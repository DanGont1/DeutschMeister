package com.deutschmeister.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.text.BreakIterator;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;

/** Portable, local journal and level index. No credentials or network access. */
public final class JournalStore {
    public static final List<String> LEVELS=Collections.unmodifiableList(Arrays.asList("A1","A2","B1","B2","B2 Beruf","C1","C2","Offen"));
    private static final long LIMIT=40L*1024*1024;
    private static final java.util.concurrent.ConcurrentMap<Path,JournalStore> INSTANCES=new java.util.concurrent.ConcurrentHashMap<>();
    private final Path file;
    public static JournalStore open(Path file){return INSTANCES.computeIfAbsent(file.toAbsolutePath().normalize(),JournalStore::new);}
    public JournalStore(Path file){this.file=file.toAbsolutePath().normalize();}
    public static String normalize(String s){return Normalizer.normalize(s,Normalizer.Form.NFC).replaceAll("\\s+"," ").trim();}
    public static String key(String s){return normalize(s).toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim();}
    public static String hash(String s){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte v:b)out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    public static List<String> sentences(String text){ArrayList<String> out=new ArrayList<>();for(String line:text.split("\\R")){BreakIterator it=BreakIterator.getSentenceInstance(Locale.GERMANY);it.setText(line);for(int a=it.first(),b=it.next();b!=BreakIterator.DONE;a=b,b=it.next()){String s=normalize(line.substring(a,b));if(!s.isEmpty())out.add(s);}}return out;}
    public static int prefix(String expected,String typed){int i=0;while(i<Math.min(expected.length(),typed.length())&&expected.charAt(i)==typed.charAt(i))i++;return i;}
    private Properties read() throws IOException {Properties p=new Properties();if(Files.exists(file)){if(Files.size(file)>LIMIT)throw new IOException("Journal zu groß");try(InputStream in=Files.newInputStream(file)){p.load(in);}if(!"dm-journal-1".equals(p.getProperty("format")))throw new IOException("Unbekanntes Journalformat");}else p.setProperty("format","dm-journal-1");return p;}
    private void save(Properties p) throws IOException {Files.createDirectories(file.getParent());Path temp=Files.createTempFile(file.getParent(),"journal-",".tmp");try{try(OutputStream out=Files.newOutputStream(temp)){p.store(out,"DeutschMeister - private Daten, keine API-Schluessel");}if(Files.size(temp)>LIMIT)throw new IOException("Journal zu groß");try{Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    private static String day(LocalDate d){return "day."+d;}
    private static String reviewKey(LocalDate d,String s){return "review."+d+"."+hash(normalize(s))+".";}
    private static String lib(String s){return "sentence."+hash(key(s))+".";}
    public synchronized String text(LocalDate d)throws IOException{return read().getProperty(day(d),"");}
    public synchronized void text(LocalDate d,String text)throws IOException{if(text.length()>100000)throw new IOException("Maximal 100000 Zeichen pro Tag");Properties p=read();p.setProperty(day(d),text);save(p);}
    public static final class Review {
        public final String original,corrected,explanation,level,issue,typed;public final boolean approved;
        public Review(String o,String c,String e,String l,String i,boolean a,String t){original=o;corrected=c;explanation=e;level=l;issue=i;approved=a;typed=t;}
        public boolean complete(){return approved&&corrected.equals(typed);}
    }
    private static Review review(Properties p,String k){if(!p.containsKey(k+"original"))return null;return new Review(p.getProperty(k+"original"),p.getProperty(k+"corrected",""),p.getProperty(k+"explanation",""),p.getProperty(k+"level","Offen"),p.getProperty(k+"issue",""),Boolean.parseBoolean(p.getProperty(k+"approved","false")),p.getProperty(k+"typed",""));}
    public synchronized Review review(LocalDate d,String s)throws IOException{return review(read(),reviewKey(d,s));}
    public synchronized List<Review> reviews(LocalDate d)throws IOException{Properties p=read();List<Review> list=new ArrayList<>();for(String s:new LinkedHashSet<>(sentences(p.getProperty(day(d),"")))){Review r=review(p,reviewKey(d,s));if(r!=null)list.add(r);}return list;}
    public synchronized List<String> pending(LocalDate d)throws IOException{Properties p=read();Set<String> out=new LinkedHashSet<>();for(String s:sentences(p.getProperty(day(d),"")))if(review(p,reviewKey(d,s))==null)out.add(s);return new ArrayList<>(out);}
    public synchronized void putReview(LocalDate d,Review r)throws IOException{if(!LEVELS.contains(r.level)||r.original.length()>3000||r.corrected.length()>3000||r.explanation.length()>6000)throw new IOException("Ungültige Korrektur");Properties p=read();String k=reviewKey(d,r.original);Review old=review(p,k);String typed=old!=null&&old.corrected.equals(r.corrected)?old.typed:r.typed;p.setProperty(k+"original",r.original);p.setProperty(k+"corrected",r.corrected);p.setProperty(k+"explanation",r.explanation);p.setProperty(k+"level",r.level);p.setProperty(k+"issue",r.issue);p.setProperty(k+"approved",Boolean.toString(r.approved));p.setProperty(k+"typed",typed);if(r.approved&&!r.corrected.isEmpty())add(p,r.corrected,r.level,"KI doppelt geprüft · Lerntagebuch "+d);save(p);}
    public synchronized void practice(LocalDate d,String original,String typed)throws IOException{Properties p=read();String k=reviewKey(d,original);Review r=review(p,k);if(r==null||!r.approved)throw new IOException("Keine freigegebene Korrektur");if(typed.length()>6000)throw new IOException("Text zu lang");p.setProperty(k+"typed",typed);save(p);}
    private static void add(Properties p,String s,String level,String source){if(key(s).isEmpty())return;String k=lib(s);if(p.containsKey(k+"text")&&!((p.getProperty(k+"source","").startsWith("Nicht freigegeben")||"Offen".equals(p.getProperty(k+"level")))&&source.startsWith("KI ")&&!"Offen".equals(level)))return;p.setProperty(k+"text",s);p.setProperty(k+"level",level);p.setProperty(k+"source",source);}
    public synchronized void classify(String s,String level,String source)throws IOException{if(!LEVELS.contains(level)||s.length()>3000)throw new IOException("Ungültiger Satz");Properties p=read();add(p,s,level,source);save(p);}
    public synchronized boolean classified(String s)throws IOException{return read().containsKey(lib(s)+"text");}
    public synchronized Set<String> classifiedKeys()throws IOException{Properties p=read();Set<String> out=new HashSet<>();for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".text"))out.add(key(p.getProperty(k)));return out;}
    public synchronized Map<String,Integer> counts()throws IOException{Properties p=read();Map<String,Integer> out=new LinkedHashMap<>();for(String l:LEVELS)out.put(l,0);for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".level")){String l=p.getProperty(k);out.put(l,out.getOrDefault(l,0)+1);}return out;}
    public synchronized List<String> library(String level,int max)throws IOException{Properties p=read();List<String> out=new ArrayList<>();List<String> keys=new ArrayList<>(p.stringPropertyNames());Collections.sort(keys);for(String k:keys)if(k.startsWith("sentence.")&&k.endsWith(".text")){String base=k.substring(0,k.length()-4);if(level.equals("Alle")||level.equals(p.getProperty(base+"level")))out.add(p.getProperty(k)+"\n["+p.getProperty(base+"level")+" · "+p.getProperty(base+"source")+"]");if(out.size()>=max)break;}return out;}
    public synchronized List<String> practiceTexts(String[] levels,int max)throws IOException{Properties p=read();Set<String> allowed=new HashSet<>(Arrays.asList(levels));List<String> out=new ArrayList<>();List<String> keys=new ArrayList<>(p.stringPropertyNames());Collections.sort(keys);for(String k:keys)if(k.startsWith("sentence.")&&k.endsWith(".text")){String base=k.substring(0,k.length()-4);if(allowed.contains(p.getProperty(base+"level"))&&p.getProperty(base+"source","").startsWith("KI "))out.add(p.getProperty(k));if(out.size()>=max)break;}return out;}
    public synchronized Map<String,Integer> errors()throws IOException{Properties p=read();Map<String,Integer> out=new TreeMap<>();for(String k:p.stringPropertyNames())if(k.startsWith("review.")&&k.endsWith(".issue")){String v=p.getProperty(k);String b=k.substring(0,k.length()-5);if(!v.isEmpty()&&!v.equals("Keine")&&Boolean.parseBoolean(p.getProperty(b+"approved")))out.put(v,out.getOrDefault(v,0)+1);}return out;}
    public synchronized void exportTo(OutputStream out)throws IOException{read().store(out,"Private DeutschMeister Journal-Sicherung");}
    /** Merge-only backup: keep current drafts; imported conflicting day preserved separately. */
    public synchronized int importFrom(InputStream in)throws IOException{ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(buf.size()+n>LIMIT)throw new IOException("Backup zu groß");buf.write(b,0,n);}Properties incoming=new Properties();incoming.load(new ByteArrayInputStream(buf.toByteArray()));if(!"dm-journal-1".equals(incoming.getProperty("format")))throw new IOException("Falsches Backupformat");Properties p=read();int n=0;for(String k:incoming.stringPropertyNames()){if(k.equals("format"))continue;String v=incoming.getProperty(k);if(!k.matches("(?:day\\.\\d{4}-\\d{2}-\\d{2}|review\\.\\d{4}-\\d{2}-\\d{2}\\.[0-9a-f]{64}\\.(?:original|corrected|explanation|level|issue|approved|typed)|sentence\\.[0-9a-f]{64}\\.(?:text|level|source)|conflict\\.[0-9a-f]{64})")||v.length()>100000)throw new IOException("Ungültiges Backupfeld");if(k.endsWith(".level")&&!LEVELS.contains(v))throw new IOException("Ungültiges Niveau");if(!p.containsKey(k)){p.setProperty(k,v);n++;}else if(k.startsWith("day.")&&!p.getProperty(k).equals(v)&&!v.isEmpty()){String ck="conflict."+hash(k+v);if(!p.containsKey(ck)){p.setProperty(ck,k+"\n"+v);n++;}}}save(p);return n;}
    public synchronized List<String> conflicts()throws IOException{Properties p=read();List<String> list=new ArrayList<>();for(String k:p.stringPropertyNames())if(k.startsWith("conflict."))list.add(p.getProperty(k));return list;}
}
