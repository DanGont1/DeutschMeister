package com.deutschmeister.core;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import org.json.*;

public class LibraryPublisherTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File home=Files.createTempDirectory("source").toFile();
        File client=Files.createTempDirectory("client").toFile();
        Practice original=new Practice(home,"BERUF","DIKTAT");
        String text="Mein Name ist Daniel. Ich heiße Daniel. Wir verschieben die Lieferung, weil mehrere Bauteile fehlen.";
        original.classify(text);
        check(original.list().size()==1);
        Practice easy=new Practice(home,"A1_A2","DIKTAT");
        check(easy.list().size()==2);
        for(Practice.Item entry:easy.list())check(entry.title.startsWith("[A1]"));
        File mp3=new File(home,"audio.mp3");
        Files.write(mp3.toPath(),new byte[]{1,2,3});
        new Practice(home,"B1_B2","HOEREN").save("audio","","",mp3);
        original.save("private","","private note",null);
        String token="github_pat_"+"X".repeat(25);
        JSONArray tree=new JSONArray();
        LibraryPublisher.Transport remote=(path,body)->{
            if(path.equals("/user"))return new JSONObject().put("id",206102293);
            if(path.contains("/git/ref/"))return new JSONObject().put("object",new JSONObject().put("sha","a".repeat(40)));
            if(path.contains("/git/trees/"))return new JSONObject().put("tree",tree).put("truncated",false);
            check(path.equals("/graphql"));
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            body.write(data);
            String json=data.toString("UTF-8");
            check(!json.contains(token));
            JSONObject input=new JSONObject(json).getJSONObject("variables").getJSONObject("input");
            check(input.getString("expectedHeadOid").equals("a".repeat(40)));
            JSONArray files=input.getJSONObject("fileChanges").getJSONArray("additions");
            check(files.length()==4);
            for(int i=0;i<files.length();i++){
                JSONObject file=files.getJSONObject(i);
                tree.put(new JSONObject().put("path",file.getString("path")));
                byte[] zip=Base64.getDecoder().decode(file.getString("contents"));
                check(SharedLibrary.install(client,new ByteArrayInputStream(zip)));
                check(!SharedLibrary.install(client,new ByteArrayInputStream(zip)));
            }
            return new JSONObject("{\"data\":{\"createCommitOnBranch\":{\"commit\":{\"oid\":\"abc\"}}}}");
        };
        try{new LibraryPublisher(home,token,(path,body)->new JSONObject().put("id",1));throw new AssertionError();}
        catch(IOException expected){check(expected.getMessage().contains("DanGont1"));}
        LibraryPublisher plan=new LibraryPublisher(home,token,remote);
        check(plan.entries.size()==5);
        List<LibraryPublisher.Entry> selected=new ArrayList<>(plan.entries);
        selected.removeIf(e->e.item.title.equals("private"));
        plan.publish(selected);
        check(new Practice(client,"A1_A2","DIKTAT").list().size()==2);
        check(new Practice(client,"BERUF","DIKTAT").list().size()==1);
        check(new Practice(client,"B1_B2","HOEREN").list().get(0).audio.length()==3);
        check(new LibraryPublisher(client,token,remote).entries.isEmpty());
        check(new LibraryPublisher(home,token,remote).entries.size()==1);
        File second=Files.createTempDirectory("additional").toFile();
        JournalStore exercises=JournalStore.open(second.toPath().resolve("journal.properties"));
        exercises.addExercise("BERUF","GRAMMAR","Satz mit weil","Ich bleibe, weil es regnet.","");
        exercises.text(java.time.LocalDate.now(),"Privater Tagebucheintrag");
        LibraryPublisher.Extra extra=out->{
            out.exercises(exercises);
            out.sentences("Ich heiße Daniel.");
            out.track("Telefonat","",StudyLevel.B1_B2,true,()->new ByteArrayInputStream(new byte[]{8,9,10}));
            out.track("Text","Ich heiße Anna.",StudyLevel.UNKNOWN,false,null);
            out.vocabulary(new JSONArray().put(new JSONObject().put("level","B2").put("term","Frist").put("example","Die Frist läuft ab.")));
        };
        LibraryPublisher expanded=new LibraryPublisher(second,token,remote,extra);
        check(expanded.entries.size()==4 && expanded.existing==1);
        for(LibraryPublisher.Entry e:expanded.entries)check(!e.details().contains("Tagebucheintrag"));
        expanded.publish(expanded.entries);
        check(new Practice(client,"A1_A2","DIKTAT").list().size()==3);
        check(new Practice(client,"BERUF","GRAMMAR").list().size()==1);
        check(new Practice(client,"B1_B2","WORDS").list().size()==1);
        check(new Practice(client,"B1_B2","HOEREN").list().size()==2);
        check(new LibraryPublisher(second,token,remote,extra).entries.isEmpty());
        System.out.println("PASS: optional sources, journal exclusion, deduplication, streamed MP3, destination modules");
        System.out.println("PASS: owner, A1/B2 Beruf, preview, ZIP transfer, MP3, private exclusions, incremental sync");
    }
}
