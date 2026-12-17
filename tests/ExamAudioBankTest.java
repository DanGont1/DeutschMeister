package com.deutschmeister.app;
import java.util.*;
public class ExamAudioBankTest {
 public static void main(String[] args){
  int count=0;
  for(boolean full:new boolean[]{false,true}){
   Set<String> keys=new HashSet<>();for(String[] c:ExamAudioBank.catalog(full)){if(!keys.add(c[0]))throw new AssertionError("Duplicate: "+c[0]);}
   for(int i=0;i<2000;i++)for(int mode=1;mode<=2;mode++){
    TelefonExercise exercise=TelefonExercise.create(new Random(i),mode,false,0);String[][] plan=ExamAudioBank.plan(exercise.name,exercise.formatted,mode==1,full);
    for(String[] r:plan)if(!keys.contains(r[0]))throw new AssertionError("Missing clip "+r[0]);
    if(mode==1){StringBuilder n=new StringBuilder();for(String[] r:plan)if(r[0].startsWith("letter-"))n.append(r[0].substring(7));if(!n.toString().equals(exercise.name.toUpperCase(Locale.ROOT)))throw new AssertionError("Spelling mismatch");}
    count++;
   }
   String[][] plan=ExamAudioBank.plan("","0176 24 315 0 87",false,full);
   String[] expected=full?new String[]{"phone-intro","prefix-0176","num-24","num-315","num-0","num-87"}:new String[]{"phone-intro","prefix-0176","num-24","num-300","num-15","num-0","num-87"};
   if(!Arrays.equals(expected,Arrays.stream(plan).map(x->x[0]).toArray(String[]::new)))throw new AssertionError("Wrong grouping");
   System.out.println((full?"Full":"Compact")+" catalog: "+keys.size()+" clips");
  }
  System.out.println("PASS "+count+" randomized exercise plans, all clip keys available, spelling and number grouping correct");
 }
}
