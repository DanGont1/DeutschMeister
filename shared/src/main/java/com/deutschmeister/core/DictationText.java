package com.deutschmeister.core;

import java.util.*;
import java.text.Normalizer;
import java.util.regex.*;

/** Platform-neutral German sentence and number handling. Original source and word indices stay intact. */
public final class DictationText {
    private DictationText() {}
    private static final Set<String> ABBR = new HashSet<>(Arrays.asList("dr.","prof.","hr.","fr.","bzw.","usw.","ca.","nr.","z.b.","d.h.","u.a.","u.u.","vgl.","ggf.","evtl.","inkl.","mio.","mrd.","abs.","str.","tel.","sog.","etc."));
    private static final Pattern END = Pattern.compile(".*[.!?…][\\\"“”’»)]*$");
    private static final Pattern SPEAKER = Pattern.compile("(?iu)^(?:[AB]|Person\\s+[AB]|Sprecher(?:in)?\\s*\\d+|Dialog\\s*\\d+|Mann|Frau):$");
    private static final Pattern SPEAKER_PREFIX = Pattern.compile("(?iu)^(?:Person|Sprecher(?:in)?|Dialog)$");
    private static String bare(String w){return w.replaceAll("^[\\\"„«(]+|[\\\"“”’»)]$","");}
    public static boolean endsSentence(String[] words,int i){
        if(i<0||i>=words.length)return false;if(i==words.length-1)return true;
        String w=bare(words[i]); if(!END.matcher(w).matches())return false;
        String lower=w.toLowerCase(Locale.GERMAN);
        if(ABBR.contains(lower))return false;
        if(w.matches("[0-9]{1,4}\\."))return words[i+1].matches("(?iu)(?:Ich|Du|Er|Sie|Wir|Ihr|Es|Danach|Dann|Anschließend|Deshalb|Daher|Trotzdem|Außerdem|Heute|Morgen)"); // ordinal/date, e.g. 10. Klasse
        if(w.matches("(?iu)[a-zäöü]\\.")&&i+1<words.length&&words[i+1].matches("(?iu)[a-zäöü]\\."))return false;
        if(w.matches("(?iu)[a-zäöü]\\.")&&i>0&&words[i-1].matches("(?iu)[a-zäöü]\\."))return false;
        return true;
    }
    // Final position of the Lehrer selector after 1–15 words.
    public static final int WHOLE_SENTENCE=16;
    public static String teacherSizeLabel(int size){
        return size==WHOLE_SENTENCE?"Ganzer Satz":size==1?"1 Wort":size+" Wörter";
    }
    /** Speech only. Never change manuscript text, answer keys or sentence indices. */
    public static List<String> teacherGroups(String text,int size){
        return teacherGroups(text,size,false);
    }
    /** The player pauses between entries. Finish each grouped sentence with one natural reading. */
    public static List<String> teacherPlayback(String text,int size){
        return teacherGroups(text,size,size!=WHOLE_SENTENCE);
    }
    private static List<String> teacherGroups(String text,int size,boolean recap){
        if(size<1||size>WHOLE_SENTENCE)throw new IllegalArgumentException("Group size");
        List<String> result=new ArrayList<>();
        for(String line:text.split("[\\r\\n]+")){
            if(line.trim().isEmpty())continue;
            // Keep multi-part abbreviations and separated full stops with their word.
            String compact=line.trim().replaceAll("(?iu)\\b([zdu])\\.\\s+([hbua])\\.","$1.$2.")
                    .replaceAll("(?<=\\S)\\s+\\.(?=\\s|$)",".");
            String[] words=compact.split("[\\s\\p{Z}]+");
            for(int[] sentence:chunks(words,0,0)){
                int end=sentence[1];
                int groupSize=size==WHOLE_SENTENCE?end-sentence[0]:size;
                for(int i=sentence[0];i<end;i+=groupSize){
                    int next=Math.min(i+groupSize,end);
                    String phrase=String.join(" ",Arrays.copyOfRange(words,i,next));
                    String last=bare(words[next-1]);
                    if(next==end&&last.endsWith(".")&&!last.endsWith("..")
                            &&!ABBR.contains(last.toLowerCase(Locale.GERMAN))){
                        phrase+=" Punkt.";
                    }
                    result.add(phrase);
                }
                if(recap)result.add(String.join(" ",Arrays.copyOfRange(words,sentence[0],end)));
            }
        }
        return result;
    }
    public static int teacherPause(int seconds){return Math.max(1,Math.min(30,seconds));}
    public static boolean speakerAt(String[] words,int i){
        if(i<0||i>=words.length)return false;
        if(i>0&&SPEAKER_PREFIX.matcher(words[i-1]).matches()&&words[i].matches("(?iu)(?:[AB]:|[0-9]+:?)"))return false;
        if(SPEAKER.matcher(words[i]).matches())return true;
        return SPEAKER_PREFIX.matcher(words[i]).matches()&&i+1<words.length&&words[i+1].matches("(?iu)(?:[AB]:|[0-9]+:?)");
    }
    public static boolean lineStart(String[] words,int i){return i==0||endsSentence(words,i-1)||speakerAt(words,i);}
    public static List<int[]> chunks(String[] words,int size,int maxChars){
        List<int[]> out=new ArrayList<>();int start=0,chars=0;
        for(int i=0;i<words.length;i++){
            if(i>start&&speakerAt(words,i)){out.add(new int[]{start,i});start=i;chars=0;}
            chars+=words[i].length()+1;
            if(i==words.length-1||(size>0&&i-start+1>=size)||(maxChars>0&&chars>=maxChars)||endsSentence(words,i)){
                out.add(new int[]{start,i+1});start=i+1;chars=0;
            }
        }return out;
    }
    private static final String[] SMALL={"null","eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun","zehn","elf","zwölf","dreizehn","vierzehn","fünfzehn","sechzehn","siebzehn","achtzehn","neunzehn"};
    private static final String[] TENS={"","","zwanzig","dreißig","vierzig","fünfzig","sechzig","siebzig","achtzig","neunzig"};
    public static String cardinal(int n){
        if(n<0||n>999999)return Integer.toString(n);if(n<20)return SMALL[n];
        if(n<100)return n%10==0?TENS[n/10]:(n%10==1?"ein":SMALL[n%10])+"und"+TENS[n/10];
        int unit=n>=1000?1000:100;int a=n/unit,b=n%unit;
        return (a==1?"ein":cardinal(a))+(unit==1000?"tausend":"hundert")+(b==0?"":cardinal(b));
    }
    private static String ordinalStem(int n){if(n==1)return "erst";if(n==3)return "dritt";if(n==7)return "siebt";if(n==8)return "acht";return cardinal(n)+(n<20?"t":"st");}
    private static final Pattern NUMBER=Pattern.compile("^([0-9]{1,6})([.,!?;:]?)$");
    private static final Pattern ORDINAL_NEXT=Pattern.compile("(?iu)(?:Klasse|Stock|Etage|Tag|Woche|Monat|Jahr|Platz|Versuch|Januar|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember)[.,!?;:]?");
    private static final Set<String> WEAK_E=new HashSet<>(Arrays.asList("die","das","der","diese","dieses","dieser","jene","jenes","jener"));
    private static final Set<String> WEAK_EN=new HashSet<>(Arrays.asList("dem","den","des","im","am","zum","zur","einem","einer","einen","meinem","meiner","meinen"));
    /** Display-only number expansion: conservative around ambiguous grammar. */
    public static String displayWord(String[] words,int i,boolean spell){
        String w=words[i];if(!spell)return w;
        Matcher m=NUMBER.matcher(w);if(!m.matches())return w;int n=Integer.parseInt(m.group(1));String p=m.group(2);
        String prev=i==0?"":words[i-1].toLowerCase(Locale.GERMAN);String prev2=i<2?"":words[i-2].toLowerCase(Locale.GERMAN);
        String next=i+1>=words.length?"":words[i+1];
        if(SPEAKER_PREFIX.matcher(prev).matches())return w;
        if(p.equals(".")&&i+1<words.length){
            if(!ORDINAL_NEXT.matcher(next).matches()||n<1||n>100)return w;
            String suffix=WEAK_EN.contains(prev)?"en":WEAK_E.contains(prev)?"e":"";
            if(prev.equals("der")&&(Arrays.asList("in","nach","auf","aus","bei","seit","von","mit","zu","vor").contains(prev2)||next.matches("(?iu)(?:Klasse|Etage|Woche)[.,!?;:]?")))suffix="en";
            if(suffix.isEmpty())return w;return ordinalStem(n)+suffix;
        }
        if(m.group(1).length()>1&&m.group(1).startsWith("0")||n>=1000)return w; // years, identifiers and leading zero remain verbatim
        if(n==1&&!next.isEmpty()&&Character.isUpperCase(next.charAt(0)))return w; // article inflection is contextual
        if((i>0&&words[i-1].matches("[0-9]+"))||(i+1<words.length&&next.matches("[0-9]+")))return w; // phone/grouped identifiers
        return cardinal(n)+p;
    }
    public static String format(String[] words,boolean spell,boolean numbered){StringBuilder s=new StringBuilder();int line=0;for(int i=0;i<words.length;i++){
        if(lineStart(words,i)){if(i>0)s.append("\n\n");if(numbered)s.append(++line).append(".  ");}else s.append(' ');
        s.append(displayWord(words,i,spell));}return s.toString();}
    private static String normalize(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.GERMAN).replace("ß","ss").replaceAll("[^\\p{L}\\p{N}]","");}
    private static final Map<String,Integer> CARD=new HashMap<>(),ORD=new HashMap<>();
    static {for(int i=0;i<=999;i++){CARD.put(normalize(cardinal(i)),i);if(i>0)for(String suf:new String[]{"e","en","er","es","em"})ORD.put(normalize(ordinalStem(i)+suf),i);}}
    /** ASR matching only: accepts numeric representations without rewriting the transcript. */
    public static String alignmentKey(String word,boolean ordinal){String k=normalize(word);if(k.matches("[0-9]{1,3}")){int n=Integer.parseInt(k);return (ordinal?"#o":"#n")+n;}Integer o=ORD.get(k);if(o!=null)return "#o"+o;Integer n=CARD.get(k);return n==null?k:"#n"+n;}
    public static boolean ordinalAt(String[] words,int i){return i+1<words.length&&words[i].matches("[0-9]{1,3}\\.")&&ORDINAL_NEXT.matcher(words[i+1]).matches();}
}
