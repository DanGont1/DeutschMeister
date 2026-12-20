package com.deutschmeister.core;
import java.io.*;
import java.util.*;
import java.text.Normalizer;
import java.util.regex.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
public final class Practice {
 public static final String[] IDS={"DIKTAT","HOEREN","NAME","PHONE","NOTES","GRAMMAR","SENTENCE","WORDS","FORUM","COMPLAINT","PRESENT","PARAPHRASE","PROFESSIONAL","KI_SATZ","DTB"};
 public static final String[] LABELS={"Diktat","Hören","Namen","Telefonnummern","Telefonnotizen","Grammatik","Satzbau","Wortschatz","Forum","Beschwerde","Präsentation","Synonyme B1–B2","Synonyme Beruf","Satztraining","Prüfung"};
 public static String label(String key){int i=Arrays.asList(IDS).indexOf(key);return i<0?key:LABELS[i];}
 public static int mode(String k){return k.equals("PHONE")?3:k.equals("NAME")?2:k.equals("DIKTAT")||k.equals("KI_SATZ")?1:0;}
 public static String clean(String input){
  String s=Normalizer.normalize(input==null?"":input,Normalizer.Form.NFC);
  StringBuilder out=new StringBuilder();boolean pending=false;
  for(int i=0;i<s.length();){
   int c=s.codePointAt(i);i+=Character.charCount(c);
   if(Character.isWhitespace(c)||Character.isSpaceChar(c)||c==0x85){pending=out.length()>0;continue;}
   if(pending)out.append(' ');
   out.appendCodePoint(c);pending=false;
  }
  return out.toString();
 }
 static List<String> units(String s,int mode){
  s=clean(s);List<String> r=new ArrayList<>();
  if(mode>=2){
   for(int i=0;i<s.length();){
    int c=s.codePointAt(i);i+=Character.charCount(c);
    if(mode==3&&" ()/.-".indexOf(c)>=0)continue;
    r.add(new String(Character.toChars(c)));
   }
  }else{
   Matcher m=Pattern.compile("[\\p{L}\\p{M}\\p{N}]+|[^\\s]").matcher(s);
   while(m.find())r.add(m.group());
  }
  return r;
 }
 public static final class Mark {public final String text; public final int color;Mark(String t,int c){text=t;color=c;}}
 public static List<Mark> diff(String typed,String ref,int mode){
  try{return compareAnswer(typed,ref,mode);}
  catch(RuntimeException failure){
   List<Mark> fallback=new ArrayList<>();
   fallback.add(new Mark("Vergleich nicht verfügbar · deine Antwort bleibt erhalten.",0));
   if(ref!=null&&!ref.isEmpty())fallback.add(new Mark("\nMusterlösung\n"+ref,0));
   return fallback;
  }
 }
 private static List<Mark> compareAnswer(String typed,String ref,int mode){
  List<String>a=units(typed,mode),b=units(ref,mode);List<Mark> out=new ArrayList<>();
  if(mode==2||mode==4){
   a=units(clean(typed).toLowerCase(Locale.GERMAN).replace(" ",""),mode==4?3:2);
   b=units(clean(ref).toLowerCase(Locale.GERMAN).replace(" ",""),mode==4?3:2);
  }
  if(a.isEmpty()||b.isEmpty()){out.add(new Mark(b.isEmpty()?"Keine Referenz · Selbstkontrolle":"Bitte zuerst schreiben.",0));return out;}
  if(a.equals(b)){out.add(new Mark("😊 Richtig!\n"+typed,1));return out;}
  if(mode==0){
   out.add(new Mark("💡 Vergleiche deine Formulierung mit dem Beispiel. Auch andere Antworten können richtig sein.\n",0));
   out.add(new Mark("Dein Text\n"+typed+"\n\n",0));
   out.add(new Mark("Beispiel\n"+ref,1));
   return out;
  }
  out.add(new Mark("😠 Noch einmal · Rot = Abweichung, [ ] = fehlt\n",-1));
  int n=a.size(),m=b.size();String space=mode>=2?"":" ";
  // Bounded lookahead keeps long transcripts linear in length and memory.
  for(int i=0,j=0;i<n||j<m;){
   if(i<n&&j<m&&a.get(i).equals(b.get(j))){out.add(new Mark(a.get(i++)+space,1));j++;continue;}
   int x=1,y=1;
   if(i==n)x=0;else if(j==m)y=0;else outer:for(int d=1;d<=16;d++)for(int k=0;k<=d;k++){
    if(i+k<n&&j+d-k<m&&a.get(i+k).equals(b.get(j+d-k))){x=k;y=d-k;break outer;}
   }
   for(int k=0;k<x;k++)out.add(new Mark(a.get(i++)+space,-1));
   for(int k=0;k<y;k++)out.add(new Mark("["+b.get(j++)+"]"+space,mode==0?0:-1));
  }
  out.add(new Mark("\n"+(mode==0?"Musterlösung":"Richtig")+"\n"+ref,1));return out;
 }
 public static String spoken(String module,String value){
  if(module.equals("NAME")||module.equals("PHONE"))return (module.equals("NAME")?"Ich buchstabiere. ":"Telefonnummer. ")+String.join(", ",units(value,module.equals("NAME")?2:3));
  return value;
 }
 public static final class Item {
  public final String title,answer,prompt,date,id; public final File audio;
  Item(String id,String title,String prompt,String answer){
   this.id=id;this.title=title;this.prompt=prompt;this.answer=answer;date="";audio=null;
  }
  Item(File f)throws Exception{Properties p=new Properties();try(InputStream in=new FileInputStream(f)){p.load(in);}
   title=p.getProperty("title");answer=p.getProperty("answer");prompt=p.getProperty("prompt");date=p.getProperty("date");id=f.getName().replace(".properties","");audio=p.containsKey("audio")?new File(f.getParentFile(),id+("video".equals(p.getProperty("audio"))?".mp4":".mp3")):null;}
  public boolean isVideo(){return audio!=null&&audio.getName().endsWith(".mp4");}
  public String toString(){return date+" · "+title;}
 }
 public static final class Duplicate extends IOException {Duplicate(String text){super(text);}}
 /** Sort German sentences locally. Keep uncertain results in the selected course. */
 public String classify(String text)throws Exception{
  if(text.length()>100000)throw new IOException("Bitte in kürzere Abschnitte teilen.");
  List<String> sentences=JournalStore.sentences(text);
  if(sentences.isEmpty())throw new IOException("Bitte einen Satz schreiben.");
  Map<String,Integer> counts=new LinkedHashMap<>();
  int skipped=0;
  for(String sentence:sentences){
   String level=LevelEstimate.sentence(sentence);
   String route;
   switch(level){
    case "A1": case "A2": route="A1_A2";break;
    case "B1": case "B2": route="B1_B2";break;
    case "B2 Beruf": case "C1": route="BERUF";break;
    default: route=dir.getParentFile().getName();
   }
   Practice target=new Practice(dir.getParentFile().getParentFile(),route,kind);
   int end=sentence.offsetByCodePoints(0,Math.min(62,sentence.codePointCount(0,sentence.length())));
   try{
    target.save("["+level+"] "+sentence.substring(0,end),"",sentence,null);
    counts.merge(level,1,Integer::sum);
   }catch(Duplicate duplicate){skipped++;}
  }
  StringBuilder summary=new StringBuilder("Gespeichert nach Niveau");
  counts.forEach((level,count)->summary.append("\n").append(level).append(" · ").append(count));
  return summary+"\nBereits vorhanden · "+skipped;
 }
 public String addLines(String lines)throws Exception{
  int added=0,skipped=0;
  for(String raw:lines.split("\\r?\\n")){
   String s=clean(raw);if(s.isEmpty())continue;
   try{save(s.substring(0,s.offsetByCodePoints(0,Math.min(62,s.codePointCount(0,s.length())))),"",s,null);added++;}
   catch(Duplicate e){skipped++;}
  }
  if(added+skipped==0)throw new IOException("Bitte einen Satz schreiben.");
  return added+" gespeichert · "+skipped+" bereits vorhanden";
 }
 private final File dir;private final String kind;
 public Practice(File home,String level,String module){
  if(!level.matches("[A-Z0-9_]+")||!Arrays.asList(IDS).contains(module))throw new IllegalArgumentException("Niveau / Modul");
  kind=module;dir=new File(new File(home,level),module);
 }
 public List<Item> list()throws Exception{
  List<Item> out=new ArrayList<>();File[] fs=dir.listFiles((d,n)->n.endsWith(".properties"));
  if(fs!=null){Arrays.sort(fs,(a,b)->Long.compare(b.lastModified(),a.lastModified()));for(File f:fs)out.add(new Item(f));}return out;
 }
 public static void copy(InputStream in,File target)throws IOException{
  try(OutputStream o=new FileOutputStream(target)){byte[] b=new byte[32768];long size=0;int n;while((n=in.read(b))!=-1){if((size+=n)>256L*1024*1024)throw new IOException("Maximal 256 MB");o.write(b,0,n);}if(size==0)throw new IOException("Leere Datei");}
 }
 public Item save(String title,String prompt,String answer,File audio)throws Exception{
  synchronized(Practice.class){
   if(audio==null&&clean(answer).isEmpty())throw new IOException("Text oder Lösung fehlt");
   if(answer.length()>100000||prompt.length()>20000)throw new IOException("Bitte in kürzere Abschnitte teilen.");
   dir.mkdirs();MessageDigest hash=MessageDigest.getInstance("SHA-256");
   if(audio!=null){try(InputStream in=new FileInputStream(audio)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)hash.update(buf,0,n);}}
   else hash.update((clean(prompt)+"\n"+(kind.equals("PHONE")?String.join("",units(answer,3)):clean(answer))).toLowerCase(Locale.GERMAN).getBytes(StandardCharsets.UTF_8));
   StringBuilder id=new StringBuilder();for(byte b:hash.digest())id.append(String.format(Locale.ROOT,"%02x",b&255));
   File dest=new File(dir,id+".properties"),media=new File(dir,id+(audio!=null&&audio.getName().endsWith(".mp4")?".mp4":".mp3"));
   if(dest.exists())throw new Duplicate("Bereits vorhanden · "+new Item(dest));
   Properties p=new Properties();p.setProperty("title",title.trim().isEmpty()?"Eigene Aufgabe":title.trim());p.setProperty("answer",answer.trim());p.setProperty("prompt",prompt.trim());p.setProperty("date",new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.GERMANY).format(new Date()));
   File tmp=File.createTempFile("new",".tmp",dir);
   try{if(audio!=null){try(InputStream in=new FileInputStream(audio)){copy(in,media);}p.setProperty("audio",media.getName().endsWith(".mp4")?"video":"1");}
    try(OutputStream os=new FileOutputStream(tmp)){p.store(os,null);}Files.move(tmp.toPath(),dest.toPath());}
   finally{tmp.delete();if(!dest.exists())media.delete();}
   return new Item(dest);
  }
 }
}
