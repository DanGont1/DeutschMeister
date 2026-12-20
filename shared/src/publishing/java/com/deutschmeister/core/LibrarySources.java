package com.deutschmeister.core;

import java.io.*;
import java.util.*;
import java.security.*;
import org.json.*;

/** Read-only preview. Never enumerate journal text, answers, progress or chats. */
public final class LibrarySources {
    public interface Audio { InputStream open() throws IOException; }
    final List<LibraryPublisher.Entry> rows=new ArrayList<>();
    int skipped;
    static DigestInputStream digest(Audio source)throws Exception{
        return new DigestInputStream(source.open(),MessageDigest.getInstance("SHA-256"));
    }
    static String id(DigestInputStream stream){
        StringBuilder out=new StringBuilder();
        for(byte b:stream.getMessageDigest().digest())out.append(String.format(Locale.ROOT,"%02x",b&255));
        return out.toString();
    }
    private void add(String origin,String level,String module,String title,String prompt,String answer,Audio audio)throws Exception{
        if(!Arrays.asList("A1_A2","B1_B2","BERUF").contains(level)||answer.length()>100000||
           prompt.length()>20000||title.length()>500||(answer.trim().isEmpty()&&audio==null)){
            skipped++;return;
        }
        String id;
        long bytes=0;
        if(audio==null){
            String value=module.equals("PHONE")?String.join("",Practice.units(answer,3)):Practice.clean(answer);
            id=JournalStore.hash((Practice.clean(prompt)+"\n"+value).toLowerCase(Locale.GERMAN));
        }else try(DigestInputStream stream=digest(audio)){
            byte[] buf=new byte[32768];int n;
            while((n=stream.read(buf))!=-1)if((bytes+=n)>23000000){skipped++;return;}
            if(bytes==0){skipped++;return;}
            id=id(stream);
        }
        rows.add(new LibraryPublisher.Entry(level,module,new Practice.Item(id,title,prompt,answer),origin,audio,bytes));
    }
    public void exercises(JournalStore store)throws Exception{
        for(StudyLevel level:StudyLevel.categories())for(String module:Practice.IDS)
            for(String[] row:store.exercises(level.name(),module))
                add("Datenbank",level.name(),module,Practice.label(module),row[0],row[1],null);
    }
    public void vocabulary(JSONArray entries)throws Exception{
        for(int i=0;entries!=null&&i<entries.length();i++){
            JSONObject row=entries.getJSONObject(i);
            String term=row.optString("term").trim(),example=row.optString("example").trim();
            if(term.isEmpty()||example.isEmpty()){skipped++;continue;}
            String source=row.optString("source_url")+" "+row.optString("license");
            add("Wortschatz",JournalStore.route(row.optString("level")),"WORDS",term,
                ("Bilde einen Satz mit: "+term+"\n"+source).trim(),example,null);
        }
    }
    public void sentences(String text)throws Exception{
        for(String s:JournalStore.sentences(text)){
            String level=LevelEstimate.sentence(s);
            add("Datenbank",JournalStore.route(level),"DIKTAT","["+level+"] "+s.substring(0,Math.min(70,s.length())),"",s,null);
        }
    }
    public void track(String title,String text,StudyLevel level,boolean listen,Audio audio)throws Exception{
        String route=level==StudyLevel.UNKNOWN?JournalStore.route(text.trim().length()<20?LevelEstimate.sentence(text):LevelEstimate.material(text)):level.name();
        add("Audio-Bibliothek",route,listen?"HOEREN":"DIKTAT",title,"",text,audio);
    }
}
