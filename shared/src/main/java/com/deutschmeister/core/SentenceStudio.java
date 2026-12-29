package com.deutschmeister.core;

import java.io.*;
import java.util.*;
import java.nio.file.*;

/** Local, per-module sentence practice. Classic drafts and Lernplan time are independent. */
public final class SentenceStudio {
    public static final String[] THEMES={"Tag","Nacht","System"};
    public static final int IDLE=0, RETRY=1, RIGHT=2, DONE=3;
    private final File root, file;
    private final Properties data=new Properties();
    private final List<String> lines;
    private int pos, xp, state, gain, theme;
    private String tip="";
    private boolean failed, assisted;
    public SentenceStudio(File home,String module,String script)throws IOException{
        if(!module.matches("FORUM|PRESENT|COMPLAINT|DIKTAT"))throw new IllegalArgumentException();
        lines=Dw.sentences(script);
        if(lines.isEmpty())throw new IOException("Kein Übungstext");
        root=new File(home,"Satzstudio");
        File folder=new File(root,module);
        Files.createDirectories(folder.toPath());
        file=new File(folder,JournalStore.hash(script)+".properties");
        File[] list=folder.listFiles((d,n)->n.endsWith(".properties"));
        if(list!=null)for(File f:list){
            Properties p=f.equals(file)?data:new Properties();
            load(f,p);
            xp+=number(p,"points");
        }
        theme=readTheme(home);
        pos=Math.min(lines.size()-1,number(data,"index"));
        state=number(data,"state");
        assisted=Boolean.parseBoolean(data.getProperty("assisted"));
        if(state==RETRY)explain();
    }
    private static void load(File f,Properties p)throws IOException{
        if(f.isFile())try(FileInputStream in=new FileInputStream(f)){p.load(in);}
    }
    private static int number(Properties p,String name){return Math.max(0,Integer.parseInt(p.getProperty(name,"0")));}
    private static boolean write(File f,Properties p){
        try{
            File tmp=File.createTempFile("satz",".tmp",f.getParentFile());
            try{
                try(FileOutputStream out=new FileOutputStream(tmp)){p.store(out,null);out.getFD().sync();}
                try{Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                catch(AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);}
                return true;
            }finally{tmp.delete();}
        }catch(IOException|SecurityException ex){return false;}
    }
    private void save(){
        data.setProperty("index",Integer.toString(pos));
        data.setProperty("state",Integer.toString(state));
        data.setProperty("assisted",Boolean.toString(assisted));
        failed=!write(file,data);
    }
    public boolean failed(){return failed;}
    public static int readTheme(File home){
        Properties options=new Properties();
        try{
            load(new File(new File(home,"Satzstudio"),"theme"),options);
            int i=Integer.parseInt(options.getProperty("mode","2"));
            return i>=0&&i<THEMES.length?i:2;
        }catch(IOException|IllegalArgumentException ex){return 2;}
    }
    public static boolean saveTheme(File home,int mode){
        File folder=new File(home,"Satzstudio");
        if(mode<0||mode>=THEMES.length||(!folder.isDirectory()&&!folder.mkdirs()))return false;
        Properties p=new Properties();p.setProperty("mode",Integer.toString(mode));
        return write(new File(folder,"theme"),p);
    }
    public int theme(){return theme;}
    public boolean theme(int mode){
        if(mode<0||mode>=THEMES.length)return false;
        if(!saveTheme(root.getParentFile(),mode))return false;
        theme=mode;return true;
    }
    public int index(){return pos;}
    public int count(){return lines.size();}
    public int state(){return state;}
    public int level(){return 1+xp/150;}
    public int xp(){return xp;}
    public String expected(){return lines.get(pos);}
    public String draft(){return data.getProperty("draft","");}
    public String assembled(){return String.join(" ",lines.subList(0,pos+(state>=RIGHT?1:0)));}
    public float progress(){return (pos+(state>=RIGHT?1:0))/(float)count();}
    public String heading(){
        if(state==DONE)return "Text geschafft!";
        if(state==RIGHT)return gain>0?"Sehr gut!  +"+gain+" XP":"Richtig!";
        return state==RETRY?"Fast richtig!":"Satz "+(pos+1)+" von "+count();
    }
    public String help(){
        if(state==DONE)return "Alle Sätze sind vollständig. Hier ist dein Text.";
        if(state==RIGHT)return pos+1==count()?"Dein Text ist fertig.":"Der Satz stimmt. Weiter zum nächsten?";
        return state==RETRY?tip:"Hör zu und schreibe den Satz auf.";
    }
    public String button(){
        if(state==DONE)return "Noch einmal üben";
        if(state==RIGHT)return pos+1==count()?"Gesamttext ansehen":"Weiter";
        return state==RETRY?"Verbessern":"Prüfen";
    }
    public void edit(String text){
        if(state>=RIGHT||draft().equals(text))return;
        data.setProperty("draft",text);
        if(state==RETRY)state=IDLE;
        save();
    }
    private static String clean(String s){return s.trim().replaceAll("[\\s\\p{Z}]+"," ");}
    private void explain(){
        String target=expected(), actual=clean(draft());
        int i=0;
        while(i<target.length()&&i<actual.length()&&target.charAt(i)==actual.charAt(i))i++;
        if(i==target.length()){tip="Prüfe das Ende. Dort steht etwas zu viel.";return;}
        char c=target.charAt(i);
        if(c==','){
            String next=target.substring(i+1).trim().split(" ")[0];
            tip=next.isEmpty()?"Am Ende fehlt ein Komma.":"Vor „"+next+"“ fehlt ein Komma.";
        }else if(c=='.')tip="Hier fehlt ein Punkt.";
        else if(i<actual.length()&&Character.toLowerCase(c)==Character.toLowerCase(actual.charAt(i)))
            tip="Achte auf die Groß- und Kleinschreibung.";
        else tip="Prüfe die markierte Stelle ab Zeichen "+(i+1)+".";
    }
    public int correctionOffset(){
        String a=draft(),b=expected();
        int i=0;
        while(i<a.length()&&i<b.length()&&a.charAt(i)==b.charAt(i))i++;
        return i;
    }
    public void correct(){
        if(state==RETRY){state=IDLE;save();}
    }
    public InlineReview feedback(){return InlineReview.guided(clean(draft()),expected(),1);}
    public void act(){
        if(state==DONE||state==RIGHT){
            if(state==RIGHT&&pos+1==count()){state=DONE;save();return;}
            pos=state==DONE?0:pos+1;
            data.remove("draft");state=IDLE;gain=0;assisted=false;
        }else if(clean(draft()).equals(clean(expected()))){
            state=RIGHT;gain=0;
            if(!data.containsKey("earned."+pos)){
                gain=assisted?10:15;xp+=gain;
                data.setProperty("earned."+pos,Integer.toString(gain));
                data.setProperty("points",Integer.toString(number(data,"points")+gain));
            }
        }else if(!clean(draft()).isEmpty()){
            state=RETRY;assisted=true;explain();
        }
        save();
    }
}
