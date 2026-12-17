package com.deutschmeister.app;

import android.media.AudioFormat;
import com.deutschmeister.core.DictationText;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.util.AtomicFile;
import org.json.*;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.zip.*;

/** Local ASR, retaining the supplied official transcript. No audio is uploaded. */
final class DiktatAlignment {
    private static final String NAME="vosk-model-small-de-0.15";
    private static final String URL_MODEL="https://alphacephei.com/vosk/models/"+NAME+".zip";
    interface Progress { void report(String text); }
    static File modelDir(File files){return new File(new File(files,"diktat_asr"),NAME);}
    static boolean installed(File files){File f=modelDir(files);return new File(f,"am/final.mdl").isFile()&&new File(f,"conf/model.conf").isFile()&&new File(f,".ready").isFile();}
    private static void cancel() throws IOException {if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Abgebrochen");}
    static synchronized void install(File files,Progress progress)throws Exception{
        if(installed(files))return;
        File base=new File(files,"diktat_asr");base.mkdirs();File stage=new File(base,"download_"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("Speicher nicht verfügbar");
        HttpURLConnection c=null;
        try{
            progress.report("Deutsches Offline-Modell wird geladen …");
            c=(HttpURLConnection)new URL(URL_MODEL).openConnection();c.setConnectTimeout(20000);c.setReadTimeout(30000);
            if(c.getResponseCode()!=200)throw new IOException("Modelldownload HTTP "+c.getResponseCode());
            long total=0;int entries=0;byte[] b=new byte[32768];String root=stage.getCanonicalPath()+File.separator;
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(c.getInputStream()))){ZipEntry e;while((e=zip.getNextEntry())!=null){cancel();if(++entries>1000)throw new IOException("Zu viele Modelldateien");File out=new File(stage,e.getName());if(!out.getCanonicalPath().startsWith(root))throw new IOException("Ungültiger Modellpfad");if(e.isDirectory()){out.mkdirs();continue;}out.getParentFile().mkdirs();try(OutputStream os=new FileOutputStream(out)){int n;while((n=zip.read(b))!=-1){cancel();total+=n;if(total>350L*1024*1024)throw new IOException("Modell zu groß");os.write(b,0,n);}}zip.closeEntry();}}
            File extracted=new File(stage,NAME);if(!new File(extracted,"am/final.mdl").isFile()||!new File(extracted,"conf/model.conf").isFile())throw new IOException("Modell unvollständig");
            try(FileOutputStream ready=new FileOutputStream(new File(extracted,".ready"))){ready.write(1);}
            File dest=modelDir(files);erase(dest);if(!extracted.renameTo(dest))throw new IOException("Modell konnte nicht gespeichert werden");
        }finally{if(c!=null)c.disconnect();erase(stage);}
    }
    private static void erase(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)erase(x);}f.delete();}
    static final class Heard {final String text;final int a,b;Heard(String t,int a,int b){text=t;this.a=a;this.b=b;}}
    static final class Result {final int[][] times;final int coverage;Result(int[][] t,int c){times=t;coverage=c;}}
    private static void append(String json,List<Heard> heard)throws JSONException{JSONArray a=new JSONObject(json).optJSONArray("result");if(a==null)return;for(int i=0;i<a.length();i++){JSONObject w=a.getJSONObject(i);int start=(int)Math.round(w.getDouble("start")*1000),end=(int)Math.round(w.getDouble("end")*1000);String text=w.getString("word");if(!norm(text).isEmpty())heard.add(new Heard(text,start,end));}}
    // Streaming PCM -> mono 16 kHz. Average each source-rate interval, including stereo.
    private static final class Feed {
        final Recognizer r;final List<Heard> heard;final short[] data=new short[4096];int used=0;long phase=0,sum=0;int count=0;
        Feed(Recognizer r,List<Heard> h){this.r=r;heard=h;}
        void emit(short s)throws JSONException{data[used++]=s;if(used==data.length)flush();}
        void flush()throws JSONException{if(used>0){if(r.acceptWaveForm(data,used))append(r.getResult(),heard);used=0;}}
        void pcm(ByteBuffer b,int rate,int channels,int encoding)throws Exception{if(rate<8000||rate>192000||channels<1||channels>16)throw new IOException("Nicht unterstütztes PCM-Format");int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;if(encoding!=AudioFormat.ENCODING_PCM_FLOAT&&encoding!=AudioFormat.ENCODING_PCM_16BIT)throw new IOException("PCM-Kodierung nicht unterstützt");b.order(ByteOrder.nativeOrder());while(b.remaining()>=channels*bytes){int mono=0;for(int c=0;c<channels;c++)mono+=bytes==4?(int)(Math.max(-1f,Math.min(1f,b.getFloat()))*32767):b.getShort();mono/=channels;sum+=mono;count++;phase+=16000;while(phase>=rate){emit((short)(count>0?sum/count:mono));phase-=rate;sum=0;count=0;}}}
    }
    private static List<Heard> recognize(Model model,File audio,int duration,Progress progress)throws Exception{
        List<Heard> heard=new ArrayList<>();MediaExtractor ex=new MediaExtractor();MediaCodec codec=null;boolean started=false;
        try(Recognizer rec=new Recognizer(model,16000f)){
            rec.setWords(true);Feed feed=new Feed(rec,heard);ex.setDataSource(audio.getAbsolutePath());MediaFormat format=null;
            for(int i=0;i<ex.getTrackCount();i++){MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){ex.selectTrack(i);format=f;break;}}
            if(format==null)throw new IOException("Keine Audiospur");int rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding=AudioFormat.ENCODING_PCM_16BIT;
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));codec.configure(format,null,null,0);codec.start();started=true;
            boolean inputEnd=false,outputEnd=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();long last=System.nanoTime();int lastPct=-1;
            while(!outputEnd){cancel();boolean work=false;if(!inputEnd){int i=codec.dequeueInputBuffer(10000);if(i>=0){ByteBuffer b=codec.getInputBuffer(i);if(b==null)throw new IOException("Decoder-Eingabe fehlt");b.clear();int n=ex.readSampleData(b,0);if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}else{codec.queueInputBuffer(i,0,n,Math.max(0,ex.getSampleTime()),0);ex.advance();}work=true;}}
                int o=codec.dequeueOutputBuffer(info,10000);if(o==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){MediaFormat f=codec.getOutputFormat();rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;work=true;}else if(o>=0){try{if(info.size>0){ByteBuffer b=codec.getOutputBuffer(o);if(b==null)throw new IOException("Decoder-Ausgabe fehlt");b.position(info.offset);b.limit(info.offset+info.size);feed.pcm(b.slice(),rate,channels,encoding);int pct=duration>0?(int)Math.min(99,info.presentationTimeUs/10L/duration):0;if(pct>=lastPct+5){lastPct=pct;progress.report("Audio analysieren · "+pct+" %");}}outputEnd=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;}finally{codec.releaseOutputBuffer(o,false);}work=true;}
                if(work)last=System.nanoTime();else if(System.nanoTime()-last>30_000_000_000L)throw new IOException("Audio-Decoder antwortet nicht");}
            feed.flush();append(rec.getFinalResult(),heard);
        }finally{if(codec!=null){if(started)try{codec.stop();}catch(Exception ignored){}codec.release();}ex.release();}
        return heard;
    }
    static Result process(Model model,File audio,String[] words,int duration,Progress progress)throws Exception{
        return align(words,recognize(model,audio,duration,progress),duration);
    }
    static final class Generated {
        final String text; final String[] words; final int[][] times;
        Generated(String text,String[] words,int[][] times){this.text=text;this.words=words;this.times=times;}
    }
    static Generated transcribe(Model model,File audio,int duration,Progress progress)throws Exception{
        List<Heard> recognized=recognize(model,audio,duration,progress);
        if(recognized.isEmpty()||duration<=0)throw new IOException("Keine verständliche Sprache erkannt. Original-Audio bleibt verfügbar.");
        int n=recognized.size();String[] words=new String[n];int[][] times=new int[n][2];int count=0;
        for(int i=0;i<n;i++){
            Heard w=recognized.get(i);String s=w.text;
            if(count==0&&!s.isEmpty())s=s.substring(0,1).toUpperCase(Locale.GERMAN)+s.substring(1);
            count++;
            // Vosk provides no sentence punctuation; use pauses or a maximum fragment length.
            if(i==n-1||count>=12||(count>=2&&recognized.get(i+1).a-w.b>=650)){s+=".";count=0;}
            words[i]=s;int start=Math.max(0,Math.min(duration-1,w.a));int end=Math.max(start+1,Math.min(duration,w.b));
            if(i>0){start=Math.max(start,times[i-1][0]);end=Math.max(end,times[i-1][1]);}
            times[i][0]=start;times[i][1]=Math.max(start+1,end);
        }
        return new Generated(String.join(" ",words),words,times);
    }
    private static File generatedCache(File audio){return new File(audio.getParentFile(),audio.getName()+".asr-transcript-v1.json");}
    static void saveGenerated(File audio,Generated g)throws Exception{
        JSONObject j=new JSONObject();j.put("audioBytes",audio.length());j.put("text",g.text);JSONArray words=new JSONArray(),t=new JSONArray();
        for(int i=0;i<g.words.length;i++){words.put(g.words[i]);t.put(new JSONArray().put(g.times[i][0]).put(g.times[i][1]));}
        j.put("words",words);j.put("timings",t);AtomicFile af=new AtomicFile(generatedCache(audio));FileOutputStream o=af.startWrite();
        try{o.write(j.toString().getBytes(StandardCharsets.UTF_8));af.finishWrite(o);}catch(Exception e){af.failWrite(o);throw e;}
    }
    static Generated loadGenerated(File audio,int duration){try{
        byte[] raw=new AtomicFile(generatedCache(audio)).readFully();JSONObject j=new JSONObject(new String(raw,StandardCharsets.UTF_8));if(j.getLong("audioBytes")!=audio.length())return null;
        JSONArray w=j.getJSONArray("words"),a=j.getJSONArray("timings");int n=w.length();if(n==0||a.length()!=n)return null;
        String[] words=new String[n];int[][] t=new int[n][2];for(int i=0;i<n;i++){words[i]=w.getString(i);JSONArray x=a.getJSONArray(i);t[i][0]=x.getInt(0);t[i][1]=x.getInt(1);if(t[i][0]<0||t[i][1]<=t[i][0]||t[i][1]>duration||(i>0&&(t[i][0]<t[i-1][0]||t[i][1]<t[i-1][1])))return null;}
        return new Generated(j.getString("text"),words,t);
    }catch(Exception e){return null;}}
    static String norm(String x){return Normalizer.normalize(x,Normalizer.Form.NFKC).toLowerCase(Locale.GERMAN).replace("ß","ss").replaceAll("[^\\p{L}\\p{N}]","");}
    // LCS with the recognized audio as reference; skips spoken exercise headings.
    static Result align(String[] words,List<Heard> heard,int duration)throws IOException{
        int n=words.length,m=heard.size();if(n==0||m==0||duration<=0)throw new IOException("Keine passenden Wörter gefunden");if((long)(n+1)*(m+1)>8_000_000L)throw new IOException("Track zu lang; bitte aufteilen");
        String[] x=new String[n],y=new String[m];for(int i=0;i<n;i++)x[i]=DictationText.alignmentKey(words[i],DictationText.ordinalAt(words,i));for(int j=0;j<m;j++)y[j]=DictationText.alignmentKey(heard.get(j).text,false);
        int[][] dp=new int[n+1][m+1];for(int i=n-1;i>=0;i--)for(int j=m-1;j>=0;j--)dp[i][j]=!x[i].isEmpty()&&x[i].equals(y[j])?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
        int[] match=new int[n];Arrays.fill(match,-1);int i=0,j=0;while(i<n&&j<m){if(!x[i].isEmpty()&&x[i].equals(y[j])&&dp[i][j]==1+dp[i+1][j+1]){match[i++]=j++;}else if(dp[i][j+1]>=dp[i+1][j])j++;else i++;}
        int hits=dp[0][0],coverage=100*hits/n;if(coverage<70||hits<1)throw new IOException("Nur "+coverage+" % Worttreffer. Live-Text wäre unzuverlässig.");
        int[][] t=new int[n][2];int first=-1,last=-1;for(i=0;i<n;i++)if(match[i]>=0){Heard h=heard.get(match[i]);t[i][0]=Math.max(0,Math.min(duration-1,h.a));t[i][1]=Math.max(t[i][0]+1,Math.min(duration,h.b));if(first<0)first=i;last=i;}
        if(first>2||n-1-last>3)throw new IOException("Textanfang / Textende nicht zuverlässig erkannt");
        for(i=0;i<first;i++){// Reserve time before the first recognized word instead of cutting leading words.
            int start=Math.max(0,t[first][0]-350*first);t[i][0]=start+(t[first][0]-start)*i/first;t[i][1]=start+(t[first][0]-start)*(i+1)/first;}
        int left=first;while(left<last){int right=left+1;while(match[right]<0)right++;int missing=right-left-1;if(missing>8)throw new IOException("Zu große Lücke in der Worterkennung");int lo=t[left][1],hi=Math.max(lo,t[right][0]);for(i=1;i<=missing;i++){t[left+i][0]=lo+(hi-lo)*(i-1)/missing;t[left+i][1]=lo+(hi-lo)*i/missing;}left=right;}
        for(i=last+1;i<n;i++){t[i][0]=t[last][1];t[i][1]=duration;}
        for(i=0;i<n;i++){if(i>0){t[i][0]=Math.max(t[i][0],t[i-1][0]);t[i][1]=Math.max(t[i][1],t[i-1][1]);}t[i][0]=Math.min(duration-1,t[i][0]);t[i][1]=Math.min(duration,Math.max(t[i][0]+1,t[i][1]));}
        return new Result(t,coverage);
    }
    static File cache(File audio){return new File(audio.getParentFile(),audio.getName()+".asr-v4.json");}
    static void save(File audio,String text,Result r)throws Exception{JSONObject j=new JSONObject();j.put("text",text);j.put("audioBytes",audio.length());j.put("coverage",r.coverage);JSONArray a=new JSONArray();for(int[] t:r.times)a.put(new JSONArray().put(t[0]).put(t[1]));j.put("timings",a);AtomicFile af=new AtomicFile(cache(audio));FileOutputStream o=af.startWrite();try{o.write(j.toString().getBytes(StandardCharsets.UTF_8));af.finishWrite(o);}catch(Exception e){af.failWrite(o);throw e;}}
    static Result load(File audio,String text,int count,int duration){try{AtomicFile af=new AtomicFile(cache(audio));byte[] b=af.readFully();JSONObject j=new JSONObject(new String(b,StandardCharsets.UTF_8));if(!text.equals(j.getString("text"))||j.getLong("audioBytes")!=audio.length())return null;JSONArray a=j.getJSONArray("timings");if(a.length()!=count)return null;int[][] t=new int[count][2];for(int i=0;i<count;i++){JSONArray p=a.getJSONArray(i);t[i][0]=p.getInt(0);t[i][1]=p.getInt(1);if(t[i][0]<0||t[i][1]<=t[i][0]||t[i][1]>duration||(i>0&&(t[i][0]<t[i-1][0]||t[i][1]<t[i-1][1])))return null;}return new Result(t,j.getInt("coverage"));}catch(Exception e){return null;}}
}
