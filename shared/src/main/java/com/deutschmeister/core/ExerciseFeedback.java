package com.deutschmeister.core;
import java.util.Locale;
/** Exact comparison preserves German capitalization, umlauts and punctuation. Free answers may vary. */
public final class ExerciseFeedback {
    private ExerciseFeedback(){}
    public static final int EMPTY=0,CORRECT=1,DIFFERENT=2,REVIEW=3;
    public static int compare(String typed,String expected,boolean exact){
        String a=JournalStore.normalize(typed),b=JournalStore.normalize(expected);
        if(a.isEmpty())return EMPTY;
        if(!b.isEmpty()&&a.equals(b))return CORRECT;
        return exact?DIFFERENT:REVIEW;
    }
    public static int phone(String typed,String expected,boolean number){
        String a=Practice.clean(typed),b=Practice.clean(expected);if(a.isEmpty())return EMPTY;
        if(number){if(!a.matches("[0-9+() /.-]+"))return DIFFERENT;a=a.replaceAll("[^0-9]","");b=b.replaceAll("[^0-9]","");}
        else {a=a.replaceAll("[\\s-]+","").toLowerCase(Locale.GERMAN);b=b.replaceAll("[\\s-]+","").toLowerCase(Locale.GERMAN);}
        return !b.isEmpty()&&a.equals(b)?CORRECT:DIFFERENT;
    }
    /** Word-level reference alignment. Punctuation/case still count; extra words are flagged by compare(). */
    public static String[] tokens(String text){String s=JournalStore.normalize(text);return s.isEmpty()?new String[0]:s.split(" ");}
    public static boolean[] matchedWords(String answer,String expected){
        String[] typed=tokens(answer),target=tokens(expected);boolean[] marks=new boolean[target.length];
        if(typed.length==0)return marks;
        if((long)typed.length*target.length>1000000||typed.length>2000||target.length>2000){for(int i=0;i<Math.min(typed.length,target.length);i++)marks[i]=typed[i].equals(target[i]);return marks;}
        int[][] dp=new int[target.length+1][typed.length+1];
        for(int i=target.length-1;i>=0;i--)for(int j=typed.length-1;j>=0;j--)dp[i][j]=target[i].equals(typed[j])?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
        for(int i=0,j=0;i<target.length&&j<typed.length;){if(target[i].equals(typed[j])){marks[i++]=true;j++;}else if(dp[i+1][j]>=dp[i][j+1])i++;else j++;}
        return marks;
    }
    public static String label(int result){switch(result){case CORRECT:return "✓ Richtig";case DIFFERENT:return "✗ Abweichung · bitte mit der Lösung vergleichen";case REVIEW:return "Andere Formulierung · KI prüfen oder selbst vergleichen";default:return "Bitte zuerst deine Antwort eingeben.";}}
}
