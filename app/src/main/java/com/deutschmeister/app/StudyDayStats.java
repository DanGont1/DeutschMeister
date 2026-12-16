package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.BreakIterator;
import java.time.LocalDate;
import java.util.Locale;
import org.json.JSONObject;

/** Counts completed exercises, not unverified handwriting. The calendar retains previous minute logs. */
final class StudyDayStats {
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(LernplanTraining.STORE,Context.MODE_PRIVATE);}
    private static String key(LocalDate d,LernplanEngine.Kind k,String field){return "daystats_"+d+"_"+k.name()+"_"+field;}
    static int get(Context c,LocalDate d,LernplanEngine.Kind k,String field){return prefs(c).getInt(key(d,k,field),0);}
    static void record(Context c,LernplanEngine.Kind k,int sentences,int grade){
        if(k==null)return; LocalDate d=LocalDate.now();SharedPreferences p=prefs(c);SharedPreferences.Editor ed=p.edit();
        increment(p,ed,key(d,k,"tasks"),1);increment(p,ed,key(d,k,"sentences"),Math.max(0,sentences));
        if(grade>=0&&grade<=2)increment(p,ed,key(d,k,"grade"+grade),1);ed.commit();
    }
    static void spelling(Context c,LernplanEngine.Kind k,int grade){if(grade<0||grade>1)return;SharedPreferences p=prefs(c);SharedPreferences.Editor ed=p.edit();increment(p,ed,key(LocalDate.now(),k,"spelling"+grade),1);ed.commit();}
    private static void increment(SharedPreferences p,SharedPreferences.Editor ed,String key,int n){ed.putInt(key,p.getInt(key,0)+n);}
    static int sentences(String s){if(s==null||s.trim().isEmpty())return 0;BreakIterator b=BreakIterator.getSentenceInstance(Locale.GERMAN);b.setText(s);int count=0,start=b.first();for(int end=b.next();end!=BreakIterator.DONE;start=end,end=b.next())if(!s.substring(start,end).trim().isEmpty())count++;return count;}
    static String detail(Context c,LocalDate d,LernplanEngine.Kind k){int tasks=get(c,d,k,"tasks"),n=get(c,d,k,"sentences");if(tasks==0)return "";String out=tasks+" abgeschlossene Übungen"+(n>0?" · "+n+" Diktatsätze":"");int a=get(c,d,k,"grade0"),b=get(c,d,k,"grade1"),e=get(c,d,k,"grade2");if(a+b+e>0)out+=" · Verständnis: "+a+" nicht / "+b+" teilweise / "+e+" vollständig";int wrong=get(c,d,k,"spelling0"),right=get(c,d,k,"spelling1");if(wrong+right>0)out+=" · Schrift: "+right+" richtig / "+wrong+" mit Fehlern";return out;}
    static String summary(Context c,LocalDate d){int tasks=0,n=0,a=0,b=0,e=0;for(LernplanEngine.Kind k:LernplanEngine.Kind.values()){tasks+=get(c,d,k,"tasks");n+=get(c,d,k,"sentences");a+=get(c,d,k,"grade0");b+=get(c,d,k,"grade1");e+=get(c,d,k,"grade2");}return tasks+" abgeschlossene Übungen · "+n+" Diktatsätze\nVerständnis: "+a+" nicht / "+b+" teilweise / "+e+" vollständig\nDiktatsätze = bearbeitete Hörtexte, keine Prüfung der Handschrift. Zählung ab diesem Update.";}
    static JSONObject export(Context c,LocalDate d)throws Exception{JSONObject obj=new JSONObject();SharedPreferences p=prefs(c);for(LernplanEngine.Kind k:LernplanEngine.Kind.values()){JSONObject row=new JSONObject();int minutes=p.getInt("log_"+d+"_"+k.name()+"_min",0),tasks=get(c,d,k,"tasks");if(minutes==0&&tasks==0)continue;row.put("minutes",minutes);for(String field:new String[]{"tasks","sentences","grade0","grade1","grade2","spelling0","spelling1"})row.put(field,get(c,d,k,field));obj.put(k.name(),row);}return obj;}
}
