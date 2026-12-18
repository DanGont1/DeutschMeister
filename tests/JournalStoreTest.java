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
            LocalDate later=day.plusDays(2);String original="Heute ich arbeite an meiner App.\nDanach ich lerne Deutsch.";String corrected="Heute arbeite ich an meiner App.\nDanach lerne ich Deutsch.";s.text(later,original);
            s.putFull(later,new JournalStore.FullReview(original,corrected,"Satzbau: Verb an zweiter Stelle.",true,"",List.of("A2","A1")));
            yes(s.fullReviews(later).size()==1);yes(s.fullReviews(later).get(0).original.equals(original));yes(s.fullReviews(later).get(0).corrected.equals(corrected));yes(s.fullReviews(later).get(0).explanation.contains("Satzbau"));
            s.practiceFull(later,original,corrected+"\n");yes(s.fullReviews(later).get(0).complete());yes(s.counts().get("A1")>=2);
            String newText=original+"\nIch bin müde.";s.text(later,newText);yes(s.fullReviews(later).get(0).original.equals(original));
            s.putFull(later,new JournalStore.FullReview(newText,corrected+"\nIch bin müde.","Satzbau.",true,"",List.of("A2","A1","A1")));yes(s.fullReviews(later).size()==2);yes(s.fullReviews(later).stream().anyMatch(x->x.original.equals(original)&&x.complete()));
            Map<String,Integer> stock=s.inventory(List.of("Heute arbeite ich an meiner App.","Heute arbeite ich an meiner App!","Unbekannter Satz."));yes(stock.get("Gesamt")==s.counts().values().stream().mapToInt(Integer::intValue).sum()+1);yes(stock.get("Nicht geprüft")==1);
            yes(JournalStore.sentences("Ich gehe.Heute arbeite ich.").size()==2);yes(JournalStore.route("C1").equals("BERUF"));yes(JournalStore.route("Offen").equals("UNKNOWN"));yes(JournalStore.excerpt("x".repeat(5000)).length()<1200);
            s.putMaterialLevel("pack/track","C1");yes(s.materialLevels().get(JournalStore.hash("pack/track")).equals("C1"));ByteArrayOutputStream fullBackup=new ByteArrayOutputStream();s.exportTo(fullBackup);JournalStore restored=new JournalStore(tmp.resolve("full.properties"));restored.importFrom(new ByteArrayInputStream(fullBackup.toByteArray()));yes(restored.fullReviews(later).size()==2);yes(restored.materialLevels().equals(s.materialLevels()));yes(restored.fullReviews(later).stream().anyMatch(x->x.original.equals(original)&&x.complete()));
            s.classifyBatch(List.of("Das ist ein Test.","Die Instandhaltung erfolgt gemäß den Vorgaben.","Unsicherer Satz."),List.of("A1","B2 Beruf","Offen"),"Altbibliothek");
            yes(s.classifiedKeys().contains(JournalStore.key("Unsicherer Satz.")));yes(!s.classifiedKeys(false).contains(JournalStore.key("Unsicherer Satz.")));
            yes(s.uncertainTexts().contains("Unsicherer Satz."));yes(s.practiceTexts(new String[]{"B2 Beruf"},500).contains("Die Instandhaltung erfolgt gemäß den Vorgaben."));
            yes(!s.practiceTexts(new String[]{"A1","A2"},500).contains("Die Instandhaltung erfolgt gemäß den Vorgaben."));
            s.classifyBatch(List.of("Unsicherer Satz."),List.of("B1"),"Altbibliothek");yes(s.classifiedKeys(false).contains(JournalStore.key("Unsicherer Satz.")));
            boolean batchRejected=false;try{s.classifyBatch(List.of("Neu, noch nicht gespeichert.","Ungültig."),List.of("B2","BAD"),"Altbibliothek");}catch(IOException e){batchRejected=true;}yes(batchRejected&&!s.classified("Neu, noch nicht gespeichert."));
            s.classify("Wir berücksichtigen Ihre Anliegen.","B2","KI geprüft · Wortschatz: berücksichtigen");yes(s.vocabularyTerms().contains("berücksichtigen"));
            yes(JournalStore.agreedLevel("A1","A2").equals("A1"));yes(JournalStore.agreedLevel("B2","B2 Beruf").equals("Offen"));yes(JournalStore.agreedLevel("C1","B2 Beruf").equals("B2 Beruf"));
            yes(Arrays.equals(com.deutschmeister.core.StudyProgress.segments(100,new long[]{20,30}),new long[]{20,30,50}));
            yes(Arrays.equals(com.deutschmeister.core.StudyProgress.segments(100,new long[]{70,80,-1}),new long[]{70,30,0,0}));
            System.out.println("PASS: "+n+" journal persistence, correction, deduplication and backup checks");
        }finally{try(var files=Files.walk(tmp)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
