package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Offline JSON backup/restore; uses Android's document picker; no permissions or server. */
public final class LocalBackup {
    private static final String[] PREFS={"deutschmeister_settings","deutschmeister_quick_v25",
        "deutschmeister_lessons_v21","deutschmeister_adaptive_v31","personal_knowledge_v33",
        "deutschmeister_review_queue_v1","deutschmeister_progress","adaptive_memory_v1",
        "deutschmeister_lexicon_practice_v38","deutschmeister_sentence_practice_v39","knowledge_builder_v36"};
    private static final int VERSION=2;
    public static JSONObject exportData(Context ctx)throws Exception {
        JSONObject root=new JSONObject();root.put("format","DeutschMeisterOfflineBackup");root.put("version",VERSION);
        root.put("createdAt",System.currentTimeMillis());
        JSONObject prefs=new JSONObject();
        for(String name:allPrefNames(ctx)){
            JSONObject records=new JSONObject();
            for(Map.Entry<String,?> item:ctx.getSharedPreferences(name,Context.MODE_PRIVATE).getAll().entrySet()){
                Object value=item.getValue();JSONObject v=new JSONObject();
                if(value instanceof String){v.put("type","string");v.put("value",value);}
                else if(value instanceof Boolean){v.put("type","boolean");v.put("value",value);}
                else if(value instanceof Integer){v.put("type","int");v.put("value",value);}
                else if(value instanceof Long){v.put("type","long");v.put("value",value);}
                else if(value instanceof Float){v.put("type","float");v.put("value",((Float)value).doubleValue());}
                else if(value instanceof Set){v.put("type","set");v.put("value",new JSONArray((Set<?>)value));}
                else continue;
                records.put(item.getKey(),v);
            }
            prefs.put(name,records);
        }
        root.put("preferences",prefs);
        JSONArray materials=new JSONArray();
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(ctx);Cursor cur=db.getAllMaterials()){
            int id=cur.getColumnIndexOrThrow("id"),content=cur.getColumnIndexOrThrow("content");
            int type=cur.getColumnIndexOrThrow("material_type"),created=cur.getColumnIndexOrThrow("created_at"),updated=cur.getColumnIndexOrThrow("updated_at");
            while(cur.moveToNext()){
                JSONObject row=new JSONObject();row.put("id",cur.getLong(id));row.put("content",cur.getString(content));
                row.put("material_type",cur.getString(type));row.put("created_at",cur.getLong(created));row.put("updated_at",cur.getLong(updated));
                materials.put(row);
            }
        }
        root.put("personalMaterials",materials);
        root.put("privateFiles",collectFiles(ctx));
        root.put("bundledGrammar",collectGrammarAssets(ctx));
        return root;
    }
    public static void validate(JSONObject root)throws Exception{
        if(!"DeutschMeisterOfflineBackup".equals(root.optString("format")))throw new Exception("Keine DeutschMeister-Backup-Datei.");
        int ver=root.optInt("version",-1);if(ver!=1 && ver!=VERSION)throw new Exception("Nicht unterstützte Backup-Version.");
        JSONObject preferences=root.getJSONObject("preferences");JSONArray materials=root.getJSONArray("personalMaterials");
        if(materials.length()>100000)throw new Exception("Zu viele Einträge.");
        for(String name:PREFS){JSONObject section=preferences.optJSONObject(name);
            if(section==null && !"deutschmeister_lexicon_practice_v38".equals(name) && !"deutschmeister_sentence_practice_v39".equals(name) && !"knowledge_builder_v36".equals(name))throw new Exception("Fehlender Bereich: "+name);}
        if(root.optInt("version",1)>=2){
            verifyFiles(root.getJSONObject("privateFiles"));
            verifyFiles(root.getJSONObject("bundledGrammar"));
        }
        HashSet<Long> ids=new HashSet<>();
        for(int i=0;i<materials.length();i++){
            JSONObject row=materials.getJSONObject(i);long id=row.getLong("id");
            String content=row.getString("content");
            if(id<=0||content.trim().isEmpty()||!ids.add(id))throw new Exception("Ungültiger Eintrag #"+(i+1));
        }
    }
    public static void restoreData(Context ctx,JSONObject root)throws Exception{
        validate(root);
        // Before replacing anything, retain an emergency copy on the device.
        // A subsequent complete backup deliberately excludes this recovery file.
        try{
            android.util.AtomicFile recovery=new android.util.AtomicFile(new java.io.File(ctx.getFilesDir(),"backup_safety_before_restore.json"));
            java.io.FileOutputStream backup=recovery.startWrite();
            try{backup.write(exportData(ctx).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));recovery.finishWrite(backup);}
            catch(Exception e){recovery.failWrite(backup);throw e;}
        }catch(Exception e){throw new Exception("Sicherheitskopie konnte nicht erstellt werden: "+e.getMessage());}
        JSONArray materials=root.getJSONArray("personalMaterials");JSONObject preferences=root.getJSONObject("preferences");
        // Validate all preference item types BEFORE mutating any data.
        for(String name:preferenceNames(preferences)){JSONObject section=preferences.optJSONObject(name);
            if(section==null)continue; // Earlier backups can omit newly added preferences.
            java.util.Iterator<String> it=section.keys();
            while(it.hasNext()){JSONObject record=section.getJSONObject(it.next());String type=record.getString("type");
                if(!"string".equals(type)&&!"boolean".equals(type)&&!"int".equals(type)&&!"long".equals(type)&&!"float".equals(type)&&!"set".equals(type))throw new Exception("Unbekannter Datentyp: "+type);
                record.get("value");}
        }
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(ctx)){
            SQLiteDatabase sql=db.getWritableDatabase();sql.beginTransaction();
            try{
                sql.delete(PersonalLibraryDatabase.TABLE,null,null);
                for(int i=0;i<materials.length();i++){
                    JSONObject row=materials.getJSONObject(i);ContentValues v=new ContentValues();
                    v.put("id",row.getLong("id"));v.put("content",row.getString("content"));
                    v.put("material_type",row.getString("material_type"));v.put("created_at",row.getLong("created_at"));v.put("updated_at",row.getLong("updated_at"));
                    if(sql.insertOrThrow(PersonalLibraryDatabase.TABLE,null,v)<0)throw new Exception("Speichern fehlgeschlagen");
                }
                sql.setTransactionSuccessful();
            }finally{sql.endTransaction();}
        }
        // Validate and restore private knowledge cache before changing preferences.
        // Bundled grammar is included as an archive snapshot. It remains supplied
        // by the installed APK and cannot be overwritten by a backup import.
        if(root.optInt("version",1)>=2)restorePrivateFiles(ctx,root.getJSONObject("privateFiles"));
        for(String name:preferenceNames(preferences)){JSONObject section=preferences.optJSONObject(name);
            if(section==null)continue;
            SharedPreferences.Editor ed=ctx.getSharedPreferences(name,Context.MODE_PRIVATE).edit().clear();
            java.util.Iterator<String> keys=section.keys();while(keys.hasNext()){
                String key=keys.next();JSONObject item=section.getJSONObject(key);String type=item.getString("type");
                switch(type){
                    case "string":ed.putString(key,item.getString("value"));break;
                    case "boolean":ed.putBoolean(key,item.getBoolean("value"));break;
                    case "int":ed.putInt(key,item.getInt("value"));break;
                    case "long":ed.putLong(key,item.getLong("value"));break;
                    case "float":ed.putFloat(key,(float)item.getDouble("value"));break;
                    case "set":JSONArray arr=item.getJSONArray("value");Set<String> set=new HashSet<>();for(int i=0;i<arr.length();i++)set.add(arr.getString(i));ed.putStringSet(key,set);break;
                }
            }
            if(!ed.commit())throw new Exception("Einstellungen konnten nicht gespeichert werden.");
        }
    }

    private static java.util.List<String> allPrefNames(Context ctx){
        java.util.TreeSet<String> names=new java.util.TreeSet<>();
        java.util.Collections.addAll(names,PREFS);
        java.io.File folder=new java.io.File(ctx.getApplicationInfo().dataDir,"shared_prefs");
        java.io.File[] files=folder.listFiles();
        if(files!=null)for(java.io.File f:files){String n=f.getName();
            if(n.endsWith(".xml") && !n.contains(".."))names.add(n.substring(0,n.length()-4));
        }
        return new java.util.ArrayList<>(names);
    }
    private static java.util.List<String> preferenceNames(JSONObject obj)throws Exception{
        java.util.ArrayList<String> names=new java.util.ArrayList<>();
        java.util.Iterator<String> keys=obj.keys();
        while(keys.hasNext()){
            String n=keys.next();
            if(!n.matches("[A-Za-z0-9_.-]{1,130}"))throw new Exception("Ungültiger Einstellungsbereich");
            names.add(n);
        }
        return names;
    }
    private static byte[] bytes(java.io.InputStream in,int limit)throws Exception{
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new Exception("Eine Datei ist zu groß");out.write(b,0,n);}
        return out.toByteArray();
    }
    private static String hash(byte[] b)throws Exception{
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(b);
        StringBuilder sb=new StringBuilder();for(byte x:digest)sb.append(String.format(java.util.Locale.US,"%02x",x&255));
        return sb.toString();
    }
    private static JSONObject pack(byte[] b)throws Exception{
        JSONObject v=new JSONObject();v.put("base64",android.util.Base64.encodeToString(b,android.util.Base64.NO_WRAP));
        v.put("sha256",hash(b));v.put("bytes",b.length);return v;
    }
    private static JSONObject collectFiles(Context ctx)throws Exception{
        JSONObject out=new JSONObject();java.io.File[] files=ctx.getFilesDir().listFiles();
        int total=0;
        if(files!=null)for(java.io.File f:files){
            if(!f.isFile()||f.getName().startsWith("backup_safety_before_restore"))continue;
            if(!f.getName().matches("[A-Za-z0-9_.-]{1,180}"))continue;
            if(f.length()>32_000_000)throw new Exception("Datei zu groß für Export: "+f.getName());
            total+=f.length();if(total>48_000_000)throw new Exception("Zu viele Offline-Daten für einen JSON-Export");
            try(java.io.InputStream in=new java.io.FileInputStream(f)){out.put(f.getName(),pack(bytes(in,32_000_000)));}
        }
        return out;
    }
    private static JSONObject collectGrammarAssets(Context ctx)throws Exception{
        JSONObject out=new JSONObject();String[] names=ctx.getAssets().list("");int total=0;
        if(names!=null)for(String name:names){
            if(!name.matches("[A-Za-z0-9_.-]{1,180}\\.json"))continue;
            try(java.io.InputStream in=ctx.getAssets().open(name)){
                byte[] data=bytes(in,4_000_000);total+=data.length;
                if(total>14_000_000)throw new Exception("Grammatik-Paket zu groß");
                out.put(name,pack(data));
            }
        }
        return out;
    }
    private static void verifyFiles(JSONObject files)throws Exception{
        java.util.Iterator<String> it=files.keys();long total=0;
        while(it.hasNext()){
            String name=it.next();
            if(!name.matches("[A-Za-z0-9_.-]{1,180}"))throw new Exception("Unsicherer Dateiname");
            JSONObject item=files.getJSONObject(name);
            byte[] b=android.util.Base64.decode(item.getString("base64"),android.util.Base64.DEFAULT);
            total+=b.length;if(total>65_000_000)throw new Exception("Backup zu groß");
            if(b.length!=item.getInt("bytes") || !hash(b).equals(item.getString("sha256")))
                throw new Exception("Beschädigtes Backup: "+name);
        }
    }
    private static void restorePrivateFiles(Context ctx,JSONObject files)throws Exception{
        java.util.Iterator<String> it=files.keys();
        while(it.hasNext()){
            String name=it.next();
            if(name.startsWith("backup_safety_before_restore"))continue;
            byte[] data=android.util.Base64.decode(files.getJSONObject(name).getString("base64"),android.util.Base64.DEFAULT);
            android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(ctx.getFilesDir(),name));
            java.io.FileOutputStream out=file.startWrite();
            try{out.write(data);file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}
        }
    }

}
