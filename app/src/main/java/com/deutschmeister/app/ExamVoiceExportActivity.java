package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.speech.tts.UtteranceProgressListener;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TtsSpan;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;

/** Optional private export of locally generated training audio; does not change Android training. */
public final class ExamVoiceExportActivity extends Activity {
    private static final int EXPORT=501;
    private TextToSpeech tts; private TextView status; private Spinner voices; private Button start, cancel;
    private CheckBox complete; private final List<Voice> available=new ArrayList<>();
    private volatile boolean cancelled, working; private volatile Wait active; private Thread worker;
    private Voice chosen; private boolean full;
    private static final class Wait {final String id;final CountDownLatch done=new CountDownLatch(1);volatile boolean ok;Wait(String s){id=s;}}
    @Override public void onCreate(Bundle b){super.onCreate(b);
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*getResources().getDisplayMetrics().density);l.setPadding(pad,pad,pad,pad);ScrollView scroll=new ScrollView(this);scroll.addView(l);setContentView(scroll);
        TextView title=new TextView(this);title.setText("Windows · Prüfungsstimmen exportieren");title.setTextSize(24);l.addView(title);
        TextView info=new TextView(this);info.setText("Nur Namen buchstabieren und Telefonnummern. Wähle eine bereits installierte deutsche Offline-Stimme. Es werden nur WAV-Übungsaufnahmen exportiert, keine Stimmenmodelle. Verwende das Paket privat und nur soweit die Bedingungen deiner Sprachausgabe dies erlauben. Nicht mit der öffentlichen App weitergeben.");l.addView(info);
        voices=new Spinner(this);l.addView(voices);complete=new CheckBox(this);complete.setText("Komplett: jede Zahl 0–999 einzeln (mehr Dateien; natürlichere Dreiergruppen)");complete.setChecked(false);l.addView(complete);
        TextView note=new TextView(this);note.setText("Kompakt: alle Buchstaben, Namen, Vorwahlen und 0–99 sowie volle Hunderter. Dreistellige Zahlen werden aus zwei Clips verbunden. Komplett: 0–999 ohne Zusammenfügen innerhalb einer Zahl. Pro Paket eine Stimme; mehrere Pakete sind möglich. App während des Exports geöffnet lassen.");l.addView(note);
        status=new TextView(this);status.setText("Offline-Stimmen werden gesucht …");l.addView(status);
        start=new Button(this);start.setText("Stimmenpaket als ZIP exportieren");start.setEnabled(false);l.addView(start);
        cancel=new Button(this);cancel.setText("Abbrechen");cancel.setEnabled(false);l.addView(cancel);cancel.setOnClickListener(v->stopExport());
        start.setOnClickListener(v->{if(working||available.isEmpty())return;chosen=available.get(voices.getSelectedItemPosition());full=complete.isChecked();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip");i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister-Pruefungsstimme-"+chosen.getName().replaceAll("[^A-Za-z0-9._-]","_")+(full?"-Komplett":"-Kompakt")+".zip");startActivityForResult(i,EXPORT);});
        tts=new TextToSpeech(this,result->new Handler(Looper.getMainLooper()).post(()->initVoices(result)));
    }
    private void initVoices(int result){if(isFinishing()||isDestroyed()||tts==null)return;if(result!=TextToSpeech.SUCCESS){status.setText("Sprachausgabe konnte nicht gestartet werden.");return;}
        Set<Voice> all=tts.getVoices();if(all!=null)for(Voice v:all)if("de".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))available.add(v);
        available.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));ArrayList<String> names=new ArrayList<>();for(Voice v:available)names.add(v.getName());ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);voices.setAdapter(a);start.setEnabled(!available.isEmpty());status.setText(available.isEmpty()?"Keine deutsche Offline-Stimme installiert.":available.size()+" Offline-Stimmen gefunden.");
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){signal(id,true);}public void onError(String id){signal(id,false);}public void onError(String id,int code){signal(id,false);}public void onStop(String id,boolean interrupted){signal(id,false);}});
    }
    private void signal(String id,boolean ok){Wait w=active;if(w!=null&&w.id.equals(id)){w.ok=ok;w.done.countDown();}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==EXPORT&&result==RESULT_OK&&data!=null&&data.getData()!=null&&chosen!=null&&!working)begin(data.getData());}
    private void begin(Uri dest){cancelled=false;working=true;start.setEnabled(false);voices.setEnabled(false);complete.setEnabled(false);cancel.setEnabled(true);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);final Voice voice=chosen;final boolean mode=full;worker=new Thread(()->generate(dest,voice,mode),"dm-exam-voice-export");worker.start();}
    private void stopExport(){cancelled=true;Wait w=active;if(w!=null)w.done.countDown();if(tts!=null)tts.stop();}
    private void checkCancelled() throws InterruptedException {if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedException("Abgebrochen");}
    private void generate(Uri dest,Voice voice,boolean mode){File archive=null;String message;try{
        checkCancelled();if(tts.setVoice(voice)!=TextToSpeech.SUCCESS)throw new IOException("Offline-Stimme nicht verfügbar");tts.setSpeechRate(1f);tts.setPitch(1f);
        String[][] catalog=ExamAudioBank.catalog(mode);archive=File.createTempFile("dm-exam-voice-",".zip",getCacheDir());
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(archive)))){
            Properties manifest=new Properties();manifest.setProperty("format",ExamAudioBank.FORMAT);manifest.setProperty("voice",voice.getName());manifest.setProperty("complete",Boolean.toString(mode));manifest.setProperty("id",UUID.randomUUID().toString());manifest.setProperty("count",Integer.toString(catalog.length));zip.putNextEntry(new ZipEntry("manifest.properties"));manifest.store(zip,"DeutschMeister private practice audio");zip.closeEntry();
            for(int i=0;i<catalog.length;i++){checkCancelled();String[] clip=catalog[i];final int n=i+1;runOnUiThread(()->status.setText("Audio wird erzeugt · "+n+" / "+catalog.length));File wav=File.createTempFile("dm-exam-clip-",".wav",getCacheDir());try{
                synth(clip,wav);zip.putNextEntry(new ZipEntry("clips/"+clip[0]+".wav"));try(InputStream in=new FileInputStream(wav)){byte[] buf=new byte[32768];for(int c;(c=in.read(buf))!=-1;)zip.write(buf,0,c);}zip.closeEntry();
            }finally{wav.delete();}}
        }
        checkCancelled();runOnUiThread(()->status.setText("ZIP wird gespeichert …"));try(InputStream in=new BufferedInputStream(new FileInputStream(archive));OutputStream out=getContentResolver().openOutputStream(dest,"w")){if(out==null)throw new IOException("Zieldatei nicht verfügbar");byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;){checkCancelled();out.write(buf,0,n);}}
        message="Fertig · "+catalog.length+" Audiodateien. ZIP auf den PC kopieren und in Namen/Telefonnummern importieren.";
    }catch(Exception e){message=cancelled?"Export abgebrochen. Unvollständige Zieldatei bitte löschen.":"Export fehlgeschlagen: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}finally{active=null;if(archive!=null)archive.delete();}
        final String result=message;runOnUiThread(()->{working=false;if(!isFinishing()&&!isDestroyed()){status.setText(result);start.setEnabled(!available.isEmpty());voices.setEnabled(true);complete.setEnabled(true);cancel.setEnabled(false);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}});
    }
    private void synth(String[] clip,File wav)throws Exception{CharSequence text=clip[1];if("true".equals(clip[2])){SpannableString literal=new SpannableString(text);literal.setSpan(new TtsSpan.VerbatimBuilder(clip[1]).build(),0,literal.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);text=literal;}
        Wait wait=new Wait(UUID.randomUUID().toString());active=wait;if(tts.synthesizeToFile(text,new Bundle(),wav,wait.id)!=TextToSpeech.SUCCESS)throw new IOException("Sprachausgabe: "+clip[0]);if(!wait.done.await(60,TimeUnit.SECONDS))throw new IOException("Zeitlimit: "+clip[0]);checkCancelled();if(!wait.ok||wav.length()<44||wav.length()>2_000_000)throw new IOException("Ungültiger Audioclip: "+clip[0]);try(InputStream in=new FileInputStream(wav)){byte[] h=new byte[12];if(in.read(h)!=12||!"RIFF".equals(new String(h,0,4,StandardCharsets.US_ASCII))||!"WAVE".equals(new String(h,8,4,StandardCharsets.US_ASCII)))throw new IOException("Kein WAV: "+clip[0]);}active=null;
    }
    @Override public void onBackPressed(){if(!working){super.onBackPressed();return;}new AlertDialog.Builder(this).setMessage("Export abbrechen?").setPositiveButton("Abbrechen",(d,w)->{stopExport();finish();}).setNegativeButton("Weiter",null).show();}
    @Override protected void onDestroy(){stopExport();if(tts!=null)tts.shutdown();super.onDestroy();}
}
