package com.deutschmeister.app;

import java.util.*;

/** Stable keys shared between the Android voice exporter and Windows exercise player.
 * Names and numbers are synthetic practice data; no personal recordings are included. */
public final class ExamAudioBank {
    private ExamAudioBank(){}
    public static final String FORMAT="DeutschMeister-ExamAudio-1";
    /** [key, spoken text, verbatim letter] */
    public static String[][] catalog(boolean complete){
        List<String[]> out=new ArrayList<>();
        for(char c='A';c<='Z';c++)out.add(new String[]{"letter-"+c,String.valueOf(c),"true"});
        for(String name:TelefonExercise.NAMES)out.add(new String[]{"intro-"+name,"Mein Name ist "+name+". Ich buchstabiere:","false"});
        out.add(new String[]{"phone-intro","Meine Telefonnummer lautet:","false"});
        for(String prefix:TelefonExercise.PREFIX)out.add(new String[]{"prefix-"+prefix,TelefonExercise.digitWords(prefix),"false"});
        for(int i=0;i<1000;i++)if(complete||i<100||i%100==0)out.add(new String[]{"num-"+i,TelefonExercise.numberWord(i),"false"});
        return out.toArray(new String[0][]);
    }
    /** [clip key, following gap in milliseconds]. The full pack reads 3-digit groups in one clip. */
    public static String[][] plan(String name,String formatted,boolean spelling,boolean complete){
        List<String[]> out=new ArrayList<>();
        if(spelling){
            if(!Arrays.asList(TelefonExercise.NAMES).contains(name))throw new IllegalArgumentException("Unbekannter Übungsname");
            add(out,"intro-"+name,160);
            for(char c:name.toUpperCase(Locale.ROOT).toCharArray()){
                if(c<'A'||c>'Z')throw new IllegalArgumentException("Ungültiger Buchstabe");
                add(out,"letter-"+c,90);
            }
        }else{
            String[] groups=formatted.trim().split(" +");
            if(groups.length<2||!Arrays.asList(TelefonExercise.PREFIX).contains(groups[0]))throw new IllegalArgumentException("Unbekannte Vorwahl");
            add(out,"phone-intro",140);add(out,"prefix-"+groups[0],140);
            for(int i=1;i<groups.length;i++){
                String g=groups[i];if(!g.matches("[0-9]{1,3}"))throw new IllegalArgumentException("Ungültige Nummerngruppe");
                int p=0;while(p<g.length()-1&&g.charAt(p)=='0'){add(out,"num-0",35);p++;}
                int n=Integer.parseInt(g.substring(p));
                if(!complete&&n>=100&&n%100!=0){add(out,"num-"+(n/100*100),0);add(out,"num-"+(n%100),140);}
                else add(out,"num-"+n,140);
            }
        }
        return out.toArray(new String[0][]);
    }
    private static void add(List<String[]> list,String key,int gap){list.add(new String[]{key,Integer.toString(gap)});}
}
