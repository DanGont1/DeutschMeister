package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import com.deutschmeister.core.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.*;

final class PublishingSources {
    static void collect(Context c,LibrarySources out,boolean data,boolean tracks,boolean listen)throws Exception{
        if(data){
            out.exercises(JournalStore.open(new File(c.getNoBackupFilesDir(),"dm_journal_v1.properties").toPath()));
            out.vocabulary(KnowledgeSyncEngine.snapshot(c).optJSONArray("entries"));
            try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(c);Cursor rows=db.getAllMaterials()){
                int col=rows.getColumnIndexOrThrow("content");
                while(rows.moveToNext())if(!rows.isNull(col))out.sentences(rows.getString(col));
            }
        }
        if(tracks)scan(c,(title,text,level,file)->out.track(title,text,level,listen,file==null?null:()->new FileInputStream(file)));
    }
    interface Reader { void accept(String title,String text,StudyLevel level,File file)throws Exception; }
    static void scan(Context c,Reader reader)throws Exception{
        SharedPreferences prefs=c.getSharedPreferences("diktat_v1",0);
        File[] dirs=new File(c.getFilesDir(),"diktat_library").listFiles(f->f.isDirectory()&&f.getName().startsWith("pack_"));
        if(dirs==null)return;
        for(File dir:dirs){
            File manifest=new File(dir,"manifest.json");
            if(!manifest.isFile()||manifest.length()>40000000)continue;
            JSONObject pack=new JSONObject(new String(Files.readAllBytes(manifest.toPath()),StandardCharsets.UTF_8));
            JSONArray rows=pack.getJSONArray("tracks");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                String key=dir.getName()+"/"+row.getString("id");
                if(prefs.getBoolean("trash_"+key,false))continue;
                String title=pack.optString("collection")+" · Track "+row.optInt("track")+" · "+row.optString("title");
                StudyLevel level=StudyLevel.parse(prefs.getString("level_"+key,"UNKNOWN"));
                if(level==StudyLevel.UNKNOWN)level=StudyLevel.sourceLevel(title);
                String text=row.optString("text");
                if(text.trim().isEmpty()&&row.has("words")){
                    StringBuilder b=new StringBuilder();JSONArray w=row.getJSONArray("words");
                    for(int j=0;j<w.length();j++)b.append(w.getString(j)).append(' ');
                    text=b.toString().trim();
                }
                File audio=null;
                if(!row.optBoolean("textOnly",false)){
                    String name=row.optString("audio");
                    if(!name.matches("[A-Za-z0-9_.-]+\\.mp3"))continue;
                    File file=new File(dir,name);
                    if(!file.isFile()||!file.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))continue;
                    audio=file;
                }
                reader.accept(title,text,level,audio);
            }
        }
    }
}
