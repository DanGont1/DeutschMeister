import com.deutschmeister.core.*;
import com.deutschmeister.app.SharedStudy;
import java.nio.file.*;
import java.util.*;
import java.io.*;

public class ExerciseUpgradeTest {
    static int checks=0;
    static void ok(boolean v,String m){if(!v)throw new AssertionError(m);checks++;}
    public static void main(String[] args)throws Exception{
        String[][] grammar=SharedStudy.cards(1,"BERUF");
        ok(grammar.length==224,"24 existing plus 200 new cards");Set<String> solutions=new HashSet<>();Map<String,Integer> topics=new HashMap<>();
        for(int i=24;i<grammar.length;i++){String[] row=grammar[i];ok(row.length==3&&!row[0].isBlank()&&!row[1].isBlank()&&!row[2].isBlank(),"Complete exercise");ok(solutions.add(row[1]),"Unique new solution");String topic=row[0].substring(0,row[0].indexOf(':'));topics.merge(topic,1,Integer::sum);}
        ok(topics.size()==10&&topics.values().stream().allMatch(n->n==20),"Ten topics, twenty examples each");ok(SharedStudy.cards(1,"A1_A2").length==8,"Beginner unchanged");ok(SharedStudy.cards(1,"B1_B2").length==8,"Middle unchanged");
        ok(ExerciseFeedback.compare("Wir  kommen.\n","Wir kommen.",false)==ExerciseFeedback.CORRECT,"Whitespace only");
        ok(ExerciseFeedback.compare("wir kommen.","Wir kommen.",false)==ExerciseFeedback.REVIEW,"Free answer not marked wrong");
        ok(ExerciseFeedback.compare("Wir kommen","Wir kommen.",true)==ExerciseFeedback.DIFFERENT,"Exact punctuation");
        ok(Arrays.equals(ExerciseFeedback.matchedWords("Ich morgen.","Ich komme morgen."),new boolean[]{true,false,true}),"Word alignment after omission");
        ok(ExerciseFeedback.phone("0152 123-456","0152123456",true)==ExerciseFeedback.CORRECT,"Number grouping");
        ok(ExerciseFeedback.phone("M-E-I-E-R","Meier",false)==ExerciseFeedback.CORRECT,"Spelled name");
        ok(ExerciseFeedback.phone("Meier","Meyer",false)==ExerciseFeedback.DIFFERENT,"Different name");
        ok(LevelEstimate.sentence("Ich bin hier.") .equals("A1"),"A1");
        ok(LevelEstimate.sentence("Wir verschieben die Lieferung, weil mehrere Bauteile fehlen.").equals("B2 Beruf"),"Professional");
        ok(LevelEstimate.sentence("The quick brown fox.") .equals("Offen"),"Non German");
        Path root=Files.createTempDirectory("dm-upgrade-test"),path=root.resolve("journal.properties");
        JournalStore s=JournalStore.open(path);s.classify("Wir kommen morgen.","A1","KI geprüft · Altbibliothek");
        List<String> texts=List.of("Wir kommen morgen.","Wir verschieben die Lieferung, weil mehrere Bauteile fehlen.","Ich bin hier.","The quick brown fox.");
        ok(s.estimateAll(texts)==3,"Only new entries sorted");
        ok(s.estimateAll(texts)==0,"Idempotent");
        ok(s.estimatedCount()==3,"Marked estimates");
        ok(s.practiceTexts(new String[]{"B2 Beruf"},100).isEmpty(),"Estimates not approved");
        ok(s.practiceTexts(new String[]{"B2 Beruf"},100,true).size()==1,"Explicit estimate practice");
        ok(!s.classifiedKeys(true).contains(JournalStore.key(texts.get(1))),"Estimates eligible for online verify");
        s.classifyBatch(List.of(texts.get(1)),List.of("B2 Beruf"),"Altbibliothek");
        ok(s.estimatedCount()==2&&s.practiceTexts(new String[]{"B2 Beruf"},100).size()==1,"AI upgrades estimate");
        s.addExercise("BERUF","GRAMMAR","Eigene Frage","Eigener Satz.","Erklärung");
        s.addExercise("BERUF","GRAMMAR","Eigene Frage","Eigener Satz.","Erklärung");
        ok(s.exercises("BERUF","GRAMMAR").size()==1,"Dedup personal");
        ok(s.exercises("B1_B2","GRAMMAR").isEmpty(),"No level mixing");
        ok(SharedStudy.withPersonal(grammar,s.exercises("BERUF","GRAMMAR"),"GRAMMAR").length==225,"Personal appends");
        s.addExercise("BERUF","FORUM","Deine Meinung?","Ich schlage vor, dass wir gemeinsam lernen.","");
        ok(SharedStudy.withPersonal(SharedStudy.writing(0),s.exercises("BERUF","FORUM"),"FORUM").length==11,"Writing");
        ok(s.putMaterialEstimates(Map.of("track1","B2 Beruf","track2","Offen"))==1,"No insufficient audio");
        ok(s.estimatedMaterialCount()==1,"Estimated track provenance");
        ByteArrayOutputStream out=new ByteArrayOutputStream();s.exportTo(out);JournalStore copy=new JournalStore(root.resolve("copied.properties"));
        copy.importFrom(new ByteArrayInputStream(out.toByteArray()));
        ok(copy.exercises("BERUF","GRAMMAR").size()==1&&copy.estimatedCount()==2&&copy.estimatedMaterialCount()==1,"Compatible journal backup");
        // realistic archive size and repeat performance, no network
        List<String> many=new ArrayList<>();for(int i=0;i<10000;i++)many.add("Der Lieferant bestätigt den Auftrag mit der Nummer "+i+".");
        long start=System.nanoTime();ok(s.estimateAll(many)==10000,"10000 entries sorted");
        ok(s.inventory(many).get("Nicht geprüft")==0,"Inventory reflects offline sort");long elapsed=(System.nanoTime()-start)/1000000;
        System.out.println("PASS "+checks+" exercise-upgrade checks; 10000-entry local sort and inventory: "+elapsed+" ms");
    }
}
