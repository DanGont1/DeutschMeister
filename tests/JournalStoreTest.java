import com.deutschmeister.core.JournalStore;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;

public final class JournalStoreTest {
    private static int n=0;
    private static void yes(boolean value){n++;if(!value)throw new AssertionError("check "+n);}
    public static void main(String[] args)throws Exception{
        Path tmp=Files.createTempDirectory("dm-journal-test");try{
            LocalDate day=LocalDate.of(2026,12,17);JournalStore s=new JournalStore(tmp.resolve("one.properties"));
            String raw="Heute gehe ich einkaufen.\nIch bin müde.";s.text(day,raw);yes(s.text(day).equals(raw));yes(s.text(day.plusDays(1)).isEmpty());yes(s.pending(day).size()==2);
            JournalStore.Review good=new JournalStore.Review("Heute gehe ich einkaufen.","Heute gehe ich einkaufen.","Richtig.","A1","Keine",true,"");s.putReview(day,good);yes(s.pending(day).size()==1);yes(s.counts().get("A1")==1);yes(s.practiceTexts(new String[]{"A1"},50).size()==1);yes(s.practiceTexts(new String[]{"C1"},50).isEmpty());
            s.practice(day,good.original,"Heute");yes(s.review(day,good.original).typed.equals("Heute"));yes(JournalStore.prefix(good.corrected,"Heute") == 5);yes(JournalStore.prefix(good.corrected,"Heuta") == 4);yes(!s.review(day,good.original).complete());
            s.practice(day,good.original,good.corrected);yes(s.review(day,good.original).complete());s.putReview(day,good);yes(s.review(day,good.original).complete());
            s.putReview(day,new JournalStore.Review("Ich bin müde.","","Offen","Offen","",false,""));yes(s.pending(day).isEmpty());yes(s.counts().get("Offen")==0);yes(s.reviews(day).size()==2);
            s.text(day,raw+"\nIch habe Zeit.\nHeute gehe ich einkaufen.");yes(s.pending(day).equals(List.of("Ich habe Zeit.")));yes(s.reviews(day).size()==2);yes(s.review(day,good.original).complete());yes(new JournalStore(tmp.resolve("one.properties")).text(day).contains("Ich habe Zeit."));
            s.classify("Hallo Welt.","Offen","Nicht freigegeben · Altbibliothek");yes(s.practiceTexts(new String[]{"Offen"},50).isEmpty());s.classify("Hallo Welt.","A2","KI geprüft · Altbibliothek");yes(s.counts().get("A2")==1);yes(s.counts().get("Offen")==0);s.classify("HALLO WELT!","B2","KI geprüft · Altbibliothek");yes(s.counts().get("A2")==1);yes(s.counts().get("B2")==0);
            s.putReview(day,new JournalStore.Review("Ich habe Zeit.","Ich habe Zeit.","Wortwahl","A2","Wortwahl",true,""));yes(s.errors().get("Wortwahl")==1);
            ByteArrayOutputStream out=new ByteArrayOutputStream();s.exportTo(out);JournalStore copy=new JournalStore(tmp.resolve("two.properties"));copy.text(day,"Meine lokale Notiz.");yes(copy.importFrom(new ByteArrayInputStream(out.toByteArray()))>0);yes(copy.text(day).equals("Meine lokale Notiz."));yes(copy.conflicts().size()==1);yes(copy.counts().equals(s.counts()));yes(copy.importFrom(new ByteArrayInputStream(out.toByteArray()))==0);
            boolean rejected=false;try{copy.importFrom(new ByteArrayInputStream("format=dm-journal-1\napiKey=secret".getBytes()));}catch(IOException e){rejected=true;}yes(rejected);yes(copy.text(day).equals("Meine lokale Notiz."));
            Files.writeString(tmp.resolve("bad.properties"),"bad=invalid\n");rejected=false;try{new JournalStore(tmp.resolve("bad.properties")).text(day);}catch(IOException e){rejected=true;}yes(rejected);
            System.out.println("PASS: "+n+" journal persistence, correction, deduplication and backup checks");
        }finally{try(var files=Files.walk(tmp)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
