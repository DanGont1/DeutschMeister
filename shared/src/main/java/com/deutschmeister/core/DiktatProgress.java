package com.deutschmeister.core;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** One crash-safe local snapshot per exercise. The resume pointer is independent of the Lernplan clock. */
public final class DiktatProgress {
    private final File root;
    public DiktatProgress(File home){root=new File(home,"BerufDiktat-v1");}
    private File file(int id){return new File(root,id+".properties");}
    public boolean started(int id){return file(id).isFile();}
    public int last(){
        try{
            int id=Integer.parseInt(read(new File(root,"last")).getProperty("id","-1"));
            if(id>=0&&id<BerufDiktat.LEVELS.length*BerufDiktat.TOPICS.length*BerufDiktat.COUNT&&started(id))return id;
        }catch(Exception ignored){}
        return -1;
    }
    private static Properties read(File f)throws IOException{
        Properties p=new Properties();
        if(f.exists())try(FileInputStream in=new FileInputStream(f)){p.load(in);}
        return p;
    }
    private void write(File target,Properties p)throws IOException{
        Files.createDirectories(root.toPath());
        File tmp=File.createTempFile("save",".tmp",root);
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){
                p.store(out,null);
                out.getFD().sync();
            }
            try{Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}
        }finally{tmp.delete();}
    }
    public final class Session {
        public final int id;
        public final String script;
        public String draft;
        public int sentence,repeats;
        public boolean automatic;
        private boolean linked;
        private Session(int id)throws IOException{
            this.id=id;
            Properties p=read(file(id));
            script=p.getProperty("script",BerufDiktat.script(id));
            draft=p.getProperty("draft","");
            sentence=Math.max(0,Math.min(Dw.sentences(script).size()-1,Integer.parseInt(p.getProperty("sentence","0"))));
            repeats=Math.max(1,Math.min(4,Integer.parseInt(p.getProperty("repeats","2"))));
            automatic=Boolean.parseBoolean(p.getProperty("automatic"));
        }
        public boolean save(){
            try{
                Properties p=new Properties();
                p.setProperty("script",script);
                p.setProperty("draft",draft);
                p.setProperty("sentence",String.valueOf(sentence));
                p.setProperty("repeats",String.valueOf(repeats));
                p.setProperty("automatic",String.valueOf(automatic));
                write(file(id),p);
                if(!linked){
                    Properties link=new Properties();
                    link.setProperty("id",String.valueOf(id));
                    write(new File(root,"last"),link);
                    linked=true;
                }
                return true;
            }catch(IOException|SecurityException ex){return false;}
        }
    }
    public Session open(int id)throws IOException{return new Session(id);}
}
