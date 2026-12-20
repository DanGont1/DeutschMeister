package com.deutschmeister.core;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.net.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

public final class SharedLibrary {
 public static final String UPLOAD="https://github.com/DanGont1/DeutschMeister/upload/main/library";
 static final String BASE="https://raw.githubusercontent.com/DanGont1/DeutschMeister/main/library/";
 static final int MAX=24500000;
 private static final java.util.concurrent.atomic.AtomicBoolean syncing=new java.util.concurrent.atomic.AtomicBoolean();
 static void validate(String level,String module)throws IOException{
  if(!Arrays.asList("A1_A2","B1_B2","BERUF").contains(level)||!Arrays.asList(Practice.IDS).contains(module))
   throw new IOException("Unbekanntes Niveau oder Modul");
 }
 public static String filename(String level,String module,Practice.Item i){
  return level+"-"+module+"-"+i.id+".dmzip";
 }
 static void copy(InputStream in,OutputStream out,int limit)throws IOException{
  byte[] buf=new byte[16384];int n;
  while((n=in.read(buf))!=-1){if((limit-=n)<0)throw new IOException("Datei zu groß");out.write(buf,0,n);}
 }
 public static void exportItem(OutputStream target,String level,String module,Practice.Item item)throws IOException{
  validate(level,module);
  if(item.isVideo())throw new IOException("Videos bleiben lokal.");
  if(item.audio!=null&&item.audio.length()>23000000)throw new IOException("MP3 für die Freigabe auf 23 MB kürzen.");
  try(InputStream mp3=item.audio==null?null:new FileInputStream(item.audio)){
   exportStream(target,level,module,item,mp3);
  }
 }
 static void exportStream(OutputStream target,String level,String module,Practice.Item item,InputStream mp3)throws IOException{
  validate(level,module);
  try(ZipOutputStream zip=new ZipOutputStream(target)){
   zip.putNextEntry(new ZipEntry("lesson.properties"));
   Properties p=new Properties();
   p.setProperty("level",level);p.setProperty("module",module);p.setProperty("title",item.title);
   p.setProperty("prompt",item.prompt);p.setProperty("answer",item.answer);
   p.setProperty("audio",mp3==null?"0":"1");p.store(zip,null);zip.closeEntry();
   if(mp3!=null){
    zip.putNextEntry(new ZipEntry("audio.mp3"));
    copy(mp3,zip,23000000);
    zip.closeEntry();
   }
  }
 }
 public static boolean install(File root,InputStream data)throws Exception{
  root.mkdirs();File sound=null;
  try(ZipInputStream zip=new ZipInputStream(data)){
   ZipEntry e=zip.getNextEntry();
   if(e==null||!"lesson.properties".equals(e.getName()))throw new IOException("Paketformat");
   ByteArrayOutputStream meta=new ByteArrayOutputStream();copy(zip,meta,1100000);
   Properties p=new Properties();p.load(new ByteArrayInputStream(meta.toByteArray()));
   String level=p.getProperty("level"),module=p.getProperty("module");
   validate(level,module);
   e=zip.getNextEntry();
   if("1".equals(p.getProperty("audio"))){
    if(e==null||!"audio.mp3".equals(e.getName()))throw new IOException("MP3 fehlt");
    sound=File.createTempFile("shared-",".tmp",root);
    try(OutputStream out=new FileOutputStream(sound)){copy(zip,out,23000000);}
    e=zip.getNextEntry();
   }
   if(e!=null)throw new IOException("Unerwarteter Inhalt");
   try{new Practice(root,level,module).save(p.getProperty("title"),p.getProperty("prompt"),p.getProperty("answer"),sound);return true;}
   catch(Practice.Duplicate alreadySaved){return false;}
  }finally{if(sound!=null)sound.delete();}
 }
 private static void download(String name,OutputStream out,int limit)throws IOException{
  HttpURLConnection c=(HttpURLConnection)new URL(BASE+name).openConnection();
  c.setConnectTimeout(8000);c.setReadTimeout(20000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
  try{
   if(c.getResponseCode()!=200)throw new IOException("Bibliothek HTTP "+c.getResponseCode());
   try(InputStream in=c.getInputStream()){copy(in,out,limit);}
  }finally{c.disconnect();}
 }
 public static String sync(File root,boolean manual)throws Exception{
  if(!syncing.compareAndSet(false,true))return "Aktualisierung läuft bereits.";
  try{
   File cache=new File(root,".shared");cache.mkdirs();
   File stamp=new File(cache,"checked");
   if(!manual&&stamp.exists()&&System.currentTimeMillis()-stamp.lastModified()<3600000)return "";
   ByteArrayOutputStream index=new ByteArrayOutputStream();download("index.txt",index,4000000);
   int added=0,failed=0;
   for(String line:new String(index.toByteArray(),StandardCharsets.US_ASCII).split("\\r?\\n")){
    if(line.isEmpty())continue;
    if(!line.matches("[0-9a-f]{64} [a-zA-Z0-9_-]{1,120}\\.dmzip")){failed++;continue;}
    File marker=new File(cache,line.substring(0,64));if(marker.exists())continue;
    File temp=File.createTempFile("lesson-",".tmp",cache);
    try{
     MessageDigest digest=MessageDigest.getInstance("SHA-256");
     try(OutputStream out=new DigestOutputStream(new FileOutputStream(temp),digest)){download(line.substring(65),out,MAX);}
     StringBuilder hash=new StringBuilder();for(byte b:digest.digest())hash.append(String.format(Locale.ROOT,"%02x",b&255));
     if(!hash.toString().equals(marker.getName()))throw new IOException("Prüfsumme");
     try(InputStream in=new FileInputStream(temp)){if(install(root,in))added++;}
     marker.createNewFile();
    }catch(Exception error){failed++;}finally{temp.delete();}
   }
   if(failed==0){stamp.createNewFile();stamp.setLastModified(System.currentTimeMillis());}
   return "Bibliothek · "+added+" neu · "+failed+" fehlgeschlagen";
  }finally{syncing.set(false);}
 }
}
