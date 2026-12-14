package com.deutschmeister.app;

import java.util.*;
import java.util.regex.*;

/** Deterministic parsing only. No correction or invention of learning text. */
final class UniversalText {
    static final int MAX_CHARS=500000, MAX_TRACKS=500, MAX_TRACK_CHARS=100000;
    static final Pattern HEADER=Pattern.compile("(?im)^\\h*(?:Track|Titel|Hörtext|Audio)\\h*[-:]?\\h*0*([0-9]{1,4})\\h*(?:[:–—-]\\h*([^\\r\\n]+))?\\h*$");
    static final Pattern NUMBER=Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}])(?:track|titel|audio)[ _.-]*0*([0-9]{1,4})(?![0-9])");
    static final class Part {
        final int number; final String title,text;
        Part(int number,String title,String text){this.number=number;this.title=title;this.text=text;}
    }
    static String pdfPage(String input,boolean klett){
        String s=input.replace("\r\n","\n").replace('\r','\n').replace("\u00ad\n","").replace("\u0002\n","").replace("\u00ad","").replace("\u0002","");
        if(!klett)return s;
        // This publisher's recurring page furniture is not spoken text. Keep other lines for review.
        StringBuilder out=new StringBuilder();
        for(String line:s.split("\n",-1)){
            String t=line.trim();
            if(t.matches("(?i)Berufliches Deutsch B2\\s*:?\\s*(?:Transkriptionen(?: der Hörtexte)?)?")||t.matches("(?i)Transkriptionen der Hörtexte")||t.matches("(?i)ISBN\\s*:.*978[- ]3[- ]12[- ]675075[- ]2.*")||t.matches("(?i)Alle Rechte vorbehalten\\.?")||t.matches("(?i)©\\s*Ernst Klett Sprachen GmbH.*")||t.matches("[0-9]{1,2}"))continue;
            // Some embedded speaker bullets are extracted as punctuation or 0.
            line=line.replaceFirst("^\\s*[●○•◦▪■□◆◇]\\s+","").replaceFirst("^\\s*[.0]\\s+(?=\\p{L})","");
            out.append(line).append('\n');
        }
        return out.toString();
    }
    static List<Part> split(String source){
        String s=source.replace("\r\n","\n").replace('\r','\n').trim();
        if(s.isEmpty()||s.length()>MAX_CHARS)throw new IllegalArgumentException("Text fehlt oder ist zu groß (max. 500.000 Zeichen).");
        Matcher m=HEADER.matcher(s);List<Part> result=new ArrayList<>();int start=-1,n=0;String name="";
        Set<Integer> ids=new HashSet<>();
        while(m.find()){
            if(start>=0)add(result,n,name,s.substring(start,m.start()));
            else if(!s.substring(0,m.start()).trim().isEmpty())add(result,0,"Vorspann",s.substring(0,m.start()));
            n=Integer.parseInt(m.group(1));if(n==0||!ids.add(n))throw new IllegalArgumentException("Doppelte oder ungültige Tracknummer: "+n+". Überschriften im Vorschautext korrigieren.");
            name=m.group(2)==null?"Track "+n:m.group(2).trim();start=m.end();
        }
        if(start>=0)add(result,n,name,s.substring(start));else add(result,1,"Text",s);
        if(result.isEmpty())throw new IllegalArgumentException("Kein lesbarer Hörtext.");return result;
    }
    private static void add(List<Part> out,int n,String name,String text){
        String t=text.trim();if(t.isEmpty())throw new IllegalArgumentException("Leerer Abschnitt: "+name);
        for(String word:t.split("\\s+"))if(word.length()>500)throw new IllegalArgumentException("Unlesbares oder zu langes Wort in "+name+". Vorschau prüfen.");
        if(t.length()>MAX_TRACK_CHARS||out.size()>=MAX_TRACKS)throw new IllegalArgumentException("Zu viele oder zu lange Tracks. Text in kleinere Abschnitte teilen.");
        out.add(new Part(n,name,t));
    }
    static int audioNumber(String name){
        String s=name.replaceFirst("(?i)\\.mp3$","");
        if(s.matches("[0-9]{1,4}"))return Integer.parseInt(s);
        Matcher m=NUMBER.matcher(s);if(!m.find())return -1;int n=Integer.parseInt(m.group(1));return m.find()?-1:n;
    }
    static int[] suggest(List<Part> parts,List<String> files){
        int[] out=new int[parts.size()];Arrays.fill(out,-1);
        if(parts.size()==1&&files.size()==1){out[0]=0;return out;}
        Map<Integer,Integer> unique=new HashMap<>();Set<Integer> duplicates=new HashSet<>();
        for(int i=0;i<files.size();i++){int n=audioNumber(files.get(i));if(n<=0)continue;if(unique.put(n,i)!=null)duplicates.add(n);}
        for(int i=0;i<parts.size();i++){int n=parts.get(i).number;if(!duplicates.contains(n)&&unique.containsKey(n))out[i]=unique.get(n);}
        return out;
    }
}
