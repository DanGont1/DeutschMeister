import com.deutschmeister.app.SharedStudy;
import com.deutschmeister.core.StudyLevel;
import java.util.*;
public class SharedStudyTest {
  static int checks;
  static void check(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
  public static void main(String[] args){
    check(StudyLevel.categories().length==3);check(StudyLevel.parse("bad")==StudyLevel.UNKNOWN);check(StudyLevel.parse("ALL")==StudyLevel.UNKNOWN);
    check(StudyLevel.ALL.matches(StudyLevel.UNKNOWN));check(!StudyLevel.B1_B2.matches(StudyLevel.UNKNOWN));check(!StudyLevel.A1_A2.eligibleForB1Plan());check(StudyLevel.UNKNOWN.eligibleForB1Plan());
    check(StudyLevel.BERUF.matches(StudyLevel.BERUF));
    for(boolean pro:new boolean[]{false,true}){String[][] a=SharedStudy.paraphrases(pro);check(a.length==50);for(String[] row:a)check(row.length==5&&Arrays.stream(row).allMatch(s->!s.isBlank()));a[0][0]="changed";check(!SharedStudy.paraphrases(pro)[0][0].equals("changed"));}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.writing(i);check(a.length==10);for(String[] row:a)check(row.length==3&&!row[1].isBlank()&&!row[2].isBlank());}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.cards(i);check(a.length>=20);for(String[] row:a)check(row.length==3);}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.phone(i,42,1);check(a.length>1&&a[0].length==6);check(Arrays.equals(a[0],SharedStudy.phone(i,42,1)[0]));for(int j=1;j<a.length;j++)check(a[j].length==3&&Integer.parseInt(a[j][1])>=0);}
    for(int h:new int[]{4,5,6,8}){String[][] a=SharedStudy.plan("2026-12-17","2026-12-17",h);check(Arrays.stream(a).anyMatch(x->x[0].equals("DIKTAT")));check(Arrays.stream(a).mapToInt(x->Integer.parseInt(x[2])).sum()==h*60+60);}
    check(Arrays.equals(StudyLevel.categories(),new StudyLevel[]{StudyLevel.A1_A2,StudyLevel.B1_B2,StudyLevel.BERUF}));
    check(StudyLevel.route("C1_C2")==StudyLevel.BERUF);check(!StudyLevel.BERUF.matches(StudyLevel.C1_C2));
    check(!StudyLevel.BERUF.matches(StudyLevel.UNKNOWN));check(StudyLevel.sourceLevel("Prüfungstraining Deutsch-Test für den Beruf B2 – Track 1")==StudyLevel.BERUF);check(StudyLevel.sourceLevel("Dialog 1")==StudyLevel.UNKNOWN);
    check(StudyLevel.BERUF.planStore().equals("lernplan_v1"));check(Arrays.stream(StudyLevel.categories()).map(StudyLevel::planStore).distinct().count()==3);
    for(StudyLevel route:StudyLevel.categories()){
      String[][] plan=SharedStudy.plan("2026-12-17","2026-12-17",4,route.name());
      check(Arrays.stream(plan).anyMatch(x->x[0].equals("DIKTAT")));check(Arrays.stream(plan).allMatch(x->route.supports(x[0])));
      check(Arrays.stream(plan).mapToInt(x->Integer.parseInt(x[2])).sum()==(route==StudyLevel.A1_A2?90:route==StudyLevel.B1_B2?240:300));
      for(int type=0;type<3;type++){String[][] deck=SharedStudy.cards(type,route.name());check(deck.length>=8);check(Arrays.stream(deck).allMatch(x->x.length==3&&Arrays.stream(x).noneMatch(String::isBlank)));if(route!=StudyLevel.BERUF)check(!Arrays.equals(deck[0],SharedStudy.cards(type)[0]));}
    }
    java.time.LocalDate start=java.time.LocalDate.of(2026,12,17);
    for(StudyLevel route:StudyLevel.categories())for(int minutes:new int[]{30,45,60,90,120,180,240,330,480,720}){
      Set<String> all=new HashSet<>();Set<String> patterns=new HashSet<>();
      for(int day=0;day<7;day++){
        String[][] plan=SharedStudy.plan(start.plusDays(day).toString(),start.toString(),SharedStudy.adaptiveBudget(minutes,route.name()),route.name());
        check(Arrays.stream(plan).mapToInt(b->Integer.parseInt(b[2])).sum()==minutes);
        check(plan[0][0].equals("DIKTAT"));check(Arrays.stream(plan).allMatch(b->route.supports(b[0])&&Integer.parseInt(b[2])>=5));
        check(Arrays.stream(plan).map(b->b[0]).distinct().count()==plan.length);
        if(minutes<=120)check(plan.length<=4);
        for(String[] b:plan){all.add(b[0]);if(b[0].equals("NAME")||b[0].equals("PHONE"))check(Integer.parseInt(b[2])<=15);}
        patterns.add(Arrays.toString(Arrays.stream(plan).map(b->b[0]).toArray()));
      }
      if(minutes==120){check(patterns.size()>1);if(route==StudyLevel.BERUF)check(all.containsAll(Arrays.asList("FORUM","COMPLAINT","NAME","PHONE","NOTES","DTB","PARAPHRASE","PROFESSIONAL")));}
    }
    System.out.println("SharedStudyTest: "+checks+" checks passed");
  }
}
