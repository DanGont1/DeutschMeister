package com.deutschmeister.app;
import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import android.media.MediaPlayer;
import android.speech.tts.TextToSpeech;
import com.deutschmeister.core.Practice;
import com.deutschmeister.core.SharedLibrary;
import java.io.*;
import java.util.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

public class OwnMaterials extends DialogFragment {
 private Practice store;private String module;private LinearLayout box;private EditText title,prompt,answer;
 private File audio;private MediaPlayer player;private TextToSpeech voice;private boolean ready,busy;
 private TextView status;private int generation;
 static void choose(Activity a,String level){
  new AlertDialog.Builder(a).setTitle("Material · Lernbereich "+level).setItems(Practice.LABELS,(d,i)->open(a,level,Practice.IDS[i])).show();
 }
 static void open(Activity a,String level,String module){
  OwnMaterials f=new OwnMaterials();Bundle b=new Bundle();b.putString("level",level);b.putString("module",module);f.setArguments(b);f.show(a.getFragmentManager(),"dm-own");
 }
 static void button(LinearLayout row,Activity a,String level,String module){
  Button b=new Button(a);b.setAllCaps(false);b.setText("+ Material");b.setTextSize(13);b.setPadding(2,0,2,0);b.setOnClickListener(v->open(a,level,module));row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
 }
 public Dialog onCreateDialog(Bundle saved){
  Activity a=getActivity();module=getArguments().getString("module");String level=getArguments().getString("level");
  store=new Practice(new File(a.getFilesDir(),"practice-v3"),level,module);
  ScrollView sc=new ScrollView(a);box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setBackgroundColor(0xff121923);box.setPadding(24,12,24,24);sc.addView(box);
  voice=new TextToSpeech(a,r->{if(voice!=null&&r==TextToSpeech.SUCCESS)ready=voice.setLanguage(Locale.GERMANY)>=0;});
  library();return new AlertDialog.Builder(a).setTitle(Practice.label(module)+" · "+level.replace('_','–')).setView(sc).setNegativeButton("Schließen",null).create();
 }
 private void reset(){stop();generation++;box.removeAllViews();box.post(()->{if(box.getParent() instanceof ScrollView)((ScrollView)box.getParent()).scrollTo(0,0);});}
 private Button action(String s,Runnable run){Button b=new Button(getActivity());b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->{if(!busy)run.run();});box.addView(b);return b;}
 private TextView text(String s){TextView v=new TextView(getActivity());v.setTextColor(0xffe2edf8);v.setText(s);box.addView(v);return v;}
 private EditText field(String s,int lines){EditText e=new EditText(getActivity());e.setHint(s);e.setHintTextColor(0xffb4c6de);e.setTextColor(0xffffffff);e.setInputType(1|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);FocusOptions.editor(e,lines);box.addView(e);return e;}
 interface Work<T>{T run()throws Exception;}
 private <T> void io(Work<T> work,java.util.function.Consumer<T> done){
  Activity a=getActivity();int token=generation;busy=true;status.setText("Bitte warten …");
  new Thread(()->{try{T value=work.run();a.runOnUiThread(()->{if(isAdded()&&generation==token){busy=false;status.setText("");done.accept(value);}});}
  catch(Exception e){a.runOnUiThread(()->{if(isAdded()&&generation==token){busy=false;status.setText("Hinweis · "+e.getMessage());}});}}).start();
 }
 private Practice.Item exporting;
 private void writeLines(){
  reset();discard();
  EditText lines=field("Ein Satz pro Zeile",3);
  status=text("");
  action("Sätze speichern",()->{
   String typed=lines.getText().toString();
   io(()->store.addLines(typed),msg->{Toast.makeText(getActivity(),msg,Toast.LENGTH_LONG).show();library();});
  });
  action("← Meine Übungen",this::library);
  lines.requestFocus();
  lines.post(()->{if(isAdded())((android.view.inputmethod.InputMethodManager)getActivity().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(lines,0);});
 }
 private void library(){
  reset();discard();action("✎ Sätze schreiben",this::writeLines);action("Text / PDF / TXT / MP3",this::form);status=text("");
  action("Bibliothek aktualisieren",()->{
   File root=new File(getActivity().getFilesDir(),"practice-v3");
   io(()->SharedLibrary.sync(root,true),msg->{Toast.makeText(getActivity(),msg,Toast.LENGTH_LONG).show();library();});
  });
  io(store::list,items->{if(items.isEmpty())status.setText("Noch keine eigenen Übungen.");for(Practice.Item item:items)action(item.toString(),()->practice(item));});
 }
 private void form(){
  reset();action("← Meine Übungen",this::library);title=field("Titel (optional)",1);prompt=field("Aufgabe / Thema (optional)",1);
  answer=field("Text, Name, Nummer, Lösung oder Transkript",3);status=text("Bei MP3 die Mitschrift für den Vergleich vor dem Speichern ergänzen.");
  action("PDF / TXT einlesen",()->pick(41));action("MP3 auswählen",()->pick(42));
  action("Speichern und üben",()->{String t=title.getText().toString(),p=prompt.getText().toString(),s=answer.getText().toString();File f=audio;
   io(()->store.save(t,p,s,f),item->{discard();practice(item);});});
 }
 private void pick(int req){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(req==42?"audio/mpeg":"*/*");
  if(req==41)i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","text/plain"});startActivityForResult(i,req);}
 public void onActivityResult(int req,int result,Intent data){
  if(req==43){
   Practice.Item selected=exporting;exporting=null;
   if(result!=Activity.RESULT_OK||data==null||data.getData()==null||selected==null)return;
   Activity host=getActivity();String level=getArguments().getString("level");
   io(()->{try(OutputStream out=host.getContentResolver().openOutputStream(data.getData(),"wt")){
    SharedLibrary.exportItem(out,level,module,selected);
   }return "Paket gespeichert";},msg->new AlertDialog.Builder(host).setTitle(msg)
    .setMessage("Nur eigene oder freigegebene Inhalte veröffentlichen. Die gespeicherte .dmzip auf GitHub in library hochladen und bestätigen. Sie ist dann öffentlich.")
    .setPositiveButton("GitHub öffnen",(d,w)->{try{host.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(SharedLibrary.UPLOAD)));}catch(Exception ex){status.setText(SharedLibrary.UPLOAD);}})
    .setNegativeButton("Schließen",null).show());
   return;
  }
  if(result!=Activity.RESULT_OK||data==null||data.getData()==null||answer==null)return;
  Activity a=getActivity();android.net.Uri uri=data.getData();
  io(()->{File f=File.createTempFile("dm-import",req==42?".mp3":".tmp",a.getCacheDir());
   try{try(InputStream in=a.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Datei nicht lesbar");Practice.copy(in,f);}
    if(req==42)return f;
    try(FileInputStream in=new FileInputStream(f)){if(in.read()=='%'&&in.read()=='P'&&in.read()=='D'&&in.read()=='F'){
     PDFBoxResourceLoader.init(a.getApplicationContext());try(PDDocument doc=PDDocument.load(f)){if(doc.getNumberOfPages()>200||!doc.getCurrentAccessPermission().canExtractContent())throw new IOException("PDF nicht geeignet");return new PDFTextStripper().getText(doc);}}}
    if(f.length()>500000)throw new IOException("Text zu lang");return new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);
   }finally{if(req!=42)f.delete();}},value->{if(value instanceof File){discard();audio=(File)value;status.setText("MP3 ausgewählt · Transkript optional");}
    else if(value.toString().trim().isEmpty())status.setText("Keine Textebene · OCR erforderlich");else answer.append((answer.length()>0?"\n":"")+value);});
 }
 private void practice(Practice.Item item){
  reset();action("← Meine Übungen",this::library);text(item.toString());if(!item.prompt.isEmpty())text(item.prompt);
  action("▶ Hören",()->play(item));action("Stop",this::stop);status=text("");
  DigitalAnswer d=new DigitalAnswer(box,getActivity(),"Deine Antwort",Practice.mode(module)>=2?1:2);
  d.bind(getActivity().getSharedPreferences("own-v3",0),getArguments().getString("level")+module+item.id,true);
  d.configure(item.prompt,item.answer,Practice.mode(module));d.retry(()->play(item));
  action("Für Bibliothek exportieren",()->{
   exporting=item;
   startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,SharedLibrary.filename(getArguments().getString("level"),module,item)),43);
  });
 }
 private void play(Practice.Item item){
  stop();try{if(item.audio!=null){player=new MediaPlayer();player.setDataSource(item.audio.getAbsolutePath());player.setOnPreparedListener(p->{if(player==p)p.start();});player.setOnErrorListener((p,w,e)->{status.setText("MP3 nicht abspielbar");return true;});player.prepareAsync();}
   else if(ready){String s=Practice.spoken(module,item.answer);for(int i=0;i<s.length();i+=3000)voice.speak(s.substring(i,Math.min(i+3000,s.length())),TextToSpeech.QUEUE_ADD,null,"own"+i);}
   else status.setText("Deutsche Stimme fehlt oder lädt noch.");}catch(Exception e){status.setText(e.getMessage());}
 }
 private void stop(){if(player!=null){player.release();player=null;}if(voice!=null)voice.stop();}
 private void discard(){if(audio!=null){audio.delete();audio=null;}}
 public void onStop(){stop();super.onStop();}
 public void onDestroy(){generation++;stop();discard();if(voice!=null){voice.shutdown();voice=null;}super.onDestroy();}
}
