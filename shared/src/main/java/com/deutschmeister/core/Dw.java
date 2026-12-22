package com.deutschmeister.core;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;

/** Public DW feeds only. Media and manuscripts are not written to the card store. */
public final class Dw {
    public static final String[] sections={"Langsam gesprochene Nachrichten","Alltagsdeutsch · Test"};
    private static final String[] feeds={"lgn","alltagsdeutsch"};
    public final String title,page,media;
    private Dw(String title,String page,String media){
        this.title=title;this.page=page;this.media=media;
    }
    private static String read(String address)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(URI.create(address).toASCIIString()).openConnection();
        c.setConnectTimeout(9000);c.setReadTimeout(15000);c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        try{
            if(c.getResponseCode()!=200)throw new IOException("DW HTTP "+c.getResponseCode());
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];int n;
                while((n=in.read(buf))!=-1){
                    if(out.size()+n>4000000)throw new IOException("DW: Datei zu groß");
                    out.write(buf,0,n);
                }
                return out.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }
    static String match(String s,String regex){
        Matcher m=Pattern.compile(regex,Pattern.DOTALL).matcher(s);
        return m.find()?m.group(1):"";
    }
    static String plain(String s){
        return s.replaceAll("(?i)<(?:br\\s*/?|/p|/h2)>","\n").replaceAll("<[^>]+>","")
            .replace("&bdquo;","„").replace("&ldquo;","“").replace("&rdquo;","”")
            .replace("&rsquo;","’").replace("&ndash;","–").replace("&hellip;","…")
            .replace("&quot;","\"").replace("&#39;","'").replace("&nbsp;"," ").replace("&#160;"," ")
            .replace("&amp;","&").replaceAll("[\\t \\u00a0]+"," ").replaceAll("\\s*\\n\\s*","\n").trim();
    }
    public static List<Dw> list(int section)throws IOException{
        List<Dw> out=new ArrayList<>();
        String rss=read("https://rss.dw.com/xml/DKpodcast_"+feeds[section]+"_de");
        for(String part:rss.split("<item>")){
            if(!part.contains("</item>"))continue;
            String page=match(part,"<link>(https://learngerman\\.dw\\.com/de/[^?<]+)");
            String title=plain(match(part,"<title>(.*?)</title>"));
            String media=match(part,"<enclosure url=\"(https://(?:radio|tv)downloaddw-a\\.akamaihd\\.net/[^\"?]+\\.(?:mp3|mp4))\"");
            if(!page.matches(".*/[al]-[0-9]+")||media.isEmpty()||title.isEmpty())continue;
            out.add(new Dw(title,page+(section==0?"":"/lm"),media));
        }
        if(out.isEmpty())throw new IOException("Keine DW-Beiträge gefunden");
        return out;
    }
    public static final class Choice {
        public final String label;
        public final boolean correct;
        Choice(String label, boolean correct){this.label=label;this.correct=correct;}
    }
    public static final class Lesson {
        public final String script;
        public final List<Choice> test=new ArrayList<>();
        public boolean generated;
        public Lesson(String script){this.script=script;}
        public void parseTest(String html){
            // Only independent assertions from the DW multiple-selection exercise.
            if(!html.contains("\"selectionType\":\"MULTIPLE\""))return;
            Matcher rows=Pattern.compile("\"alternativeText\":\"([^\"\\\\]{10,600})\",\"isCorrect\":(true|false)").matcher(html);
            while(rows.find())test.add(new Choice(plain(rows.group(1)),Boolean.parseBoolean(rows.group(2))));
            if(test.size()<2||test.size()>15||test.stream().noneMatch(c->c.correct))test.clear();
        }
        public void fallback(){
            if(!test.isEmpty())return;
            generated=true;
            Set<String> seen=new HashSet<>();
            for(String sentence:script.split("(?<=[.!?])\\s+|\\n")){
                if(sentence.length()<45||sentence.length()>180)continue;
                Matcher words=Pattern.compile("\\b\\p{Lu}\\p{L}{5,}\\b").matcher(sentence);
                if(words.find(3)&&seen.add(words.group())){
                    test.add(new Choice(sentence.substring(0,words.start())+" […] "+sentence.substring(words.end())+"|"+words.group(),true));
                    if(test.size()==5)break;
                }
            }
        }
        public String prompt(int i){return test.get(i).label.split("\\|",2)[0];}
        public String solution(int i){return generated?test.get(i).label.split("\\|",2)[1]:(test.get(i).correct?"Ja":"Nein");}
        public String grade(List<String> answers){
            int score=0;
            StringBuilder errors=new StringBuilder();
            for(int i=0;i<test.size();i++){
                if(i<answers.size()&&solution(i).equalsIgnoreCase(answers.get(i).trim()))score++;
                else errors.append("\n").append(i+1).append(". ").append(prompt(i)).append(" → ").append(solution(i));
            }
            return score+" / "+test.size()+" richtig"+errors;
        }
        public String instruction(){return generated?"Lückentest · Ergänze das fehlende Wort.":"DW · Was ist richtig? Markiere alle zutreffenden Aussagen.";}
    }
    public Lesson lesson(boolean topic)throws IOException{
        String html=read(page);
        Lesson l=new Lesson(transcript(html));
        if(topic){
            String href=match(html,"href=\"(/de/[^\"/]+/l-\\d+/e-\\d+)\"");
            if(!href.isEmpty())try{l.parseTest(read("https://learngerman.dw.com"+href));}catch(IOException ignored){}
            l.fallback();
        }
        return l;
    }
    private String transcript(String html)throws IOException{
        String s=plain(match(html,"data-testid=\"richtext-content-container\"[^>]*>(.*?)</div>").replace("<h2>","§DW§<h2>")).replace("§DW§","\n").trim();
        if(s.length()<100)throw new IOException("Kein Manuskript verfügbar");
        return s;
    }
    /** Advance only after successful audio completion, never on a failed voice. */
    public static final class Sequence {
        private final int size;
        public int index,played;
        public Sequence(int size,int start){
            if(start<0||start>=size)throw new IllegalArgumentException();
            this.size=size;index=start;
        }
        public static final int HOLD = -2;
        // A replay never consumes the next sentence, including at the end.
        public int afterPlayback(int repeats,boolean automatic,boolean once){
            if(once || (!automatic && played+1>=repeats && index<size-1)){
                played=0;
                return HOLD;
            }
            return completed(repeats);
        }
        // Returns the writing pause in milliseconds, or -1 at the end.
        public int completed(int repeats){
            if(++played<repeats)return 1700;
            played=0;
            if(index==size-1)return -1;
            index++;
            return 5000;
        }
    }
    public static List<String> sentences(String script){
        List<String> result=new ArrayList<>();
        for(String line:script.split("\\n")){
            if(line.trim().isEmpty())continue;
            String[] words=line.trim().split("\\s+");
            for(int[] bounds:DictationText.chunks(words,0,3200))
                result.add(String.join(" ",Arrays.copyOfRange(words,bounds[0],bounds[1])));
        }
        return result;
    }
    public static String time(int seconds){
        return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
    }
    public static String[] portions(String script){
        return script.split("\\n{2,}");
    }
    public static String check(String typed,String ref){
        StringBuilder b=new StringBuilder();
        for(Practice.Mark m:Practice.diff(typed,ref,1)){
            if(m.text.startsWith("😠"))b.append("− abweichend · [ ] fehlt\n");
            else if(m.color<0&&!m.text.startsWith("["))b.append("−").append(m.text);
            else b.append(m.text);
        }
        return b.toString();
    }
    public static class Cards {
        private final File file;
        private final Properties data=new Properties();
        public Cards(File dir)throws IOException{
            file=new File(dir,"dw-beruf.properties");
            if(file.exists())try(InputStream in=new FileInputStream(file)){data.load(in);}
        }
        private void save()throws IOException{
            Files.createDirectories(file.getParentFile().toPath());
            File tmp=new File(file+".tmp");
            try(OutputStream out=new FileOutputStream(tmp)){data.store(out,null);}
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        public String add(String input,String text)throws IOException{
            String term=input.replaceAll("\\s+"," ").trim();
            if(term.isEmpty()||term.length()>300)return "Bitte 1–300 Zeichen auswählen.";
            for(String old:data.stringPropertyNames())if(old.equalsIgnoreCase(term))return "Bereits im Wortschatz";
            String context="";
            for(String sentence:text.split("(?<=[.!?])\\s+|\\n")){
                if(sentence.length()<=500&&sentence.toLowerCase(Locale.GERMAN).contains(term.toLowerCase(Locale.GERMAN))){
                    context=sentence;break;
                }
            }
            data.setProperty(term,"0|0|"+context);
            try{save();}catch(IOException e){data.remove(term);throw e;}
            return "Gespeichert · Wortschatz B2 Beruf";
        }
        public List<String> due(){
            List<String> rows=new ArrayList<>();
            for(String t:data.stringPropertyNames())if(Long.parseLong(fields(t)[1])<=LocalDate.now().toEpochDay())rows.add(t);
            Collections.sort(rows);return rows;
        }
        private String[] fields(String t){return data.getProperty(t).split("\\|",3);}
        public String prompt(String t){
            String hint=fields(t)[2].replaceAll("(?iu)"+Pattern.quote(t),"[…]");
            return (hint.isEmpty()||hint.equals("[…]")?"Ergänze das Wort oder die Wendung":hint)
                +"\n"+t.substring(0,1)+"… · "+t.length()+" Zeichen";
        }
        public void rate(String t,boolean known)throws IOException{
            String[] f=fields(t);int stage=known?Math.min(4,Integer.parseInt(f[0])+1):0;
            long day=LocalDate.now().toEpochDay()+new int[]{0,1,3,7,14}[stage];
            String old=data.getProperty(t);
            data.setProperty(t,stage+"|"+day+"|"+f[2]);
            try{save();}catch(IOException e){data.setProperty(t,old);throw e;}
        }
    }
}
