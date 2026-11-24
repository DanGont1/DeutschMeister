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
        "deutschmeister_lexicon_practice_v38","deutschmeister_sentence_practice_v39"};
    private static final int VERSION=1;
    public static JSONObject exportData(Context ctx)throws Exception {
        JSONObject root=new JSONObject();root.put("format","DeutschMeisterOfflineBackup");root.put("version",VERSION);
        root.put("createdAt",System.currentTimeMillis());
        JSONObject prefs=new JSONObject();
        for(String name:PREFS){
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
        root.put("personalMaterials",materials);return root;
    }
    public static void validate(JSONObject root)throws Exception{
        if(!"DeutschMeisterOfflineBackup".equals(root.optString("format")))throw new Exception("Keine DeutschMeister-Backup-Datei.");
        if(root.optInt("version",-1)!=VERSION)throw new Exception("Nicht unterstützte Backup-Version.");
        JSONObject preferences=root.getJSONObject("preferences");JSONArray materials=root.getJSONArray("personalMaterials");
        if(materials.length()>100000)throw new Exception("Zu viele Einträge.");
        for(String name:PREFS){JSONObject section=preferences.optJSONObject(name);
            if(section==null && !"deutschmeister_lexicon_practice_v38".equals(name) && !"deutschmeister_sentence_practice_v39".equals(name))throw new Exception("Fehlender Bereich: "+name);}
        HashSet<Long> ids=new HashSet<>();
        for(int i=0;i<materials.length();i++){
            JSONObject row=materials.getJSONObject(i);long id=row.getLong("id");
            String content=row.getString("content");
            if(id<=0||content.trim().isEmpty()||!ids.add(id))throw new Exception("Ungültiger Eintrag #"+(i+1));
        }
    }
    public static void restoreData(Context ctx,JSONObject root)throws Exception{
        validate(root);
        JSONArray materials=root.getJSONArray("personalMaterials");JSONObject preferences=root.getJSONObject("preferences");
        // Validate all preference item types BEFORE mutating any data.
        for(String name:PREFS){JSONObject section=preferences.optJSONObject(name);
            if(section==null)continue; // Old backups do not contain the new lexicon-training progress.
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
        for(String name:PREFS){JSONObject section=preferences.optJSONObject(name);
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
}
