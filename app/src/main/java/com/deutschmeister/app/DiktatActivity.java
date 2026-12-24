package com.deutschmeister.app;

import android.app.Activity;
import com.deutschmeister.core.DictationText;
import com.deutschmeister.core.AudioBounds;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Personal audio library. No TELC content is shipped with the app. */
public class DiktatActivity extends Activity {
    private static final int PICK=7201, BG=0xff121923, FG=0xfff0f3f8, SUB=0xffaebdcc, GOLD=0xffffc76b;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ArrayList<Track> tracks=new ArrayList<>(), trashedTracks=new ArrayList<>();
    private String skipOnceKey="";
    private com.deutschmeister.core.StudyLevel learningRoute=com.deutschmeister.core.StudyLevel.BERUF;
    private boolean scopedLearning;
    private com.deutschmeister.core.StudyLevel levelFilter=com.deutschmeister.core.StudyLevel.ALL;
    private boolean reloadAfterRestore=false;
    private int[] lineNumbers=new int[0];
    private int audioPadding=500;
    private boolean spellNumbers=true;
    private final ArrayList<int[]> chunks=new ArrayList<>();
    private SharedPreferences prefs;
    private File library;
    private UniversalImport universal;
    private LinearLayout root;
    private Spinner trackPick,modePick,speedPick,repeatPick,chunkPick,pausePick,betweenPick,textPick,pitchPick,continuePick,paddingPick,numbersPick;
    private TextView status,transcript,progress,warning,importStatus;
    private ProgressBar bar;
    private ScrollView transcriptScroll;
    private TextView trackNumber, homeStatus, sessionStatus, sessionTitle, timer;
    private LinearLayout homePanel, sessionPanel, sessionContent, digitalPanel, homeDraftHolder;
    private boolean focusAudioLayout;
    private TextView digitalCount, transcriptHeading,digitalResult;private Button digitalCheck,digitalKi,digitalRetry;
    private EditText digitalInput;
    private Button digitalToggle;
    private boolean digitalVisible=true, loadingDraft=false, listeningModule=false;
    private String currentDraftKey="";
    private boolean sessionOpen=false, followText=true;
    private TelefonTraining telefonTraining;
    private SchreibenTraining schreibenTraining;
    private LernplanTraining lernplanTraining;
    private GuidedLernplan guided;
    private TextView guidedTimer;
    private Button guidedNext,guidedBack,diktatStop;

    private int repeatCursor=0, paintedRepeat=0, audioPosition=0;
    private static final int[] REP_COLORS={FG,0xff69df91,0xffff7979,0xff7ac9ff,0xffffc76b};
    private boolean fullTextShown=false;
    private boolean syncing=false; private Thread syncThread; private Button syncBtn;
    private Button startBtn,pauseBtn,nextBtn,prevBtn,repeatBtn,showBtn,importBtn;
    private Track track;
    private MediaPlayer mp;
    private TextToSpeech tts;
    private boolean ttsReady=false, running=false, waiting=false, paused=false, finished=false, destroyed=false, importing=false;
    private int token=0, index=0, repetitions=0, visible=0, resumeAt=-1;
    private String utterance="";
    private boolean ttsSpeaking=false;
    private long waitUntil=0, remainingWait=0;
    private Runnable waitAction;
    private int mode=0, reveal=2, chunkSize=4, repeats=2, pauseMs=5000, betweenMs=2000;
    private float speed=.75f, pitch=1f;
    private boolean auto=true,onceOnly,reviewOnly,draggingPlayer;
    private SeekBar playerBar;
    private static final float[] SPEEDS={.5f,.6f,.75f,.85f,1f,1.15f,1.25f,1.5f,1.7f,1.85f,2f};
    private static final int[] SIZES={2,3,4,5,8,0}, PAUSES={3,5,8,10,15,20,30}, BETWEEN={0,1,2,3,5};
    private static final float[] PITCHES={.85f,1f,1.15f};
    private static class Track {
        final String key, title; String text, alignment; final File audio; final int duration; String[] words; final boolean hasOfficialText, textOnly, textReviewed; int[][] times; int coverage=0;
        Track(String collection,File dir,JSONObject j)throws Exception{
            key=dir.getName()+"/"+j.getString("id");
            title=collection.replaceFirst(" · [0-9a-f]{16}$","")+" · Track "+String.format(Locale.ROOT,"%03d",j.getInt("track"))+" · "+j.optString("title","").replace("Kein Hörtext im Original-PDF","Audio · ASR-Transkript");
            text=j.optString("text",""); alignment=j.optString("alignment","none");
            String name=j.getString("audio"); textOnly=j.optBoolean("textOnly",false);
            if(textOnly?!name.isEmpty():!name.matches("[A-Za-z0-9_.-]+\\.mp3"))throw new IOException("Ungültiger Audio-Dateiname");
            audio=textOnly?null:new File(dir,name);duration=j.optInt("durationMs",0);
            JSONArray w=j.optJSONArray("words"), t=j.optJSONArray("timings");
            int n=w==null?0:w.length();words=new String[n];times=new int[n][2];
            for(int i=0;i<n;i++){words[i]=w.getString(i);if(t!=null&&i<t.length()){JSONArray x=t.getJSONArray(i);times[i][0]=x.getInt(0);times[i][1]=x.getInt(1);}}
            hasOfficialText=n>0; textReviewed=hasOfficialText&&j.optBoolean("textReviewed",true);
            if(textOnly){if(n==0||text.trim().isEmpty()||duration!=0)throw new IOException("Text-Track ungültig");return;}
            if(hasOfficialText){DiktatAlignment.Result cached=DiktatAlignment.load(audio,text,n,duration);if(cached!=null)applyAlignment(cached);}
            else {DiktatAlignment.Generated generated=DiktatAlignment.loadGenerated(audio,duration);if(generated!=null)applyGenerated(generated);}
        }
        void applyAlignment(DiktatAlignment.Result r){times=r.times;coverage=r.coverage;alignment="local-asr";}
        void applyGenerated(DiktatAlignment.Generated g){text=g.text;words=g.words;times=g.times;coverage=0;alignment="generated-asr";}
        boolean aligned(){return "local-asr".equals(alignment)||"verified".equals(alignment)||"generated-asr".equals(alignment);}
        boolean hasTiming(){return words.length>0&&times[words.length-1][1]>0;}
        boolean available(){return textOnly?words.length>0:audio.isFile()&&audio.length()>0;}
        public String toString(){return title;}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("diktat_v1",MODE_PRIVATE);if(!prefs.getBoolean("v3_live_default",false))prefs.edit().putInt("reveal",0).putBoolean("v3_live_default",true).apply();if(!prefs.getBoolean("v5_sentence_default",false)){
            SharedPreferences.Editor e=prefs.edit();
            if(prefs.getInt("mode",0)==0)e.putInt("mode",1).putInt("chunk",5);
            e.putBoolean("v5_sentence_default",true).apply();
        }String requested=getIntent().getStringExtra("dm_level");if(requested!=null&&!requested.equals("ALL")){scopedLearning=true;learningRoute=com.deutschmeister.core.StudyLevel.route(requested);levelFilter=learningRoute;}listeningModule="listen".equals(getIntent().getStringExtra("dm_module"));library=new File(getFilesDir(),"diktat_library");library.mkdirs();build();loadLibrary();guided=new GuidedLernplan(this);
        tts=new TextToSpeech(this,result->{if(destroyed)return;if(result==TextToSpeech.SUCCESS){int lang=tts.setLanguage(Locale.GERMANY);ttsReady=lang>=TextToSpeech.LANG_AVAILABLE;chooseOfflineVoice();} });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){h.post(()->{if(!destroyed&&id.equals(utterance)&&running&&!paused){ttsSpeaking=false;onPartEnd();}});}
            @Override public void onError(String id){h.post(()->{if(Listening.belongs(id,utterance))fail("Sprachausgabe fehlgeschlagen. Deutsche Offline-Stimme prüfen.");});}
            @Override public void onRangeStart(String id,int start,int end,int frame){h.post(()->{if(id.equals(utterance)&&running&&!paused&&reveal==0&&index<chunks.size()){int[] c=chunks.get(index);String part=join(c[0],c[1]);int upto=Math.min(end,part.length());int count=part.substring(0,upto).trim().split("\\s+").length;repeatCursor=Math.max(repeatCursor,Math.min(c[1],c[0]+count));visible=Math.max(visible,repeatCursor);if(track.hasTiming()&&repeatCursor>0)updateTimer(track.times[repeatCursor-1][1]);renderText();}});}
        });
        String module=getIntent().getStringExtra("dm_module");listeningModule="listen".equals(module);
        if(module==null&&guided.hasPlan()||"plan".equals(module))h.post(()->{if(!destroyed&&!isFinishing())guidedShowPlan();});
        else if(module!=null&&!module.equals("audio"))h.post(()->{if(destroyed||isFinishing())return;switch(module){case "materials":OwnMaterials.choose(this,learningRoute.name());break;case "para":guided.openFreeParaphrase();break;case "pro":guided.openFreeParaphrase(true);break;case "forum":openSchreibenTraining(0);break;case "complaint":openSchreibenTraining(1);break;case "present":openSchreibenTraining(2);break;case "phone":case "name":case "number":getSharedPreferences("telefon_training_v1",MODE_PRIVATE).edit().putInt("mode",module.equals("name")?1:module.equals("number")?2:0).apply();openTelefonTraining();break;case "listen":modePick.setSelection(0);repeatPick.setSelection(0);textPick.setSelection(2);break;case "words":case "grammar":case "sentence":guidedShowPlan();lernplanTraining.openFreeCard(module.equals("words")?LernplanEngine.Kind.WORDS:module.equals("grammar")?LernplanEngine.Kind.GRAMMAR:LernplanEngine.Kind.SENTENCE);break;}});
    }
    private void chooseOfflineVoice(){ttsReady=tts!=null&&Listening.apply(this,tts);}
    void cardAudio(LinearLayout view,String phrase){
        Button play=new Button(this);play.setText("▶ Anhören");view.addView(play);
        play.setOnClickListener(v->{if(tts!=null&&Listening.apply(this,tts))
            Listening.dictate(this,tts,phrase,TextToSpeech.QUEUE_FLUSH,"card");});
        Button manage=new Button(this);manage.setText("Stimmen verwalten");view.addView(manage);
        manage.setOnClickListener(v->Listening.manage(this,tts,this::chooseOfflineVoice));
        Button tempo=new Button(this);tempo.setText("Sprechtempo");view.addView(tempo);
        tempo.setOnClickListener(v->Listening.tempo(this));
    }
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));root.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
    private Button button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff263649));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(3),0,dp(3));root.addView(b,p);b.setOnClickListener(v->r.run());return b;}
    private Spinner spinner(String name,String[] opts,String key,int def){label(name,14,SUB);Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,opts){@Override public View getView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getView(p,v,g);t.setTextColor(FG);t.setPadding(dp(6),dp(10),dp(6),dp(10));return t;}};a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(Math.max(0,Math.min(opts.length-1,prefs.getInt(key,def))));root.addView(s,new LinearLayout.LayoutParams(-1,-2));s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){prefs.edit().putInt(key,pos).apply();}});return s;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);root.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private Button compact(LinearLayout r,String text,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff263649));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);r.addView(b,p);b.setOnClickListener(v->action.run());return b;}
    private void moveTrack(int delta){if((guided!=null&&guided.ownsDiktat())||importing||syncing||tracks.isEmpty())return;int pos=tracks.indexOf(track);int dest=Math.max(0,Math.min(tracks.size()-1,pos+delta));if(dest!=pos)trackPick.setSelection(dest);}
    private void build(){
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);shell.setPadding(dp(12),dp(8),dp(12),dp(8));setContentView(shell);shell.setFocusableInTouchMode(true);shell.requestFocus();
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});shell.requestApplyInsets();
        homePanel=new LinearLayout(this);homePanel.setOrientation(LinearLayout.VERTICAL);shell.addView(homePanel,new LinearLayout.LayoutParams(-1,0,1));
        ScrollView homeScroll=new ScrollView(this);homeScroll.setFillViewport(true);homePanel.addView(homeScroll,new LinearLayout.LayoutParams(-1,-1));root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);homeScroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        focusAudioLayout=!"manage".equals(getIntent().getStringExtra("dm_module"));
        LinearLayout top=row();compact(top,"← Lernbereich",()->{if(!importing)finish();});
        if(focusAudioLayout)OwnMaterials.button(top,this,learningRoute.name(),listeningModule?"HOEREN":"DIKTAT");
        Button focusConfig=focusAudioLayout?compact(top,"⚙ Einstellungen",()->{}):null;
        if(focusAudioLayout && scopedLearning && isAudioPage())
            button(learningRoute==com.deutschmeister.core.StudyLevel.BERUF?"Tracks · löschen / Papierkorb":"Tracks · verschieben / löschen / Papierkorb",this::showTrackMenu);
        if(focusAudioLayout)button("Meine Übungen · Bibliothek",()->OwnMaterials.open(this,learningRoute.name(),listeningModule?"HOEREN":"DIKTAT",true));
        if(!focusAudioLayout)importBtn=compact(top,"+ Material importieren",this::pickFile);
        label("manage".equals(getIntent().getStringExtra("dm_module"))?"Audio-Bibliothek · Verwaltung":listeningModule?"Hören · "+learningRoute.shortTitle():focusAudioLayout?"Diktat · "+learningRoute.shortTitle():"Diktat · Audio-Bibliothek",21,GOLD).setTypeface(null,Typeface.BOLD);if(!focusAudioLayout)importStatus=label("PDF / TXT / MP3 / Material-ZIP importieren",12,SUB);
        if(!focusAudioLayout&&!scopedLearning)button("Niveau filtern / alle Tracks",this::chooseLevelFilter);else if(!focusAudioLayout)label(learningRoute.title,15,GOLD);trackNumber=label("Noch keine Tracks",14,GOLD);trackNumber.setMaxLines(2);trackPick=new Spinner(this);root.addView(trackPick,new LinearLayout.LayoutParams(-1,-2));
        trackPick.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){if(pos<tracks.size()&&track!=tracks.get(pos)){stop();track=tracks.get(pos);prefs.edit().putString(lastTrackKey(),track.key).apply();resetText();}}});
        LinearLayout nav=row();compact(nav,"◀ Track",()->moveTrack(-1));
        if(focusAudioLayout)startBtn=compact(nav,"▶ Start",this::startSession);
        compact(nav,"Track ▶",()->moveTrack(1));Button config=focusAudioLayout?focusConfig:compact(nav,"⚙ Optionen",()->{});
        if(!focusAudioLayout){
            button("Themenstatus · Audio",this::showGuidedTrackStatus);
            button("Audio verwalten · Papierkorb",this::showTrackMenu);
            warning=label("",12,GOLD);
            syncBtn=button("↻ Audio synchronisieren (offline)",()->requestSync(false));
        }
        LinearLayout outer=root;LinearLayout settings=new LinearLayout(this);settings.setOrientation(LinearLayout.VERTICAL);settings.setPadding(dp(16),dp(4),dp(16),dp(10));root=settings;
        if(focusAudioLayout){
            if(!scopedLearning){
                button("Lernplan · Kalender",()->{FocusOptions.close(settings);openLernplan();});
                button("B1–B2 · Umformulierungen",()->{FocusOptions.close(settings);if(!importing&&!syncing&&guided!=null)guided.openFreeParaphrase();});
                button("B2–B2 Beruf · Synonyme",()->{FocusOptions.close(settings);if(!importing&&!syncing&&guided!=null)guided.openFreeParaphrase(true);});
                button("Neue Sätze importieren",()->{FocusOptions.close(settings);if(!importing&&!syncing)ParaphraseLibrary.chooseImport(this);});
                button("Lernfortschritt exportieren",()->{FocusOptions.close(settings);if(!importing&&!syncing)ParaphraseLibrary.chooseExport(this);});
                button("DeutschMeister AI · Chat & Satzbibliothek",()->{FocusOptions.close(settings);SatzIntelligence.open(this,"");});
                button("Telefonnotizen · Namen und Nummern",()->{FocusOptions.close(settings);openTelefonTraining();});
                button("Forumsbeitrag",()->{FocusOptions.close(settings);openSchreibenTraining(0);});
                button("Beschwerde",()->{FocusOptions.close(settings);openSchreibenTraining(1);});
                button("Präsentation",()->{FocusOptions.close(settings);openSchreibenTraining(2);});
            }
            if(!scopedLearning)button("Niveau filtern / alle Tracks",()->{FocusOptions.close(settings);chooseLevelFilter();});
            importBtn=button("+ Material importieren",this::pickFile);
            importStatus=label("PDF / TXT / MP3 / Material-ZIP importieren",12,SUB);
            button("Themenstatus · Audio",this::showGuidedTrackStatus);
            button("Audio verwalten · Papierkorb",this::showTrackMenu);
            warning=label("",12,GOLD);
            syncBtn=button("↻ Audio synchronisieren (offline)",()->requestSync(false));
        }
        modePick=spinner("Stimme / Modus",new String[]{"Original · ganzer Track (Wiederholung des gesamten Tracks)","Original · Diktat (Sätze / Fragmente)","Lehrer · deutsche Offline-Stimme"},"mode",1);
        button("Lehrer · Schreibpausen",()->Listening.teacherDialog(this,()->{
            modePick.setSelection(2);chunkPick.setSelection(5);
        }));
        button("Stimmen verwalten · Lehrer",()->Listening.manage(this,tts,this::chooseOfflineVoice));
        speedPick=spinner("Geschwindigkeit",new String[]{"0,50×","0,60×","0,75×","0,85×","1,00×","1,15×","1,25×","1,50×","1,70×","1,85×","2,00×"},"speed",2);
        repeatPick=spinner("Anzahl der Redewiederholungen pro Satz / Fragment (im Track-Modus: ganzer Track)",new String[]{"1×","2×","3×","4×","5×"},"repeat",1);
        chunkPick=spinner("Fragmentlänge (Fragment / Lehrer)",new String[]{"2 Wörter","3 Wörter","4 Wörter","5 Wörter","8 Wörter","Ganze Sätze"},"chunk",5);
        betweenPick=spinner("Pause zwischen Wiederholungen",new String[]{"0 s","1 s","2 s","3 s","5 s"},"between",2);
        pausePick=spinner("Schreibpause nach Fragment / Track",new String[]{"3 s","5 s","8 s","10 s","15 s","20 s","30 s"},"pause",1);
        textPick=spinner("Transkription",new String[]{"Live · Wort für Wort (Original: Zeitmarken)","Nach dem Fragment","Erst am Ende"},"reveal",0);
        paddingPick=spinner("Original-Audio · Sicherheitspuffer",new String[]{"200 ms · kurz","500 ms · normal","900 ms · mehr Kontext"},"audio_padding",1);
        numbersPick=spinner("Zahlen in der Korrektur",new String[]{"Ausschreiben, wenn eindeutig","Originalschreibweise"},"spell_numbers",0);
        pitchPick=spinner("Tonhöhe (nur Lehrer-Stimme)",new String[]{"Tiefer","Normal","Höher"},"pitch",1);
        continuePick=spinner("Fortsetzung",new String[]{"Automatisch","Manuell · Weiter drücken"},"auto",1);
        root=outer;
        config.setOnClickListener(v->{if(syncing)return;if(running&&!paused)togglePause();FocusOptions.show(this,"Audio · Einstellungen",settings);});
        if(!focusAudioLayout)startBtn=button("▶ Diktat starten",this::startSession);
        if(focusAudioLayout){
            homeDraftHolder=new LinearLayout(this);homeDraftHolder.setOrientation(LinearLayout.VERTICAL);
            root.addView(homeDraftHolder,new LinearLayout.LayoutParams(-1,-2));
        }else label("Im Diktatmodus wird jeder Satz / jedes Fragment vollständig wiederholt, bevor es weitergeht. Im ganzen Track-Modus wird die gesamte Aufnahme wiederholt.",13,SUB);
        homeStatus=label("Bitte Lernpaket importieren.",13,SUB);status=homeStatus;homeStatus.setMaxLines(3);
        LinearLayout homeContent=root;
        sessionPanel=new LinearLayout(this);sessionPanel.setOrientation(LinearLayout.VERTICAL);shell.addView(sessionPanel,new LinearLayout.LayoutParams(-1,0,1));
        ScrollView sessionScroll=new ScrollView(this);sessionScroll.setFillViewport(true);sessionPanel.addView(sessionScroll,new LinearLayout.LayoutParams(-1,0,1));
        sessionContent=new LinearLayout(this);sessionContent.setOrientation(LinearLayout.VERTICAL);sessionScroll.addView(sessionContent,new ScrollView.LayoutParams(-1,-2));root=sessionContent;
        sessionTitle=label("Diktat",18,GOLD);sessionTitle.setTypeface(null,Typeface.BOLD);sessionTitle.setMaxLines(2);
        LinearLayout timing=row();timer=new TextView(this);timer.setTextSize(13);timer.setTextColor(FG);timing.addView(timer,new LinearLayout.LayoutParams(0,-2,1));
        progress=new TextView(this);progress.setTextSize(13);progress.setTextColor(GOLD);progress.setMaxLines(2);timing.addView(progress,new LinearLayout.LayoutParams(0,-2,1));
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);root.addView(bar,new LinearLayout.LayoutParams(-1,dp(6)));
        playerBar=new SeekBar(this);
        root.addView(playerBar,new LinearLayout.LayoutParams(-1,-2));
        playerBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){draggingPlayer=true;if(running&&!paused)togglePause();}
            public void onStopTrackingTouch(SeekBar s){draggingPlayer=false;seekPlayer(s.getProgress());}
            public void onProgressChanged(SeekBar s,int pos,boolean user){
                if(user&&!draggingPlayer)seekPlayer(pos);
            }
        });
        LinearLayout play=row();pauseBtn=compact(play,"Ⅱ Pause",this::pauseOrContinue);diktatStop=compact(play,"■ Stop / Zurück",()->{if(guided!=null&&guided.ownsDiktat()&&running)pauseOrContinue();else exitSessionScreen();});
        LinearLayout tools=row();compact(tools,"↶ Satz",()->jump(-1));repeatBtn=compact(tools,"↻ Noch einmal",()->jump(0));nextBtn=compact(tools,"Weiter ▶",()->jump(1));digitalToggle=compact(row(),"Hörtext ▾",this::digitalDictation);
        // Keep the transport above the scrolling editor when the keyboard opens.
        if(getResources().getConfiguration().orientation!=android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            int slot=0;
            for(View control:new View[]{timing,playerBar,play,tools}){
                sessionContent.removeView(control);
                sessionPanel.addView(control,slot++,new LinearLayout.LayoutParams(-1,-2));
            }
        }
        sessionStatus=label("",12,SUB);sessionStatus.setMaxLines(2);
        guidedTimer=label("",14,GOLD);guidedTimer.setVisibility(View.GONE);
        transcriptHeading=label("Eigene Mitschrift",15,GOLD);transcriptHeading.setTypeface(null,Typeface.BOLD);
        digitalPanel=new LinearLayout(this);digitalPanel.setOrientation(LinearLayout.VERTICAL);root.addView(digitalPanel,new LinearLayout.LayoutParams(-1,-2));
        digitalInput=new EditText(this);digitalInput.setTextColor(FG);digitalInput.setHintTextColor(SUB);digitalInput.setTextSize(17);digitalInput.setGravity(android.view.Gravity.TOP);digitalInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);digitalInput.setHint("Hier auf Deutsch schreiben …");int pad=dp(10);android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();surface.setColor(0xff182532);surface.setCornerRadius(pad);surface.setStroke(dp(1),0xff52677a);digitalInput.setBackground(surface);digitalInput.setPadding(pad,pad,pad,pad);FocusOptions.editor(digitalInput,2);digitalPanel.addView(digitalInput,new LinearLayout.LayoutParams(-1,-2));
        digitalCount=new TextView(this);digitalCount.setTextColor(SUB);digitalPanel.addView(digitalCount);digitalResult=new TextView(this);digitalResult.setTextSize(15);digitalResult.setTextIsSelectable(true);digitalPanel.addView(digitalResult);
        LinearLayout answerActions=new LinearLayout(this);answerActions.setOrientation(LinearLayout.HORIZONTAL);digitalPanel.addView(answerActions,new LinearLayout.LayoutParams(-1,-2));digitalCheck=new Button(this);OwnMaterials.tint(digitalCheck,"prüfen");digitalCheck.setAllCaps(false);digitalCheck.setText("Prüfen");answerActions.addView(digitalCheck,new LinearLayout.LayoutParams(0,-2,1));digitalCheck.setOnClickListener(v->showDigitalFeedback());
        digitalKi=new Button(this);OwnMaterials.tint(digitalKi,"prüfen");digitalKi.setAllCaps(false);digitalKi.setText("KI-Korrektur");answerActions.addView(digitalKi,new LinearLayout.LayoutParams(0,-2,1));digitalKi.setOnClickListener(v->{if(track!=null){String selectedKey=currentDraftKey;ExerciseTools.review(this,"Notiere die relevanten Informationen aus dem Hörtext.",DictationText.format(track.words,spellNumbers,false),InlineEditor.answer(digitalInput),digitalResult,()->selectedKey.equals(currentDraftKey)?InlineEditor.answer(digitalInput):"");}});
        digitalRetry=new Button(this);OwnMaterials.tint(digitalRetry,"prüfen");digitalRetry.setText("↻ Wiederholen");digitalRetry.setAllCaps(false);digitalPanel.addView(digitalRetry,1);digitalRetry.setVisibility(View.GONE);
        digitalRetry.setOnClickListener(v->{if(track==null||importing||syncing)return;
            getSharedPreferences("digital_diktat_v1",MODE_PRIVATE).edit().putString("previous_"+currentDraftKey,InlineEditor.answer(digitalInput)).apply();
            InlineEditor.reset(digitalInput);digitalInput.setText("");digitalResult.setText("");startSession();});
        digitalCheck.setVisibility(View.GONE);digitalKi.setVisibility(View.GONE);
        digitalInput.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(!InlineEditor.active(digitalInput))saveDigitalDraft(s.toString());}public void afterTextChanged(android.text.Editable s){}});
        digitalPanel.setVisibility(View.GONE);sessionPanel.setFocusableInTouchMode(true);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        transcriptScroll=new ScrollView(this);transcriptScroll.setFillViewport(true);transcriptScroll.setVerticalScrollBarEnabled(true);root.addView(transcriptScroll,new LinearLayout.LayoutParams(-1,dp(200)));transcriptScroll.setMinimumHeight(dp(100));
        transcript=new TextView(this);transcript.setTextSize(22);transcript.setTextColor(FG);transcript.setLineSpacing(dp(4),1.12f);transcript.setPadding(dp(3),dp(6),dp(3),dp(16));transcript.setTextIsSelectable(true);transcriptScroll.addView(transcript,new ScrollView.LayoutParams(-1,-2));
        transcriptScroll.setOnTouchListener((v,event)->{if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)followText=false;return false;});
        transcriptScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(!transcriptScroll.canScrollVertically(1))followText=true;});
        guidedNext=button("Fertig – Weiter",()->{if(guided!=null)guided.confirm();});guidedNext.setVisibility(View.GONE);
        guidedBack=button("← Lernplan",()->{if(guided!=null&&guided.ownsDiktat()){if(running&&!paused)togglePause();guided.returnToPlan();}else exitSessionScreen();});guidedBack.setVisibility(View.GONE);
        sessionPanel.setVisibility(View.GONE);root=homeContent;if(focusAudioLayout)placeDraftAtHome();
    }
    private void placeDraftAtHome(){
        if(!focusAudioLayout||homeDraftHolder==null||digitalPanel==null)return;
        if(digitalPanel.getParent()!=homeDraftHolder){((android.view.ViewGroup)digitalPanel.getParent()).removeView(digitalPanel);homeDraftHolder.addView(digitalPanel,new LinearLayout.LayoutParams(-1,-2));}
        digitalInput.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        digitalInput.setHint(isListening()?"Eigene Antwort / Notizen …":"Eigene Mitschrift …");
        digitalPanel.setVisibility(View.VISIBLE);digitalInput.setEnabled(track!=null);if(track==null){digitalInput.setHint("Zuerst einen Track auswählen / Material importieren");loadingDraft=true;digitalInput.setText("");loadingDraft=false;digitalCount.setText("Kein aktiver Track");digitalResult.setText("");}updateDigitalChecks();
    }
    private void placeDraftInSession(){
        if(digitalPanel.getParent()!=sessionContent){((android.view.ViewGroup)digitalPanel.getParent()).removeView(digitalPanel);int position=sessionContent.indexOfChild(transcriptScroll);sessionContent.addView(digitalPanel,position,new LinearLayout.LayoutParams(-1,-2));}
        digitalInput.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));digitalInput.setEnabled(true);digitalInput.setHint(isListening()?"Eigene Antwort / Notizen …":"Eigene Mitschrift …");
    }
    private boolean isListening(){return listeningModule||(guided!=null&&guided.owns(LernplanEngine.Kind.DTB));}
    private void saveDigitalDraft(String value){
        if(loadingDraft||currentDraftKey.isEmpty())return;
        getSharedPreferences("digital_diktat_v1",MODE_PRIVATE).edit().putString(currentDraftKey,value).apply();
        refreshDraftCount();if(digitalResult!=null)digitalResult.setText("");
    }
    private void refreshDraftCount(){String value=InlineEditor.answer(digitalInput).trim();digitalCount.setText((value.isEmpty()?0:value.split("\\s+").length)+" Wörter · lokal gespeichert");}
    private void loadDraft(){InlineEditor.reset(digitalInput);currentDraftKey=(isListening()?"listen_":"draft_")+track.key;loadingDraft=true;SharedPreferences saved=getSharedPreferences("digital_diktat_v1",MODE_PRIVATE);digitalInput.setText(saved.getString(currentDraftKey,""));loadingDraft=false;refreshDraftCount();digitalResult.setText("");updateDigitalChecks();}
    private void updateDigitalChecks(){if(digitalCheck==null)return;boolean ready=track!=null&&track.words.length>0;digitalRetry.setVisibility(track!=null&&finished?View.VISIBLE:View.GONE);digitalCheck.setVisibility(ready?View.VISIBLE:View.GONE);digitalKi.setVisibility(ready&&isListening()&&track.textReviewed?View.VISIBLE:View.GONE);}
    private void showDigitalFeedback(){if(track==null||track.words.length==0)return;if(!track.textReviewed){digitalResult.setTextColor(GOLD);digitalResult.setText("Ungeprüftes Transkript · keine sichere Bewertung.");return;}String expected=DictationText.format(track.words,spellNumbers,false);digitalResult.setText("");setDigitalVisible(true);InlineEditor.check(digitalInput,expected,isListening()?0:1);InlineEditor.onAnswer(digitalInput,this::saveDigitalDraft);}
    private void setDigitalVisible(boolean visible){updateDigitalChecks();digitalVisible=visible;digitalPanel.setVisibility(View.VISIBLE);transcriptScroll.setVisibility(visible?View.GONE:View.VISIBLE);transcriptHeading.setText(isListening()?"Eigene Antwort / Notizen":"Eigene Mitschrift");digitalToggle.setText(visible?"Text ▾":"Text ▴");}
    private void digitalDictation(){if(track!=null)setDigitalVisible(!digitalVisible);}
    private void openSessionScreen(){
        onceOnly=false;reviewOnly=false;draggingPlayer=false;
        playerBar.setMax(mode==0?Math.max(1,track.duration):chunks.size()-1);
        playerBar.setProgress(0);
        playerBar.setContentDescription(mode==0?"Audioposition":"Satz auswählen");
        repeatBtn.setText(mode==0?"↻ Track":"↻ Noch einmal");
        nextBtn.setVisibility(mode==0?View.GONE:View.VISIBLE);
        boolean g=guided!=null&&guided.ownsDiktat();guidedTimer.setVisibility(g?View.VISIBLE:View.GONE);guidedBack.setVisibility(g?View.VISIBLE:View.GONE);guidedNext.setVisibility(View.GONE);diktatStop.setText(g?"■ Pause":"■ Stop / Zurück");if(g)guided.attachLabel(guidedTimer);sessionOpen=true;placeDraftInSession();homePanel.setVisibility(View.GONE);sessionPanel.setVisibility(View.VISIBLE);status=sessionStatus;sessionTitle.setText("Track "+(tracks.indexOf(track)+1)+" / "+tracks.size()+" · "+(isListening()?"Hören":"Diktat"));sessionStatus.setText("");if(track.textOnly)sessionTitle.setText("Track "+(tracks.indexOf(track)+1)+" / "+tracks.size()+" · Lehrer-Stimme (TTS)"+(track.textReviewed?"":" · Text ungeprüft"));else if(!track.textReviewed&&track.words.length>0)sessionTitle.setText("Track "+(tracks.indexOf(track)+1)+" / "+tracks.size()+" · Text ungeprüft");pauseBtn.setText("Ⅱ Pause");followText=true;transcript.setTextIsSelectable(false);transcriptScroll.scrollTo(0,0);loadDraft();setDigitalVisible(true);sessionPanel.requestFocus();}
    private void exitSessionScreen(){if(guided!=null&&guided.ownsDiktat()){if(running&&!paused)togglePause();guided.returnToPlan();return;}stop();sessionOpen=false;sessionPanel.setVisibility(View.GONE);homePanel.setVisibility(View.VISIBLE);status=homeStatus;placeDraftAtHome();status.setText("Bereit · Start oder nächsten Track wählen.");}
    private void pauseOrContinue(){if(!running)return;if(paused&&mode==2&&!ttsReady){status.setText("Deutsche Stimme wird vorbereitet. Bitte erneut versuchen.");return;}if(waiting&&waitAction==null){paused=false;waiting=false;if(index==chunks.size()-1)complete();else advance();return;}togglePause();pauseBtn.setText(paused?"▶ Weiter":"Ⅱ Pause");if(guided!=null&&guided.ownsDiktat()){if(paused)guided.pauseClock();else guided.startClock();captureGuided();}}
    @Override public void onBackPressed(){if(importing){Toast.makeText(this,"Import läuft.",Toast.LENGTH_SHORT).show();return;}if(sessionOpen){exitSessionScreen();return;}if(guided!=null&&guided.ownsDiktat()){guided.returnToPlan();return;}super.onBackPressed();}
    private static String clock(int ms){int seconds=(int)Math.ceil(Math.max(0,ms)/1000.0);return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);}
    private void updateTimer(int position){if(mode==0&&!draggingPlayer)playerBar.setProgress(position);audioPosition=Math.max(0,Math.min(track.duration,position));String value=track.textOnly?"Lehrer-Stimme · kein Original-Audio":(mode==2?"Original-Audio (Referenz)":"Audio verbleibend")+"  "+clock(track.duration-audioPosition)+" / "+clock(track.duration);if(!value.contentEquals(timer.getText()))timer.setText(value);}
    private void openLernplan(){if(importing||syncing){homeStatus.setText("Bitte Import / Synchronisierung beenden.");return;}if(guided!=null)guided.leave();guidedShowPlan();}
    private DwDialog dw;
    private void openDw(boolean timed){
        dw=new DwDialog(this,timed?guided:null);
        dw.open(false);
    }
    void launchLernplan(LernplanEngine.Kind kind){
        if(kind==LernplanEngine.Kind.DIKTAT && learningRoute==com.deutschmeister.core.StudyLevel.BERUF){
            openDw(guided.ownsDiktat());
        }else launchLocal(kind);
    }
    private void launchLocal(LernplanEngine.Kind kind){
        if(kind==LernplanEngine.Kind.PARAPHRASE||kind==LernplanEngine.Kind.PROFESSIONAL){guided.openFreeParaphrase(kind==LernplanEngine.Kind.PROFESSIONAL);return;}
        if(importing||syncing)return;
        switch(kind){
            case NAME: case PHONE: case NOTES:
                getSharedPreferences("telefon_training_v1",MODE_PRIVATE).edit().putInt("mode",kind==LernplanEngine.Kind.NAME?1:kind==LernplanEngine.Kind.PHONE?2:0).apply();openTelefonTraining();return;
            case FORUM: case COMPLAINT: case PRESENT:
                int cat=kind==LernplanEngine.Kind.FORUM?0:kind==LernplanEngine.Kind.COMPLAINT?1:2;
                SharedPreferences wp=getSharedPreferences("schreiben_training_v1",MODE_PRIVATE);SharedPreferences lp=getSharedPreferences(LernplanTraining.STORE,MODE_PRIVATE);
                String key=SchreibenMaterial.KEYS[cat], today=java.time.LocalDate.now().toString();
                if(guided.ownsWriting(cat)){int best=guided.snapshot().optInt("selected",-1);if(best<0||best>=SchreibenMaterial.DATA[cat].length){best=0;for(int i=1;i<SchreibenMaterial.DATA[cat].length;i++)if(wp.getInt(key+"_attempts_"+i,0)<wp.getInt(key+"_attempts_"+best,0))best=i;}wp.edit().putInt(key+"_index",best).apply();}
                else if(!today.equals(lp.getString("choice_"+key,""))){int best=0;for(int i=1;i<SchreibenMaterial.DATA[cat].length;i++)if(wp.getInt(key+"_attempts_"+i,0)<wp.getInt(key+"_attempts_"+best,0))best=i;wp.edit().putInt(key+"_index",best).apply();lp.edit().putString("choice_"+key,today).apply();}
                openSchreibenTraining(cat);return;
            case DIKTAT: case DTB:
                if(reloadAfterRestore){reloadAfterRestore=false;loadLibrary();}
                boolean dtb=kind==LernplanEngine.Kind.DTB;int pos=-1,best=Integer.MAX_VALUE;
                for(int i=0;i<tracks.size();i++){Track t=tracks.get(i);boolean isDtb=t.title.startsWith("Prüfungstraining");if((dtb&&!isDtb)||(dtb&&t.textOnly)||!t.textReviewed||t.words.length<(learningRoute==com.deutschmeister.core.StudyLevel.A1_A2?3:15)||excluded(t)||!planEligible(t)||t.key.equals(skipOnceKey))continue;int n=prefs.getInt("sessions_"+t.key,0);if(n<best){best=n;pos=i;}}
                if(guided.ownsDiktat()){String saved=guided.snapshot().optString("track","");if(!saved.isEmpty()){for(int i=0;i<tracks.size();i++)if(tracks.get(i).key.equals(saved)&&!excluded(tracks.get(i))&&planEligible(tracks.get(i))&&!saved.equals(skipOnceKey)){pos=i;break;}}}skipOnceKey="";
                if(pos<0){if(guided.ownsDiktat()){guided.returnToPlan();new AlertDialog.Builder(this).setTitle("Lernmaterial fehlt").setMessage(dtb?"Bitte DTB B2-Lernpaket importieren.":"Kein passender aktiver Track. Bitte unter Bibliothek Material diesem Lernbereich zuordnen.").setPositiveButton("OK",null).show();return;}homeStatus.setText(dtb?"DTB B2-Lernpaket importieren oder Track selbst auswählen.":"Original-Lernpaket importieren oder Track selbst auswählen.");return;}
                stop();track=tracks.get(pos);trackPick.setSelection(pos);prefs.edit().putString(lastTrackKey(),track.key).apply();resetText();
                if(track.textOnly){modePick.setSelection(2);chunkPick.setSelection(5);textPick.setSelection(2);}else if(dtb){modePick.setSelection(0);repeatPick.setSelection(0);textPick.setSelection(2);}else{modePick.setSelection(1);chunkPick.setSelection(5);textPick.setSelection(2);}
                homeStatus.setText(dtb?"Lernplan: DTB-Track · einmal hören, Text erst am Ende. Start drücken.":"Lernplan: Satzdiktat · Text erst am Ende. Optionen prüfen und Start drücken.");if(guided.ownsDiktat()){trackPick.setEnabled(false);startBtn.setText(focusAudioLayout?"▶ Start":"▶ Lernplan-Diktat starten");if(!restoreGuidedDiktat()){captureGuided();ScrollView sc=(ScrollView)homePanel.getChildAt(0);sc.post(()->sc.scrollTo(0,0));}}return;
            default:return;
        }
    }
    private void openTelefonTraining(){if(importing||syncing){homeStatus.setText("Bitte Import / Synchronisierung beenden.");return;}stop();if(telefonTraining!=null)telefonTraining.close();telefonTraining=new TelefonTraining(this);}
    private void openSchreibenTraining(int category){if(importing||syncing){homeStatus.setText("Bitte Import / Synchronisierung beenden.");return;}stop();if(telefonTraining!=null)telefonTraining.close();if(schreibenTraining!=null)schreibenTraining.close();schreibenTraining=new SchreibenTraining(this,category);}
    private void pickFile(){
        if(importing||syncing)return;stop();universal=new UniversalImport(this);
        new AlertDialog.Builder(this).setTitle("Material importieren")
            .setItems(new String[]{"PDF / TXT · mit oder ohne MP3","MP3-Dateien ohne Hörtext","Text einfügen","DeutschMeister Material-ZIP"},(d,w)->{
                if(w==0)universal.chooseDocument();else if(w==1)universal.chooseAudio();else if(w==2)universal.paste();else oldZipPicker();
            }).setNegativeButton("Abbrechen",null).show();
    }
    private void oldZipPicker(){new AlertDialog.Builder(this).setTitle("Lernpaket importieren")
        .setMessage("DeutschMeister-Lernpaket (ZIP mit manifest.json) auswählen. Nicht die Update-ZIP.")
        .setPositiveButton("Datei auswählen",(d,w)->openPicker(false))
        .setNeutralButton("Alternativer Dateimanager",(d,w)->openPicker(true))
        .setNegativeButton("Abbrechen",null).show();}
    void universalBusy(boolean busy,String message){importing=busy;importBtn.setEnabled(!busy);startBtn.setEnabled(!busy);trackPick.setEnabled(!busy);syncBtn.setEnabled(!busy&&track!=null&&!track.textOnly);importStatus.setText(message);status.setText(message);}
    void universalError(String message){importError(message);}
    void universalDone(String message){universalBusy(false,message);loadLibrary();importStatus.setText(message);new AlertDialog.Builder(this).setTitle("Import erfolgreich").setMessage(message).setPositiveButton("OK",null).show();}
    private void openPicker(boolean alternative){
        Intent i=new Intent(alternative?Intent.ACTION_GET_CONTENT:Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(i,PICK);}catch(Exception e){importError("Dateiauswahl konnte nicht geöffnet werden: "+e.getMessage());}
    }
    private void importError(String message){
        importStatus.setText("Import fehlgeschlagen: "+message);status.setText("Import fehlgeschlagen: "+message);
        new AlertDialog.Builder(this).setTitle("Import fehlgeschlagen").setMessage(message).setPositiveButton("OK",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(ParaphraseLibrary.result(this,request,result,data))return;
        if(SatzIntelligence.onVoiceResult(this,request,result,data))return;
        if(request==UniversalImport.DOC||request==UniversalImport.AUDIO){if(universal==null){importError("Import nach App-Neustart bitte erneut beginnen.");return;}universal.result(request,result,data);return;}
        if(request!=PICK)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){importStatus.setText("Keine Datei ausgewählt. Bitte erneut versuchen.");return;}
        final Uri uri=data.getData();
        importing=true;importBtn.setEnabled(false);startBtn.setEnabled(false);
        importStatus.setText("ZIP wird gelesen und geprüft …");
        new Thread(()->{
            String error=null;
            try{importPack(uri);}catch(Exception e){android.util.Log.e("DiktatImport","Import failed",e);error=e.getMessage();if(error==null)error=e.toString();}
            final String msg=error;
            // Separate from the playback handler: Stop/Pause must not cancel import completion.
            runOnUiThread(()->{
                if(destroyed||isFinishing())return;
                importing=false;importBtn.setEnabled(true);startBtn.setEnabled(true);
                if(msg!=null){importError(msg);return;}
                loadLibrary();
                if(tracks.isEmpty()){importError("Das Paket wurde gespeichert, aber keine Tracks konnten geladen werden.");return;}
                importStatus.setText("✓ Import fertig · "+tracks.size()+" Tracks in der Bibliothek");
                status.setText("Import fertig. Track auswählen.");
                new AlertDialog.Builder(this).setTitle("Import erfolgreich").setMessage(tracks.size()+" Tracks in der Bibliothek. Track auswählen und Diktat starten.").setPositiveButton("OK",null).show();
            });
        },"DiktatImport").start();
    }
    private void importPack(Uri uri)throws Exception{
        File tmp=new File(library,"tmp_"+UUID.randomUUID());if(!tmp.mkdir())throw new IOException("Speicher nicht verfügbar");
        File archive=new File(tmp,"download.zip");boolean done=false;
        final long limit=600L*1024*1024;
        try{
            byte[] buf=new byte[32768];long total=0;
            try(InputStream raw=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(archive)){
                if(raw==null)throw new IOException("Datei nicht lesbar");int n;
                while((n=raw.read(buf))!=-1){total+=n;if(total>limit)throw new IOException("ZIP zu groß");out.write(buf,0,n);}
            }
            if(total==0)throw new IOException("Datei ist leer. Material-ZIP erneut herunterladen.");
            try(ZipFile zip=new ZipFile(archive)){
                ZipEntry manifest=null;String prefix="";Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();String name=e.getName();
                    if(!e.isDirectory()&&(name.equals("manifest.json")||name.endsWith("/manifest.json"))){
                        if(manifest!=null)throw new IOException("Mehrere manifest.json gefunden");manifest=e;prefix=name.substring(0,name.length()-"manifest.json".length());
                    }
                }
                if(manifest==null)throw new IOException("manifest.json fehlt. Bitte das DeutschMeister-Material-ZIP auswählen, nicht TELC-Original oder Update-ZIP.");
                entries=zip.entries();HashSet<String> seen=new HashSet<>();total=0;
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();String path=e.getName();if(e.isDirectory()||!path.startsWith(prefix))continue;
                    String name=path.substring(prefix.length());
                    if(!name.equals("manifest.json")&&!name.matches("[A-Za-z0-9_.-]+[.]mp3"))continue;
                    if(!seen.add(name)||seen.size()>501)throw new IOException("Doppelte Datei oder zu viele Dateien: "+name);
                    try(InputStream in=zip.getInputStream(e);OutputStream out=new FileOutputStream(new File(tmp,name))){int n;while((n=in.read(buf))!=-1){total+=n;if(total>limit)throw new IOException("Lernpaket zu groß");out.write(buf,0,n);}}
                }
            }catch(ZipException e){throw new IOException("ZIP beschädigt oder falscher Dateityp: "+e.getMessage(),e);}
            if(!archive.delete())throw new IOException("Temporäre ZIP konnte nicht gelöscht werden");
            JSONObject m=readJson(new File(tmp,"manifest.json"));if(m.getInt("format")!=1)throw new IOException("Unbekanntes Format");
            JSONArray rows=m.getJSONArray("tracks");if(rows.length()==0||rows.length()>500)throw new IOException("Keine Tracks");
            Set<String> keys=new HashSet<>();for(int i=0;i<rows.length();i++){Track t=new Track(m.getString("collection"),tmp,rows.getJSONObject(i));if(!t.available()||!keys.add(t.key))throw new IOException("Audio fehlt oder doppelte Track-ID: "+t.title);}
            String name="pack_"+UUID.nameUUIDFromBytes(m.getString("collection").getBytes(StandardCharsets.UTF_8));
            File dest=new File(library,name),backup=new File(library,"tmp_backup_"+UUID.randomUUID());
            if(dest.exists()&&!dest.renameTo(backup))throw new IOException("Altes Paket kann nicht gesichert werden");
            if(!tmp.renameTo(dest)){if(backup.exists())backup.renameTo(dest);throw new IOException("Paket kann nicht gespeichert werden");}
            done=true;delete(backup);
        }finally{if(!done)delete(tmp);}
    }
    private static void delete(File f){if(f==null||!f.exists())return;if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)delete(x);}f.delete();}
    private static JSONObject readJson(File f)throws Exception{if(!f.isFile()||f.length()>40L*1024*1024)throw new IOException("manifest.json fehlt / zu groß");try(InputStream in=new FileInputStream(f);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)o.write(b,0,n);return new JSONObject(o.toString("UTF-8"));}}
    private void indexSentences(){ArrayList<SatzCorpus.Source> sources=new ArrayList<>();for(Track t:tracks)if(t.text!=null&&!t.text.trim().isEmpty())sources.add(new SatzCorpus.Source(t.text,t.title,t.textReviewed?SatzCorpus.ORIGINAL:SatzCorpus.ASR));for(int i=0;i<SchreibenMaterial.DATA.length;i++)for(SchreibenMaterial.Entry e:SchreibenMaterial.DATA[i])sources.add(new SatzCorpus.Source(e.text,SchreibenMaterial.TITLES[i]+" · "+e.title,SatzCorpus.MODEL));SatzCorpus.queue(this,sources);}
    private String lastTrackKey(){return scopedLearning&&learningRoute!=com.deutschmeister.core.StudyLevel.BERUF?"lastTrack_"+learningRoute.name():"lastTrack";}
    private com.deutschmeister.core.StudyLevel level(Track t){String saved=prefs.getString("level_"+t.key,"UNKNOWN");com.deutschmeister.core.StudyLevel l=com.deutschmeister.core.StudyLevel.parse(saved);if(l==com.deutschmeister.core.StudyLevel.UNKNOWN&&!prefs.contains("level_"+t.key))return com.deutschmeister.core.StudyLevel.sourceLevel(t.title);return l;}
    private void chooseLevelFilter(){if(importing||syncing||sessionOpen||guided!=null&&guided.ownsDiktat())return;final com.deutschmeister.core.StudyLevel[] levels=com.deutschmeister.core.StudyLevel.values();String[] labels=new String[levels.length];for(int i=0;i<levels.length;i++)labels[i]=levels[i].title;new AlertDialog.Builder(this).setTitle("Audio-Niveau filtern").setItems(labels,(d,w)->{levelFilter=levels[w];loadLibrary();}).setNegativeButton("Abbrechen",null).show();}
    private void assignLevel(Track selected){if(guided!=null&&guided.ownsDiktat()){Toast.makeText(this,"Niveau bitte in der Bibliothek ändern.",Toast.LENGTH_SHORT).show();return;}final com.deutschmeister.core.StudyLevel[] levels=com.deutschmeister.core.StudyLevel.assignments();String[] labels=new String[levels.length];for(int i=0;i<levels.length;i++)labels[i]=levels[i].title;new AlertDialog.Builder(this).setTitle("Niveau zuordnen · "+level(selected).title).setItems(labels,(d,w)->{prefs.edit().putString("level_"+selected.key,levels[w].name()).apply();Toast.makeText(this,levels[w].title,Toast.LENGTH_SHORT).show();if(!sessionOpen&&(guided==null||!guided.ownsDiktat()))loadLibrary();}).setNegativeButton("Abbrechen",null).show();}
    private boolean excluded(Track t){return prefs.getBoolean("easy_"+t.key,false);}
    private boolean trashed(Track t){return prefs.getBoolean("trash_"+t.key,false);}
    private boolean isAudioPage(){
        String module=getIntent().getStringExtra("dm_module");
        return "audio".equals(module)||"listen".equals(module);
    }
    private void assignModule(Track selected){
        String[] names={"Diktat","Hören","Beide Module"};
        new AlertDialog.Builder(this).setTitle(selected.title).setItems(names,(dialog,i)->{
            prefs.edit().putString("module_"+selected.key,new String[]{"audio","listen","both"}[i]).apply();
            loadLibrary();
            Toast.makeText(this,names[i],Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Abbrechen",null).show();
    }
    private void showTrackMenu(){if(importing||syncing)return;if(running&&!paused)pauseOrContinue();final Track selected=track;
        if(selected==null){showTrash();return;}
        String[] items={"Überspringen · nächster Track",excluded(selected)?"Wieder im Lernplan verwenden":"Zu einfach · aus Lernplan ausschließen","Audio löschen · in Papierkorb","Papierkorb öffnen","Niveau zuordnen","Verschieben · Diktat / Hören"};
        if(learningRoute==com.deutschmeister.core.StudyLevel.BERUF)items=java.util.Arrays.copyOf(items,5);
        new AlertDialog.Builder(this).setTitle(selected.title).setItems(items,(d,w)->{if(w==0)changeTrack(selected,false,false);else if(w==1){if(excluded(selected)){prefs.edit().remove("easy_"+selected.key).apply();Toast.makeText(this,"Wieder im Lernplan verfügbar",Toast.LENGTH_SHORT).show();if(!sessionOpen&&(guided==null||!guided.ownsDiktat())){loadLibrary();}}else changeTrack(selected,true,false);}else if(w==2)new AlertDialog.Builder(this).setTitle("Audio entfernen?").setMessage("Der Track wird aus der aktiven Bibliothek und dem Lernplan entfernt. Im Papierkorb kann er wiederhergestellt werden. Audio-Datei und Lernhistorie bleiben erhalten.").setPositiveButton("Entfernen",(x,y)->changeTrack(selected,false,true)).setNegativeButton("Abbrechen",null).show();else if(w==3)showTrash();else if(w==4)assignLevel(selected);
        else if(sessionOpen||(guided!=null&&guided.ownsDiktat()))Toast.makeText(this,"Bitte zuerst die Sitzung beenden.",Toast.LENGTH_SHORT).show();
        else assignModule(selected);}).setNegativeButton("Schließen",null).show();}
    private void showTrash(){if(trashedTracks.isEmpty()){new AlertDialog.Builder(this).setTitle("Papierkorb").setMessage("Keine entfernten Tracks.").setPositiveButton("OK",null).show();return;}final ArrayList<Track> copy=new ArrayList<>(trashedTracks);String[] names=new String[copy.size()];for(int i=0;i<names.length;i++)names[i]=copy.get(i).title;new AlertDialog.Builder(this).setTitle("Papierkorb · Wiederherstellen").setItems(names,(d,w)->new AlertDialog.Builder(this).setMessage(copy.get(w).title+" wiederherstellen?").setPositiveButton("Wiederherstellen",(a,b)->{prefs.edit().remove("trash_"+copy.get(w).key).apply();if(!sessionOpen&&(guided==null||!guided.ownsDiktat())){loadLibrary();}else{trashedTracks.remove(copy.get(w));reloadAfterRestore=true;Toast.makeText(this,"Beim nächsten Öffnen verfügbar",Toast.LENGTH_SHORT).show();}}).setNegativeButton("Abbrechen",null).show()).setNegativeButton("Schließen",null).show();}
    private void changeTrack(Track selected,boolean easy,boolean trash){if(track!=selected)return;boolean g=guided!=null&&guided.ownsDiktat();int old=tracks.indexOf(selected);if(easy||trash){SharedPreferences.Editor ed=prefs.edit();if(easy)ed.putBoolean("easy_"+selected.key,true);if(trash)ed.putBoolean("trash_"+selected.key,true);if(!ed.commit()){status.setText("Änderung konnte nicht gespeichert werden.");return;}}
        stop();if(g)guided.pauseClock();guidedCloseViews();loadLibrary();if(g){skipOnceKey=selected.key;guided.restartDiktat();return;}
        if(!tracks.isEmpty()){int pos=trash?Math.min(old,tracks.size()-1):(old+1)%tracks.size();trackPick.setSelection(Math.max(0,pos));}homeStatus.setText(trash?"Track im Papierkorb.":easy?"Track aus Lernplan ausgeschlossen.":"Nächster Track ausgewählt.");}
    private void loadLibrary(){stop();track=null;tracks.clear();trashedTracks.clear();File[] dirs=library.listFiles(f->f.isDirectory()&&f.getName().startsWith("pack_"));if(dirs!=null){Arrays.sort(dirs);for(File dir:dirs)try{JSONObject m=readJson(new File(dir,"manifest.json"));JSONArray a=m.getJSONArray("tracks");for(int i=0;i<a.length();i++){Track t=new Track(m.getString("collection"),dir,a.getJSONObject(i));if(t.available()){if(trashed(t))trashedTracks.add(t);else tracks.add(t);}}}catch(Exception e){android.util.Log.e("DiktatImport","Library load failed: "+dir.getName(),e);}}
        indexSentences();
        if(isAudioPage() && learningRoute!=com.deutschmeister.core.StudyLevel.BERUF)tracks.removeIf(t->{
            String module=prefs.getString("module_"+t.key,"both");
            return !"both".equals(module)&&!module.equals(getIntent().getStringExtra("dm_module"));
        });
        if(levelFilter!=com.deutschmeister.core.StudyLevel.ALL)tracks.removeIf(t->!levelFilter.matches(level(t)));
        ArrayList<String> names=new ArrayList<>();for(Track t:tracks){String shortTitle=t.title;names.add((prefs.getBoolean("done_"+t.key,false)?"✓ ":"")+(t.textOnly?"[TTS] ":"")+(excluded(t)?"[Zu einfach] ":"")+"["+level(t).shortTitle()+"] "+shortTitle);}if(names.isEmpty())names.add("Noch keine Tracks");ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,names){@Override public View getView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getView(p,v,g);t.setTextColor(FG);t.setMaxLines(2);return t;}@Override public View getDropDownView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getDropDownView(p,v,g);t.setSingleLine(false);t.setMaxLines(4);return t;}};adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);trackPick.setAdapter(adapter);if(!tracks.isEmpty()){int pos=0;String last=prefs.getString(lastTrackKey(),"");for(int i=0;i<tracks.size();i++)if(tracks.get(i).key.equals(last))pos=i;track=tracks.get(pos);trackPick.setSelection(pos);resetText();}else{trackNumber.setText("Keine aktiven Tracks · "+levelFilter.title);warning.setText(scopedLearning?"Unter Bibliothek Materialien diesem Niveau zuordnen.":"PDF, TXT, MP3 oder Material-ZIP importieren oder Papierkorb öffnen.");syncBtn.setEnabled(false);status.setText("Keine Tracks vorhanden.");progress.setText("");transcript.setText("");currentDraftKey="";if(focusAudioLayout&&!sessionOpen)placeDraftAtHome();}}
    private void resetText(){visible=0;finished=false;fullTextShown=false;trackNumber.setText("Track "+(tracks.indexOf(track)+1)+" / "+tracks.size()+" · "+levelFilter.title);chunks.clear();index=0;bar.setProgress(0);transcript.setText("Hörtext verborgen");progress.setText("Bereit");updateAlignmentLabel();status.setText("Bereit · "+track.words.length+" Wörter · "+(track.textOnly?"TTS":(track.duration/1000)+" s")+" · "+prefs.getInt("sessions_"+track.key,0)+" abgeschlossen");if(focusAudioLayout&&!sessionOpen){placeDraftAtHome();loadDraft();}}
    private void readSettings(){mode=modePick.getSelectedItemPosition();speed=SPEEDS[speedPick.getSelectedItemPosition()];repeats=repeatPick.getSelectedItemPosition()+1;chunkSize=SIZES[chunkPick.getSelectedItemPosition()];pauseMs=PAUSES[pausePick.getSelectedItemPosition()]*1000;betweenMs=BETWEEN[betweenPick.getSelectedItemPosition()]*1000;reveal=textPick.getSelectedItemPosition();pitch=PITCHES[pitchPick.getSelectedItemPosition()];audioPadding=new int[]{200,500,900}[paddingPick.getSelectedItemPosition()];spellNumbers=numbersPick.getSelectedItemPosition()==0;auto=continuePick.getSelectedItemPosition()==0;}
    private void startSession(){if(importing||syncing)return;if(track==null){status.setText("Zuerst ein Lernpaket importieren.");return;}stop();readSettings();
        if(track.textOnly)mode=2;
        if(mode==2){if(Listening.teacher(this)){chunkSize=0;repeats=1;}chooseOfflineVoice();}
        if(mode==2&&!ttsReady){status.setText("Deutsche Offline-Stimme fehlt. Deutsche Android-Sprachausgabe installieren."+(track.textOnly?"":" Oder Original wählen."));return;}
        if(track.words.length==0&&(mode!=0||reveal!=2)){requestSync(true);return;}
        if(mode!=2&&track.words.length>0&&(mode==1||reveal==0)&&(!track.aligned()||!track.hasTiming())){requestSync(true);return;}begin();}
    private void updateAlignmentLabel(){if(track==null)return;
        syncBtn.setEnabled(!importing&&!syncing&&!track.textOnly);
        if(track.textOnly){warning.setText("Nur Text · deutsche Offline-Stimme (TTS)"+(track.textReviewed?" · Text geprüft":" · Importtext ungeprüft"));syncBtn.setText("Kein Original-Audio zum Synchronisieren");return;}
        if(!track.hasOfficialText){warning.setText(track.words.length==0?"Kein Original-Hörtext · Offline-Transkript beim Start möglich":"Automatisches ASR-Transkript · ungeprüft · Satzgrenzen geschätzt");syncBtn.setText(track.words.length==0?"↓ Hörtext offline erstellen":"↻ ASR-Hörtext neu erstellen");}
        else{warning.setText(track.aligned()?"Zeitmarken: "+(track.coverage>0?"lokale ASR · "+track.coverage+" % Worttreffer (nicht geprüft)":"geprüft"):"Live-Text benötigt Audio-Synchronisierung");syncBtn.setText("↻ Audio synchronisieren (offline)");if(!track.textReviewed)warning.append(" · Importtext ungeprüft");}}
    private void requestSync(boolean playAfter){if(syncing||importing||track==null||track.textOnly)return;stop();if(!DiktatAlignment.installed(getFilesDir())){new AlertDialog.Builder(this).setTitle("Deutsches Offline-Modell").setMessage("Einmalig ca. 45 MB herunterladen. Danach werden alle MP3 lokal auf dem Gerät analysiert. Internet nur für diesen Download. WLAN empfohlen.").setPositiveButton("Herunterladen",(d,w)->runSync(playAfter)).setNegativeButton("Abbrechen",null).show();}else runSync(playAfter);}
    private void runSync(boolean playAfter){if(syncing||track==null)return;final Track selected=track;syncing=true;setSyncControls(false);status.setText("Audio wird lokal analysiert …");syncBtn.setText(selected.hasOfficialText?"Synchronisierung läuft …":"Hörtext wird erkannt …");
        syncThread=new Thread(()->{
            DiktatAlignment.Result result=null;DiktatAlignment.Generated generated=null;String error=null;
            try{DiktatAlignment.Progress reporter=message->runOnUiThread(()->{if(!destroyed&&syncing)status.setText(message);});DiktatAlignment.install(getFilesDir(),reporter);
                try(org.vosk.Model model=new org.vosk.Model(DiktatAlignment.modelDir(getFilesDir()).getAbsolutePath())){
                    if(selected.hasOfficialText){result=DiktatAlignment.process(model,selected.audio,selected.words,selected.duration,reporter);DiktatAlignment.save(selected.audio,selected.text,result);}
                    else {generated=DiktatAlignment.transcribe(model,selected.audio,selected.duration,reporter);DiktatAlignment.saveGenerated(selected.audio,generated);}
                }
            }catch(Exception|LinkageError e){error=e.getMessage()==null?e.toString():e.getMessage();android.util.Log.e("DiktatASR","Alignment failed",e);}
            final DiktatAlignment.Result ready=result;final DiktatAlignment.Generated textReady=generated;final String msg=error;
            runOnUiThread(()->{if(destroyed||isFinishing())return;syncing=false;syncThread=null;setSyncControls(true);updateAlignmentLabel();
                if(msg!=null){status.setText("Audio-Analyse fehlgeschlagen: "+msg);AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Audio-Analyse nicht möglich").setMessage(msg+"\n\nOriginal-Audio kann ohne Hörtext abgespielt werden.").setPositiveButton("OK",null);if(!selected.hasOfficialText)dialog.setNeutralButton("Nur hören",(d,w)->{if(track==selected){stop();readSettings();if(mode==2)chooseOfflineVoice();mode=0;reveal=2;begin();}});dialog.show();return;}
                if(textReady!=null){selected.applyGenerated(textReady);indexSentences();}else selected.applyAlignment(ready);
                if(track==selected){updateAlignmentLabel();status.setText(textReady!=null?"✓ ASR-Hörtext gespeichert · ungeprüft":"✓ Synchronisiert · "+ready.coverage+" % Worttreffer");if(playAfter)startSession();}
            });},"DiktatASR");syncThread.start();}
    private void setSyncControls(boolean enabled){trackPick.setEnabled(enabled);importBtn.setEnabled(enabled);startBtn.setEnabled(enabled);syncBtn.setEnabled(enabled&&track!=null&&!track.textOnly);}
    private void buildChunks(){chunks.clear();int n=track.words.length;lineNumbers=new int[n];int line=0;for(int i=0;i<n;i++)if(DictationText.lineStart(track.words,i))lineNumbers[i]=++line;
        if(mode==0)chunks.add(new int[]{0,n});else chunks.addAll(DictationText.chunks(track.words,chunkSize,mode==2?900:0));}
    private void begin(){buildChunks();if(chunks.isEmpty())return;running=true;finished=false;fullTextShown=false;visible=0;index=0;repetitions=0;repeatCursor=0;paintedRepeat=0;openSessionScreen();updateTimer(0);bar.setMax(chunks.size());bar.setProgress(0);renderText();if(guided!=null&&guided.ownsDiktat()){guided.startClock();captureGuided();}playPart();}
    private String join(int a,int b){StringBuilder s=new StringBuilder();if(track==null)return "";for(int i=Math.max(0,a);i<Math.min(b,track.words.length);i++){if(s.length()>0)s.append(' ');s.append(track.words[i]);}return s.toString();}
    private void renderText(){
        if(track==null)return;
        if(finished||fullTextShown){transcript.setText(track.words.length==0?"Kein Hörtext verfügbar.":(!track.hasOfficialText?"Automatisches Transkript (ungeprüft):\n\n":!track.textReviewed?"Importierter Text (ungeprüft):\n\n":"")+DictationText.format(track.text.trim().isEmpty()?track.words:track.text.trim().split("\\s+"),spellNumbers,true));return;}
        if(visible<=0){transcript.setText("…");return;}
        android.text.SpannableStringBuilder out=new android.text.SpannableStringBuilder();
        int a=0,b=0;if(index<chunks.size()){a=chunks.get(index)[0];b=Math.min(repeatCursor,chunks.get(index)[1]);}
        int color=REP_COLORS[Math.min(paintedRepeat,REP_COLORS.length-1)];
        for(int i=0;i<Math.min(visible,track.words.length);i++){
            if(lineNumbers.length>i&&lineNumbers[i]>0){if(i>0)out.append("\n\n");out.append(Integer.toString(lineNumbers[i])).append(".  ");}else if(i>0)out.append(' ');int st=out.length();out.append(DictationText.displayWord(track.words,i,spellNumbers));
            if(i>=a&&i<b&&paintedRepeat>0)out.setSpan(new android.text.style.ForegroundColorSpan(color),st,out.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        transcript.setText(out,TextView.BufferType.SPANNABLE);
        if(followText)transcriptScroll.post(()->{if(followText&&sessionOpen)transcriptScroll.scrollTo(0,Math.max(0,transcript.getHeight()-transcriptScroll.getHeight()));});
    }
    private void progress(){if(mode!=0&&!draggingPlayer)playerBar.setProgress(index);progress.setText((mode==0?"Ganzer Track":(chunkSize==0?"Satz ":"Fragment ")+(index+1)+" / "+chunks.size())+(onceOnly?" · ↻": " · Wiederholung "+Math.min(repeats,repetitions+1)+" / "+repeats));bar.setProgress(index);}
    private int[] bounds(){if(mode==0)return new int[]{0,track.duration};int[] c=chunks.get(index);return AudioBounds.segment(track.times,c[0],c[1],track.duration,audioPadding);}
    private int from(){return bounds()[0];}
    private int to(){return bounds()[1];}
    private void playPart(){if(!running||paused||index>=chunks.size())return;waiting=false;pauseBtn.setText("Ⅱ Pause");progress();status.setText("Wird diktiert …");int[] c=chunks.get(index);final int current=++token;boolean resuming=mode!=2&&resumeAt>=0;final int seekAt=mode==2?0:(resuming?Math.max(from(),Math.min(resumeAt,to()-1)):from());resumeAt=-1;
        paintedRepeat=repetitions;if(!resuming)repeatCursor=c[0];renderText();
        if(mode!=2)updateTimer(seekAt);else if(track.hasTiming()&&c[0]<track.words.length)updateTimer(track.times[c[0]][0]);
        if(mode==2){utterance="dm_diktat_"+current;if(tts.setSpeechRate(speed)!=TextToSpeech.SUCCESS){fail("Sprechtempo nicht verfügbar");return;}tts.setPitch(pitch);ttsSpeaking=true;if(Listening.dictate(this,tts,join(c[0],c[1]),TextToSpeech.QUEUE_FLUSH,utterance)==TextToSpeech.ERROR)fail("Sprachausgabe nicht verfügbar");return;}
        try{releasePlayer();mp=new MediaPlayer();mp.setDataSource(track.audio.getAbsolutePath());mp.setOnErrorListener((p,a,b)->{if(current==token)fail("Audiofehler "+a+" / "+b);return true;});mp.setOnCompletionListener(p->{if(current==token&&p==mp&&running&&!paused)onPartEnd();});mp.setOnPreparedListener(p->{if(current!=token||p!=mp||!running||paused)return;try{if(seekAt>0){p.setOnSeekCompleteListener(q->{if(current==token&&q==mp&&running&&!paused){q.setOnSeekCompleteListener(null);startPrepared(q,current);}});p.seekTo(seekAt,MediaPlayer.SEEK_CLOSEST);}else startPrepared(p,current);}catch(Exception e){fail("Audio konnte nicht gestartet werden");}});mp.prepareAsync();}catch(Exception e){fail("Audio konnte nicht geöffnet werden");}}
    private void startPrepared(MediaPlayer player,int current){try{player.setPlaybackParams(new PlaybackParams().setSpeed(speed).setPitch(1f));player.start();tick(current);}catch(Exception e){fail("Audio konnte nicht gestartet werden");}}
    private void tick(int current){h.postDelayed(()->{if(current!=token||!running||paused||mp==null)return;try{int pos=mp.getCurrentPosition();updateTimer(pos);int[] c=chunks.get(index);if(reveal==0&&track.aligned()&&track.hasTiming()){int j=c[0];while(j<c[1]&&track.times[j][1]<=pos)j++;if(j>repeatCursor){repeatCursor=j;visible=Math.max(visible,j);renderText();}}if(mode==1&&pos>=to()){onPartEnd();return;}tick(current);}catch(Exception e){fail("Audio-Wiedergabe abgebrochen");}},35);}
    private void onPartEnd(){if(!running||paused||waiting)return;++token;utterance="";releasePlayer();ttsSpeaking=false;int[] c=chunks.get(index);
        if(mode!=2)updateTimer(to());else if(track.hasTiming()&&c[1]>0)updateTimer(track.times[c[1]-1][1]);
        repeatCursor=c[1];if(reveal==0){visible=Math.max(visible,c[1]);renderText();}
        if(onceOnly){
            onceOnly=false;
            repetitions=repeats;
            if(reveal==1){visible=Math.max(visible,c[1]);renderText();}
            if(reviewOnly){
                running=false;finished=true;pauseBtn.setText("✓ Fertig");
            }else{
                waiting=true;waitAction=null;pauseBtn.setText(index==chunks.size()-1?"✓ Fertig":"Weiter ▶");
            }
            status.setText("↻ Noch einmal · Weiter nur auf Tastendruck");
            return;
        }
        repetitions++;if(repetitions<repeats){waitFor(betweenMs,"Wiederholung folgt",this::playPart);return;}
        if(reveal==1){visible=Math.max(visible,c[1]);renderText();}
        if(index==chunks.size()-1){waitFor(pauseMs,"Letzte Schreibpause",this::complete);return;}
        if(auto)waitFor(pauseMs,"Schreibpause",this::advance);else{waiting=true;waitAction=null;pauseBtn.setText("▶ Weiter");status.setText("Schreibpause · Weiter drücken");}}
    private void waitFor(int ms,String s,Runnable r){waiting=true;waitAction=r;waitUntil=android.os.SystemClock.elapsedRealtime()+ms;status.setText(s+" · "+ms/1000+" s");final int current=token;h.postDelayed(()->{if(current==token&&running&&!paused&&waiting){waiting=false;waitAction=null;r.run();}},ms);}
    private void advance(){if(index>=chunks.size()-1){if(!reviewOnly)complete();return;}index++;repetitions=0;playPart();}
    private void complete(){if(finished)return;StudyDayStats.record(this,guided!=null&&guided.ownsDiktat()?guided.kind():LernplanEngine.Kind.DIKTAT,DictationText.chunks(track.words,0,0).size(),-1);running=false;waiting=false;paused=false;finished=true;visible=track.words.length;updateTimer(track.duration);pauseBtn.setText("✓ Fertig");setDigitalVisible(true);renderText();transcript.setTextIsSelectable(true);bar.setProgress(chunks.size());progress.setText("✓ Diktat abgeschlossen");status.setText("Fertig · Hörtext zur Korrektur");prefs.edit().putBoolean("done_"+track.key,true).putInt("sessions_"+track.key,prefs.getInt("sessions_"+track.key,0)+1).apply();if(guided!=null&&guided.ownsDiktat()){guidedNext.setVisibility(View.VISIBLE);diktatStop.setText("← Lernplan");guided.review();captureGuided();}}
    private void seekPlayer(int pos){
        if(!running&&!finished)return;
        if(mode==0)restartAt(0,Math.min(pos,Math.max(0,track.duration-1)),true);
        else restartAt(pos,-1,true);
    }
    private void jump(int delta){
        if(track==null||chunks.isEmpty()||(!running&&!finished))return;
        int target=index+delta;
        if(target<0)return;
        if(target>=chunks.size()){
            if(running&&!reviewOnly&&waiting&&repetitions>=repeats)complete();
            return;
        }
        restartAt(target,-1,delta==0);
    }
    private void restartAt(int target,int position,boolean once){
        if(target<0||target>=chunks.size())return;
        if(mode==2&&!ttsReady){status.setText("Stimme wird vorbereitet");return;}
        reviewOnly=reviewOnly||finished;
        stop();
        onceOnly=once||reviewOnly;
        resumeAt=position;index=target;repetitions=0;
        running=true;finished=false;paused=false;
        if(reviewOnly)fullTextShown=true;
        if(!reviewOnly){
            fullTextShown=false;visible=reveal==2?0:chunks.get(index)[0];
            if(guided!=null&&guided.ownsDiktat())guided.startClock();
        }
        renderText();playPart();
    }
    private void togglePause(){if(!running)return;if(!paused){paused=true;if(!waiting&&mode!=2&&mp!=null)try{resumeAt=mp.getCurrentPosition();}catch(Exception ignored){resumeAt=-1;}++token;remainingWait=waiting?Math.max(0,waitUntil-android.os.SystemClock.elapsedRealtime()):0;h.removeCallbacksAndMessages(null);releasePlayer();utterance="";if(tts!=null)tts.stop();ttsSpeaking=false;status.setText(mode==2?"Pausiert · Lehrer wiederholt das aktuelle Fragment":"Pausiert · Weiter zum Fortsetzen");}else{paused=false;if(waiting){if(waitAction==null){status.setText("Nächstes Fragment drücken");return;}Runnable r=waitAction;waitFor((int)remainingWait,"Schreibpause",r);}else playPart();}}
    private void releasePlayer(){if(mp!=null){try{mp.release();}catch(Exception ignored){}mp=null;}}
    private void stop(){++token;resumeAt=-1;running=false;paused=false;waiting=false;waitAction=null;utterance="";ttsSpeaking=false;h.removeCallbacksAndMessages(null);releasePlayer();if(tts!=null)tts.stop();}
    private void fail(String s){if(guided!=null&&guided.ownsDiktat()){if(running&&!paused)togglePause();guided.pauseClock();captureGuided();pauseBtn.setText("▶ Weiter");status.setText(s);return;}stop();if(sessionOpen)pauseBtn.setText("—");status.setText(s);}
    @Override protected void onPause(){super.onPause();if(dw!=null)dw.pauseMedia();SatzIntelligence.onHostPause(this);if(telefonTraining!=null)telefonTraining.onHostPause();if(schreibenTraining!=null)schreibenTraining.onHostPause();if(running&&!paused){togglePause();if(sessionOpen)pauseBtn.setText("▶ Weiter");}if(guided!=null)guided.beforeBackground();}
    @Override protected void onDestroy(){if(dw!=null){dw.setOnDismissListener(null);dw.dismiss();}if(guided!=null)guided.dispose();destroyed=true;SatzIntelligence.onHostDestroy(this);if(lernplanTraining!=null)lernplanTraining.close();if(telefonTraining!=null)telefonTraining.close();if(schreibenTraining!=null)schreibenTraining.close();if(syncThread!=null)syncThread.interrupt();stop();if(tts!=null){tts.shutdown();tts=null;}super.onDestroy();}

    GuidedLernplan guided(){return guided;}
    boolean currentWriting(SchreibenTraining t){return schreibenTraining==t;}
    boolean currentPhone(TelefonTraining t){return telefonTraining==t;}
    void guidedCloseViews(){
        LernplanTraining lp=lernplanTraining;lernplanTraining=null;if(lp!=null)lp.close();
        TelefonTraining ph=telefonTraining;telefonTraining=null;if(ph!=null)ph.close();
        SchreibenTraining wr=schreibenTraining;schreibenTraining=null;if(wr!=null)wr.close();
        stop();sessionOpen=false;sessionPanel.setVisibility(View.GONE);homePanel.setVisibility(View.VISIBLE);status=homeStatus;placeDraftAtHome();trackPick.setEnabled(true);startBtn.setText(focusAudioLayout?"▶ Start":"▶ Diktat starten");
    }
    com.deutschmeister.core.StudyLevel learningRoute(){return learningRoute;}
    private boolean planEligible(Track t){return scopedLearning?learningRoute.matches(level(t)):level(t).eligibleForB1Plan();}
    void guidedShowPlan(){if(destroyed||isFinishing())return;guidedCloseViews();com.deutschmeister.core.StudyLevel wanted=scopedLearning?learningRoute:com.deutschmeister.core.StudyLevel.ALL;if(levelFilter!=wanted){levelFilter=wanted;loadLibrary();}lernplanTraining=new LernplanTraining(this);}
    void guidedLaunch(LernplanEngine.Kind k){if(k==LernplanEngine.Kind.PARAPHRASE||k==LernplanEngine.Kind.PROFESSIONAL){guided.openParaphrase();return;}if(LernplanEngine.internal(k)){guided.openInternal();return;}launchLernplan(k);}
    void captureGuided(){if(guided==null)return;if(guided.ownsDiktat()){guided.saveSnapshot(diktatCheckpoint());}else if(guided.ownsPhone()&&telefonTraining!=null){telefonTraining.captureGuided();}else if(schreibenTraining!=null&&guided.ownsWriting(schreibenTraining.categoryForPlan())){schreibenTraining.captureGuided();}else guided.captureInternal();}
    private void showGuidedTrackStatus(){boolean dtb=guided!=null&&guided.owns(LernplanEngine.Kind.DTB);if(guided==null||!guided.ownsDiktat())dtb=track!=null&&track.title.startsWith("Prüfungstraining");ArrayList<Track> list=new ArrayList<>();int min=Integer.MAX_VALUE;for(Track t:tracks){if((dtb&&!t.title.startsWith("Prüfungstraining"))||(dtb&&t.textOnly)||!t.textReviewed||t.words.length<(learningRoute==com.deutschmeister.core.StudyLevel.A1_A2?3:15)||excluded(t)||!planEligible(t))continue;list.add(t);min=Math.min(min,prefs.getInt("sessions_"+t.key,0));}String[] names=new String[list.size()];for(int i=0;i<names.length;i++){Track t=list.get(i);names[i]=(prefs.getInt("sessions_"+t.key,0)>min?"🔴 ":t==track?"🟢 ":"⚪ ")+t.title;}new AlertDialog.Builder(this).setTitle("Audio · Themenstatus im aktuellen Durchlauf").setItems(names,null).setPositiveButton("OK",null).show();}
    private JSONObject diktatCheckpoint(){JSONObject j=new JSONObject();if(track==null)return j;try{
        j.put("track",track.key);j.put("started",sessionOpen);if(!sessionOpen)return j;
        j.put("chunkVersion",2);j.put("chunkStart",chunks.isEmpty()?0:chunks.get(Math.min(index,chunks.size()-1))[0]);j.put("audioPadding",audioPadding);j.put("spellNumbers",spellNumbers);j.put("finished",finished||reviewOnly);j.put("onceOnly",onceOnly);j.put("automatic",auto);j.put("mode",mode);j.put("speed",(double)speed);j.put("pitch",(double)pitch);j.put("reveal",reveal);j.put("repeats",repeats);j.put("chunkSize",chunkSize);j.put("pauseMs",pauseMs);j.put("betweenMs",betweenMs);j.put("index",index);j.put("repetitions",repetitions);j.put("visible",visible);j.put("repeatCursor",repeatCursor);j.put("paintedRepeat",paintedRepeat);j.put("position",resumeAt>=0?resumeAt:audioPosition);j.put("waiting",waiting);j.put("manualWait",waiting&&waitAction==null);j.put("remainingWait",waiting?(paused?remainingWait:Math.max(0,waitUntil-android.os.SystemClock.elapsedRealtime())):0);j.put("scroll",transcriptScroll.getScrollY());
    }catch(Exception ignored){}return j;}
    private boolean restoreGuidedDiktat(){JSONObject j=guided.snapshot();if(track==null||!track.key.equals(j.optString("track"))||!j.optBoolean("started"))return false;
        mode=j.optInt("mode",track.textOnly?2:1);speed=(float)j.optDouble("speed",.75);pitch=(float)j.optDouble("pitch",1);reveal=j.optInt("reveal",2);repeats=mode==2&&Listening.teacher(this)?1:j.optInt("repeats",2);chunkSize=j.optInt("chunkSize",0);pauseMs=j.optInt("pauseMs",5000);betweenMs=j.optInt("betweenMs",2000);auto=j.optBoolean("automatic",continuePick.getSelectedItemPosition()==0);audioPadding=j.optInt("audioPadding",500);spellNumbers=j.optBoolean("spellNumbers",true);buildChunks();if(chunks.isEmpty())return false;
        openSessionScreen();finished=j.optBoolean("finished");onceOnly=!finished&&j.optBoolean("onceOnly");running=!finished;paused=running;index=Math.max(0,Math.min(chunks.size()-1,j.optInt("index")));repetitions=j.optInt("repetitions",0);visible=j.optInt("visible",0);repeatCursor=j.optInt("repeatCursor",0);paintedRepeat=j.optInt("paintedRepeat",0);resumeAt=mode==2?-1:j.optInt("position",0);waiting=j.optBoolean("waiting",false)&&running;if(waiting)resumeAt=-1;remainingWait=j.optLong("remainingWait",0);waitAction=null;if(waiting&&!j.optBoolean("manualWait")){waitAction=repetitions<repeats?this::playPart:index==chunks.size()-1?this::complete:this::advance;}
        if(finished){setDigitalVisible(true);}if(!finished&&mode!=0&&j.optInt("chunkVersion",0)!=2){int anchor=j.optInt("visible",0);if(mode==1&&track.hasTiming()){int position=j.optInt("position",0);anchor=0;while(anchor+1<track.words.length&&track.times[anchor][1]<position)anchor++;}for(int k=0;k<chunks.size();k++){int[] c=chunks.get(k);if(anchor>=c[0]&&anchor<c[1]){index=k;break;}}repetitions=0;repeatCursor=chunks.get(index)[0];paintedRepeat=0;resumeAt=-1;waiting=false;waitAction=null;remainingWait=0;visible=reveal==2?0:repeatCursor;}bar.setMax(chunks.size());updateTimer(j.optInt("position",0));renderText();if(finished){pauseBtn.setText("✓ Fertig");guidedNext.setVisibility(View.VISIBLE);bar.setProgress(chunks.size());progress.setText("✓ Diktat abgeschlossen");status.setText("Hörtext zur Korrektur · Fertig bestätigen");transcript.setTextIsSelectable(true);}else{progress();pauseBtn.setText("▶ Weiter");status.setText("Gespeicherte Aufgabe · Weiter zum Fortsetzen");}int y=j.optInt("scroll",0);transcriptScroll.post(()->transcriptScroll.scrollTo(0,y));return true;
    }

}
