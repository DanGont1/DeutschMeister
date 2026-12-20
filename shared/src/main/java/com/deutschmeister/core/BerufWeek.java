package com.deutschmeister.core;

import java.io.*;
import java.util.*;
import java.time.LocalDate;

/** Five workdays plus two listening-only exam days. Independent of legacy plan timers. */
public final class BerufWeek {
    static final String[] DAYS={"Mo","Di","Mi","Do","Fr","Sa","So"};
    static final String[] NOTES={
        "Wer spricht und in welcher Situation?",
        "Worum geht es hauptsächlich?",
        "Welche Ursache oder Begründung wird genannt?",
        "Welche konkreten Angaben sind wichtig (z. B. Zeit, Menge, Ort)?",
        "Was ist das Ergebnis oder der nächste Schritt?"
    };
    public static final class Track {
        public final String title,text;
        public final File file;
        public final boolean exam;
        public final String archiveKey;
        public Track(String name,String transcript,File mp3,String key,boolean weekend){
            title=name;text=transcript.trim();file=mp3;archiveKey=key;exam=weekend;
        }
    }
    public static List<Track> own(File root,boolean listen)throws Exception{
        List<Track> out=new ArrayList<>();
        for(Practice.Item item:new Practice(root,"BERUF",listen?"HOEREN":"DIKTAT").list()){
            if(item.isVideo()||item.audio==null&&item.answer.isEmpty())continue;
            out.add(new Track(item.title,item.answer,item.audio,null,false));
        }
        return out;
    }
    /** Allow free practice without overwriting progress in an unfinished weekly lesson. */
    public int checkpoint(int previous){
        if(track!=null||day>=5)return previous;
        return previous==step-1||step==8&&previous==6?step:previous;
    }
    public static String label(int day){
        return DAYS[day]+" · "+(day<5?BerufLessons.DAYS[day][0]:"TELC / DTB");
    }
    public static int today(){return LocalDate.now().getDayOfWeek().getValue()-1;}
    public static String key(int day){
        return "berufweek1_"+LocalDate.now().minusDays(today())+"_"+day;
    }
    public final int day;
    public final Track track;
    private final int end;
    public int step;
    public int part;
    public boolean reviewed;
    public String feedback="";
    private final String[] row;
    public BerufWeek(int d,int s,Track t){
        day=d;row=d<5?BerufLessons.DAYS[d]:null;track=t;
        end=d>=5?12:t==null?17:s<6?6:12;
        step=Math.min(last(),Math.max(d<5?0:6,s));
    }
    public int last(){return end;}
    public boolean complete(){return step==last();}
    public boolean listening(){return step>=6&&step<=11;}
    public boolean question(){return !complete()&&(step>=1&&step<=5||step>=7&&step<=11);}
    public String passage(){
        if(track!=null)return track.text;
        if(row==null)return "";
        return row[listening()?7:1];
    }
    public boolean original(){return track!=null&&(track.file!=null||track.archiveKey!=null);}
    public List<String> parts(){
        String s=passage();
        if(s.isEmpty())return Collections.emptyList();
        return listening()?Arrays.asList(s.split("\\r?\\n")):JournalStore.sentences(s);
    }
    public String heading(){
        if(complete())return "Geschafft · "+label(day);
        String name=step<6?"Diktat":step<12?"Hören":new String[]{"Wortschatz","Grammatik","Satzbau","Umformulieren","Transfer"}[step-12];
        return name+" · "+(question()?"Frage "+(step%6)+" / 5":label(day));
    }
    public String prompt(){
        if(complete())return "Wiederhole morgen die Stellen, die dir schwergefallen sind.";
        if(step==0)return "Zuerst ganz hören, dann mitschreiben und vergleichen.";
        if(step==6)return "Einmal ohne Text hören. Notiere Stichwörter. Danach folgen fünf Fragen.";
        if(question())return track==null?row[step+1].split("\\|",2)[0]:NOTES[step%6-1]+" Falls nicht genannt, vermerke das.";
        switch(step){
            case 12:return "Bilde je einen eigenen Satz mit diesen Wendungen: "+row[13];
            case 13:return row[14];
            case 14:return "Bilde einen vollständigen Satz: "+row[16];
            case 15:return "Formuliere höflich oder professionell um: "+row[18].split(" → ")[0];
            default:return row[19]+" Sprich zuerst frei und schreibe dann.";
        }
    }
    public String reference(){
        if(complete()||step==6)return "";
        if(step==0||question()&&track!=null)return passage();
        if(question())return row[step+1].split("\\|",2)[1];
        switch(step){
            case 12:return row[13];
            case 13:return row[15];
            case 14:return row[17];
            case 15:return row[18].split(" → ")[1];
            default:return "Prüfe Anlass, konkrete Angaben, passende Anrede und nächsten Schritt.";
        }
    }
    public String aiTask(){
        if(track!=null&&question())return prompt()+" Beurteile anhand des Transkripts in der Referenz.";
        return prompt()+(question()?"\nHörtext: "+passage():"");
    }
    public boolean aiAllowed(){
        return !complete()&&step!=6&&step!=0&&reference().length()<=16000&&
            !(track!=null&&track.exam)&&!(track!=null&&reference().isEmpty());
    }
    public boolean check(String typed){
        if(step==6){reviewed=true;return true;}
        if(typed.trim().isEmpty()){feedback="Bitte zuerst antworten.";reviewed=false;return false;}
        String ref=reference();
        if(step==0&&!ref.isEmpty()){
            StringBuilder result=new StringBuilder();
            for(Practice.Mark m:Practice.diff(typed,ref,1)){
                if(m.text.startsWith("😠"))result.append("− abweichend · [ ] fehlt\n");
                else if(m.color<0&&!m.text.startsWith("["))result.append("−").append(m.text);
                else result.append(m.text);
            }
            feedback=result.toString();
        }else if(ref.isEmpty())feedback="Kein Transkript. Noch einmal hören und selbst vergleichen.";
        else if(question()&&track!=null)feedback="Selbstkontrolle · Transkript\n"+ref;
        else if(step==12||step==16)feedback="Selbstkontrolle · "+ref+"\nPrüfe Wortstellung, Kasus und Bedeutung.";
        else feedback=Practice.clean(typed).equals(Practice.clean(ref))?"Richtig!":
            "Vergleiche Inhalt und Grammatik. Andere Formulierungen sind möglich.\nBeispiel: "+ref;
        reviewed=true;
        return true;
    }
    public void evaluation(String[] reply){
        reviewed=true;
        feedback=(reply[0].equals("correct")?"KI · richtig":reply[0].equals("uncertain")?"KI · nicht eindeutig":"KI · Korrektur: "+reply[1])+"\n"+reply[2];
    }
    public void edit(){reviewed=false;feedback="";}
    public void next(){
        if(!complete()&&(step==6||reviewed)){step++;part=0;edit();}
    }
}
