package com.deutschmeister.core;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;

/** Public DW feeds only. Media and manuscripts are not written to the card store. */
public final class Dw {
    public static final String[] sections={"Nachrichten","Alltagsdeutsch","Video-Thema"};
    private static final String[] feeds={"lgn","alltagsdeutsch","videothema"};
    public final String title,page,media;
    public final boolean video;
    private Dw(String title,String page,String media){
        this.title=title;this.page=page;this.media=media;video=media.endsWith(".mp4");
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
    public static Dw sample(boolean topic){
        return new Dw(topic?"Im Weihnachtsstress":"09.12.2026 · Nachrichten",
          "https://learngerman.dw.com/de/"+(topic?"im-weihnachtsstress/l-18845472/lm":"09122026-langsam-gesprochene-nachrichten/a-80176823"),
          "https://radiodownloaddw-a.akamaihd.net/Events/dwelle/dira/mp3/deutschkurse/"+(topic?"alltagsdeutsch/66081A43_2.mp3":"langsamenachrichten/E64D1A06_2.mp3"));
    }
    public String transcript()throws IOException{
        String s=plain(match(read(page),"data-testid=\"richtext-content-container\"[^>]*>(.*?)</div>").replace("<h2>","§DW§<h2>")).replace("§DW§","\n").trim();
        if(s.length()<100)throw new IOException("Kein Manuskript verfügbar");
        return s;
    }
    public static String[] portions(String script){
        return script.split("\\n{2,}");
    }
    public String questions(){
        if(page.contains("18845472"))return "1. Warum entstehen zu Weihnachten Konflikte?\n2. Welche Erwartungen treffen aufeinander?\n3. Welche Rolle spielen alte Familienmuster?\n4. Was sollte man vorher besprechen?\n5. Wie lassen sich die Aufgaben verteilen?";
        return "1. Worum geht es konkret?\n2. Wer ist betroffen?\n3. Welche Gründe werden genannt?\n4. Welche Folgen hat das? Nenne ein Detail.\n5. Wie würdest du die Situation im Team zusammenfassen?";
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
