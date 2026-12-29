package com.deutschmeister.core;

import java.io.*;
import java.util.*;
import java.time.*;
import java.util.regex.*;

/** Read-only projection of existing timers and completed sentence rewards. */
public final class LearningOverview {
    private static final Pattern KEY=Pattern.compile("(?:seconds(?:_[A-Z0-9_]+)?|guided2|log)_(\\d{4}-\\d{2}-\\d{2})_([A-Z0-9_]+?)(_ms|_min)?");
    private final Map<String,Long> blocks=new HashMap<>();
    private final Map<LocalDate,Long> days=new HashMap<>();
    private final LocalDate today;
    private int points;
    public LearningOverview(LocalDate today){this.today=today;}
    public void add(String route,String key,long value){
        Matcher m=KEY.matcher(key);
        if(!m.matches()||value<=0)return;
        if(key.startsWith("guided2_")&&!"_ms".equals(m.group(3)))return;
        if(key.startsWith("log_")&&!"_min".equals(m.group(3)))return;
        LocalDate d;
        try{d=LocalDate.parse(m.group(1));}catch(DateTimeException e){return;}
        if(d.isAfter(today))return;
        String id=route+"."+m.group(1)+"."+m.group(2);
        if(key.startsWith("seconds"))id=key;
        long seconds="_ms".equals(m.group(3))?value/1000:"_min".equals(m.group(3))?value*60:value;
        long old=blocks.getOrDefault(id,0L);
        if(seconds>old){blocks.put(id,seconds);days.put(d,days.getOrDefault(d,0L)+seconds-old);}
    }
    public void readStudio(File home){
        points=0;
        for(String name:new String[]{"FORUM","PRESENT","COMPLAINT","DIKTAT"}){
            File[] files=new File(new File(home,"Satzstudio"),name).listFiles((dir,n)->n.endsWith(".properties"));
            if(files==null)continue;
            for(File f:files)try(FileInputStream in=new FileInputStream(f)){
                Properties p=new Properties();p.load(in);
                points+=Math.max(0,Integer.parseInt(p.getProperty("points","0")));
            }catch(IOException|IllegalArgumentException ignored){}
        }
    }
    public int activeDays(){
        int n=0;
        for(LocalDate d:days.keySet())if(YearMonth.from(d).equals(YearMonth.from(today))&&days.get(d)>=60)n++;
        return n;
    }
    public long minutes(int ago){return days.getOrDefault(today.minusDays(ago),0L)/60;}
    public long monthMinutes(){
        long n=0;
        for(LocalDate d:days.keySet())if(YearMonth.from(d).equals(YearMonth.from(today)))n+=days.get(d);
        return n/60;
    }
    public long xp(){long n=0;for(long s:days.values())n+=s;return points+n/60;}
    public String medal(){int d=activeDays();return d>=20?"Gold":d>=10?"Silber":d>=5?"Bronze":"Bronze ab 5 Tagen";}
    public String summary(){return "Gesamtlevel "+(1+xp()/150)+"   ·   "+xp()+" XP";}
    public String month(){return "Diesen Monat: "+monthMinutes()+" min · "+activeDays()+" Lerntage · "+medal();}
    public static String greeting(String name,int hour){
        String hello=hour<11?"Guten Morgen":hour<18?"Guten Tag":"Guten Abend";
        return hello+(name.trim().isEmpty()?"":", "+name.trim())+"!";
    }
}
