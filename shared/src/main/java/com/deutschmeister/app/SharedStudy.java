package com.deutschmeister.app;
import java.time.LocalDate;
import java.util.*;
/** Shared original material and daily plan, with no Android dependencies. */
public final class SharedStudy {
    private SharedStudy() {}
    public static String[][] paraphrases(boolean professional){return copy(professional?ProfessionalParaphraseMaterial.DATA:ParaphraseMaterial.DATA);}
    public static String[][] writing(int category){SchreibenMaterial.Entry[] entries=SchreibenMaterial.DATA[category];String[][] result=new String[entries.length][];for(int i=0;i<entries.length;i++){SchreibenMaterial.Entry e=entries[i];result[i]=new String[]{e.title,e.task,e.text};}return result;}
    public static String[][] cards(int type){return cards(type,"BERUF");}
    public static String[][] cards(int type,String route){return copy(LernplanMaterial.forKind(new LernplanEngine.Kind[]{LernplanEngine.Kind.WORDS,LernplanEngine.Kind.GRAMMAR,LernplanEngine.Kind.SENTENCE}[type],com.deutschmeister.core.StudyLevel.route(route)));}
    public static int adaptiveBudget(int value,String route){return LernplanEngine.adaptiveBudget(value,com.deutschmeister.core.StudyLevel.route(route));}
    public static String[][] plan(String date,String anchor,int hours){return plan(date,anchor,hours,"BERUF");}
    public static String[][] plan(String date,String anchor,int hours,String route){List<LernplanEngine.Block> blocks=LernplanEngine.plan(LocalDate.parse(date),LocalDate.parse(anchor),hours,com.deutschmeister.core.StudyLevel.route(route));String[][] result=new String[blocks.size()][];for(int i=0;i<blocks.size();i++){LernplanEngine.Block b=blocks.get(i);result[i]=new String[]{b.kind.name(),b.kind.title,Integer.toString(b.minutes),b.kind.method};}return result;}
    public static String[][] phone(int mode,long seed,int caseIndex){TelefonExercise e=TelefonExercise.create(new Random(seed),mode,false,caseIndex);String[][] rows=new String[e.parts.size()+1][];rows[0]=new String[]{e.message,e.name,e.formatted,e.reason,e.info1,e.info2};for(int i=0;i<e.parts.size();i++){TelefonExercise.Part p=e.parts.get(i);rows[i+1]=new String[]{p.spoken,Integer.toString(p.gap),Boolean.toString(p.letter)};}return rows;}
    public static String[][] withPersonal(String[][] original,java.util.List<String[]> added,String module){
        java.util.List<String[]> result=new java.util.ArrayList<>(java.util.Arrays.asList(original));for(String[] row:added){
            if(module.equals("FORUM")||module.equals("COMPLAINT")||module.equals("PRESENT"))result.add(new String[]{"Eigener Text",row[0],row[1]});
            else if(module.equals("PARAPHRASE")||module.equals("PROFESSIONAL"))result.add(new String[]{row[0],row[1],"",row[2],""});
            else result.add(row.clone());
        }return result.toArray(new String[0][]);
    }
    private static String[][] copy(String[][] rows){String[][] r=new String[rows.length][];for(int i=0;i<r.length;i++)r[i]=rows[i].clone();return r;}
}
