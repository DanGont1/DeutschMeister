package com.deutschmeister.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.JournalStore;
import com.deutschmeister.core.StudyLevel;
import org.json.*;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Private dated notebook and the restored library hub. Network calls are explicit. */
public final class JournalActivity extends Activity {
    private static final int BG=0xff121923, FG=0xfff0f3f8, GOLD=0xffffc76b, GREEN=0xff76dc93, RED=0xffff7979, PANEL=0xff263649;
    private static final int EXPORT=7210, IMPORT=7211;
    private JournalStore store; private LocalDate day=LocalDate.now(); private LinearLayout body; private TextView status; private EditText draft;
    private boolean library,busy; private volatile boolean stopRequested; private String route="",section="",browseRoute=""; private int practiceIndex,practiceTempo=1; private boolean dictationMode,practiceReveal,practiceEstimated; private android.speech.tts.TextToSpeech practiceTts; private boolean practiceTtsReady; private final Handler handler=new Handler(Looper.getMainLooper()); private Runnable pendingSave;
    private static final java.util.concurrent.ExecutorService INVENTORY=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final class LibrarySnapshot {
        final List<AudioRow> audio;final Map<String,Integer> counts,errors;final int estimated,estimatedAudio;
        LibrarySnapshot(List<AudioRow> a,Map<String,Integer> c,Map<String,Integer> e,int n,int m){audio=a;counts=c;errors=e;estimated=n;estimatedAudio=m;}
    }
    private LibrarySnapshot librarySnapshot;private boolean inventoryLoading;private String notice="";
    private void refreshInventory(){
        if(inventoryLoading)return;inventoryLoading=true;
        INVENTORY.execute(()->{try(SatzCorpus db=new SatzCorpus(this)){
            List<AudioRow> rows=audioRows();restoreLevels(rows);rows=audioRows();
            LibrarySnapshot loaded=new LibrarySnapshot(rows,store.inventory(allSources(db,rows)),store.errors(),store.estimatedCount(),store.estimatedMaterialCount());
            runOnUiThread(()->{inventoryLoading=false;librarySnapshot=loaded;if(library&&!busy&&!isFinishing()&&!isDestroyed())render();});
        }catch(Exception e){runOnUiThread(()->{inventoryLoading=false;notice="Bestand: "+e.getMessage();if(!isFinishing()&&!isDestroyed()&&status!=null)status.setText(notice);});}});
    }
    private void invalidateInventory(){librarySnapshot=null;refreshInventory();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){super.onCreate(state);store=JournalStore.open(new File(getNoBackupFilesDir(),"dm_journal_v1.properties").toPath());route=getIntent().getStringExtra("route");if(route==null)route="";library=getIntent().getBooleanExtra("library",false);section=getIntent().getStringExtra("section");if(section==null)section="";browseRoute=getIntent().getStringExtra("browse_route");if(browseRoute==null)browseRoute="";if(state!=null){try{day=LocalDate.parse(state.getString("date"));}catch(Exception ignored){}library=state.getBoolean("library",library);section=state.getString("section",section);}if(!route.isEmpty())practiceTts=new android.speech.tts.TextToSpeech(this,result->{if(result==android.speech.tts.TextToSpeech.SUCCESS&&practiceTts!=null&&!isDestroyed()){try{android.speech.tts.Voice best=null;for(android.speech.tts.Voice voice:practiceTts.getVoices())if("de".equals(voice.getLocale().getLanguage())&&!voice.isNetworkConnectionRequired()&&(voice.getFeatures()==null||!voice.getFeatures().contains("notInstalled"))&&(best==null||voice.getQuality()>best.getQuality()))best=voice;if(best!=null)practiceTtsReady=practiceTts.setVoice(best)==android.speech.tts.TextToSpeech.SUCCESS;}catch(Exception ignored){practiceTtsReady=false;}}});render();}
    @Override protected void onSaveInstanceState(Bundle out){flush();out.putString("date",day.toString());out.putBoolean("library",library);out.putString("section",section);super.onSaveInstanceState(out);}
    @Override protected void onResume(){super.onResume();if(library&&!busy&&body!=null&&librarySnapshot!=null){invalidateInventory();render();}}
    @Override protected void onPause(){if(practiceTts!=null)practiceTts.stop();flush();SatzIntelligence.onHostPause(this);super.onPause();}
    @Override protected void onDestroy(){stopRequested=true;if(practiceTts!=null){practiceTts.stop();practiceTts.shutdown();practiceTts=null;}flush();SatzIntelligence.onHostDestroy(this);super.onDestroy();}
    private void flush(){if(pendingSave!=null){handler.removeCallbacks(pendingSave);Runnable r=pendingSave;pendingSave=null;r.run();}}
    private void err(Exception e){if(status!=null)status.setText("Fehler: "+(e.getMessage()==null?"Speichern / Verbindung prüfen":e.getMessage()));}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(6),0,dp(6));body.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button btn(LinearLayout parent,String title,Runnable run,boolean weight){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));LinearLayout.LayoutParams lp=weight?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(2),dp(2),dp(2));parent.addView(b,lp);b.setEnabled(!busy);b.setOnClickListener(v->run.run());return b;}
    private Button colorBtn(String title,int color,Runnable run){Button b=btn(body,title,run,false);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));b.setMinHeight(dp(55));return b;}
    private void subsection(String value){section=value;render();}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);body.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private void init(){ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(16),dp(16),dp(24));sc.addView(body);setContentView(sc);body.setFocusableInTouchMode(true);body.requestFocus();getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);draft=null;}
    private void navigate(LocalDate next){flush();day=next;render();}
    private void render(){if(isFinishing()||isDestroyed())return;flush();init();if(!route.isEmpty()){try{renderPractice();}catch(Exception e){text("Fehler: "+e.getMessage(),15,RED);}return;}LinearLayout bar=row();btn(bar,library&&!section.isEmpty()?"← Datenbank":"← Start",()->{if(library&&!section.isEmpty()){section="";browseRoute="";render();}else finish();},true);btn(bar,library?"Tagebuch":"Datenbank",()->{library=!library;section="";render();},true);text(library?"Meine Datenbank":"Mein Lerntagebuch · KI-Sprachtrainer",25,GOLD).setTypeface(null,Typeface.BOLD);status=text(busy?"KI prüft … Zwischenergebnisse werden gespeichert.":notice.isEmpty()?"Lokal gespeichert · Online nur auf Wunsch":notice,14,GREEN);if(busy&&library){Button pause=btn(body,"Nach aktuellem Paket pausieren",()->{stopRequested=true;status.setText("Pause nach diesem Paket …");},false);pause.setEnabled(true);}try{if(library)renderLibrary();else renderDiary();}catch(Exception e){err(e);}}
    @Override public void onBackPressed(){if(busy){stopRequested=true;progress("Pause nach diesem Paket …");return;}if(library&&!section.isEmpty()){section="";browseRoute="";render();}else super.onBackPressed();}
    private void renderPractice()throws Exception{
        LinearLayout options=new LinearLayout(this);options.setOrientation(LinearLayout.VERTICAL);options.setPadding(dp(12),0,dp(12),dp(8));
        LinearLayout header=row();btn(header,"← Lernbereich",this::finish,true);OwnMaterials.button(header,this,route,"KI_SATZ");btn(header,"⚙ Einstellungen",()->FocusOptions.show(this,"KI-Sätze · Einstellungen",options),true);
        text("KI-Sätze · Diktat / Nachschreiben",20,GOLD);
        String[] levels=route.equals("A1_A2")?new String[]{"A1","A2"}:route.equals("B1_B2")?new String[]{"B1","B2"}:new String[]{"B2 Beruf","C1","C2"};
        btn(options,practiceEstimated?"Nur KI-geprüfte Sätze":"Auch lokal geschätzte Sätze üben",()->{FocusOptions.close(options);practiceEstimated=!practiceEstimated;practiceIndex=0;practiceReveal=false;if(practiceTts!=null)practiceTts.stop();render();},false);
        if(practiceEstimated)text("Auch ungeprüfte lokale Niveauschätzungen; Sätze können Fehler enthalten.",13,GOLD);
        Button manageVoices=new Button(this);manageVoices.setText("Stimmen verwalten");options.addView(manageVoices);
        manageVoices.setOnClickListener(v->Listening.manage(this,practiceTts,()->{}));
        float[] rates={0.75f,1f,1.25f,1.5f,1.7f,2f};
        Spinner tempo=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"0,75×","1,00×","1,25×","1,50×","1,70×","2,00×"});tempo.setAdapter(adapter);tempo.setSelection(practiceTempo);options.addView(tempo);
        tempo.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){practiceTempo=pos;}});
        List<String> rows=store.practiceTexts(levels,40000,practiceEstimated);
        if(rows.isEmpty()){text("Noch keine Sätze dieser Auswahl. In der Datenbank lokal einstufen oder online prüfen lassen.",16,FG);return;}
        practiceIndex=Math.floorMod(practiceIndex,rows.size());String expected=rows.get(practiceIndex);text((practiceIndex+1)+" / "+rows.size()+" · "+String.join(" / ",levels),14,GOLD);
        LinearLayout nav=row();btn(nav,"← Satz",()->{if(practiceTts!=null)practiceTts.stop();practiceReveal=false;practiceIndex--;render();},true);btn(nav,"Weiter →",()->{if(practiceTts!=null)practiceTts.stop();practiceReveal=false;practiceIndex++;render();},true);
        btn(options,dictationMode?"Modus: Nachschreiben":"Modus: Diktat",()->{FocusOptions.close(options);dictationMode=!dictationMode;practiceReveal=false;if(practiceTts!=null)practiceTts.stop();render();},false);
        if(dictationMode)btn(options,"Lehrer · Schreibpausen",()->Listening.teacherDialog(this,null),false);
        if(dictationMode){LinearLayout play=row();btn(play,"▶ Satz hören",()->{if(practiceTtsReady&&practiceTts!=null){Listening.apply(this,practiceTts);practiceTts.setPitch(1f);practiceTts.setSpeechRate(rates[practiceTempo]);Listening.dictate(this,practiceTts,expected,android.speech.tts.TextToSpeech.QUEUE_FLUSH,"dm-ki-diktat");}else Toast.makeText(this,"Deutsche Offline-Stimme fehlt oder lädt noch.",Toast.LENGTH_LONG).show();},true);btn(play,"Stop",()->{if(practiceTts!=null)practiceTts.stop();},true);}
        if(!dictationMode)FocusOptions.prompt(this,text(expected,18,FG),"Vollständiger Satz",3);
        DigitalAnswer answer=new DigitalAnswer(body,this,"Eigene Antwort …",4);answer.bind(getSharedPreferences("dm_indexed_practice",MODE_PRIVATE),"satz_"+DigitalAnswer.id(expected),true);answer.configure("Schreibe den Satz",expected,1);
        // Keep the solution below the editable field, not above it.
        TextView target=text("",19,FG);TextView mark=text("",14,GREEN);
        if(dictationMode){target.setVisibility(View.GONE);mark.setVisibility(View.GONE);btn(body,"Lösung anzeigen / verbergen",()->{practiceReveal=!practiceReveal;target.setVisibility(practiceReveal?View.VISIBLE:View.GONE);mark.setVisibility(practiceReveal?View.VISIBLE:View.GONE);if(practiceReveal)paint(target,mark,expected,answer.value());},false);}else{target.setVisibility(View.GONE);mark.setVisibility(View.GONE);}
        answer.retry(()->{practiceReveal=false;if(dictationMode){target.setVisibility(View.GONE);mark.setVisibility(View.GONE);if(practiceTtsReady&&practiceTts!=null&&Listening.apply(this,practiceTts)){practiceTts.setSpeechRate(rates[practiceTempo]);Listening.dictate(this,practiceTts,expected,android.speech.tts.TextToSpeech.QUEUE_FLUSH,"dm-ki-retry");}}});answer.onChange(v->{if(dictationMode&&practiceReveal)paint(target,mark,expected,v);});
    }
    private void renderDiary()throws Exception{
        LinearLayout dates=row();btn(dates,"◀",()->navigate(day.minusDays(1)),true);btn(dates,"Heute",()->navigate(LocalDate.now()),true);btn(dates,"▶",()->navigate(day.plusDays(1)),true);
        btn(body,day.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY)),()->new DatePickerDialog(this,(v,y,m,d)->navigate(LocalDate.of(y,m+1,d)),day.getYear(),day.getMonthValue()-1,day.getDayOfMonth()).show(),false);
        text("Schreibe frei auf Deutsch. Notizen und Original bleiben erhalten.",15,FG);draft=new EditText(this);draft.setTextColor(FG);draft.setHintTextColor(0xffaebdcc);draft.setHint("Heute habe ich …");draft.setGravity(Gravity.TOP);FocusOptions.editor(draft,5);draft.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);draft.setText(store.text(day));draft.setEnabled(!busy);body.addView(draft,new LinearLayout.LayoutParams(-1,-2));
        final LocalDate date=day;draft.addTextChangedListener(watch(typed->{if(pendingSave!=null)handler.removeCallbacks(pendingSave);pendingSave=()->{try{store.text(date,typed);status.setText("Entwurf lokal gespeichert");}catch(Exception e){err(e);}};handler.postDelayed(pendingSave,250);}));
        LinearLayout controls=row();btn(controls,"Speichern",()->{flush();status.setText("Tag gespeichert");},true);btn(controls,"Gesamten Text prüfen · KI",()->{flush();consent(false,false);},true);
        btn(body,"Lernfortschritt anzeigen",()->{LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);for(StudyLevel l:StudyLevel.categories()){TextView heading=new TextView(this);heading.setText(l.shortTitle());heading.setTextColor(GOLD);panel.addView(heading);PlanProgressView.add(this,panel,l,day,true);}FocusOptions.show(this,"Lernfortschritt",panel);},false);
        List<JournalStore.FullReview> versions=store.fullReviews(day);
        text(JournalStore.sentences(store.text(day)).size()+" Sätze im Original · "+versions.size()+" gespeicherte Textprüfungen",16,GOLD);
        if(!versions.isEmpty()){
            JournalStore.FullReview v=versions.get(0);if(!v.original.equals(store.text(day)))text("Gespeicherte frühere Fassung · neue Änderungen noch nicht geprüft",15,GOLD);
            text("Originaltext · unverändert",18,GOLD);text(v.original,17,FG);
            text("Grammatik & Fehleranalyse",18,GOLD);text(v.explanation,16,FG);if(!v.approved&&!v.corrected.isEmpty())text("KI-Entwurf · noch nicht freigegeben\n"+v.corrected,16,GOLD);
            if(v.approved){text("Gesamter korrigierter Text · Nachschreiben",18,GOLD);TextView target=text("",20,FG);EditText input=new EditText(this);input.setTextColor(FG);input.setHintTextColor(0xffaebdcc);input.setHint("Gesamten Text nachschreiben …");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setText(v.typed);input.setEnabled(!busy);body.addView(input,new LinearLayout.LayoutParams(-1,-2));TextView mark=text("",13,GREEN);target.setText(v.corrected);
                java.util.function.Consumer<String> savePractice=value->{try{store.practiceFull(date,v.original,value);}catch(Exception e){err(e);}};
                btn(body,"Prüfen",()->{target.setVisibility(View.GONE);InlineEditor.check(input,v.corrected,1);InlineEditor.onAnswer(input,savePractice);},false);
                input.addTextChangedListener(watch(value->{if(!InlineEditor.active(input))savePractice.accept(value);}));}
            if(versions.size()>1)btn(body,"Frühere Textfassungen ("+(versions.size()-1)+")",()->{StringBuilder out=new StringBuilder();for(JournalStore.FullReview old:versions.subList(1,versions.size()))out.append("Original:\n").append(old.original).append("\n\nKorrektur:\n").append(old.corrected).append("\n\nAnalyse:\n").append(old.explanation).append("\n\nNachgeschrieben:\n").append(old.typed).append("\n──────────\n");new AlertDialog.Builder(this).setTitle("Gespeicherte Fassungen").setMessage(out).setPositiveButton("OK",null).show();},false);
        }
        List<JournalStore.Review> legacy=store.reviews(day);if(!legacy.isEmpty())btn(body,"Frühere Einzelkorrekturen ("+legacy.size()+")",()->{StringBuilder b=new StringBuilder();for(JournalStore.Review old:legacy)b.append(old.original).append("\n").append(old.corrected).append("\n").append(old.explanation).append("\n").append(old.typed).append("\n\n");new AlertDialog.Builder(this).setTitle("Einzelkorrekturen").setMessage(b).setPositiveButton("OK",null).show();},false);
        if(!busy)btn(body,"Alles speichern · Original + Korrektur + Grammatik",()->{flush();status.setText("Tag und alle Korrekturen lokal gespeichert.");},false);
        text("Journal sichern / zusammenführen",18,GOLD);
        btn(body,"Journal + Niveauindex exportieren (privat)",()->pick(EXPORT),false);btn(body,"Journal + Niveauindex zusammenführen",()->pick(IMPORT),false);
        if(!store.conflicts().isEmpty())btn(body,"Konflikte aus Backup ansehen",()->{try{showRows("Importierte Tagesentwürfe",store.conflicts(),0);}catch(Exception e){err(e);}},false);
    }
    private static TextWatcher watch(java.util.function.Consumer<String> action){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){action.accept(s.toString());}public void afterTextChanged(Editable s){}};}
    private void paint(TextView target,TextView mark,String expected,String typed){SpannableString s=new SpannableString(expected);int n=JournalStore.prefix(expected,typed);if(n>0)s.setSpan(new ForegroundColorSpan(GREEN),0,n,0);if(n<expected.length()&&typed.length()>n)s.setSpan(new ForegroundColorSpan(RED),n,n+1,0);target.setText(s);mark.setText(expected.equals(typed.replaceFirst("\\s+$", ""))?"✓ Genau nachgeschrieben · gespeichert":n+" / "+expected.length()+" Zeichen richtig"+(typed.length()>n?" · Fehler korrigieren":""));}
    private static final class AudioRow {final String key,title,text;final boolean audio,reviewed;final StudyLevel route;AudioRow(String k,String t,String s,boolean a,boolean v,StudyLevel l){key=k;title=t;text=s;audio=a;reviewed=v;route=l;}}
    private List<AudioRow> audioRows()throws Exception{List<AudioRow> out=new ArrayList<>();File root=new File(getFilesDir(),"diktat_library");File[] dirs=root.listFiles(f->f.isDirectory()&&f.getName().startsWith("pack_"));if(dirs==null)return out;SharedPreferences prefs=getSharedPreferences("diktat_v1",MODE_PRIVATE);for(File dir:dirs){File manifest=new File(dir,"manifest.json");if(!manifest.isFile())continue;if(manifest.length()>40L*1024*1024)throw new IOException("Manifest zu groß");JSONObject m=new JSONObject(new String(java.nio.file.Files.readAllBytes(manifest.toPath()),java.nio.charset.StandardCharsets.UTF_8));JSONArray rows=m.getJSONArray("tracks");for(int i=0;i<rows.length();i++){JSONObject j=rows.getJSONObject(i);String k=dir.getName()+"/"+j.getString("id");if(prefs.getBoolean("trash_"+k,false))continue;boolean a=!j.optBoolean("textOnly",false);String name=j.optString("audio");if(a&&(!name.matches("[A-Za-z0-9_.-]+\\.mp3")||!new File(dir,name).isFile()))continue;String t=m.getString("collection")+" · Track "+j.optInt("track")+" · "+j.optString("title");String text=j.optString("text","");if(text.trim().isEmpty()){JSONArray w=j.optJSONArray("words");if(w!=null){StringBuilder b=new StringBuilder();for(int z=0;z<w.length();z++)b.append(w.getString(z)).append(' ');text=b.toString();}}StudyLevel l=StudyLevel.parse(prefs.getString("level_"+k,"UNKNOWN"));if(l==StudyLevel.UNKNOWN&&!prefs.contains("level_"+k))l=StudyLevel.sourceLevel(t);out.add(new AudioRow(k,t,text,a,j.optBoolean("textReviewed",true)&&!text.trim().isEmpty(),l));}}return out;}
    private void restoreLevels(List<AudioRow> audio)throws Exception{
        Map<String,String> index=store.materialLevels();SharedPreferences p=getSharedPreferences("diktat_v1",MODE_PRIVATE);SharedPreferences.Editor ed=p.edit();
        for(AudioRow a:audio)if(a.route==StudyLevel.UNKNOWN&&!p.contains("level_"+a.key)){String level=JournalStore.route(index.getOrDefault(JournalStore.hash(a.key),"Offen"));if(!level.equals("UNKNOWN"))ed.putString("level_"+a.key,level);}
        ed.apply();
    }
    private List<String> allSources(SatzCorpus db,List<AudioRow> audio)throws Exception{LinkedHashMap<String,String> rows=new LinkedHashMap<>();try(Cursor c=db.getReadableDatabase().rawQuery("SELECT content FROM sentences ORDER BY k",null)){while(c.moveToNext()){String v=c.getString(0);rows.putIfAbsent(JournalStore.key(v),v);}}for(AudioRow a:audio)for(String v:JournalStore.sentences(a.text))rows.putIfAbsent(JournalStore.key(v),v);try(PersonalLibraryDatabase personal=new PersonalLibraryDatabase(this);Cursor c=personal.getAllMaterials()){int type=c.getColumnIndex("material_type"),content=c.getColumnIndex("content");while(c.moveToNext())if(!"word".equals(c.getString(type))){String s=c.getString(content);for(String v:JournalStore.sentences(s))rows.putIfAbsent(JournalStore.key(v),v);}}
        JSONArray entries=KnowledgeSyncEngine.snapshot(this).optJSONArray("entries");if(entries!=null)for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e==null)continue;String v=e.optString("example");if(!v.trim().isEmpty())rows.putIfAbsent(JournalStore.key(v),v);}
        for(String v:store.exerciseSources())rows.putIfAbsent(JournalStore.key(v),v);return new ArrayList<>(rows.values());}
    private void showRows(String title,List<String> values,int page){
        int pages=Math.max(1,(values.size()+49)/50),current=Math.max(0,Math.min(page,pages-1));String message=values.isEmpty()?"Noch keine Einträge.":String.join("\n\n",values.subList(current*50,Math.min(values.size(),current*50+50)));
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(title+" · "+values.size()+" · "+(current+1)+"/"+pages).setMessage(message).setPositiveButton("Schließen",null);
        if(current>0)b.setNegativeButton("←", (d,w)->showRows(title,values,current-1));if(current+1<pages)b.setNeutralButton("→",(d,w)->showRows(title,values,current+1));b.show();
    }
    private void browseLevel(String l){status.setText("Sätze laden …");INVENTORY.execute(()->{try{List<String> values=store.library(l,40000);runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())showRows(l,values,0);});}catch(Exception e){runOnUiThread(()->err(e));}});}
    private void renderLibrary()throws Exception{
        final LibrarySnapshot snap=librarySnapshot;final List<AudioRow> audio=snap==null?Collections.emptyList():snap.audio;
        Map<String,Integer> counts=snap==null?Collections.emptyMap():snap.counts;
        if(snap==null){text("Bestand wird im Hintergrund geladen …",15,GOLD);if(!busy)refreshInventory();}

        if(section.isEmpty()){
            text("GESAMTBESTAND · "+counts.getOrDefault("Gesamt",0)+" unterschiedliche Sätze",23,GREEN);
            text(counts.getOrDefault("Nicht geprüft",0)+" noch ungeprüft · "+audio.size()+" Audio-/Textmaterialien",15,FG);
            colorBtn("Gesamtbestand · Niveaus & Materialien",0xff22694f,()->subsection("sentences"));
            colorBtn("KI · Niveauanalyse",0xff245e91,()->subsection("analysis"));
            colorBtn("Online-Wortschatz & Offline-Lexikon",0xff765299,()->subsection("vocabulary"));
            colorBtn("Datensicherung · private Dateien",0xff865735,()->subsection("backup"));
        }
        if(section.equals("sentences")){
            text("Gesamtbestand · "+counts.getOrDefault("Gesamt",0)+" unterschiedliche Sätze",22,GREEN);
            text("Noch nicht eingestuft: "+counts.getOrDefault("Nicht geprüft",0)+" · Offen: "+counts.getOrDefault("Offen",0),15,GOLD);if(snap!=null)text(snap.estimated+" Sätze lokal geschätzt (keine Grammatikprüfung).",14,GOLD);
            for(StudyLevel l:StudyLevel.categories()){
                if(!browseRoute.isEmpty()&&!browseRoute.equals(l.name()))continue;
                String[] levels=l==StudyLevel.A1_A2?new String[]{"A1","A2"}:l==StudyLevel.B1_B2?new String[]{"B1","B2"}:new String[]{"B2 Beruf","C1","C2"};
                int count=0;for(String level:levels)count+=counts.getOrDefault(level,0);
                text(l.title,19,GOLD);text(count+" eingestufte Sätze · "+audio.stream().filter(x->x.route==l).count()+" Tracks",15,FG);
                for(String level:levels)colorBtn(level+" · "+counts.getOrDefault(level,0)+" Sätze",l.accent(),()->browseLevel(level));
                btn(body,"Audio / Texte",()->{List<String> v=new ArrayList<>();for(AudioRow x:audio)if(x.route==l)v.add(x.title);showRows("Audio / Texte",v,0);},false);
                String[] labels={"Wortschatz","Grammatik","Satzbau"};for(int i=0;i<labels.length;i++){final int type=i;btn(body,labels[i],()->{List<String> v=new ArrayList<>();for(String[] card:ExerciseTools.append(this,SharedStudy.cards(type,l.name()),l.name(),new String[]{"WORDS","GRAMMAR","SENTENCE"}[type]))v.add(String.join("\n",card));showRows(labels[type],v,0);},false);}
            }
            if(browseRoute.isEmpty()){btn(body,"Offene Sätze · "+counts.getOrDefault("Offen",0),()->browseLevel("Offen"),false);btn(body,"Offene Tracks · "+audio.stream().filter(x->x.route==StudyLevel.UNKNOWN).count(),()->{List<String> v=new ArrayList<>();for(AudioRow x:audio)if(x.route==StudyLevel.UNKNOWN)v.add(x.title);showRows("Offene Tracks",v,0);},false);}
            btn(body,"Bestand neu zählen",()->{invalidateInventory();render();},false);
        }
        if(section.equals("analysis")){
            text("Niveauanalyse · lokal oder KI",22,GOLD);
            colorBtn("Offline · alle Sätze jetzt nach Niveau sortieren",0xff22694f,()->runAI("local_sentences"));
            colorBtn("Offline · Audio / Texte nach Niveau sortieren",0xff22694f,()->runAI("local_material"));
            text("Offline ist eine Schätzung, keine sprachliche Freigabe. Die Originaldaten bleiben unverändert.",14,GOLD);
            if(snap!=null)text(snap.estimated+" Sätze / "+snap.estimatedAudio+" Tracks lokal geschätzt · "+audio.stream().filter(x->x.route==StudyLevel.UNKNOWN&&x.text.trim().isEmpty()).count()+" offene Tracks ohne Text",14,FG);
            text(counts.getOrDefault("Nicht geprüft",0)+" Sätze noch nicht eingestuft · "+counts.getOrDefault("Offen",0)+" offen",16,FG);
            for(StudyLevel l:StudyLevel.assignments())text(l.shortTitle()+": "+audio.stream().filter(x->x.route==l).count()+" Tracks",15,FG);
            colorBtn("Alle ungeprüften Sätze prüfen / fortsetzen",0xff245e91,()->consent("classify"));
            btn(body,"Unsichere Sätze erneut prüfen",()->consent("retry"),false);
            colorBtn("Alle Audio-/Textniveaus zuordnen / fortsetzen",0xff245e91,()->consent("material"));
            btn(body,"Offene Tracks erneut prüfen",()->consent("material_retry"),false);
            text("Nur geprüfte, vorhandene Transkripte. Unsichere Ergebnisse bleiben offen. Originalaudio und manuelle Niveaus bleiben erhalten.",14,FG);
            text("Fehlerprofil · bisherige Einzelkorrekturen",18,GOLD);
            Map<String,Integer> errors=snap==null?Collections.emptyMap():snap.errors;if(errors.isEmpty())text("Noch keine bestätigten Fehler.",15,FG);else for(Map.Entry<String,Integer> e:errors.entrySet())text(e.getKey()+": "+e.getValue(),15,FG);
        }
        if(section.equals("vocabulary")){
            JSONObject lex=KnowledgeSyncEngine.snapshot(this);JSONArray entries=lex.optJSONArray("entries");
            text("Online-Wortschatz · B2 / C1",22,GOLD);text((entries==null?0:entries.length())+" Wörter · letztes Update: "+lex.optString("last_run","—")+" · neu: "+lex.optInt("last_added"),15,FG);
            colorBtn("Wörter aktualisieren / automatische Updates",0xff765299,()->startActivity(new Intent(this,KnowledgeSyncActivity.class)));
            colorBtn("KI · neue Beispiele erzeugen und einordnen",0xff765299,()->consent("vocab"));
            for(String l:new String[]{"B2","C1"})btn(body,l+" Wörter & Quellen",()->{List<String> values=new ArrayList<>();if(entries!=null)for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e!=null&&l.equals(e.optString("level")))values.add(e.optString("term")+" · "+e.optString("wortart")+"\n"+e.optString("kurzbedeutung")+"\n"+e.optString("example")+"\n"+e.optString("source_url")+" · "+e.optString("license"));}showRows(l+" Wörter & Quellen",values,0);},false);
            btn(body,"KI-Beispielsätze ansehen",()->{try{List<String> values=store.library("Alle",40000);values.removeIf(v->!v.contains("KI geprüft · Wortschatz:"));showRows("KI-Beispielsätze",values,0);}catch(Exception e){err(e);}},false);
        }
        if(section.equals("backup")){
            text("Datensicherung · private Dateien",22,GOLD);
            text("Journal + Niveauindex im Lerntagebuch. Audio, Lexikon und Materialbackup getrennt.",15,FG);
            colorBtn("Audio & Vollbackup",0xff865735,()->startActivity(new Intent(this,FullBackupActivity.class)));
            btn(body,"Lexikon sichern / zusammenführen",()->startActivity(new Intent(this,KnowledgeSyncActivity.class)),false);
            btn(body,"Altbestand · eigene Materialien ansehen",()->startActivity(new Intent(this,PersonalLibraryActivity.class)),false);
        }
        if(section.equals("analysis")||section.isEmpty())btn(body,"Groq API-Schlüssel einstellen",()->keyDialog(null),false);
    }
    private void keyDialog(Runnable next){EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setHint("gsk_…");new AlertDialog.Builder(this).setTitle("Groq API-Schlüssel").setMessage("Der Schlüssel wird lokal verschlüsselt gespeichert, nie exportiert. Leer lassen und speichern zum Entfernen.").setView(input).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",(d,w)->{try{SatzKeyStore.save(this,input.getText().toString().trim());if(next!=null)next.run();}catch(Exception e){err(e);}}).show();}
    private void progress(String message){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&status!=null)status.setText(message);});}
    private void consent(boolean archive,boolean material){consent(archive?(material?"material":"classify"):"check");}
    private void consent(String action){if(busy)return;flush();String description=action.equals("check")?"Der gesamte aktuelle Tagesentwurf (max. 8000 Zeichen)":action.startsWith("material")?"Alle geeigneten unzugeordneten Transkriptausschnitte (kein Audio)":action.equals("vocab")?"Öffentliche Wörter und Beispielkandidaten (keine Tagebuchtexte)":"Alle noch zu prüfenden Sätze der Bibliothek in Paketen zu 12";
        new AlertDialog.Builder(this).setTitle("Online-KI nutzen?").setMessage(description+" werden an Groq gesendet. Nur Inhalte senden, die du weitergeben darfst. Zwei Modelle prüfen; CEFR bleibt eine Schätzung. Je nach API-Tarif können Kosten entstehen. Pausieren und später fortsetzen ist möglich.").setNegativeButton("Abbrechen",null).setPositiveButton("Jetzt prüfen",(d,w)->runAI(action)).show();}
    private void runAI(String action){if(busy)return;final String key;if(action.startsWith("local_"))key="";else{try{key=SatzKeyStore.load(this);}catch(Exception e){err(e);return;}if(key.isEmpty()){keyDialog(()->consent(action));return;}}
        flush();stopRequested=false;busy=true;render();final LocalDate date=day;SatzCorpus.IO.execute(()->{int done=0;String msg;
        try(SatzCorpus db=new SatzCorpus(this)){
            if(action.equals("local_sentences")){progress("Offline · Sätze werden gesammelt und eingestuft …");List<String> source=allSources(db,audioRows());if(!stopRequested)done=store.estimateAll(source);msg=done+" Sätze lokal eingestuft. Schätzungen sind keine Grammatikprüfung.";}
            else if(action.equals("local_material")){
                progress("Offline · Transkripte werden eingestuft …");restoreLevels(audioRows());SharedPreferences p=getSharedPreferences("diktat_v1",MODE_PRIVATE);
                Map<String,String> estimates=new LinkedHashMap<>();
                for(AudioRow a:audioRows()){if(stopRequested)break;if(a.route!=StudyLevel.UNKNOWN||p.contains("level_"+a.key)||a.text.trim().isEmpty())continue;String level=com.deutschmeister.core.LevelEstimate.material(a.text);if(!"Offen".equals(level))estimates.put(a.key,level);}
                done=store.putMaterialEstimates(estimates);restoreLevels(audioRows());msg=done+" Tracks lokal eingestuft · ohne ausreichenden Text bleiben offen.";
            }
            else if(action.equals("check")){String original=store.text(date);JournalStore.FullReview v=JournalAI.checkText(key,original,this::progress);store.putFull(date,v);if(v.approved){List<SatzCorpus.Source> additions=new ArrayList<>();for(String s:JournalStore.sentences(v.corrected))if(s.length()<=3000)additions.add(new SatzCorpus.Source(s,"KI-Tagebuch · Gesamttext",SatzCorpus.AI));db.ingestChecked(additions);}msg=v.approved?"Gesamter Text geprüft und gespeichert.":"Text gespeichert · KI-Prüfung nicht freigegeben.";}
            else if(action.startsWith("material")){
                restoreLevels(audioRows());List<AudioRow> candidates=new ArrayList<>();Map<String,String> previous=store.materialLevels();
                for(AudioRow a:audioRows())if(a.route==StudyLevel.UNKNOWN&&a.reviewed&&!a.text.trim().isEmpty()&&(action.equals("material_retry")||!previous.containsKey(JournalStore.hash(a.key))))candidates.add(a);
                SharedPreferences prefs=getSharedPreferences("diktat_v1",MODE_PRIVATE);int processed=0;
                for(int from=0;from<candidates.size()&&!stopRequested;from+=3){List<AudioRow> batch=candidates.subList(from,Math.min(from+3,candidates.size()));progress("Audio-Niveau · "+processed+" / "+candidates.size()+" Texte geprüft …");List<String> texts=new ArrayList<>();for(AudioRow a:batch)texts.add(JournalStore.excerpt(a.text));List<String> levels=JournalAI.classifyBatch(key,texts,true);
                    for(int i=0;i<batch.size();i++){AudioRow a=batch.get(i);if(StudyLevel.parse(prefs.getString("level_"+a.key,"UNKNOWN"))==StudyLevel.UNKNOWN){store.putMaterialLevel(a.key,levels.get(i));String l=JournalStore.route(levels.get(i));if(!l.equals("UNKNOWN")){prefs.edit().putString("level_"+a.key,l).apply();done++;}}processed++;}}
                msg=done+" Tracks zugeordnet · "+processed+" / "+candidates.size()+" geprüft · unsichere bleiben offen.";
            }else if(action.equals("vocab")){
                JSONArray entries=KnowledgeSyncEngine.snapshot(this).optJSONArray("entries");Set<String> seen=store.vocabularyTerms();List<JSONObject> terms=new ArrayList<>();
                if(entries!=null)for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e!=null&&Arrays.asList("B2","C1").contains(e.optString("level"))&&!e.optString("term").trim().isEmpty()&&seen.add(JournalStore.key(e.optString("term"))))terms.add(e);}
                int checked=0;for(JSONObject e:terms){if(stopRequested)break;String term=e.optString("term");progress("Wortschatz · "+checked+" / "+terms.size()+" · "+term);String[] v=JournalAI.vocabularyExample(key,term,e.optString("level"));if(v.length==2){store.classify(v[0],v[1],"KI geprüft · Wortschatz: "+term);done++;}checked++;}
                msg=done+" neue geprüfte Beispielsätze · "+checked+" / "+terms.size()+" Wörter geprüft.";
            }else{
                Set<String> seen=store.classifiedKeys(!action.equals("retry"));List<String> candidates=new ArrayList<>();List<String> source=allSources(db,audioRows());if(action.equals("retry"))source.addAll(store.uncertainTexts());for(String s:source)if(s.length()<=3000&&!JournalStore.key(s).trim().isEmpty()&&seen.add(JournalStore.key(s)))candidates.add(s);
                for(int i=0;i<candidates.size()&&!stopRequested;i+=12){List<String> batch=candidates.subList(i,Math.min(i+12,candidates.size()));progress("Satzbestand · "+i+" / "+candidates.size()+" geprüft …");List<String> levels=JournalAI.classifyBatch(key,batch,false);store.classifyBatch(batch,levels,"Altbibliothek");done+=batch.size();}
                msg=done+" / "+candidates.size()+" Sätze gespeichert.";
            }
        }catch(Exception e){msg=done+" gespeichert · "+(e.getMessage()==null?"KI nicht verfügbar":e.getMessage())+" · Fortsetzen möglich.";}
        final String result=msg+(stopRequested?" · Pausiert.":"");runOnUiThread(()->{busy=false;if(!isFinishing()&&!isDestroyed()){notice=result;librarySnapshot=null;render();status.setText(result);}});});}
    private void pick(int code){Intent i=new Intent(code==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);i.setType(code==EXPORT?"application/octet-stream":"*/*");i.addCategory(Intent.CATEGORY_OPENABLE);if(code==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister-Journal.properties");startActivityForResult(i,code);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(SatzIntelligence.onVoiceResult(this,request,result,data))return;if(result!=RESULT_OK||data==null||data.getData()==null)return;try{flush();if(request==EXPORT){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Datei nicht verfügbar");store.exportTo(out);}status.setText("Private Sicherung exportiert.");}else if(request==IMPORT){int n;try(InputStream in=getContentResolver().openInputStream(data.getData())){if(in==null)throw new IOException("Datei nicht verfügbar");n=store.importFrom(in);}librarySnapshot=null;render();status.setText(n+" Felder ergänzt · bestehende Entwürfe behalten.");}}catch(Exception e){err(e);}}
}
