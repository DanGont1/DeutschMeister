import com.deutschmeister.app.SharedStudy;
import com.deutschmeister.core.StudyLevel;
import java.util.*;
public class SharedStudyTest {
  static int checks;
  static void check(boolean b){if(!b)throw new AssertionError("check "+(checks+1));checks++;}
  public static void main(String[] args){
    check(StudyLevel.categories().length==4);check(StudyLevel.parse("bad")==StudyLevel.UNKNOWN);check(StudyLevel.parse("ALL")==StudyLevel.UNKNOWN);
    check(StudyLevel.ALL.matches(StudyLevel.UNKNOWN));check(!StudyLevel.B1_B2.matches(StudyLevel.UNKNOWN));check(!StudyLevel.A1_A2.eligibleForB1Plan());check(StudyLevel.UNKNOWN.eligibleForB1Plan());
    check(StudyLevel.BERUF.matches(StudyLevel.BERUF));
    for(boolean pro:new boolean[]{false,true}){String[][] a=SharedStudy.paraphrases(pro);check(a.length==50);for(String[] row:a)check(row.length==5&&Arrays.stream(row).allMatch(s->!s.isBlank()));a[0][0]="changed";check(!SharedStudy.paraphrases(pro)[0][0].equals("changed"));}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.writing(i);check(a.length==10);for(String[] row:a)check(row.length==3&&!row[1].isBlank()&&!row[2].isBlank());}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.cards(i);check(a.length>=20);for(String[] row:a)check(row.length==3);}
    for(int i=0;i<3;i++){String[][] a=SharedStudy.phone(i,42,1);check(a.length>1&&a[0].length==6);check(Arrays.equals(a[0],SharedStudy.phone(i,42,1)[0]));for(int j=1;j<a.length;j++)check(a[j].length==3&&Integer.parseInt(a[j][1])>=0);}
    for(int h:new int[]{4,5,6,8}){String[][] a=SharedStudy.plan("2026-12-17","2026-12-17",h);check(Arrays.stream(a).anyMatch(x->x[0].equals("DIKTAT")));check(Arrays.stream(a).mapToInt(x->Integer.parseInt(x[2])).sum()==h*60+60);}
    System.out.println("SharedStudyTest: "+checks+" checks passed");
  }
}
