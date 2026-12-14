package com.deutschmeister.app;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.*;
import android.speech.tts.*;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TtsSpan;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Full-screen independent telephone dictation module. */
final class TelefonTraining {
    private static final int BG=0xff121923, FG=0xfff0f3f8, SUB=0xffaebdcc, GOLD=0xffffc76b, GREEN=0xff69df91, RED=0xffff7979;
    private final DiktatActivity activity;
    private final Dialog dialog;
    private final SharedPreferences prefs;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Random random=new Random();
    private LinearLayout root,form;
    private Spinner speeds,repeats,voicePick;
    private final ArrayList<Voice> offlineVoices=new ArrayList<>();
    private final ArrayList<Voice> onlineVoices=new ArrayList<>();
    private final ArrayList<Voice> voiceOptions=new ArrayList<>();
    private Voice sessionVoice;
    private final Button[] modeButtons=new Button[5];
    private int selectedMode;
    private TextView timerLabel;
    private Button timerButton;
    private long timerDeadline=0;
    private boolean timerFinished=false;
    private final Runnable timerTick=new Runnable(){public void run(){updateTimer();}};
    private CheckBox exam;
    private final ArrayList<CheckBox> marks=new ArrayList<>();
    private final ArrayList<Integer> deck=new ArrayList<>();
    private int caseIndex=0, caseRound=0;
    private ScrollView scroll;
    private TextView paper;
    private TextView stats,status,solution,round;
    private Button play,stop,next,saveNotes;
    private TextToSpeech tts;
    private boolean ready,closed,playing,checked,notesSaved;
    private int plays,part,pass,token,passes;
    private float rate;
    private TelefonExercise task;
    private String lastName="",lastPhone="";
    private String currentId="";
    TelefonTraining(DiktatActivity a){activity=a;prefs=a.getSharedPreferences("telefon_training_v1",Context.MODE_PRIVATE);selectedMode=Math.max(0,Math.min(4,prefs.getInt("mode",0)));dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);build();dialog.setOnDismissListener(d->closeEngine());dialog.show();Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.setStatusBarColor(BG);w.setNavigationBarColor(BG);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}newTask();tts=new TextToSpeech(a,result->h.post(()->initVoice(result)));tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){h.post(()->partDone(id));}public void onError(String id){h.post(()->{if(id.equals(currentId)&&!closed){halt();plays=0;status.setText("Sprachausgabe fehlgeschlagen. Bitte ausgewählte deutsche Stimme prüfen.");refresh();}});}});}
    private int dp(int x){return Math.round(x*activity.getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){TextView t=new TextView(activity);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));root.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(activity);r.setOrientation(LinearLayout.HORIZONTAL);root.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private Button btn(LinearLayout parent,String text,Runnable action,boolean weighted){Button b=new Button(activity);b.setText(text);b.setAllCaps(false);b.setTextColor(FG);b.setBackgroundTintList(ColorStateList.valueOf(0xff263649));LinearLayout.LayoutParams p=weighted?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);p.setMargins(dp(2),dp(2),dp(2),dp(2));parent.addView(b,p);b.setOnClickListener(v->action.run());return b;}
    private Spinner spinner(String[] choices,int selection){Spinner s=new Spinner(activity);ArrayAdapter<String> adapter=new ArrayAdapter<String>(activity,android.R.layout.simple_spinner_item,choices){@Override public View getView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getView(p,v,g);t.setTextColor(FG);t.setPadding(dp(6),dp(9),dp(6),dp(9));return t;}};adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setSelection(Math.max(0,Math.min(choices.length-1,selection)));root.addView(s,new LinearLayout.LayoutParams(-1,-2));return s;}
    private CheckBox box(String s){CheckBox b=new CheckBox(activity);b.setText(s);b.setTextColor(FG);root.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    private void build(){LinearLayout shell=new LinearLayout(activity);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);shell.setPadding(dp(12),dp(8),dp(12),dp(8));shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});dialog.setContentView(shell);root=shell;LinearLayout top=row();btn(top,"← Diktat",dialog::dismiss,true);btn(top,"Neue Aufgabe",this::newTask,true);label("Telefonnotizen B2",24,GOLD).setTypeface(null,Typeface.BOLD);stats=label("",14,SUB);
        LinearLayout daily=row();
        modeButtons[TelefonExercise.NAME]=btn(daily,"Namen",()->selectMode(TelefonExercise.NAME),true);
        modeButtons[TelefonExercise.NUMBER]=btn(daily,"Telefonnummern",()->selectMode(TelefonExercise.NUMBER),true);
        modeButtons[TelefonExercise.COMPLETE]=btn(root,"Telefonnotizen · 30 Situationen",()->selectMode(TelefonExercise.COMPLETE),false);
        ScrollView sc=new ScrollView(activity);scroll=sc;sc.setFillViewport(true);shell.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);sc.addView(content,new ScrollView.LayoutParams(-1,-2));root=content;
        LinearLayout extra=row();
        modeButtons[TelefonExercise.BOTH]=btn(extra,"Name + Nummer",()->selectMode(TelefonExercise.BOTH),true);
        modeButtons[TelefonExercise.BATCH]=btn(extra,"5 Nummern",()->selectMode(TelefonExercise.BATCH),true);
        LinearLayout timerRow=row();
        timerLabel=new TextView(activity);timerLabel.setTextColor(GOLD);timerLabel.setTextSize(17);timerLabel.setGravity(Gravity.CENTER_VERTICAL);timerRow.addView(timerLabel,new LinearLayout.LayoutParams(0,-2,1));
        timerButton=btn(timerRow,"10 Min starten",this::toggleTimer,true);updateModeButtons();updateTimer();
        exam=box("Prüfungsmodus · nur einmal hören, normales Tempo");exam.setChecked(prefs.getBoolean("exam",true));
        label("Geschwindigkeit (Training)",14,SUB);speeds=spinner(new String[]{"0,75× · langsam","0,90×","1,00× · normal","1,10×","1,25× · schnell","1,40×","1,60× · sehr schnell","1,80×"},prefs.getInt("speed",2));
        label("Deutsche Stimme · Offline / optional Online",14,SUB);voicePick=spinner(new String[]{"Wird geladen …"},0);
        label("Online-Stimmen benötigen Internet und können Übungstext an den Sprachdienst senden. Automatisch bleibt offline.",12,SUB);
        label("Wiederholungen (Training)",14,SUB);repeats=spinner(new String[]{"1×","2×","3×"},prefs.getInt("repeat",0));
        round=label("",16,GOLD);LinearLayout controls=row();play=btn(controls,"▶ Anhören",this::start,true);stop=btn(controls,"■ Stop",this::userStop,true);status=label("Deutsche Stimme wird geladen …",13,SUB);
        form=new LinearLayout(activity);form.setOrientation(LinearLayout.VERTICAL);root.addView(form,new LinearLayout.LayoutParams(-1,-2));root=form;
        paper=label("",17,FG);
        solution=label("",17,FG);solution.setTextIsSelectable(true);
        for(int i=0;i<5;i++){CheckBox mark=box("");marks.add(mark);}
        saveNotes=btn(root,"Selbstbewertung speichern",this::recordNotes,false);next=btn(root,"Nächste Aufgabe ▶",this::newTask,false);label("Eigene Übungsanrufe · Keine offiziellen Prüfungsaufgaben. Zufallsnummern nicht anrufen.",12,SUB);
        
        exam.setOnCheckedChangeListener((b,c)->{prefs.edit().putBoolean("exam",c).apply();if(task!=null){if(task.mode==TelefonExercise.COMPLETE&&!checked&&plays==0){task=TelefonExercise.create(random,task.mode,c,caseIndex);refresh();}else newTask();}});
        speeds.setEnabled(!effectiveExam());repeats.setEnabled(!effectiveExam());
    }
    private boolean timedMode(){return selectedMode==TelefonExercise.NAME||selectedMode==TelefonExercise.NUMBER||selectedMode==TelefonExercise.BATCH||selectedMode==TelefonExercise.BOTH;}
    private void updateModeButtons(){for(int i=0;i<modeButtons.length;i++){Button b=modeButtons[i];if(b==null)continue;boolean active=i==selectedMode;b.setBackgroundTintList(ColorStateList.valueOf(active?GOLD:0xff263649));b.setTextColor(active?BG:FG);b.setSelected(active);}}
    private void selectMode(int mode){if(closed||playing||mode==selectedMode)return;resetTimer();selectedMode=mode;prefs.edit().putInt("mode",mode).apply();updateModeButtons();updateTimer();newTask();}
    private void resetTimer(){timerDeadline=0;timerFinished=false;h.removeCallbacks(timerTick);updateTimer();}
    private void toggleTimer(){if(closed||!timedMode())return;if(timerDeadline!=0){resetTimer();return;}timerFinished=false;timerDeadline=SystemClock.elapsedRealtime()+600000L;updateTimer();}
    private void updateTimer(){h.removeCallbacks(timerTick);if(closed||timerLabel==null||timerButton==null)return;boolean show=timedMode();timerLabel.setVisibility(show?View.VISIBLE:View.GONE);timerButton.setVisibility(show?View.VISIBLE:View.GONE);if(!show)return;long left=timerDeadline==0?(timerFinished?0:600000L):Math.max(0,timerDeadline-SystemClock.elapsedRealtime());if(timerDeadline!=0&&left==0){timerDeadline=0;timerFinished=true;}
        long seconds=(left+999)/1000;timerLabel.setText(timerFinished?"✓ 10 Minuten geschafft":String.format(Locale.ROOT,"Training %02d:%02d",seconds/60,seconds%60));timerButton.setText(timerDeadline!=0?"Timer stoppen":timerFinished?"Neue 10 Min":"10 Min starten");if(timerDeadline!=0)h.postDelayed(timerTick,250);}
    private boolean effectiveExam(){return selectedMode==TelefonExercise.COMPLETE&&exam.isChecked();}
    private void initVoice(int result){
        if(closed||tts==null)return;
        try{if(result==TextToSpeech.SUCCESS&&tts.setLanguage(Locale.GERMANY)>=TextToSpeech.LANG_AVAILABLE){
            Set<Voice> voices=tts.getVoices();
            if(voices!=null)for(Voice v:voices)if("de".equals(v.getLocale().getLanguage())&&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled"))){if(v.isNetworkConnectionRequired())onlineVoices.add(v);else offlineVoices.add(v);}
            offlineVoices.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));
            onlineVoices.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));
            if(!offlineVoices.isEmpty())ready=tts.setVoice(offlineVoices.get(0))==TextToSpeech.SUCCESS;
            else ready=!onlineVoices.isEmpty();
        }}catch(Exception ignored){ready=false;}
        ArrayList<String> choices=new ArrayList<>();
        choices.add(offlineVoices.size()>1?"Automatisch · Offline · wechselnd":offlineVoices.size()==1?"Automatisch · 1 Offline-Stimme":"Automatisch · keine Offline-Stimme");
        voiceOptions.clear();voiceOptions.add(null);
        for(int i=0;i<offlineVoices.size();i++){Voice v=offlineVoices.get(i);voiceOptions.add(v);choices.add("Offline "+(i+1)+" · "+v.getName());}
        for(int i=0;i<onlineVoices.size();i++){Voice v=onlineVoices.get(i);voiceOptions.add(v);choices.add("Online "+(i+1)+" · "+v.getName());}
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(activity,android.R.layout.simple_spinner_item,choices){@Override public View getView(int p,View v,android.view.ViewGroup g){TextView t=(TextView)super.getView(p,v,g);t.setTextColor(FG);return t;}};adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);voicePick.setAdapter(adapter);
        // Online voices must be explicitly selected each time the module opens.
        String saved=prefs.getString("voice_v5_offline", "");int selection=0;
        for(int i=1;i<voiceOptions.size();i++){Voice v=voiceOptions.get(i);if(!v.isNetworkConnectionRequired()&&v.getName().equals(saved))selection=i;}
        voicePick.setSelection(selection);
        status.setText(!offlineVoices.isEmpty()?"Bereit. Audio starten und Notizen machen.":ready?"Keine Offline-Stimme. Online-Stimme bewusst auswählen oder Deutsch offline installieren.":"Keine deutsche Stimme verfügbar. In Android unter Text-in-Sprache installieren.");refresh();
    }
    private int drawCase(){if(deck.isEmpty()){for(int i=0;i<TelefonExercise.caseCount();i++)deck.add(i);Collections.shuffle(deck,random);caseRound=0;}caseRound++;return deck.remove(deck.size()-1);}
    private void newTask(){if(closed)return;halt();checked=false;notesSaved=false;plays=0;int mode=selectedMode;boolean isExam=effectiveExam();if(mode==TelefonExercise.COMPLETE)caseIndex=drawCase();task=TelefonExercise.create(random,mode,isExam,caseIndex);
        String instruction=mode==TelefonExercise.COMPLETE?"41 Grund für den Anruf:\n a) Angebot   b) Bestellung/Buchung   c) Beschwerde\n\n42 Name\n43 Telefonnummer\n44 Weitere Informationen\n45 Zu erledigen":mode==TelefonExercise.BATCH?"Notiere 5 Telefonnummern auf Papier. Nummeriere von 1 bis 5.":mode==TelefonExercise.NAME?"Notiere den Nachnamen auf Papier.":mode==TelefonExercise.NUMBER?"Notiere die Telefonnummer auf Papier.":"Notiere Nachname und Telefonnummer auf Papier.";
        paper.setText("✎ Auf Papier schreiben\n\n"+instruction);solution.setText("");solution.setVisibility(View.GONE);for(CheckBox m:marks){m.setChecked(false);m.setEnabled(true);m.setVisibility(View.GONE);}saveNotes.setEnabled(true);saveNotes.setVisibility(View.GONE);round.setText(mode==TelefonExercise.COMPLETE?"Situation "+caseRound+" / "+TelefonExercise.caseCount()+" · Lösung verborgen":"Neue Aufgabe · Lösung verborgen");status.setText(ready?"Höre zu und schreibe auf Papier.":"Deutsche Stimme wird vorbereitet …");refreshStats();refresh();scroll.post(()->scroll.smoothScrollTo(0,0));}
    private void refresh(){if(closed||task==null)return;play.setEnabled(ready&&!playing&&!checked&&(!effectiveExam()||plays==0));stop.setEnabled(playing);for(Button b:modeButtons)if(b!=null)b.setEnabled(!playing);exam.setVisibility(selectedMode==TelefonExercise.COMPLETE?View.VISIBLE:View.GONE);exam.setEnabled(!playing);speeds.setEnabled(!playing&&!effectiveExam());repeats.setEnabled(!playing&&!effectiveExam());voicePick.setEnabled(ready&&!playing);next.setEnabled(!playing);}
    private void start(){if(!ready||playing||checked||task==null||(effectiveExam()&&plays>0))return;float[] rates={.75f,.90f,1f,1.10f,1.25f,1.40f,1.60f,1.80f};rate=effectiveExam()?1f:rates[speeds.getSelectedItemPosition()];passes=effectiveExam()?1:repeats.getSelectedItemPosition()+1;
        int voice=voicePick.getSelectedItemPosition();
        Voice chosen=voice>0&&voice<voiceOptions.size()?voiceOptions.get(voice):null;
        if(chosen==null){
            if(offlineVoices.isEmpty()){status.setText("Bitte eine Online-Stimme auswählen oder eine deutsche Offline-Stimme installieren.");return;}
            int i=random.nextInt(offlineVoices.size());if(offlineVoices.size()>1&&offlineVoices.get(i).equals(sessionVoice))i=(i+1)%offlineVoices.size();chosen=offlineVoices.get(i);
        }
        if(tts.setVoice(chosen)!=TextToSpeech.SUCCESS){status.setText("Stimme nicht verfügbar. Andere Stimme wählen.");return;}
        sessionVoice=chosen;
        prefs.edit().putString("voice_v5_offline",voice>0&&!chosen.isNetworkConnectionRequired()?chosen.getName():"").putInt("speed",speeds.getSelectedItemPosition()).putInt("repeat",repeats.getSelectedItemPosition()).apply();
        plays++;part=0;pass=1;token++;playing=true;tts.setSpeechRate(rate);
        // Mild variation per exercise in automatic mode, never alter the chosen speed.
        tts.setPitch(voice==0&&!effectiveExam()?(.94f+random.nextFloat()*.14f):1f);refresh();speakPart();}
    private void speakPart(){if(closed||!playing)return;round.setText("Wiedergabe "+pass+" / "+passes);status.setText("Audio läuft · Angaben notieren …");currentId="telefon_"+token+"_"+pass+"_"+part;TelefonExercise.Part segment=task.parts.get(part);String spoken=segment.spoken;if(spoken.isEmpty()){final String id=currentId;h.post(()->partDone(id));return;}
        CharSequence audioText=spoken;
        if(segment.verbatim){SpannableString literal=new SpannableString(spoken);literal.setSpan(new TtsSpan.VerbatimBuilder(spoken).build(),0,literal.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);audioText=literal;}
        int result=tts.speak(audioText,TextToSpeech.QUEUE_FLUSH,null,currentId);if(result==TextToSpeech.ERROR){halt();plays=0;status.setText("Audio konnte nicht gestartet werden.");refresh();}}
    private void partDone(String id){if(closed||!playing||!id.equals(currentId))return;currentId="";int gap=task.parts.get(part).gap;if(gap<1000)gap=Math.round(gap/Math.max(.75f,rate));part++;if(part>=task.parts.size()){if(pass>=passes){playing=false;currentId="";round.setText("Audio beendet · "+(plays==1?"1 Start":plays+" Starts"));evaluate();return;}part=0;pass++;gap=1800;}final int current=token;h.postDelayed(()->{if(playing&&current==token)speakPart();},gap);}
    private void halt(){token++;currentId="";playing=false;if(tts!=null)tts.stop();}
    private void userStop(){halt();plays=0;status.setText("Wiedergabe gestoppt · Aufgabe nicht gewertet.");refresh();}
    void onHostPause(){if(!closed&&playing)userStop();if(!closed&&timerDeadline!=0){resetTimer();}}
    void close(){if(!closed)dialog.dismiss();}
    private void closeEngine(){closed=true;halt();h.removeCallbacksAndMessages(null);if(tts!=null){tts.shutdown();tts=null;}}
    private void evaluate(){if(task==null||checked||playing||plays==0)return;checked=true;StringBuilder b=new StringBuilder("MUSTERLÖSUNG\n\n");ArrayList<String> labels=new ArrayList<>();if(task.hasNotes()){b.append("41 Grund: ").append(task.reason.equals("Angebot")?"a) ":task.reason.equals("Bestellung/Buchung")?"b) ":"c) ").append(task.reason).append('\n');labels.add("Grund richtig");}if(task.hasName()){b.append("Name: ").append(task.name).append('\n');labels.add("Name richtig");}if(task.hasPhone()){b.append("Telefonnummer").append(task.mode==TelefonExercise.BATCH?"n:\n":": ").append(task.formatted).append('\n');if(task.mode==TelefonExercise.BATCH){for(int i=1;i<=5;i++)labels.add("Nummer "+i+" richtig");}else labels.add("Telefonnummer richtig");}if(task.hasNotes()){b.append("\n44 Weitere Informationen:\n").append(task.info1).append("\n\n45 Zu erledigen:\n").append(task.info2).append('\n');labels.add("Weitere Informationen inhaltlich richtig");labels.add("Zu erledigen inhaltlich richtig");}b.append("\nVOLLSTÄNDIGER HÖRTEXT\n\n").append(task.message);solution.setText(b);solution.setVisibility(View.VISIBLE);for(int i=0;i<labels.size();i++){CheckBox m=marks.get(i);m.setText(labels.get(i));m.setVisibility(View.VISIBLE);}saveNotes.setVisibility(View.VISIBLE);addScore(0,0);status.setText("Vergleiche deine Notizen auf Papier. Stichpunkte genügen.");round.setText("✓ Audio beendet · Lösung sichtbar");refresh();scroll.post(()->{int y=form.getTop()+solution.getTop();scroll.smoothScrollTo(0,y);});}
    private String day(){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());}
    private void ensureDay(){String d=day();if(!d.equals(prefs.getString("day","")))prefs.edit().putString("day",d).putInt("tasks",0).putInt("right",0).putInt("total",0).putInt("notesRight",0).putInt("notesTotal",0).putInt("paperRight",0).putInt("paperTotal",0).apply();}
    private void addScore(int correct,int total){ensureDay();prefs.edit().putInt("tasks",prefs.getInt("tasks",0)+1).putInt("right",prefs.getInt("right",0)+correct).putInt("total",prefs.getInt("total",0)+total).apply();refreshStats();}
    private void recordNotes(){if(!checked||notesSaved)return;notesSaved=true;ensureDay();int c=0,n=0;for(CheckBox m:marks)if(m.getVisibility()==View.VISIBLE){n++;if(m.isChecked())c++;m.setEnabled(false);}prefs.edit().putInt("paperRight",prefs.getInt("paperRight",0)+c).putInt("paperTotal",prefs.getInt("paperTotal",0)+n).apply();saveNotes.setEnabled(false);status.setText("Selbstbewertung gespeichert: "+c+" / "+n);refreshStats();}
    private void refreshStats(){ensureDay();stats.setText("Heute: "+prefs.getInt("tasks",0)+" Aufgaben · Selbstbewertung "+prefs.getInt("paperRight",0)+"/"+prefs.getInt("paperTotal",0));}

}
