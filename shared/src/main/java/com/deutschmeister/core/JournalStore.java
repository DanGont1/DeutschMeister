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
    public static String hash(String s){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte v:b){int n=v&255;out.append("0123456789abcdef".charAt(n>>>4)).append("0123456789abcdef".charAt(n&15));}return out.toString();}catch(Exception e){throw new IllegalStateException(e);}}
    public static List<String> sentences(String text){ArrayList<String> out=new ArrayList<>();for(String line:text.replaceAll("(?<=[.!?])(?=[A-ZÄÖÜ])"," ").split("\\R")){BreakIterator it=BreakIterator.getSentenceInstance(Locale.GERMANY);it.setText(line);for(int a=it.first(),b=it.next();b!=BreakIterator.DONE;a=b,b=it.next()){String s=normalize(line.substring(a,b));if(!s.isEmpty())out.add(s);}}return out;}
    public static int prefix(String expected,String typed){int i=0;while(i<Math.min(expected.length(),typed.length())&&expected.charAt(i)==typed.charAt(i))i++;return i;}
    public static String route(String level){switch(level){case "A1":case "A2":return "A1_A2";case "B1":case "B2":return "B1_B2";case "B2 Beruf":case "C1":case "C2":return "BERUF";default:return "UNKNOWN";}}
    public static String agreedLevel(String a,String b){
        if(!LEVELS.contains(a)||!LEVELS.contains(b)||"Offen".equals(a)||"Offen".equals(b)||!route(a).equals(route(b)))return "Offen";
        return LEVELS.indexOf(a)<=LEVELS.indexOf(b)?a:b;
    }
    /** Bounded representative excerpt, retaining the beginning, middle and end. */
    public static String excerpt(String text){String t=normalize(text);if(t.length()<=1200)return t;int m=t.length()/2;return t.substring(0,380)+"\n[…]\n"+t.substring(m-190,m+190)+"\n[…]\n"+t.substring(t.length()-380);}
    private Properties read() throws IOException {Properties p=new Properties();if(Files.exists(file)){if(Files.size(file)>LIMIT)throw new IOException("Journal zu groß");try(InputStream in=Files.newInputStream(file)){p.load(in);}if(!"dm-journal-1".equals(p.getProperty("format")))throw new IOException("Unbekanntes Journalformat");}else p.setProperty("format","dm-journal-1");return p;}
    private void save(Properties p) throws IOException {Files.createDirectories(file.getParent());Path temp=Files.createTempFile(file.getParent(),"journal-",".tmp");try{try(OutputStream out=Files.newOutputStream(temp)){p.store(out,"DeutschMeister - private Daten, keine API-Schluessel");}if(Files.size(temp)>LIMIT)throw new IOException("Journal zu groß");try{Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(temp);}}
    private static String day(LocalDate d){return "day."+d;}
    private static String reviewKey(LocalDate d,String s){return "review."+d+"."+hash(normalize(s))+".";}
    private static String lib(String s){return "sentence."+hash(key(s))+".";}
    private static boolean estimated(Properties p,String base){return p.getProperty(base+"source","").startsWith("Lokal geschätzt");}
    /** One atomic pass; does not replace any existing online or manually curated classification. */
    public synchronized int estimateAll(Collection<String> texts)throws IOException{
        Properties p=read();int n=0;
        for(String text:texts){if(text.length()>3000||key(text).isEmpty())continue;String k=lib(text);
            if(p.containsKey(k+"text")&&(p.getProperty(k+"source","").startsWith("KI ")||!(estimated(p,k)||"Offen".equals(p.getProperty(k+"level")))))continue;
            String level=LevelEstimate.sentence(text);if(!p.containsKey(k+"text")||(!level.equals("Offen")&&"Offen".equals(p.getProperty(k+"level")))){if(!p.containsKey(k+"text"))p.setProperty(k+"text",text);p.setProperty(k+"level",level);p.setProperty(k+"source","Lokal geschätzt · nicht sprachlich geprüft");n++;}
        }
        if(n>0)save(p);return n;
    }
    public synchronized int estimatedCount()throws IOException{Properties p=read();int n=0;for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".source")&&p.getProperty(k).startsWith("Lokal geschätzt"))n++;return n;}
    public synchronized int putMaterialEstimates(Map<String,String> values)throws IOException{Properties p=read();int n=0;for(Map.Entry<String,String> e:values.entrySet()){if(!LEVELS.contains(e.getValue())||"Offen".equals(e.getValue()))continue;String k=hash(e.getKey());if(!p.containsKey("material."+k)||"Offen".equals(p.getProperty("material."+k))){p.setProperty("material."+k,e.getValue());p.setProperty("materialEstimate."+k,"true");n++;}}if(n>0)save(p);return n;}
    public synchronized int estimatedMaterialCount()throws IOException{Properties p=read();int n=0;for(String k:p.stringPropertyNames())if(k.startsWith("materialEstimate."))n++;return n;}
    /** User-authored exercises, indexed by route/module and stored in the existing journal backup. */
    public synchronized void addExercise(String route,String module,String prompt,String solution,String explanation)throws IOException{
        if(!Arrays.asList("A1_A2","B1_B2","BERUF").contains(route)||!Arrays.asList("WORDS","GRAMMAR","SENTENCE","PARAPHRASE","PROFESSIONAL","FORUM","COMPLAINT","PRESENT").contains(module)||prompt.trim().isEmpty()||solution.trim().isEmpty()||prompt.length()>8000||solution.length()>16000||explanation.length()>8000)throw new IOException("Aufgabe und Musterlösung eingeben (max. 8000/16000 Zeichen).");
        Properties p=read();String prefix="exercise."+route+"."+module+".";String id=hash(prompt.trim()+"\n"+solution.trim());for(String k:p.stringPropertyNames())if(k.startsWith(prefix)&&k.endsWith("."+id+".prompt"))return;
        String base=prefix+String.format(Locale.ROOT,"%013d",System.currentTimeMillis())+"."+id+".";
        p.setProperty(base+"prompt",prompt.trim());p.setProperty(base+"solution",solution.trim());p.setProperty(base+"explanation",explanation.trim());save(p);
    }
    public synchronized List<String[]> exercises(String route,String module)throws IOException{
        Properties p=read();String prefix="exercise."+route+"."+module+".";List<String> keys=new ArrayList<>(p.stringPropertyNames());Collections.sort(keys);List<String[]> out=new ArrayList<>();
        for(String k:keys)if(k.startsWith(prefix)&&k.endsWith(".prompt")){String base=k.substring(0,k.length()-6);String solution=p.getProperty(base+"solution","");if(!solution.isEmpty())out.add(new String[]{p.getProperty(k),solution,p.getProperty(base+"explanation","")});}return out;
    }
    public synchronized List<String> exerciseSources()throws IOException{Properties p=read();List<String> out=new ArrayList<>();for(String k:p.stringPropertyNames())if(k.startsWith("exercise.")&&k.endsWith(".solution"))out.addAll(sentences(p.getProperty(k)));return out;}

    public synchronized String text(LocalDate d)throws IOException{return read().getProperty(day(d),"");}
    public synchronized void text(LocalDate d,String text)throws IOException{if(text.length()>100000)throw new IOException("Maximal 100000 Zeichen pro Tag");Properties p=read();p.setProperty(day(d),text);save(p);}
    public static final class Review {
        public final String original,corrected,explanation,level,issue,typed;public final boolean approved;
        public Review(String o,String c,String e,String l,String i,boolean a,String t){original=o;corrected=c;explanation=e;level=l;issue=i;approved=a;typed=t;}
        public boolean complete(){return approved&&corrected.equals(typed.replaceFirst("\\s+$", ""));}
    }
    /** Immutable original/correction snapshots; later edits never erase an earlier analysis. */
    public static final class FullReview {
        public final String original,corrected,explanation,typed;
        public final boolean approved;
        public final List<String> levels;
        public FullReview(String o,String c,String e,boolean a,String t,List<String> l){original=o;corrected=c;explanation=e;approved=a;typed=t;levels=Collections.unmodifiableList(new ArrayList<>(l));}
        public boolean complete(){return approved&&corrected.equals(typed.replaceFirst("\\s+$", ""));}
    }
    private static String fullKey(LocalDate d,String text){return "full."+d+"."+hash(text)+".";}
    private static FullReview full(Properties p,String k){if(!p.containsKey(k+"original"))return null;String ls=p.getProperty(k+"levels","");return new FullReview(p.getProperty(k+"original"),p.getProperty(k+"corrected",""),p.getProperty(k+"explanation",""),Boolean.parseBoolean(p.getProperty(k+"approved","false")),p.getProperty(k+"typed",""),ls.isEmpty()?Collections.emptyList():Arrays.asList(ls.split("\\|",-1)));}
    public synchronized List<FullReview> fullReviews(LocalDate d)throws IOException{Properties p=read();List<String> keys=new ArrayList<>();String prefix="full."+d+".";for(String k:p.stringPropertyNames())if(k.startsWith(prefix)&&k.endsWith(".original"))keys.add(k.substring(0,k.length()-8));keys.sort(Comparator.comparingLong((String k)->Long.parseLong(p.getProperty(k+"saved","0"))).reversed().thenComparing(k->k));List<FullReview> out=new ArrayList<>();for(String k:keys)out.add(full(p,k));return out;}
    public synchronized void putFull(LocalDate d,FullReview v)throws IOException{if(v.original.trim().isEmpty()||v.original.length()>8000||v.corrected.length()>16000||v.explanation.length()>24000||!LEVELS.containsAll(v.levels))throw new IOException("Ungültige Textkorrektur");if(v.approved&&v.corrected.trim().isEmpty())throw new IOException("Korrektur fehlt");Properties p=read();String k=fullKey(d,v.original);FullReview old=full(p,k);if(old!=null&&old.approved&&!v.approved)return;p.setProperty(k+"original",v.original);p.setProperty(k+"corrected",v.corrected);p.setProperty(k+"explanation",v.explanation);p.setProperty(k+"approved",Boolean.toString(v.approved));p.setProperty(k+"typed",old!=null&&old.corrected.equals(v.corrected)?old.typed:v.typed);p.setProperty(k+"levels",String.join("|",v.levels));p.setProperty(k+"saved",Long.toString(System.currentTimeMillis()));if(v.approved){List<String> sentences=sentences(v.corrected);for(int i=0;i<sentences.size();i++){String a=sentences.get(i);if(a.length()<=3000)add(p,a,v.levels.size()==sentences.size()?v.levels.get(i):"Offen","KI doppelt geprüft · Lerntagebuch "+d);}}save(p);}
    public synchronized void practiceFull(LocalDate d,String original,String typed)throws IOException{Properties p=read();String k=fullKey(d,original);FullReview v=full(p,k);if(v==null||!v.approved||typed.length()>32000)throw new IOException("Keine freigegebene Textkorrektur / Text zu lang");p.setProperty(k+"typed",typed);save(p);}
    public synchronized Map<String,String> materialLevels()throws IOException{Properties p=read();Map<String,String> out=new HashMap<>();for(String k:p.stringPropertyNames())if(k.startsWith("material."))out.put(k.substring(9),p.getProperty(k));return out;}
    public synchronized void putMaterialLevel(String trackKey,String level)throws IOException{if(!LEVELS.contains(level))throw new IOException("Ungültiges Audio-Niveau");Properties p=read();p.setProperty("material."+hash(trackKey),level);p.remove("materialEstimate."+hash(trackKey));save(p);}
    public synchronized Map<String,Integer> inventory(Collection<String> sources)throws IOException{Properties p=read();Set<String> unique=new HashSet<>();for(String s:sources){String k=key(s);if(!k.isEmpty())unique.add(k);}Map<String,Integer> out=new LinkedHashMap<>();for(String l:LEVELS)out.put(l,0);for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".text")){String base=k.substring(0,k.length()-4);unique.add(key(p.getProperty(k)));String l=p.getProperty(base+"level","Offen");out.put(l,out.getOrDefault(l,0)+1);}int indexed=out.values().stream().mapToInt(Integer::intValue).sum();out.put("Nicht geprüft",Math.max(0,unique.size()-indexed));out.put("Gesamt",unique.size());return out;}
    private static Review review(Properties p,String k){if(!p.containsKey(k+"original"))return null;return new Review(p.getProperty(k+"original"),p.getProperty(k+"corrected",""),p.getProperty(k+"explanation",""),p.getProperty(k+"level","Offen"),p.getProperty(k+"issue",""),Boolean.parseBoolean(p.getProperty(k+"approved","false")),p.getProperty(k+"typed",""));}
    public synchronized Review review(LocalDate d,String s)throws IOException{return review(read(),reviewKey(d,s));}
    public synchronized List<Review> reviews(LocalDate d)throws IOException{Properties p=read();List<Review> list=new ArrayList<>();for(String s:new LinkedHashSet<>(sentences(p.getProperty(day(d),"")))){Review r=review(p,reviewKey(d,s));if(r!=null)list.add(r);}return list;}
    public synchronized List<String> pending(LocalDate d)throws IOException{Properties p=read();Set<String> out=new LinkedHashSet<>();for(String s:sentences(p.getProperty(day(d),"")))if(review(p,reviewKey(d,s))==null)out.add(s);return new ArrayList<>(out);}
    public synchronized void putReview(LocalDate d,Review r)throws IOException{if(!LEVELS.contains(r.level)||r.original.length()>3000||r.corrected.length()>3000||r.explanation.length()>6000)throw new IOException("Ungültige Korrektur");Properties p=read();String k=reviewKey(d,r.original);Review old=review(p,k);String typed=old!=null&&old.corrected.equals(r.corrected)?old.typed:r.typed;p.setProperty(k+"original",r.original);p.setProperty(k+"corrected",r.corrected);p.setProperty(k+"explanation",r.explanation);p.setProperty(k+"level",r.level);p.setProperty(k+"issue",r.issue);p.setProperty(k+"approved",Boolean.toString(r.approved));p.setProperty(k+"typed",typed);if(r.approved&&!r.corrected.isEmpty())add(p,r.corrected,r.level,"KI doppelt geprüft · Lerntagebuch "+d);save(p);}
    public synchronized void practice(LocalDate d,String original,String typed)throws IOException{Properties p=read();String k=reviewKey(d,original);Review r=review(p,k);if(r==null||!r.approved)throw new IOException("Keine freigegebene Korrektur");if(typed.length()>6000)throw new IOException("Text zu lang");p.setProperty(k+"typed",typed);save(p);}
    private static void add(Properties p,String s,String level,String source){if(key(s).isEmpty())return;String k=lib(s);if(p.containsKey(k+"text")&&!((estimated(p,k)||p.getProperty(k+"source","").startsWith("Nicht freigegeben")||"Offen".equals(p.getProperty(k+"level")))&&source.startsWith("KI ")&&!"Offen".equals(level)))return;p.setProperty(k+"text",s);p.setProperty(k+"level",level);p.setProperty(k+"source",source);}
    public synchronized void classify(String s,String level,String source)throws IOException{if(!LEVELS.contains(level)||s.length()>3000)throw new IOException("Ungültiger Satz");Properties p=read();add(p,s,level,source);save(p);}
    public synchronized void classifyBatch(List<String> sentences,List<String> levels,String source)throws IOException{
        if(sentences.size()!=levels.size()||sentences.size()>12)throw new IOException("Ungültiges Paket");
        Properties p=read();
        for(int i=0;i<sentences.size();i++){String v=sentences.get(i),l=levels.get(i);if(!LEVELS.contains(l)||v.length()>3000||key(v).isEmpty())throw new IOException("Ungültiger Satz");if("Offen".equals(l)&&estimated(p,lib(v))){p.setProperty(lib(v)+"source","Lokal geschätzt · KI unsicher");}else add(p,v,l,"Offen".equals(l)?"Nicht freigegeben · "+source:"KI geprüft · "+source);}
        save(p);
    }
    /** Do not overwrite an existing approved sentence; allow an explicitly requested retry of uncertain entries. */
    public synchronized Set<String> classifiedKeys(boolean includeUncertain)throws IOException{
        Properties p=read();Set<String> out=new HashSet<>();
        for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".text")&&((estimated(p,k.substring(0,k.length()-4))&&includeUncertain&&p.getProperty(k.substring(0,k.length()-4)+"source","").contains("KI unsicher"))||(!estimated(p,k.substring(0,k.length()-4))&&(includeUncertain||!"Offen".equals(p.getProperty(k.substring(0,k.length()-4)+"level"))))))out.add(key(p.getProperty(k)));
        return out;
    }
    public synchronized List<String> uncertainTexts()throws IOException{
        Properties p=read();List<String> out=new ArrayList<>();
        for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".text")&&("Offen".equals(p.getProperty(k.substring(0,k.length()-4)+"level"))||p.getProperty(k.substring(0,k.length()-4)+"source","").contains("KI unsicher")))out.add(p.getProperty(k));
        return out;
    }
    public synchronized Set<String> vocabularyTerms()throws IOException{
        Properties p=read();Set<String> out=new HashSet<>();String prefix="KI geprüft · Wortschatz: ";
        for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".source")&&p.getProperty(k).startsWith(prefix))out.add(key(p.getProperty(k).substring(prefix.length())));
        return out;
    }
    public synchronized boolean classified(String s)throws IOException{return read().containsKey(lib(s)+"text");}
    public synchronized Set<String> classifiedKeys()throws IOException{Properties p=read();Set<String> out=new HashSet<>();for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".text"))out.add(key(p.getProperty(k)));return out;}
    public synchronized Map<String,Integer> counts()throws IOException{Properties p=read();Map<String,Integer> out=new LinkedHashMap<>();for(String l:LEVELS)out.put(l,0);for(String k:p.stringPropertyNames())if(k.startsWith("sentence.")&&k.endsWith(".level")){String l=p.getProperty(k);out.put(l,out.getOrDefault(l,0)+1);}return out;}
    public synchronized List<String> library(String level,int max)throws IOException{Properties p=read();List<String> out=new ArrayList<>();List<String> keys=new ArrayList<>(p.stringPropertyNames());Collections.sort(keys);for(String k:keys)if(k.startsWith("sentence.")&&k.endsWith(".text")){String base=k.substring(0,k.length()-4);if(level.equals("Alle")||level.equals(p.getProperty(base+"level")))out.add(p.getProperty(k)+"\n["+p.getProperty(base+"level")+" · "+p.getProperty(base+"source")+"]");if(out.size()>=max)break;}return out;}
    public synchronized List<String> practiceTexts(String[] levels,int max)throws IOException{return practiceTexts(levels,max,false);}
    public synchronized List<String> practiceTexts(String[] levels,int max,boolean includeEstimated)throws IOException{Properties p=read();Set<String> allowed=new HashSet<>(Arrays.asList(levels));List<String> out=new ArrayList<>();List<String> keys=new ArrayList<>(p.stringPropertyNames());Collections.sort(keys);for(String k:keys)if(k.startsWith("sentence.")&&k.endsWith(".text")){String base=k.substring(0,k.length()-4);if(allowed.contains(p.getProperty(base+"level"))&&(p.getProperty(base+"source","").startsWith("KI ")||(includeEstimated&&estimated(p,base))))out.add(p.getProperty(k));if(out.size()>=max)break;}return out;}
    public synchronized Map<String,Integer> errors()throws IOException{Properties p=read();Map<String,Integer> out=new TreeMap<>();for(String k:p.stringPropertyNames())if(k.startsWith("review.")&&k.endsWith(".issue")){String v=p.getProperty(k);String b=k.substring(0,k.length()-5);if(!v.isEmpty()&&!v.equals("Keine")&&Boolean.parseBoolean(p.getProperty(b+"approved")))out.put(v,out.getOrDefault(v,0)+1);}return out;}
    public synchronized void exportTo(OutputStream out)throws IOException{read().store(out,"Private DeutschMeister Journal-Sicherung");}
    /** Merge-only backup: keep current drafts; imported conflicting day preserved separately. */
    public synchronized int importFrom(InputStream in)throws IOException{ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(buf.size()+n>LIMIT)throw new IOException("Backup zu groß");buf.write(b,0,n);}Properties incoming=new Properties();incoming.load(new ByteArrayInputStream(buf.toByteArray()));if(!"dm-journal-1".equals(incoming.getProperty("format")))throw new IOException("Falsches Backupformat");Properties p=read();int n=0;for(String k:incoming.stringPropertyNames()){if(k.equals("format"))continue;String v=incoming.getProperty(k);if(!k.matches("(?:day\\.\\d{4}-\\d{2}-\\d{2}|review\\.\\d{4}-\\d{2}-\\d{2}\\.[0-9a-f]{64}\\.(?:original|corrected|explanation|level|issue|approved|typed)|full\\.\\d{4}-\\d{2}-\\d{2}\\.[0-9a-f]{64}\\.(?:original|corrected|explanation|approved|typed|levels|saved)|sentence\\.[0-9a-f]{64}\\.(?:text|level|source)|material\\.[0-9a-f]{64}|materialEstimate\\.[0-9a-f]{64}|exercise\\.(?:A1_A2|B1_B2|BERUF)\\.(?:WORDS|GRAMMAR|SENTENCE|PARAPHRASE|PROFESSIONAL|FORUM|COMPLAINT|PRESENT)\\.[0-9]{13}\\.[0-9a-f]{64}\\.(?:prompt|solution|explanation)|conflict\\.[0-9a-f]{64})")||v.length()>100000)throw new IOException("Ungültiges Backupfeld");if(k.endsWith(".saved")&&!v.matches("[0-9]{1,16}"))throw new IOException("Ungültiger Zeitstempel");if((k.endsWith(".level")||k.startsWith("material."))&&!LEVELS.contains(v))throw new IOException("Ungültiges Niveau");if(!p.containsKey(k)){p.setProperty(k,v);n++;}else if(k.startsWith("day.")&&!p.getProperty(k).equals(v)&&!v.isEmpty()){String ck="conflict."+hash(k+v);if(!p.containsKey(ck)){p.setProperty(ck,k+"\n"+v);n++;}}}save(p);return n;}
    public synchronized List<String> conflicts()throws IOException{Properties p=read();List<String> list=new ArrayList<>();for(String k:p.stringPropertyNames())if(k.startsWith("conflict."))list.add(p.getProperty(k));return list;}
}
