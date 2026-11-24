package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Free, conservative lexical enrichment. NO private user sentences are uploaded.
 *  Only curated seeds already bundled with DeutschMeister are sent as lookup titles.
 *  Wiktionary data is attributed. Never treats web descriptions as verified grammar rules.
 */
public final class KnowledgeSyncEngine {
    private static final String NAME="daily_knowledge_v36.json";
    private static final String SETTINGS="knowledge_builder_v36";
    private static final String UA="DeutschMeister/3.6 (https://github.com/DanGont1/DeutschMeister; educational vocabulary cache)";
    private static final int PER_LEVEL_PER_DAY=25;
    private static final int MAX_LOOKUPS_PER_LEVEL=35;
    private static final ExecutorService executor=Executors.newSingleThreadExecutor();
    public interface Listener { void complete(String message); }
    private KnowledgeSyncEngine(){}
    private static String today(){return new SimpleDateFormat("yyyy-MM-dd",Locale.GERMANY).format(new Date());}
    private static String readFully(InputStream in,int max) throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[2048];int n;
        while((n=in.read(buffer))!=-1){if(out.size()+n>max)throw new Exception("Antwort zu groß");out.write(buffer,0,n);}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    private static JSONObject read(Context c){
        File base=new File(c.getFilesDir(),NAME);
        try{
            AtomicFile file=new AtomicFile(base);
            try(FileInputStream in=file.openRead()){return new JSONObject(readFully(in,30_000_000));}
        }catch(Exception ex){
            if(!base.exists() && !new File(base.getPath()+".bak").exists())return new JSONObject();
            // Refuse to overwrite an unreadable library rather than silently reset to zero.
            JSONObject fault=new JSONObject();
            try{fault.put("_read_error","Die Offline-Bibliothek konnte nicht gelesen werden. Bitte vorher eine Sicherung erstellen.");}
            catch(Exception ignored){}
            return fault;
        }
    }
    private static void write(Context c,JSONObject data)throws Exception{
        if(data.has("_read_error"))throw new Exception(data.optString("_read_error"));
        AtomicFile file=new AtomicFile(new File(c.getFilesDir(),NAME));FileOutputStream stream=null;
        try{stream=file.startWrite();stream.write(data.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(stream);}
        catch(Exception ex){if(stream!=null)file.failWrite(stream);throw ex;}
    }
    private static JSONArray seed(Context c)throws Exception{
        try(InputStream in=c.getAssets().open("daily_knowledge_seed_v37.json")){
            return new JSONObject(readFully(in,2500000)).getJSONArray("entries");
        }
    }
    private static String compact(String word){
        return word==null?"":word.toLowerCase(Locale.GERMAN).replaceAll("[\\p{P}\\p{Z}\\s]","");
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
    public static JSONObject snapshot(Context c){return read(c.getApplicationContext());}
    public static void exportKnowledge(Context c,java.io.OutputStream stream)throws Exception{
        JSONObject data=read(c);stream.write(data.toString(2).getBytes(StandardCharsets.UTF_8));stream.flush();
    }
    public static int importKnowledge(Context c,InputStream in)throws Exception{
        JSONObject incoming=new JSONObject(readFully(in,30_000_000));
        if(incoming.optInt("schema",0)!=1)throw new Exception("Unbekanntes Backup-Format");
        JSONArray input=incoming.optJSONArray("entries");if(input==null)throw new Exception("Keine Einträge");
        JSONObject current=read(c);if(current.has("_read_error"))throw new Exception(current.optString("_read_error"));JSONArray result=current.optJSONArray("entries");if(result==null)result=new JSONArray();
        Set<String> keys=new HashSet<>();for(int i=0;i<result.length();i++)keys.add(compact(result.optJSONObject(i).optString("term")));
        int added=0;
        for(int i=0;i<input.length()&&i<30000;i++){
            JSONObject entry=input.optJSONObject(i);if(entry==null)continue;
            String term=safe(entry.optString("term")),key=compact(term);
            String src=entry.optString("source","");
            if(key.length()<2||key.length()>90||keys.contains(key)||!src.equals("Wiktionary (de)"))continue;
            JSONObject clean=new JSONObject();
            for(String field:new String[]{"term","level","topic","example","translation","lesson_id","wortart","kurzbedeutung","source","source_url","license","retrieved","status","classification_note"}){
                String val=entry.optString(field,"");if(val.length()>1000)val=val.substring(0,1000);clean.put(field,val);
            }
            result.put(clean);keys.add(key);added++;
        }
        current.put("schema",1);current.put("entries",result);write(c,current);
        return added;
    }
    public static void run(Context context,boolean force,Listener listener){
        Context app=context.getApplicationContext();
        executor.execute(()->{
            String msg;try{msg=sync(app,force);}catch(Exception ex){msg="Aktualisierung nicht abgeschlossen: "+ex.getMessage();}
            if(listener!=null){String finish=msg;new Handler(Looper.getMainLooper()).post(()->listener.complete(finish));}
        });
    }
    public static void maybeSync(Context c){
        SharedPreferences p=c.getSharedPreferences(SETTINGS,Context.MODE_PRIVATE);
        if(!p.getBoolean("enabled",true)||today().equals(p.getString("day","")))return;
        if(p.getBoolean("wifi_only",true)&&!unmetered(c))return;
        run(c,false,null);
    }
    static boolean unmetered(Context context){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(cm==null)return false;
        android.net.Network network=cm.getActiveNetwork();if(network==null)return false;
        android.net.NetworkCapabilities caps=cm.getNetworkCapabilities(network);
        return caps!=null&&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
               &&caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }
    private static synchronized String sync(Context c,boolean force)throws Exception{
        SharedPreferences p=c.getSharedPreferences(SETTINGS,Context.MODE_PRIVATE);
        if(!p.getBoolean("enabled",true))return "Automatische Updates sind deaktiviert.";
        if(p.getBoolean("wifi_only",true)&&!unmetered(c))return "WLAN ohne Datenlimit erforderlich.";
        if(today().equals(p.getString("day","")))return "Heute bereits geprüft. Nächste Prüfung morgen.";
        JSONObject stored=read(c);if(stored.has("_read_error"))throw new Exception(stored.optString("_read_error"));JSONArray records=stored.optJSONArray("entries");if(records==null)records=new JSONArray();
        Set<String> existing=new HashSet<>();for(int i=0;i<records.length();i++)existing.add(compact(records.optJSONObject(i).optString("term")));
        // Separate, limited B2 and C1 daily budgets. Level refers to the curated EXAMPLE,
        // not a certified CEFR rating for a single word from Wiktionary.
        JSONArray seeds=seed(c);int tried=0,added=0,notFound=0,failed=0;
        JSONObject perLevel=new JSONObject();JSONObject checkedLevel=new JSONObject();
        StringBuilder topics=new StringBuilder();
        JSONArray addedToday=new JSONArray();
        for(String level:new String[]{"B2","C1"}){
            int levelAdded=0,levelChecked=0;
            for(int i=0;i<seeds.length() && levelAdded<PER_LEVEL_PER_DAY && levelChecked<MAX_LOOKUPS_PER_LEVEL;i++){
                JSONObject item=seeds.optJSONObject(i);if(item==null||!level.equals(item.optString("level")))continue;
                String term=safe(item.optString("term")),key=compact(term);
                if(key.isEmpty()||existing.contains(key))continue;
                levelChecked++;tried++;
                try{
                    JSONObject online=lookup(term);
                    if(!online.optBoolean("exists")){notFound++;continue;}
                    JSONObject saved=new JSONObject(item.toString());
                    saved.put("wortart",online.optString("wortart","nicht bestimmt"));
                    saved.put("kurzbedeutung",online.optString("kurzbedeutung",""));
                    saved.put("source","Wiktionary (de)");
                    saved.put("source_url","https://de.wiktionary.org/wiki/"+URLEncoder.encode(term,"UTF-8"));
                    saved.put("license","CC BY-SA; Autorinnen und Autoren siehe Versionsgeschichte");
                    saved.put("retrieved",today());
                    saved.put("status","Lexik-Information; Grammatik nicht automatisch verifiziert");
                    saved.put("classification_note","Niveau des Beispiels; kein CEFR-Niveau des Wortes");
                    records.put(saved);existing.add(key);added++;levelAdded++;
                    addedToday.put(level+": "+term);
                    if(topics.length()<180){if(topics.length()>0)topics.append(", ");topics.append(term);}
                }catch(Exception ex){failed++;}
                try{Thread.sleep(350);}catch(InterruptedException ie){Thread.currentThread().interrupt();break;}
            }
            perLevel.put(level,levelAdded);checkedLevel.put(level,levelChecked);
        }
        stored.put("schema",1);stored.put("entries",records);
        stored.put("last_run",today());stored.put("last_added",added);stored.put("last_tried",tried);
        stored.put("last_missing",notFound);stored.put("last_failed",failed);
        stored.put("last_topics",topics.toString());
        stored.put("last_by_level",perLevel);stored.put("last_checked_by_level",checkedLevel);
        // A small durable daily history, retained in the same AtomicFile as the lexicon.
        JSONObject history=stored.optJSONObject("history");if(history==null)history=new JSONObject();
        JSONObject currentDay=new JSONObject();currentDay.put("added",added);
        currentDay.put("by_level",perLevel);currentDay.put("terms",addedToday);
        currentDay.put("total_after",records.length());
        history.put(today(),currentDay);stored.put("history",history);
        write(c,stored); // atomic commit: never delete older library entries
        // A failed lookup is counted as a failure, never as a successfully added word.
        p.edit().putString("day",today()).apply();
        return "Heute: B2 +"+perLevel.optInt("B2")+" · C1 +"+perLevel.optInt("C1")+
               " · Fehler "+failed+" · Offline gesamt: "+records.length();
    }
    public static SharedPreferences options(Context c){return c.getSharedPreferences(SETTINGS,Context.MODE_PRIVATE);}
}
