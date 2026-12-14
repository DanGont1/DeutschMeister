package com.deutschmeister.app;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Portable offline ZIP. Audio is streamed, not loaded into memory or converted to Base64. */
final class FullTransfer {
    private static final String FORMAT="DeutschMeister-Transfer-1";
    private static final String AUDIO="diktat_library", MODEL="diktat_asr", LEX="daily_knowledge_v36.json";
    private static final String MODEL_NAME="vosk-model-small-de-0.15";
    private static final long LIMIT=8L*1024*1024*1024;
    private static final int MAX_ENTRIES=30000;
    private static final String PACK="pack_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String MEDIA="(?:manifest[.]json|[A-Za-z0-9_.-]+[.]mp3(?:[.]asr-v4[.]json|[.]asr-transcript-v1[.]json)?)";
    private static boolean allowed(String name){
        if(name.equals("end.json")||name.equals("transfer.json")||name.equals("corpus.json")||name.equals("personal.json")||name.equals("lexicon.json")||name.equals("state.json"))return true;
        if(name.matches(AUDIO+"/"+PACK+"/"+MEDIA))return true;
        if(!name.startsWith(MODEL+"/"+MODEL_NAME+"/"))return false;
        for(String part:name.split("/",-1))if(part.equals(".")||part.equals("..")||!part.matches("[A-Za-z0-9_.-]{1,180}"))return false;
        return name.length()<500;
    }
    private static File[] children(File dir){File[] files=dir.listFiles();return files==null?new File[0]:files;}
    private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Speicherordner nicht verfügbar");}
    private static void remove(File f){if(f.isDirectory())for(File c:children(f))remove(c);f.delete();}
    private static void move(File from,File to)throws IOException{mkdir(to.getParentFile());if(!from.renameTo(to))throw new IOException("Datei konnte nicht verschoben werden: "+to.getName());}
    private static long copy(InputStream in,OutputStream out,long limit)throws IOException{byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>limit)throw new IOException("Größenlimit überschritten");out.write(b,0,n);}return total;}
    private static void json(File file,JSONObject obj)throws Exception{try(OutputStream out=new FileOutputStream(file)){out.write(obj.toString().getBytes(StandardCharsets.UTF_8));}}
    private static JSONObject read(File f,int max)throws Exception{if(!f.isFile()||f.length()>max)throw new IOException("Fehlende oder zu große Datei: "+f.getName());try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){copy(in,out,max);return new JSONObject(out.toString("UTF-8"));}}
    private static final class Archive implements Closeable {
        final ZipOutputStream zip;long count;int entries;
        Archive(OutputStream out){zip=new ZipOutputStream(new BufferedOutputStream(out,65536));zip.setLevel(1);}
        void begin(String n)throws Exception{if(!allowed(n)||++entries>MAX_ENTRIES)throw new IOException("Ungültiger Archivpfad");zip.putNextEntry(new ZipEntry(n));}
        void file(String n,File f)throws Exception{begin(n);try(InputStream in=new FileInputStream(f)){count+=copy(in,zip,Math.min(LIMIT-count,entryLimit(n)));}zip.closeEntry();}
        void jsonEntry(String n,JSONObject obj)throws Exception{begin(n);byte[] bytes=obj.toString().getBytes(StandardCharsets.UTF_8);count+=bytes.length;if(count>LIMIT)throw new IOException("Archiv zu groß");zip.write(bytes);zip.closeEntry();}
        void tree(File f,String n)throws Exception{if(f.isDirectory()){for(File c:children(f))tree(c,n+"/"+c.getName());}else if(f.isFile()&&allowed(n))file(n,f);}
        public void close()throws IOException{zip.close();}
    }
    static void exportTo(Context c,Uri uri,boolean full)throws Exception{
        File stage=new File(c.getCacheDir(),"dm_export_"+UUID.randomUUID());mkdir(stage);
        try{
            File corpus=new File(stage,"corpus.json");try(SatzCorpus db=new SatzCorpus(c);OutputStream out=new FileOutputStream(corpus)){SatzBackup.write(db,out,full);}
            // Legacy state keeps learning progress, preferences, personal materials and the offline cache.
            // The encrypted API key lives in noBackupFilesDir and is not read by either exporter.
            if(full)json(new File(stage,"state.json"),LocalBackup.exportData(c));
            else {
                JSONArray rows=new JSONArray();try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(c);Cursor cur=db.getAllMaterials()){int col=cur.getColumnIndexOrThrow("content");while(cur.moveToNext())rows.put(cur.getString(col));}
                json(new File(stage,"personal.json"),new JSONObject().put("materials",rows));
                JSONObject source=KnowledgeSyncEngine.snapshot(c);if(source.has("_read_error"))throw new IOException(source.optString("_read_error"));JSONArray entries=source.optJSONArray("entries");
                json(new File(stage,"lexicon.json"),new JSONObject().put("schema",1).put("entries",entries==null?new JSONArray():entries));
            }
            // Do not export incomplete temporary imports or partially downloaded recognition models.
            File files=c.getFilesDir(),library=new File(files,AUDIO);
            List<File> packs=new ArrayList<>();for(File p:children(library))if(p.isDirectory()&&p.getName().matches(PACK)){validatePack(p);packs.add(p);}
            boolean model=DiktatAlignment.installed(files);
            try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Datei nicht beschreibbar");try(Archive z=new Archive(out)){
                z.jsonEntry("transfer.json",new JSONObject().put("format",FORMAT).put("kind",full?"full":"materials").put("packs",packs.size()).put("model",model));
                z.file("corpus.json",corpus);
                if(full)z.file("state.json",new File(stage,"state.json"));else{z.file("personal.json",new File(stage,"personal.json"));z.file("lexicon.json",new File(stage,"lexicon.json"));}
                for(File p:packs)z.tree(p,AUDIO+"/"+p.getName());
                if(model)z.tree(DiktatAlignment.modelDir(files),MODEL+"/"+MODEL_NAME);
                z.jsonEntry("end.json",new JSONObject().put("entries",z.entries+1));
            }}
        }finally{remove(stage);}
    }
    private static void extract(Context c,Uri uri,File stage)throws Exception{
        Set<String> seen=new HashSet<>();long bytes=0;
        try(InputStream raw=c.getContentResolver().openInputStream(uri)){if(raw==null)throw new IOException("Datei nicht lesbar");try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw,65536))){ZipEntry e;while((e=zip.getNextEntry())!=null){String n=e.getName();if(seen.contains("end.json")||e.isDirectory()||!allowed(n)||!seen.add(n)||seen.size()>MAX_ENTRIES)throw new IOException("Unsicherer oder doppelter Archivpfad");File f=new File(stage,n);if(!f.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))throw new IOException("Unsicherer Archivpfad");mkdir(f.getParentFile());try(OutputStream out=new FileOutputStream(f)){bytes+=copy(zip,out,Math.min(LIMIT-bytes,entryLimit(n)));}zip.closeEntry();}}}
        if(!seen.contains("transfer.json")||!seen.contains("corpus.json")||!seen.contains("end.json")||read(new File(stage,"end.json"),65536).getInt("entries")!=seen.size())throw new IOException("Keine DeutschMeister-Transferdatei");
    }
    private static long entryLimit(String n){if(n.equals("transfer.json")||n.equals("end.json"))return 65536;if(n.equals("corpus.json"))return 256L*1024*1024;if(n.equals("state.json"))return 160L*1024*1024;if(n.equals("personal.json")||n.equals("lexicon.json"))return 30L*1024*1024;if(n.endsWith(".json"))return 40L*1024*1024;return 600L*1024*1024;}
    private static void validatePack(File p)throws Exception{
        JSONObject m=read(new File(p,"manifest.json"),40*1024*1024);if(m.getInt("format")!=1)throw new IOException("Unbekanntes Audioformat");
        String collection=m.getString("collection");if(!p.getName().equals("pack_"+UUID.nameUUIDFromBytes(collection.getBytes(StandardCharsets.UTF_8))))throw new IOException("Audio-Paket-ID ungültig");
        JSONArray rows=m.getJSONArray("tracks");if(rows.length()==0||rows.length()>500)throw new IOException("Ungültige Track-Anzahl");Set<String> ids=new HashSet<>();
        for(int i=0;i<rows.length();i++){JSONObject t=rows.getJSONObject(i);String id=t.getString("id"),audio=t.getString("audio");boolean textOnly=t.optBoolean("textOnly",false);if(id.isEmpty()||!ids.add(id)||(textOnly?!audio.isEmpty():!audio.matches("[A-Za-z0-9_.-]+[.]mp3")))throw new IOException("Track ungültig");if(textOnly){JSONArray words=t.optJSONArray("words");if(t.optInt("durationMs",0)!=0||t.optString("text","").trim().isEmpty()||words==null||words.length()==0)throw new IOException("Text-Track ungültig");}else{File f=new File(p,audio);if(!f.isFile()||f.length()==0)throw new IOException("Audio fehlt: "+audio);}t.getInt("track");JSONArray w=t.optJSONArray("words"),times=t.optJSONArray("timings");if(w!=null)for(int j=0;j<w.length();j++){w.getString(j);if(times!=null&&j<times.length()){JSONArray pair=times.getJSONArray(j);pair.getInt(0);pair.getInt(1);}}}
    }
    private static boolean equal(File a,File b)throws Exception{if(!a.isFile()||!b.isFile()||a.length()!=b.length())return false;return MessageDigest.isEqual(hash(a),hash(b));}
    private static byte[] hash(File f)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return d.digest();}
    private static void validateCorpus(SatzCorpus helper,File snapshot,File tmp,boolean full)throws Exception{
        try(SQLiteDatabase d=SQLiteDatabase.openOrCreateDatabase(tmp,null);InputStream in=new FileInputStream(snapshot)){helper.onCreate(d);SatzBackup.readInto(d,in);if(!full){try(Cursor cur=d.rawQuery("SELECT (SELECT COUNT(*) FROM reviews)+(SELECT COUNT(*) FROM chat_messages)",null)){if(cur.moveToFirst()&&cur.getLong(0)>0)throw new IOException("Materialarchiv enthält persönliche Chatdaten");}}}
    }
    private static void mergeCorpus(SatzCorpus helper,File tmp)throws Exception{
        SQLiteDatabase dest=helper.getWritableDatabase();try(SQLiteDatabase src=SQLiteDatabase.openDatabase(tmp.getPath(),null,SQLiteDatabase.OPEN_READONLY)){
            dest.beginTransaction();try{
                // Prefer the stronger existing source. Do not copy approval onto a spelling variant.
                try(Cursor cur=src.rawQuery("SELECT k,content,source,trust FROM sentences",null)){while(cur.moveToNext()){String k=cur.getString(0);ContentValues v=new ContentValues();v.put("k",k);v.put("content",cur.getString(1));v.put("source",cur.getString(2));v.put("trust",cur.getInt(3));if(dest.insertWithOnConflict("sentences",null,v,SQLiteDatabase.CONFLICT_IGNORE)==-1){v.remove("k");dest.update("sentences",v,"k=? AND trust<?",new String[]{k,String.valueOf(cur.getInt(3))});}}}
                try(Cursor cur=src.rawQuery("SELECT k,source FROM origins",null)){while(cur.moveToNext()){ContentValues v=new ContentValues();v.put("k",cur.getString(0));v.put("source",cur.getString(1));dest.insertWithOnConflict("origins",null,v,SQLiteDatabase.CONFLICT_IGNORE);}}
                try(Cursor cur=src.rawQuery("SELECT v.k,v.state,v.checked,v.method,s.content,s.trust FROM ai_validation v JOIN sentences s ON s.k=v.k",null)){while(cur.moveToNext()){String k=cur.getString(0);int state=cur.getInt(1);boolean same=false;try(Cursor local=dest.rawQuery("SELECT content,trust FROM sentences WHERE k=?",new String[]{k})){same=local.moveToFirst()&&local.getInt(1)==SatzCorpus.AI&&cur.getInt(5)==SatzCorpus.AI&&cur.getString(4).equals(local.getString(0));}if(state!=-1&&!same)continue;ContentValues v=new ContentValues();v.put("k",k);v.put("state",state);v.put("checked",cur.getLong(2));v.put("method",cur.getString(3));if(state==-1)dest.insertWithOnConflict("ai_validation",null,v,SQLiteDatabase.CONFLICT_REPLACE);else if(dest.insertWithOnConflict("ai_validation",null,v,SQLiteDatabase.CONFLICT_IGNORE)==-1&&state==1){v.remove("k");dest.update("ai_validation",v,"k=? AND state=0",new String[]{k});}}}
                dest.setTransactionSuccessful();
            }finally{dest.endTransaction();}
        }
    }
    private static void mergePersonal(Context c,JSONArray rows)throws Exception{
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(c)){SQLiteDatabase d=db.getWritableDatabase();d.beginTransaction();try{Set<String> keys=new HashSet<>();try(Cursor cur=db.getAllMaterials()){int col=cur.getColumnIndexOrThrow("content");while(cur.moveToNext())keys.add(PersonalLibraryDatabase.duplicateKey(cur.getString(col)));}for(int i=0;i<rows.length();i++){String s=rows.getString(i);if(keys.add(PersonalLibraryDatabase.duplicateKey(s))&&db.addMaterial(s)<0)throw new IOException("Material konnte nicht gespeichert werden");}d.setTransactionSuccessful();}finally{d.endTransaction();}}
    }
    /** A conflicting pack stays intact. Only missing caches for byte-identical audio are merged. */
    private static int mergeAudio(File stage,File files)throws Exception{
        File library=new File(files,AUDIO);mkdir(library);int conflicts=0;
        for(File p:children(new File(stage,AUDIO))){File target=new File(library,p.getName());if(!target.exists()){move(p,target);continue;}
            if(!equal(new File(p,"manifest.json"),new File(target,"manifest.json"))){conflicts++;continue;}
            for(File f:children(p))if(f.getName().endsWith(".mp3")){File t=new File(target,f.getName());if(!t.exists())move(f,t);else if(!equal(f,t))conflicts++;}
            for(File f:children(p)){String n=f.getName();if(!n.endsWith(".asr-v4.json")&&!n.endsWith(".asr-transcript-v1.json"))continue;String audio=n.substring(0,n.lastIndexOf(".mp3")+4);File origin=new File(p,audio),existing=new File(target,audio),dest=new File(target,n);if(!dest.exists()&&existing.isFile()&&(!origin.exists()||equal(origin,existing)))move(f,dest);}
        }
        if(DiktatAlignment.installed(stage)&&!DiktatAlignment.installed(files)){File target=DiktatAlignment.modelDir(files);File prior=new File(stage,"prior_model");if(target.exists())move(target,prior);try{move(DiktatAlignment.modelDir(stage),target);}catch(Exception e){if(prior.exists())move(prior,target);throw e;}}
        return conflicts;
    }
    static String importFrom(Context c,Uri uri,boolean full)throws Exception{
        File stage=new File(c.getFilesDir(),"dm_transfer_"+UUID.randomUUID());mkdir(stage);boolean preserve=false;
        try{
            extract(c,uri,stage);JSONObject meta=read(new File(stage,"transfer.json"),65536);
            if(!FORMAT.equals(meta.getString("format"))||!(full?"full":"materials").equals(meta.getString("kind")))throw new IOException("Falscher Archivtyp. Bitte passende Importfunktion wählen.");
            File[] packs=children(new File(stage,AUDIO));if(packs.length!=meta.getInt("packs"))throw new IOException("Audio-Pakete unvollständig");for(File p:packs)validatePack(p);
            if(meta.getBoolean("model")!=DiktatAlignment.installed(stage)||(!meta.getBoolean("model")&&new File(stage,MODEL).exists()))throw new IOException("Sprachmodell unvollständig");
            File snapshot=new File(stage,"corpus.json"),incomingDb=new File(stage,"incoming.db");
            try(SatzCorpus db=new SatzCorpus(c)){validateCorpus(db,snapshot,incomingDb,full);
                if(full){JSONObject state=read(new File(stage,"state.json"),160*1024*1024);LocalBackup.validate(state);if(new File(stage,"personal.json").exists()||new File(stage,"lexicon.json").exists())throw new IOException("Unerwartete Archivdaten");
                    // Save current non-audio data and corpus before the first change. Old audio is renamed, not deleted.
                    json(new File(stage,"previous_state.json"),LocalBackup.exportData(c));try(OutputStream out=new FileOutputStream(new File(stage,"previous_corpus.json"))){SatzBackup.write(db,out,true);}
                    File files=c.getFilesDir();File[] old={new File(files,AUDIO),new File(files,MODEL)},saved={new File(stage,"previous_audio"),new File(stage,"previous_model")};boolean[] swapped=new boolean[2];boolean changed=false;
                    try{for(int i=0;i<2;i++){if(old[i].exists())move(old[i],saved[i]);swapped[i]=true;File next=new File(stage,i==0?AUDIO:MODEL);if(next.exists())move(next,old[i]);}changed=true;LocalBackup.restoreData(c,state);try(InputStream in=new FileInputStream(snapshot)){SatzBackup.read(db,in);}c.getSharedPreferences("dm_ai_chat_v2",Context.MODE_PRIVATE).edit().putBoolean("online",false).putBoolean("online_consent_v4",false).commit();}
                    catch(Exception failure){boolean recovered=true;for(int i=1;i>=0;i--)if(swapped[i])try{remove(old[i]);if(saved[i].exists())move(saved[i],old[i]);}catch(Exception e){recovered=false;}if(changed){try{LocalBackup.restoreData(c,read(new File(stage,"previous_state.json"),160*1024*1024));try(InputStream in=new FileInputStream(new File(stage,"previous_corpus.json"))){SatzBackup.read(db,in);}}catch(Exception e){recovered=false;}}if(!recovered){preserve=true;throw new IOException("Wiederherstellung fehlgeschlagen. Interne Sicherheitskopie erhalten: "+stage.getName()+". App nicht deinstallieren.",failure);}throw new IOException("Wiederherstellung fehlgeschlagen; bisherige Daten zurückgesichert.",failure);}
                    return "Vollbackup wiederhergestellt. "+packs.length+" Audio-Pakete. App neu starten; AI bleibt offline, bis du sie wieder aktivierst.";
                }else{if(new File(stage,"state.json").exists())throw new IOException("Materialarchiv enthält persönliche Einstellungen");JSONArray personal=read(new File(stage,"personal.json"),30*1024*1024).getJSONArray("materials");if(personal.length()>100000)throw new IOException("Zu viele Materialien");for(int i=0;i<personal.length();i++){String s=personal.getString(i);if(s.trim().isEmpty()||s.length()>100000)throw new IOException("Ungültiges Material");}
                    JSONObject lex=read(new File(stage,"lexicon.json"),30*1024*1024);if(lex.getInt("schema")!=1||lex.getJSONArray("entries").length()>30000)throw new IOException("Ungültiges Lexikon");
                    // All archives checked before any changes. Material merge never deletes local records.
                    mergeCorpus(db,incomingDb);mergePersonal(c,personal);int vocab;try(InputStream in=new FileInputStream(new File(stage,"lexicon.json"))){vocab=KnowledgeSyncEngine.importKnowledge(c,in);}int conflicts=mergeAudio(stage,c.getFilesDir());
                    return "Materialien zusammengeführt. "+packs.length+" Audio-Pakete im Archiv · "+vocab+" neue Lexikon-Einträge. "+(conflicts==0?"Keine Audio-Konflikte.":conflicts+" Audio-Konflikte: lokale Dateien beibehalten.")+" Lernfortschritt und Chats unverändert. App neu öffnen.";
                }
            }
        }finally{if(!preserve)remove(stage);}
    }
}
