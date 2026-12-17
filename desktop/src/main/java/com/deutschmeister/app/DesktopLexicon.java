package com.deutschmeister.app;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;
import org.json.*;
/** Same curated seed vocabulary and Wiktionary lookup as Android. No diary text is sent. */
public final class DesktopLexicon {
    private static final String UA="DeutschMeister/Windows (https://github.com/DanGont1/DeutschMeister; vocabulary cache)";
    private final Path file;
    public DesktopLexicon(Path file){this.file=file;}
    private static String readFully(InputStream in,int max) throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[2048];int n;
        while((n=in.read(buffer))!=-1){if(out.size()+n>max)throw new Exception("Antwort zu groß");out.write(buffer,0,n);}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    private static String safe(String word){return word==null?"":word.replaceAll("[\\p{Cntrl}]","").trim();}
    private static JSONObject lookup(String word)throws Exception{
        String endpoint="https://de.wiktionary.org/w/api.php?action=query&format=json&formatversion=2&prop=revisions&rvslots=main&rvprop=content&titles="+URLEncoder.encode(word,"UTF-8");
        HttpURLConnection conn=(HttpURLConnection)new URL(endpoint).openConnection();
        conn.setConnectTimeout(8500);conn.setReadTimeout(8500);conn.setRequestProperty("User-Agent",UA);conn.setRequestProperty("Accept","application/json");
        try{
            if(conn.getResponseCode()!=200)throw new Exception("HTTP "+conn.getResponseCode());
            JSONObject page=new JSONObject(readFully(conn.getInputStream(),350000)).getJSONObject("query").getJSONArray("pages").getJSONObject(0);
            JSONObject result=new JSONObject();result.put("exists",!page.optBoolean("missing",false)&&!page.has("missing"));
            if(!result.optBoolean("exists"))return result;
            JSONArray revisions=page.optJSONArray("revisions");if(revisions==null||revisions.length()==0)return result;
            String raw=revisions.getJSONObject(0).getJSONObject("slots").getJSONObject("main").optString("content","");
            if(!raw.contains("{{Sprache|Deutsch}}")){result.put("exists",false);return result;}
            // A small, conservative extract. Missing or template-heavy definitions stay unverified.
            Matcher pos=Pattern.compile("\\{\\{Wortart\\|([^|}]{2,55})\\|Deutsch\\}\\}",Pattern.CASE_INSENSITIVE).matcher(raw);
            if(pos.find())result.put("wortart",safe(pos.group(1)));
            int start=raw.indexOf("{{Bedeutungen}}");
            if(start>=0){
                String chunk=raw.substring(start+"{{Bedeutungen}}".length(),Math.min(raw.length(),start+2200));
                Matcher gloss=Pattern.compile("(?m)^:\\s*\\[1\\]\\s*(.{4,450})$").matcher(chunk);
                if(gloss.find()){
                    String def=gloss.group(1).replaceAll("\\[\\[([^]|]+)\\|([^]]+)\\]\\]","$2")
                        .replaceAll("\\[\\[([^]]+)\\]\\]","$1").replaceAll("\\{\\{[^{}]*\\}\\}","")
                        .replaceAll("<[^>]+>","").replaceAll("'{2,}","").replaceAll("\\s+"," ").trim();
                    if(def.length()>8&&def.length()<250&&!def.contains("{{")&&!def.contains("[["))result.put("kurzbedeutung",def);
                }
            }
            return result;
        }finally{conn.disconnect();}
    }

    public synchronized JSONObject read()throws Exception {if(!Files.exists(file))return new JSONObject().put("schema",1).put("entries",new JSONArray());if(Files.size(file)>30_000_000)throw new IOException("Lexikon zu groß");JSONObject p=new JSONObject(Files.readString(file));if(p.optInt("schema")!=1||p.optJSONArray("entries")==null)throw new IOException("Lexikonformat unbekannt");return p;}
    private void save(JSONObject p)throws Exception{Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"lex-",".tmp");try{Files.writeString(tmp,p.toString());try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}
    private static String key(String s){return s.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]","");}
    public synchronized String update()throws Exception{
        JSONArray seeds;try(InputStream in=getClass().getResourceAsStream("/daily_knowledge_seed_v37.json")){if(in==null)throw new IOException("Wortschatzliste fehlt");seeds=new JSONObject(readFully(in,2500000)).getJSONArray("entries");}
        JSONObject db=read();JSONArray entries=db.getJSONArray("entries");Set<String> seen=new HashSet<>();for(int i=0;i<entries.length();i++)seen.add(key(entries.getJSONObject(i).optString("term")));int failures=0;JSONArray added=new JSONArray();JSONObject counts=new JSONObject();
        for(String level:new String[]{"B2","C1"}){int n=0,tried=0;for(int i=0;i<seeds.length()&&n<5&&tried<10;i++){JSONObject seed=seeds.getJSONObject(i);String term=seed.optString("term");if(!level.equals(seed.optString("level"))||term.isEmpty()||seen.contains(key(term)))continue;tried++;try{JSONObject online=lookup(term);if(!online.optBoolean("exists"))continue;JSONObject entry=new JSONObject(seed.toString()).put("wortart",online.optString("wortart","nicht bestimmt")).put("kurzbedeutung",online.optString("kurzbedeutung","")).put("source","Wiktionary (de)").put("source_url","https://de.wiktionary.org/wiki/"+URLEncoder.encode(term,"UTF-8")).put("license","CC BY-SA; Autorinnen und Autoren siehe Versionsgeschichte").put("retrieved",LocalDate.now().toString()).put("classification_note","Niveau des Beispiels, kein zertifiziertes Wortniveau");entries.put(entry);seen.add(key(term));added.put(level+": "+term);n++;save(db);}catch(Exception e){failures++;}Thread.sleep(350);}counts.put(level,n);}
        db.put("last_run",LocalDate.now().toString()).put("last_added",added.length()).put("last_by_level",counts).put("last_terms",added);save(db);return added.length()+" neue Einträge · "+failures+" Fehler · "+String.join(", ",strings(added));
    }
    private static List<String> strings(JSONArray a){List<String> r=new ArrayList<>();for(int i=0;i<a.length();i++)r.add(a.optString(i));return r;}
    public synchronized String summary()throws Exception{JSONObject p=read();JSONArray a=p.getJSONArray("entries");int b=0,c=0;for(int i=0;i<a.length();i++){String l=a.getJSONObject(i).optString("level");if(l.equals("B2"))b++;if(l.equals("C1"))c++;}return a.length()+" Wörter · B2-Beispiele: "+b+" · C1-Beispiele: "+c+" · Letztes Update: "+p.optString("last_run","—")+" · Neu: "+p.optInt("last_added");}
    public synchronized List<String> entries(String level,int max)throws Exception{JSONArray a=read().getJSONArray("entries");List<String> out=new ArrayList<>();for(int i=a.length()-1;i>=0&&out.size()<max;i--){JSONObject e=a.getJSONObject(i);if(!"Alle".equals(level)&&!level.equals(e.optString("level")))continue;out.add(e.optString("term")+" · "+e.optString("level")+" (Beispiel) · "+e.optString("wortart")+"\n"+e.optString("kurzbedeutung")+"\n"+e.optString("example")+"\n"+e.optString("source_url")+" · "+e.optString("license"));}return out;}
    public synchronized void exportTo(OutputStream out)throws Exception{out.write(read().toString(2).getBytes(StandardCharsets.UTF_8));}
    public synchronized int importFrom(InputStream in)throws Exception{JSONObject incoming=new JSONObject(readFully(in,30_000_000));if(incoming.optInt("schema")!=1)throw new IOException("Falsches Lexikonformat");JSONArray rows=incoming.getJSONArray("entries");JSONObject db=read();JSONArray dest=db.getJSONArray("entries");Set<String> seen=new HashSet<>();for(int i=0;i<dest.length();i++)seen.add(key(dest.getJSONObject(i).optString("term")));int n=0;for(int i=0;i<rows.length()&&i<30000;i++){JSONObject row=rows.optJSONObject(i);if(row==null||!"Wiktionary (de)".equals(row.optString("source")))continue;String k=key(row.optString("term"));if(k.isEmpty()||k.length()>90||seen.contains(k))continue;JSONObject clean=new JSONObject();for(String field:new String[]{"term","level","topic","example","translation","lesson_id","wortart","kurzbedeutung","source","source_url","license","retrieved","status","classification_note"}){String val=row.optString(field,"");clean.put(field,val.substring(0,Math.min(1000,val.length())));}dest.put(clean);seen.add(k);n++;}save(db);return n;}
}
