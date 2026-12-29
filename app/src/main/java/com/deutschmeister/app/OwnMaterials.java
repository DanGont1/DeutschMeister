package com.deutschmeister.app;
import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;
import android.media.MediaPlayer;
import android.speech.tts.TextToSpeech;
import com.deutschmeister.core.Practice;
import com.deutschmeister.core.LibraryPublisher;
import com.deutschmeister.core.SharedLibrary;
import java.io.*;
import java.util.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

public class OwnMaterials extends DialogFragment {
 static void tint(Button b,String text){
  int bg=text.startsWith("←")?0xff293951:text.contains("löschen")?0xff803d48:
   text.startsWith("▶")||text.contains("Speichern")||text.contains("prüfen")?0xff20604f:
   text.contains("TELC")||text.contains("Admin")?0xff59437c:0xff205665;
  b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(bg));
  b.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_enabled},{}},new int[]{0xffedf6ff,0xffafbfcc}));
 }
 private Practice store;private String module;private LinearLayout box;private EditText title,prompt,answer;
 private VideoView video;
 private String draft="",draftTitle="",draftPrompt="";
 private boolean editing;
 private void remember(){
  if(!editing)return;
  draft=answer.getText().toString();
  draftTitle=title.getText().toString();
  draftPrompt=prompt.getText().toString();
 }
 public void onSaveInstanceState(Bundle out){
  super.onSaveInstanceState(out);
  remember();
  out.putString("draft",draft);
  out.putString("title",draftTitle);
  out.putString("prompt",draftPrompt);
  if(audio!=null)out.putString("media",audio.getName());
 }
 private File audio;private MediaPlayer player;private TextToSpeech voice;private boolean ready,busy;
 private TextView status;private int generation;
 static void choose(Activity a,String level){
  new AlertDialog.Builder(a).setTitle("Material · Lernbereich "+level).setItems(Practice.LABELS,(d,i)->open(a,level,Practice.IDS[i])).show();
 }
 static void open(Activity a,String level,String module){
  open(a,level,module,false);
 }
 static void open(Activity a,String level,String module,boolean showLibrary){
  OwnMaterials f=new OwnMaterials();Bundle b=new Bundle();b.putString("level",level);b.putString("module",module);b.putBoolean("library",showLibrary);f.setArguments(b);f.show(a.getFragmentManager(),"dm-own");
 }
 static void button(LinearLayout row,Activity a,String level,String module){
  Button b=new Button(a);b.setAllCaps(false);b.setText("+ Material");tint(b,"+ Material");b.setTextSize(13);b.setPadding(2,0,2,0);b.setOnClickListener(v->open(a,level,module));row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
 }
 public Dialog onCreateDialog(Bundle saved){
  Activity a=getActivity();module=getArguments().getString("module");String level=getArguments().getString("level");
  store=new Practice(new File(a.getFilesDir(),"practice-v3"),level,module);
  ScrollView sc=new ScrollView(a);box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setBackgroundColor(0xff121923);box.setPadding(24,12,24,24);sc.addView(box);
  voice=new TextToSpeech(a,r->{if(voice!=null&&r==TextToSpeech.SUCCESS)ready=voice.setLanguage(Locale.GERMANY)>=0;});
  if(saved!=null){
   draft=saved.getString("draft","");draftTitle=saved.getString("title","");draftPrompt=saved.getString("prompt","");
   String name=saved.getString("media");
   if(name!=null&&name.equals(new File(name).getName())){
    File file=new File(a.getCacheDir(),name);
    if(file.isFile())audio=file;
   }
  }
  Dialog page=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
  LinearLayout frame=new LinearLayout(a);
  frame.setOrientation(LinearLayout.VERTICAL);
  frame.setFitsSystemWindows(true);
  frame.setBackgroundColor(0xff121923);
  Button back=new Button(a);
  back.setAllCaps(false);tint(back,"←");
  back.setText("←  "+Practice.label(module)+" · "+level.replace('_','–'));
  back.setOnClickListener(v->requestClose());
  page.setCanceledOnTouchOutside(false);
  page.setOnKeyListener((dialog,key,event)->{
   if(key!=android.view.KeyEvent.KEYCODE_BACK)return false;
   if(event.getAction()==android.view.KeyEvent.ACTION_UP)requestClose();
   return true;
  });
  frame.addView(back,new LinearLayout.LayoutParams(-1,-2));
  frame.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
  page.setContentView(frame);Design.bind(page.getWindow());
  page.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  if(saved==null&&getArguments().getBoolean("library"))library();else form();
  return page;
 }
 private void requestClose(){
  if(busy)return;
  remember();
  if(draft.trim().isEmpty()&&draftTitle.trim().isEmpty()&&draftPrompt.trim().isEmpty()&&audio==null){
   dismiss();return;
  }
  new AlertDialog.Builder(getActivity()).setTitle("Entwurf verwerfen?")
   .setMessage("Ungespeicherte Eingaben und Anhänge gehen verloren.")
   .setNegativeButton("Weiterarbeiten",null)
   .setPositiveButton("Verwerfen",(dialog,which)->dismiss()).show();
 }
 public void onStart(){
  super.onStart();
  getDialog().getWindow().setLayout(-1,-1);
 }
 private void reset(){stop();video=null;generation++;box.removeAllViews();box.post(()->{if(box.getParent() instanceof ScrollView)((ScrollView)box.getParent()).scrollTo(0,0);});}
 private Button action(String s,Runnable run){Button b=new Button(getActivity());b.setAllCaps(false);b.setText(s);tint(b,s);b.setOnClickListener(v->{if(!busy)run.run();});box.addView(b);return b;}
 private TextView text(String s){TextView v=new TextView(getActivity());v.setTextColor(0xffe2edf8);v.setText(s);box.addView(v);return v;}
 private EditText field(String s,int lines){EditText e=new EditText(getActivity());e.setHint(s);e.setHintTextColor(0xffb4c6de);e.setTextColor(0xffffffff);e.setInputType(1|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);FocusOptions.editor(e,lines);box.addView(e);return e;}
 interface Work<T>{T run()throws Exception;}
 private <T> void io(Work<T> work,java.util.function.Consumer<T> done){
  Activity a=getActivity();int token=generation;busy=true;status.setText("Bitte warten …");
  new Thread(()->{try{T value=work.run();a.runOnUiThread(()->{if(isAdded()&&generation==token){busy=false;status.setText("");done.accept(value);}});}
  catch(Exception e){a.runOnUiThread(()->{if(isAdded()&&generation==token){busy=false;status.setText("Hinweis · "+e.getMessage());}});}}).start();
 }
 private Practice.Item exporting;
 private CheckBox option(String label){
  CheckBox b=new CheckBox(getActivity());
  b.setTextColor(0xffe2edf8);b.setText(label);box.addView(b);return b;
 }
 private void admin(){
  reset();
  Activity host=getActivity();
  action("← Meine Übungen",this::library);
  text("Administration · DanGont1 · alle Lernbereiche").setTextSize(20);
  text("Fine-grained GitHub-Token für DeutschMeister mit Contents: Read and write. Leer lassen, um die gespeicherte Anmeldung zu verwenden.");
  EditText key=field("GitHub-Token",1);
  key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  key.setSaveEnabled(false);
  key.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
  status=text("");
  text("Meine Übungen · weitere Quellen für die Vorschau:");
  CheckBox database=option("Meine Datenbank · eigene Texte, Aufgaben und Wortschatz");
  CheckBox tracks=option("Audio-Bibliothek · Texte und MP3");
  CheckBox listening=option("Audio-Bibliothek an Hören statt Diktat senden");
  listening.setChecked(module.equals("HOEREN"));
  listening.setVisibility(8);
  tracks.setOnCheckedChangeListener((v,on)->listening.setVisibility(on?0:8));
  action("Vorschau · nur neue Inhalte",()->{
   boolean db=database.isChecked(),audio=tracks.isChecked(),listen=listening.isChecked();
   String input=key.getText().toString().trim();
   key.setText("");
   io(()->{
    String token=input.isEmpty()?SatzKeyStore.LIBRARY.load(host):input;
    LibraryPublisher plan=new LibraryPublisher(new File(host.getFilesDir(),"practice-v3"),token,source->PublishingSources.collect(host,source,db,audio,listen));
    if(!input.isEmpty())SatzKeyStore.LIBRARY.save(host,input);
    return plan;
   },this::preview);
  });
  action("Anmeldung auf diesem Gerät löschen",()->io(()->{
   SatzKeyStore.LIBRARY.clear(host);return "Anmeldung gelöscht";
  },msg->{key.setText("");status.setText(msg);}));
 }
 private void preview(LibraryPublisher plan){
  reset();
  Activity host=getActivity();
  action("← Administration",this::admin);
  text("GitHub · DanGont1 verbunden");
  text(plan.summary());
  if(plan.entries.isEmpty())text("Keine neuen Übungen. Weitere Quellen unter Administration auswählen oder Material hinzufügen.");
  text("Nur freigegebene Inhalte auswählen. Titel, Aufgabe, Lösung und ggf. MP3 sind danach öffentlich.");
  status=text("");
  if(plan.entries.isEmpty())return;
  Set<LibraryPublisher.Entry> selected=new LinkedHashSet<>();
  Button send=action("Auswahl veröffentlichen",()->{
   List<LibraryPublisher.Entry> snapshot=new ArrayList<>(selected);
   if(snapshot.isEmpty())return;
   new AlertDialog.Builder(host).setTitle(snapshot.size()+" Übungen öffentlich teilen?")
    .setMessage("Alle können diese Inhalte auf GitHub lesen und herunterladen.")
    .setNegativeButton("Abbrechen",null)
    .setPositiveButton("Veröffentlichen",(dialog,which)->io(()->plan.publish(snapshot),msg->{
     admin();status.setText(msg);
    })).show();
  });
  send.setEnabled(false);
  LinearLayout list=new LinearLayout(host);
  list.setOrientation(LinearLayout.VERTICAL);
  int[] page={0};
  Runnable[] render=new Runnable[1];
  render[0]=()->{
   list.removeAllViews();
   for(int i=page[0];i<Math.min(plan.entries.size(),page[0]+40);i++){
    LibraryPublisher.Entry e=plan.entries.get(i);
    CheckBox check=new CheckBox(host);
    check.setTextColor(0xffe2edf8);check.setText(e.toString());check.setChecked(selected.contains(e));
    check.setOnCheckedChangeListener((v,on)->{
     if(on)selected.add(e);else selected.remove(e);
     send.setText("Auswahl veröffentlichen · "+selected.size());
     send.setEnabled(!selected.isEmpty());
    });
    check.setOnLongClickListener(v->{
     new AlertDialog.Builder(host).setMessage(e.details()).setPositiveButton("OK",null).show();return true;
    });
    list.addView(check);
   }
  };
  text("Lange drücken für Details");
  if(plan.entries.size()>40){
   action("← 40 zurück",()->{page[0]=Math.max(0,page[0]-40);render[0].run();});
   action("40 weiter →",()->{if(page[0]+40<plan.entries.size())page[0]+=40;render[0].run();});
  }
  action("Ganze Seite auswählen",()->{
   for(int i=0;i<list.getChildCount();i++)((CheckBox)list.getChildAt(i)).setChecked(true);
  });
  box.addView(list);render[0].run();
 }
 private void library(){
  remember();editing=false;
  reset();action("＋ Material schreiben oder importieren",this::form);status=text("");
  action("Bibliothek aktualisieren",()->{
   File root=new File(getActivity().getFilesDir(),"practice-v3");
   io(()->SharedLibrary.sync(root,true),msg->{Toast.makeText(getActivity(),msg,Toast.LENGTH_LONG).show();library();});
  });
  action("Bibliothek veröffentlichen · Admin",this::admin);
  io(store::list,items->{if(items.isEmpty())status.setText("Noch keine eigenen Übungen.");for(Practice.Item item:items)action(item.toString(),()->practice(item));});
 }
 private void form(){
  reset();editing=true;
  action("Meine Übungen · Bibliothek",this::library);
  action("Datei importieren · PDF / TXT / MP3 / MP4",()->{
   new AlertDialog.Builder(getActivity()).setTitle("Importieren")
    .setItems(new String[]{"PDF / TXT · Text anfügen","MP3 · Audio","MP4 · Video"},(dialog,index)->pick(index==2?44:41+index)).show();
  });
  answer=field("Deutsche Sätze schreiben oder einfügen …",1);
  answer.setText(draft);
  answer.setMinLines(1);
  answer.setMaxLines(Integer.MAX_VALUE);
  answer.setTextSize(18);
  answer.setBackgroundColor(0xff202f41);
  answer.setPadding(24,22,24,22);
  status=text(audio==null?"":audio.getName().endsWith(".mp4")?"MP4 · lokal":"MP3");
  if(!module.equals("NAME")&&!module.equals("PHONE")){
   action("Sätze einstufen und einzeln speichern",()->{
    if(audio!=null){status.setText("Für einzelne Sätze zuerst den Anhang entfernen.");return;}
    String typed=answer.getText().toString();
    io(()->store.classify(typed),summary->{
     if(answer.getText().toString().equals(typed))answer.setText("");
     new AlertDialog.Builder(getActivity()).setTitle("Offline-Schätzung").setMessage(summary+
      "\nA1/A2 → Anfänger · B1/B2 → Mittelstufe\nB2 Beruf/C1 → Beruf · Offen → aktueller Bereich")
      .setPositiveButton("OK",null).show();
    });
   }).setBackgroundColor(0xff246854);
   text("Jeder Satz wird im passenden Lernbereich gespeichert. Unsichere Sätze bleiben hier.");
  }
  action("Zeilen einzeln im aktuellen Niveau speichern",()->{
   if(audio!=null){status.setText("Für einzelne Zeilen zuerst den Anhang entfernen.");return;}
   String typed=answer.getText().toString();
   io(()->store.addLines(typed),summary->{
    if(answer.getText().toString().equals(typed))answer.setText("");
    status.setText(summary);
   });
  });
  text("Als eine Übung im aktuellen Niveau speichern · Mitschrift bei Audio oder Video optional");
  title=field("Titel (optional)",1);title.setText(draftTitle);
  prompt=field("Aufgabe / Thema (optional)",1);prompt.setText(draftPrompt);
  action("Anhang entfernen",()->{discard();status.setText("Kein Anhang");});
  action("Speichern und üben",()->{String t=title.getText().toString(),p=prompt.getText().toString(),s=answer.getText().toString();File f=audio;
   io(()->store.save(t,p,s,f),item->{editing=false;draft=draftTitle=draftPrompt="";discard();practice(item);});});
 }
 private void pick(int req){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(req==42?"audio/mpeg":req==44?"video/mp4":"*/*");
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
  io(()->{File f=File.createTempFile("dm-import",req==42?".mp3":req==44?".mp4":".tmp",a.getCacheDir());
   try{try(InputStream in=a.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Datei nicht lesbar");Practice.copy(in,f);}
    if(req==44){
     android.media.MediaMetadataRetriever metadata=new android.media.MediaMetadataRetriever();
     try{
      metadata.setDataSource(f.getAbsolutePath());
      if(!"yes".equals(metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))
       throw new IOException("Keine Videospur");
     }finally{metadata.release();}
     return f;
    }
    if(req==42)return f;
    try(FileInputStream in=new FileInputStream(f)){if(in.read()=='%'&&in.read()=='P'&&in.read()=='D'&&in.read()=='F'){
     PDFBoxResourceLoader.init(a.getApplicationContext());try(PDDocument doc=PDDocument.load(f)){if(doc.getNumberOfPages()>200||!doc.getCurrentAccessPermission().canExtractContent())throw new IOException("PDF nicht geeignet");return new PDFTextStripper().getText(doc);}}}
    if(f.length()>500000)throw new IOException("Text zu lang");return new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8);
   }catch(Exception error){f.delete();throw error;}finally{if(req==41)f.delete();}},value->{if(value instanceof File){discard();audio=(File)value;status.setText(req==44?"MP4 ausgewählt · nur lokal":"MP3 ausgewählt · Transkript optional");}
    else if(value.toString().trim().isEmpty())status.setText("Keine Textebene · OCR erforderlich");else answer.append((answer.length()>0?"\n":"")+value);});
 }
 private void practice(Practice.Item item){
  reset();action("← Meine Übungen",this::library);text(item.toString());if(!item.prompt.isEmpty())text(item.prompt);
  if(item.isVideo()){
   video=new VideoView(getActivity());
   box.addView(video,new LinearLayout.LayoutParams(-1,(int)(224*getResources().getDisplayMetrics().density)));
   video.setOnPreparedListener(mp->{try{mp.setPlaybackParams(new android.media.PlaybackParams().setSpeed(Listening.speed(getActivity())));}catch(Exception e){status.setText("Tempo nicht verfügbar");}});
   video.setMediaController(new MediaController(getActivity()));
   video.setOnErrorListener((player,what,extra)->{status.setText("Video nicht abspielbar · MP4 mit H.264 verwenden.");return true;});
  }
  action("Stimmen verwalten",()->{stop();Listening.manage(getActivity(),voice,()->{});});
  action("Sprechtempo",()->Listening.tempo(getActivity()));
  if(module.equals("WORDS"))Listening.examples(box,item.prompt);
  action(item.isVideo()?"▶ Video":"▶ Hören",()->play(item));action("Stop",this::stop);status=text("");
  DigitalAnswer d=new DigitalAnswer(box,getActivity(),"Deine Antwort",Practice.mode(module)>=2?1:2);
  d.bind(getActivity().getSharedPreferences("own-v3",0),getArguments().getString("level")+module+item.id,true);
  d.configure(item.prompt,item.answer,Practice.mode(module));d.retry(()->play(item));
  if(item.isVideo()){text("Videos bleiben auf diesem Gerät.");return;}
  action("Für Bibliothek exportieren",()->{
   exporting=item;
   startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,SharedLibrary.filename(getArguments().getString("level"),module,item)),43);
  });
 }
 private void play(Practice.Item item){
  stop();try{if(item.isVideo()){video.setVideoPath(item.audio.getAbsolutePath());video.start();return;}if(item.audio!=null){player=new MediaPlayer();player.setDataSource(item.audio.getAbsolutePath());player.setOnPreparedListener(p->{if(player==p){p.start();try{p.setPlaybackParams(new android.media.PlaybackParams().setSpeed(Listening.speed(getActivity())));}catch(Exception e){status.setText("Tempo nicht verfügbar");}}});player.setOnErrorListener((p,w,e)->{status.setText("MP3 nicht abspielbar");return true;});player.prepareAsync();}
   else if(ready&&Listening.apply(getActivity(),voice)){String s=Practice.spoken(module,item.answer);for(int i=0;i<s.length();i+=3000)Listening.dictate(getActivity(),voice,s.substring(i,Math.min(i+3000,s.length())),TextToSpeech.QUEUE_ADD,"own"+i);}
   else status.setText("Deutsche Stimme fehlt oder lädt noch.");}catch(Exception e){status.setText(e.getMessage());}
 }
 private void stop(){if(video!=null)video.stopPlayback();if(player!=null){player.release();player=null;}if(voice!=null)voice.stop();}
 private void discard(){if(audio!=null){audio.delete();audio=null;}}
 public void onStop(){stop();super.onStop();}
 public void onDestroy(){generation++;stop();if(getActivity()==null||!getActivity().isChangingConfigurations())discard();if(voice!=null){voice.shutdown();voice=null;}super.onDestroy();}
}
