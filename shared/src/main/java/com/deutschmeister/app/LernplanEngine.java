package com.deutschmeister.app;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Deterministic weekly rotation; minutes are learning time, excluding breaks. */
final class LernplanEngine {
    enum Kind {
        DIKTAT("Diktat · Originalaudio", "Hörtext verborgen. Erst hören, dann Satz für Satz auf Papier schreiben. Am Ende Fehler markieren und drei Sätze neu schreiben."),
        NAME("Namen / Buchstabieren", "Namen ohne Text hören und auf Papier notieren. Fehlerhafte Buchstaben wiederholen."),
        PHONE("Telefonnummern", "Gemischte Zifferngruppen hören. Auf Papier schreiben und erst danach kontrollieren."),
        WORDS("Wortschatz", "Bedeutung aktiv abrufen, Beispiel prüfen und einen eigenen Satz schreiben."),
        GRAMMAR("Grammatik", "Regel anwenden, Lösung vergleichen und den korrigierten Satz erneut schreiben."),
        SENTENCE("Satzbau", "Aus 3–4 Wortgruppen einen vollständigen Satz bilden. Verbposition und Kasus prüfen."),
        FORUM("Forumsbeitrag", "Einen Modelltext diktieren lassen. Danach Argumente und Redemittel ohne Vorlage wiedergeben."),
        COMPLAINT("Beschwerde", "Antwort diktieren lassen. Ursache, Entschuldigung, Lösung und Frist selbst formulieren."),
        NOTES("Telefonnotizen", "Einmal hören, Stichpunkte auf Papier notieren, dann mit Musterlösung vergleichen."),
        PRESENT("Präsentation", "Text diktieren lassen. Anschließend ohne Ablesen frei sprechen, etwa zwei Minuten."),
        DTB("TELC / DTB B2 · Hörtraining", "Originalmaterial einmal ohne Text hören. Stichpunkte schreiben, danach mit Hörtext vergleichen. Kein vollständiger Modelltest."),
        PARAPHRASE("B1–B2 · Umformulierungen", "B2-Satz hören, auf Papier schreiben, B1 vergleichen und die rumänische Bedeutung erst nach eigener Überlegung anzeigen."),
        PROFESSIONAL("B2–B2 Beruf · Synonyme & Umformulierungen", "Berufliche Reformulierungen diktieren, vergleichen, Bedeutung prüfen und Verständnis bewerten.");
        final String title, method; Kind(String t,String m){title=t;method=m;}
    }
    static final class Block {final Kind kind;final int minutes;Block(Kind k,int m){kind=k;minutes=m;}}
    static final int[] HOURS={4,5,6,8};
    static List<Block> plan(LocalDate date,LocalDate anchor,int hours){
        if(hours!=4&&hours!=5&&hours!=6&&hours!=8)hours=4;
        int cycle=(int)Math.floorMod(ChronoUnit.DAYS.between(anchor,date),7L);
        ArrayList<Block> base=new ArrayList<>();
        base.add(new Block(Kind.NAME,10));base.add(new Block(Kind.PHONE,10));base.add(new Block(Kind.DIKTAT,45));
        base.add(new Block(Kind.WORDS,25));base.add(new Block(Kind.GRAMMAR,25));base.add(new Block(Kind.SENTENCE,30));
        switch(cycle){
            case 0:add(base,Kind.FORUM,45,Kind.NOTES,30,Kind.PRESENT,20);break;
            case 1:add(base,Kind.COMPLAINT,45,Kind.DTB,30,Kind.PRESENT,20);break;
            case 2:add(base,Kind.FORUM,30,Kind.COMPLAINT,30,Kind.NOTES,20,Kind.PRESENT,15);break;
            case 3:add(base,Kind.DTB,45,Kind.FORUM,30,Kind.NOTES,20);break;
            case 4:add(base,Kind.COMPLAINT,40,Kind.NOTES,30,Kind.PRESENT,25);break;
            case 5:add(base,Kind.FORUM,30,Kind.COMPLAINT,30,Kind.DTB,35);break;
            default:add(base,Kind.DTB,45,Kind.FORUM,25,Kind.COMPLAINT,25);break;
        }
        // Extend in five-minute units, proportional to core workload. Names/phones remain 10 min.
        int extra=(hours*60-240)/5, allocated=0;double[] rem=new double[base.size()];int[] inc=new int[base.size()];
        for(int i=2;i<base.size();i++){double share=extra*base.get(i).minutes/220.0;inc[i]=(int)Math.floor(share);rem[i]=share-inc[i];allocated+=inc[i];}
        while(allocated<extra){int best=2;for(int i=3;i<base.size();i++)if(rem[i]>rem[best])best=i;inc[best]++;rem[best]=-1;allocated++;}
        ArrayList<Block> out=new ArrayList<>();for(int i=0;i<base.size();i++)out.add(new Block(base.get(i).kind,base.get(i).minutes+5*inc[i]));if(!date.isBefore(LocalDate.of(2026,12,16)))out.add(new Block(Kind.PARAPHRASE,30));if(!date.isBefore(LocalDate.of(2026,12,17)))out.add(new Block(Kind.PROFESSIONAL,30));return out;
    }
    static List<Block> plan(LocalDate date,LocalDate anchor,int hours,com.deutschmeister.core.StudyLevel route){
        // New budgets are versioned so already-started legacy plans retain their block order.
        if(hours>=1030&&hours<=1720)return smartPlan(date,anchor,hours-1000,route);
        // Legacy hour profiles remain readable. 30..720 denotes an exact total minute budget.
        if(hours>=30&&hours<=720){
            List<Block> template=plan(date,anchor,4,route);
            int budget=hours, count=template.size(), weight=0;
            for(Block b:template)weight+=b.minutes;
            int[] minutes=new int[count];double[] remainder=new double[count];int allocated=0;
            for(int i=0;i<count;i++){
                double exact=(budget-count)*(double)template.get(i).minutes/weight;
                minutes[i]=1+(int)Math.floor(exact);remainder[i]=exact-Math.floor(exact);allocated+=minutes[i];
            }
            while(allocated<budget){int best=0;for(int i=1;i<count;i++)if(remainder[i]>remainder[best])best=i;minutes[best]++;remainder[best]=-1;allocated++;}
            ArrayList<Block> result=new ArrayList<>();for(int i=0;i<count;i++)result.add(new Block(template.get(i).kind,minutes[i]));return result;
        }
        if(route==com.deutschmeister.core.StudyLevel.BERUF)return plan(date,anchor,hours);
        if(hours!=4&&hours!=5&&hours!=6&&hours!=8)hours=4;
        int minutes=hours*60; ArrayList<Block> blocks=new ArrayList<>();
        if(route==com.deutschmeister.core.StudyLevel.A1_A2){
            // Provisional plan until verified beginner content is available. Do not prescribe hours of repetitive numbers.
            add(blocks,Kind.NAME,10,Kind.PHONE,10,Kind.DIKTAT,30,Kind.WORDS,15,Kind.GRAMMAR,15,Kind.SENTENCE,10);
        }else{
            add(blocks,Kind.NAME,10,Kind.PHONE,10,Kind.DIKTAT,minutes-140,Kind.WORDS,30,Kind.GRAMMAR,30,Kind.SENTENCE,30,Kind.PARAPHRASE,30);
        }
        return blocks;
    }
    static int adaptiveBudget(int value,com.deutschmeister.core.StudyLevel route){
        if(value>=1030&&value<=1720)return value;
        if(value>=30&&value<=720)return 1000+value;
        return 1000+(route==com.deutschmeister.core.StudyLevel.A1_A2?90:(value==4||value==5||value==6||value==8?value:4)*60);
    }
    private static List<Block> smartPlan(LocalDate date,LocalDate anchor,int budget,com.deutschmeister.core.StudyLevel route){
        Kind[][] beruf={{Kind.WORDS,Kind.FORUM,Kind.NAME},{Kind.GRAMMAR,Kind.DTB,Kind.PHONE},{Kind.SENTENCE,Kind.COMPLAINT,Kind.NOTES},{Kind.PROFESSIONAL,Kind.DTB,Kind.PRESENT},{Kind.WORDS,Kind.GRAMMAR,Kind.PARAPHRASE},{Kind.FORUM,Kind.NOTES,Kind.PHONE},{Kind.COMPLAINT,Kind.PRESENT,Kind.SENTENCE}};
        Kind[][] basic={{Kind.WORDS,Kind.NAME,Kind.GRAMMAR},{Kind.GRAMMAR,Kind.PHONE,Kind.SENTENCE},{Kind.SENTENCE,Kind.WORDS,Kind.NAME},{Kind.PHONE,Kind.GRAMMAR,Kind.PARAPHRASE},{Kind.WORDS,Kind.SENTENCE,Kind.NAME},{Kind.GRAMMAR,Kind.PHONE,Kind.WORDS},{Kind.SENTENCE,Kind.NAME,Kind.PARAPHRASE}};
        Kind[][] cycle=route==com.deutschmeister.core.StudyLevel.BERUF?beruf:basic;
        int day=(int)Math.floorMod(ChronoUnit.DAYS.between(anchor,date),7L);
        LinkedHashSet<Kind> order=new LinkedHashSet<>();order.add(Kind.DIKTAT);
        for(int shift=0;shift<7;shift++)for(Kind k:cycle[(day+shift)%7])if(route.supports(k.name()))order.add(k);
        for(Kind k:Kind.values())if(route.supports(k.name()))order.add(k);
        int count=budget<=45?2:budget<=90?3:budget<=150?(day==2||day==6?3:4):budget<=210?5:budget<=270?7:budget<=330?9:budget<=420?11:13;
        List<Kind> selected=new ArrayList<>(order);selected=selected.subList(0,Math.min(count,selected.size()));
        int[] mins=new int[selected.size()];int[] weights=new int[selected.size()];int used=0;
        for(int i=0;i<selected.size();i++){Kind k=selected.get(i);weights[i]=k==Kind.DIKTAT?45:k==Kind.NAME||k==Kind.PHONE?10:k==Kind.FORUM||k==Kind.COMPLAINT||k==Kind.DTB?35:25;mins[i]=5;used+=5;}
        // Allocate each remaining minute according to relative workload. Short number/name drills are capped.
        while(used<budget){int best=-1;double score=Double.NEGATIVE_INFINITY;for(int i=0;i<selected.size();i++){Kind k=selected.get(i);if((k==Kind.NAME||k==Kind.PHONE)&&mins[i]>=15)continue;double priority=weights[i]/(double)mins[i];if(priority>score){best=i;score=priority;}}mins[best]++;used++;}
        ArrayList<Block> result=new ArrayList<>();for(int i=0;i<selected.size();i++)result.add(new Block(selected.get(i),mins[i]));return result;
    }
    static int totalMinutes(LocalDate date,LocalDate anchor,int hours,com.deutschmeister.core.StudyLevel route){int total=0;for(Block b:plan(date,anchor,hours,route))total+=b.minutes;return total;}
    static int totalMinutes(LocalDate date,LocalDate anchor,int hours){int total=0;for(Block b:plan(date,anchor,hours))total+=b.minutes;return total;}
    private static void add(List<Block> a,Object... pairs){for(int i=0;i<pairs.length;i+=2)a.add(new Block((Kind)pairs[i],(Integer)pairs[i+1]));}
    // Recall intervals: failure resets, medium consolidates, successful retrieval extends.
    static int nextLevel(int old,int grade){return grade==0?0:grade==1?Math.max(1,Math.min(2,old)):Math.min(5,Math.max(2,old+1));}
    static int delay(int level){return new int[]{1,3,7,14,30,60}[Math.max(0,Math.min(5,level))];}
    static boolean internal(Kind k){return k==Kind.WORDS||k==Kind.GRAMMAR||k==Kind.SENTENCE;}
}
