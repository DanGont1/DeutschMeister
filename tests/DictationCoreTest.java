import com.deutschmeister.core.*;
import java.util.*;
public class DictationCoreTest {
  static int checks;
  static void eq(Object a,Object b){checks++;if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
  static void yes(boolean value){eq(value,true);}
  static String[] w(String x){return x.split("\\s+");}
  public static void main(String[] args){
    String[] s=w("Ich habe die Gesamtschule nach der 10. Klasse beendet. Danach habe ich gearbeitet.");
    eq(DictationText.chunks(s,0,0).size(),2);
    yes(DictationText.format(s,true,true).contains("nach der zehnten Klasse"));
    yes(DictationText.format(s,false,true).contains("nach der 10. Klasse"));
    yes(DictationText.format(s,true,true).contains("\n\n2.  Danach"));
    eq(DictationText.chunks(w("Ich treffe Dr. Müller am 17. Dezember. Dann gehen wir."),0,0).size(),2);
    eq(DictationText.chunks(w("Wir nutzen z. B. ein Wörterbuch. Es hilft."),0,0).size(),2);
    eq(DictationText.chunks(w("Der Termin ist um 10.30 Uhr. Wir kommen."),0,0).size(),2);
    eq(DictationText.chunks(w("Ja. Nein. Gut."),0,0).size(),3);
    eq(DictationText.chunks(w("Dialog 1 Guten Morgen. Dialog 2 Guten Tag."),0,0).size(),2);
    eq(DictationText.chunks(w("Person A: Hallo! Person B: Guten Tag!"),0,0).size(),2);
    yes(DictationText.format(w("Dialog 1 Hallo. Dialog 2 Guten Tag."),true,true).contains("Dialog 2"));
    yes(DictationText.format(w("Ich zahle 25 Euro und arbeite 3 Jahre."),true,false).contains("fünfundzwanzig Euro und arbeite drei Jahre."));
    eq(DictationText.displayWord(w("Ich komme um 10 Uhr"),3,true),"zehn");
    eq(DictationText.displayWord(w("im 2. Stock"),1,true),"zweiten");
    eq(DictationText.displayWord(w("die 10. Klasse"),1,true),"zehnte");
    eq(DictationText.displayWord(w("im Jahr 2026"),2,true),"2026");
    eq(DictationText.alignmentKey("10.",true),DictationText.alignmentKey("zehnten",false));
    eq(DictationText.alignmentKey("25",false),DictationText.alignmentKey("fünfundzwanzig",false));
    eq(DictationText.alignmentKey("Hallo!",false),"hallo");
    int[][] t={{100,400},{500,800},{1000,1300},{1500,1800}};
    int[] a=AudioBounds.segment(t,1,3,2000,500);yes(a[0]<500);yes(a[1]>1300);yes(a[0]>=0);yes(a[1]<=2000);
    eq(AudioBounds.segment(t,0,1,2000,500)[0],0);
    eq(AudioBounds.segment(t,3,4,2000,500)[1],2000);
    for(com.deutschmeister.core.StudyLevel route:com.deutschmeister.core.StudyLevel.categories())for(int budget:new int[]{30,90,240,330,720}){
      String[][] plan=com.deutschmeister.app.SharedStudy.plan("2026-12-17","2026-12-17",budget,route.name());
      eq(Arrays.stream(plan).mapToInt(b->Integer.parseInt(b[2])).sum(),budget);
      yes(Arrays.stream(plan).allMatch(b->Integer.parseInt(b[2])>0));
      yes(Arrays.stream(plan).anyMatch(b->b[0].equals("DIKTAT")));
    }
    System.out.println("PASS: "+checks+" checks");
  }
}
