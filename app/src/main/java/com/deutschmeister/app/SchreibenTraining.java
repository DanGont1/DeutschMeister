package com.deutschmeister.app;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Independent, full-screen paper dictation. The solution stays hidden until completion. */
final class SchreibenTraining {
    private static final int BG=0xff121923, FG=0xfff0f3f8, SUB=0xffaebdcc, GOLD=0xffffc76b, BLUE=0xff263649, GREEN=0xff69df91;
    private static final float[] RATES={.60f,.75f,.85f,1f,1.10f,1.25f,1.40f,1.60f,1.80f,2f,.50f};
    private static final String[] RATE_LABELS={"0,60×","0,75×","0,85×","1,00×","1,10×","1,25×","1,40×","1,60×","1,80×","2,00×","0,50×"};
    private static final String[] MODES={"Ganzer Text","Ganze Sätze","Bis 5 Wörter","Bis 8 Wörter"};
    private static final int[] WRITING_PAUSES={0,3,5,8,10,15,20,30};
    private static final int[] REPEAT_PAUSES={0,1,2,3,5};
    private final DiktatActivity host;
    private final int category;
    private SchreibenMaterial.Entry[] entries;
    private final String key;
    private final Dialog dialog;
    private final SharedPreferences prefs;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ArrayList<Voice> voices=new ArrayList<>();
    private LinearLayout shell, setup, session;
    private DigitalAnswer setupAnswer, sessionAnswer;
    private TextView title, task, stats, setupStatus, sessionTitle, progress, sessionStatus, body;
    private Button select, modeBtn, speedBtn, repeatBtn, pauseBtn, repeatGapBtn, voiceBtn, start, pause, stop, next;
    private ProgressBar bar;
    private ScrollView resultScroll;
    private TextToSpeech tts;
    private boolean ready, closed, active, paused, pending, complete;
    private int selected, modeIndex, rateIndex, repeatIndex, pauseIndex, repeatGapIndex;
    private int serial,displayed;
    private boolean replay;
    private String currentId="",voiceName="";
    private long waitUntil, remainingWait, startedAt, pausedAt, pausedTotal;
    private SchreibenMaterial.Sequence seq;
    private SchreibenMaterial.Entry entry;
    private StudioDialog studio;
    private TextView planTimer;
    private boolean guidedMode(){return host.guided()!=null&&host.guided().ownsWriting(category);}
    int categoryForPlan(){return category;}


    SchreibenTraining(DiktatActivity activity,int cat){
        host=activity;category=cat;key=SchreibenMaterial.KEYS[cat];
        prefs=host.getSharedPreferences("schreiben_training_v1",Context.MODE_PRIVATE);
        entries=loadEntries();selected=clamp(prefs.getInt(key+"_index",0),entries.length);
        modeIndex=clamp(prefs.getInt(key+"_mode",1),MODES.length);
        rateIndex=clamp(prefs.getInt(key+"_rate",2),RATES.length);
        repeatIndex=clamp(prefs.getInt(key+"_repeat",1),5);
        pauseIndex=clamp(prefs.getInt(key+"_pause",3),WRITING_PAUSES.length);
        repeatGapIndex=clamp(prefs.getInt(key+"_gap",2),REPEAT_PAUSES.length);
        voiceName=prefs.getString(key+"_voice","");
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        build();dialog.setOnDismissListener(d->{boolean back=guidedMode()&&host.currentWriting(this)&&!host.guided().isSwitching();if(back)host.guided().leave();dispose();if(back&&!host.isFinishing())host.guidedShowPlan();});dialog.show();
        Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.setStatusBarColor(BG);w.setNavigationBarColor(BG);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        refreshSetup();if(guidedMode())restoreGuided();
        tts=new TextToSpeech(host,result->h.post(()->initVoice(result)));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){h.post(()->speechDone(id));}
            @Override public void onError(String id){h.post(()->{if(active&&!paused&&Listening.belongs(id,currentId))error("Sprachausgabe fehlgeschlagen. Andere Stimme wählen.");});}
        });
    }
    private String module(){return new String[]{"FORUM","COMPLAINT","PRESENT"}[category];}
    private SchreibenMaterial.Entry[] loadEntries(){String[][] rows=ExerciseTools.append(host,SharedStudy.writing(category),host.learningRoute().name(),module());SchreibenMaterial.Entry[] result=new SchreibenMaterial.Entry[rows.length];for(int i=0;i<rows.length;i++)result[i]=new SchreibenMaterial.Entry(rows[i][0],rows[i][1],rows[i][2]);return result;}
    private static int clamp(int x,int n){return Math.max(0,Math.min(x,n-1));}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(LinearLayout parent){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.HORIZONTAL);parent.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;}
    private TextView label(LinearLayout p,String text,int size,int color){TextView t=new TextView(host);t.setText(text);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(3),dp(6),dp(3),dp(6));p.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button button(LinearLayout p,String text,Runnable action,boolean weighted){Button b=new Button(host);b.setText(text);b.setTextColor(FG);b.setAllCaps(false);b.setBackgroundTintList(ColorStateList.valueOf(BLUE));LinearLayout.LayoutParams lp=weighted?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(3),dp(2),dp(3));p.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    private ScrollView scroll(LinearLayout parent,LinearLayout content){ScrollView s=new ScrollView(host);s.setFillViewport(true);s.setVerticalScrollBarEnabled(true);parent.addView(s,new LinearLayout.LayoutParams(-1,0,1));s.addView(content,new ScrollView.LayoutParams(-1,-2));return s;}
    private void build(){
        shell=vertical();shell.setBackgroundColor(BG);shell.setPadding(dp(12),dp(8),dp(12),dp(8));
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});
        dialog.setContentView(shell);Design.bind(dialog.getWindow());shell.setFocusableInTouchMode(true);shell.requestFocus();shell.requestApplyInsets();
        setup=vertical();shell.addView(setup,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout options=vertical();options.setPadding(dp(12),0,dp(12),dp(8));
        LinearLayout top=row(setup);
        button(top,guidedMode()?"← Lernplan":"← Lernbereich",()->{if(guidedMode()){if(active&&!paused)togglePause();host.guided().returnToPlan();}else close();},true);
        OwnMaterials.button(top,host,host.learningRoute().name(),module());button(top,"⚙ Einstellungen",()->FocusOptions.show(host,"Audio & Stimmen",options),true);
        Design.coach(label(setup,SchreibenMaterial.TITLES[category],19,GOLD)).setTypeface(null,Typeface.BOLD);
        if(guidedMode())host.guided().attachLabel(label(setup,"",13,GOLD));
        stats=label(options,"",13,SUB);
        button(options,"+ Eigene Aufgabe hinzufügen",()->ExerciseTools.add(host,host.learningRoute().name(),module(),()->{entries=loadEntries();selected=entries.length-1;saveSettings();refreshSetup();FocusOptions.close(options);}),false);
        modeBtn=button(options,"",()->choose("Diktat-Modus",MODES,modeIndex,i->{modeIndex=i;saveSettings();refreshSetup();}),false);
        speedBtn=button(options,"",()->choose("Geschwindigkeit",RATE_LABELS,rateIndex,i->{rateIndex=i;saveSettings();refreshSetup();}),false);
        repeatBtn=button(options,"",()->choose("Wiederholungen",new String[]{"1×","2×","3×","4×","5×"},repeatIndex,i->{repeatIndex=i;saveSettings();refreshSetup();}),false);
        pauseBtn=button(options,"",()->choose("Schreibpause",seconds(WRITING_PAUSES),pauseIndex,i->{pauseIndex=i;saveSettings();refreshSetup();}),false);
        repeatGapBtn=button(options,"",()->choose("Pause zwischen Wiederholungen",seconds(REPEAT_PAUSES),repeatGapIndex,i->{repeatGapIndex=i;saveSettings();refreshSetup();}),false);
        button(options,"Lehrer · Schreibpausen",()->Listening.teacherDialog(host,null),false);
        button(options,"Stimmen verwalten",()->{if(!active)Listening.manage(host,tts,()->{voices.clear();voiceName="";initVoice(TextToSpeech.SUCCESS);});},false);
        voiceBtn=button(options,"Stimme wird geladen …",this::chooseVoice,false);
        label(options,"Offline ist Standard. Bei Online-Stimmen kann der Übungstext an den Sprachdienst übertragen werden.",12,SUB);
        LinearLayout content=vertical();scroll(setup,content);
        LinearLayout selectRow=row(content);select=button(selectRow,"Text auswählen ▾",this::chooseText,true);
        button(selectRow,"Nächster ▶",()->move(1),true).setVisibility(guidedMode()?View.GONE:View.VISIBLE);
        title=Design.coach(label(content,"",17,GOLD));title.setTypeface(null,Typeface.BOLD);
        button(content,"Satz für Satz · Mit Lehrer üben",()->{
            SchreibenMaterial.Entry item=entries[selected];
            studio=StudioDialog.open(host,module(),SchreibenMaterial.TITLES[category]+" · "+item.title,
                item.text,voiceName.isEmpty()?null:selectedVoice(),RATES[rateIndex],
                ()->{if(guidedMode())host.guided().startClock();});
        },false);
        task=label(content,"",15,FG);FocusOptions.prompt(host,task,"Vollständige Aufgabe",3);
        start=button(content,"▶ Anhören / Diktat",this::start,false);start.setEnabled(false);
        setupAnswer=new DigitalAnswer(content,host,"Eigene Antwort auf Deutsch …",5);
        setupStatus=label(content,"Deutsche Stimmen werden geladen …",12,SUB);setupStatus.setMaxLines(3);
        session=vertical();shell.addView(session,new LinearLayout.LayoutParams(-1,0,1));
        sessionTitle=label(session,"",17,GOLD);sessionTitle.setTypeface(null,Typeface.BOLD);
        progress=label(session,"",13,FG);bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);session.addView(bar,new LinearLayout.LayoutParams(-1,dp(6)));
        LinearLayout controls=row(session);pause=button(controls,"Ⅱ Pause",this::togglePause,true);stop=button(controls,"■ Stop / Zurück",()->{if(guidedMode()){if(active)togglePause();else host.guided().returnToPlan();}else backToSetup();},true);
        LinearLayout transport=row(session);
        button(transport,"◀",()->listenAgain(-1),true);
        button(transport,"↻ Noch einmal",()->listenAgain(0),true);
        button(transport,"Weiter ▶",()->listenAgain(1),true);
        sessionStatus=label(session,"",12,SUB);sessionStatus.setMaxLines(2);
        if(guidedMode()){planTimer=label(session,"",14,GOLD);host.guided().attachLabel(planTimer);button(session,"← Lernplan",()->{if(active&&!paused)togglePause();host.guided().returnToPlan();},false);}
        LinearLayout transcript=vertical();resultScroll=scroll(session,transcript);
        sessionAnswer=new DigitalAnswer(transcript,host,"Eigene Mitschrift / Antwort …",3);
        setupAnswer.retry(this::start);sessionAnswer.retry(()->{cancel();start();});
        body=label(transcript,"",20,FG);body.setLineSpacing(dp(4),1.08f);body.setTextIsSelectable(true);
        next=button(session,guidedMode()?"Fertig – Weiter":"Nächster Text ▶",()->{if(guidedMode())host.guided().confirm();else{backToSetup();move(1);}},false);next.setVisibility(View.GONE);
        session.setVisibility(View.GONE);
    }
    private interface Choice{void pick(int i);}
    private void choose(String caption,String[] values,int checked,Choice callback){
        new AlertDialog.Builder(host).setTitle(caption).setSingleChoiceItems(values,checked,(d,i)->{d.dismiss();callback.pick(i);}).setNegativeButton("Abbrechen",null).show();
    }
    private static String[] seconds(int[] values){String[] s=new String[values.length];for(int i=0;i<s.length;i++)s[i]=values[i]+" s";return s;}
    private void chooseText(){if(guidedMode()){int min=Integer.MAX_VALUE;for(int i=0;i<entries.length;i++)min=Math.min(min,prefs.getInt(key+"_attempts_"+i,0));String[] status=new String[entries.length];for(int i=0;i<status.length;i++)status[i]=(prefs.getInt(key+"_attempts_"+i,0)>min?"🔴 ":i==selected?"🟢 ":"⚪ ")+(i+1)+". "+entries[i].title;new AlertDialog.Builder(host).setTitle("Themen · automatischer Durchlauf").setItems(status,null).setPositiveButton("OK",null).show();return;}String[] names=new String[entries.length];for(int i=0;i<names.length;i++)names[i]=(prefs.getBoolean(key+"_done_"+i,false)?"✓ ":"")+(i+1)+". "+entries[i].title;choose("Text auswählen",names,selected,i->{selected=i;saveSettings();refreshSetup();});}
    private void move(int delta){if(guidedMode())return;selected=Math.floorMod(selected+delta,entries.length);saveSettings();refreshSetup();}
    private void saveSettings(){prefs.edit().putInt(key+"_index",selected).putInt(key+"_mode",modeIndex).putInt(key+"_rate",rateIndex).putInt(key+"_repeat",repeatIndex).putInt(key+"_pause",pauseIndex).putInt(key+"_gap",repeatGapIndex).putString(key+"_voice",voiceName).apply();}
    private String date(){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());}
    private void refreshSetup(){if(closed)return;SchreibenMaterial.Entry e=entries[selected];title.setText(e.title+" · "+e.wordCount()+" Wörter");task.setText(e.task);setupAnswer.bind(prefs,answerKey(),true);setupAnswer.configure(e.task,e.text,0);select.setText("Text "+(selected+1)+" / "+entries.length+" auswählen ▾");modeBtn.setText("Diktat: "+MODES[modeIndex]+" ▾");speedBtn.setText("Geschwindigkeit: "+RATE_LABELS[rateIndex]+" ▾");repeatBtn.setText("Wiederholungen: "+(repeatIndex+1)+"× ▾");pauseBtn.setText("Schreibpause: "+WRITING_PAUSES[pauseIndex]+" s ▾");repeatGapBtn.setText("Pause zwischen Wiederholungen: "+REPEAT_PAUSES[repeatGapIndex]+" s ▾");
        Voice chosen=selectedVoice();voiceBtn.setText(!ready?"Deutsche Stimme wird vorbereitet …":chosen==null?"Stimme auswählen ▾":"Stimme: "+(voiceName.isEmpty()?"Automatisch (offline)":voiceLabel(chosen))+" ▾");voiceBtn.setEnabled(ready&&!voices.isEmpty());start.setEnabled(ready&&chosen!=null);int n=0;for(int i=0;i<entries.length;i++)if(prefs.getBoolean(key+"_done_"+i,false))n++;stats.setText("Heute: "+prefs.getInt(key+"_day_"+date(),0)+" Diktate · "+n+" / "+entries.length+" Texte bearbeitet");
    }
    private void initVoice(int result){if(closed||tts==null)return;try{if(result==TextToSpeech.SUCCESS){int lang=tts.setLanguage(Locale.GERMANY);if(lang>=TextToSpeech.LANG_AVAILABLE){Set<Voice> available=tts.getVoices();if(available!=null)for(Voice v:available)if(Listening.visible(host,v)&&"de".equals(v.getLocale().getLanguage())&&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled")))voices.add(v);voices.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(Comparator.comparingInt(Voice::getQuality).reversed()).thenComparing(Voice::getName));ready=!voices.isEmpty();}}}catch(Exception e){ready=false;}
        if(ready){if(!voiceName.isEmpty()&&voices.stream().noneMatch(v->voiceName.equals(v.getName())))voiceName="";setupStatus.setText(selectedVoice()!=null?"Bereit · Text bleibt bis zum Ende verborgen.":"Keine Offline-Stimme. Bitte eine Stimme auswählen oder installieren.");}else{setupStatus.setText("Keine deutsche Stimme verfügbar. Android-Text-in-Sprache prüfen.");}refreshSetup();
    }
    private String voiceLabel(Voice v){return (v.isNetworkConnectionRequired()?"Online":"Offline")+" · "+v.getName();}
    private Voice selectedVoice(){if(!voiceName.isEmpty())for(Voice v:voices)if(v.getName().equals(voiceName))return v;for(Voice v:voices)if(!v.isNetworkConnectionRequired())return v;return null;}
    private String answerKey(){return "digital_"+host.learningRoute().name()+"_"+key+"_"+(selected<SchreibenMaterial.DATA[category].length?String.valueOf(selected):DigitalAnswer.id(entries[selected].task+"|"+entries[selected].text));}
    private void digitalWrite(){
        final SchreibenMaterial.Entry e=entries[selected];final String draftKey=answerKey();
        LinearLayout wrap=vertical();wrap.setPadding(dp(16),dp(8),dp(16),dp(8));label(wrap,e.task,16,FG);
        TextView count=label(wrap,"",14,SUB);
        EditText field=new EditText(host);field.setHint("Eigene Antwort auf Deutsch …");field.setGravity(android.view.Gravity.TOP);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);FocusOptions.editor(field,1);field.setText(prefs.getString(draftKey,""));wrap.addView(field,new LinearLayout.LayoutParams(-1,-2));
        Runnable refresh=()->{String value=InlineEditor.answer(field).trim();count.setText((value.isEmpty()?0:value.split("\\s+").length)+" Wörter · automatisch lokal gespeichert");};
        field.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(!InlineEditor.active(field)){prefs.edit().putString(draftKey,s.toString()).apply();refresh.run();}}public void afterTextChanged(android.text.Editable s){}});
        refresh.run();TextView feedback=label(wrap,"",16,GOLD);button(wrap,"Antwort prüfen",()->{
            InlineEditor.check(field,e.text,0);
            InlineEditor.onAnswer(field,value->{prefs.edit().putString(draftKey,value).apply();refresh.run();});
        },false);button(wrap,"Freie Antwort mit KI prüfen",()->ExerciseTools.review(host,e.task,e.text,InlineEditor.answer(field),feedback,()->InlineEditor.answer(field)),false);ScrollView sc=new ScrollView(host);sc.addView(wrap);new AlertDialog.Builder(host).setTitle(e.title).setView(sc).setNegativeButton("Schließen",null).setPositiveButton("Musterlösung vergleichen",(d,w)->new AlertDialog.Builder(host).setTitle("Musterlösung").setMessage(e.text).setPositiveButton("OK",null).show()).show();
    }
    private void chooseVoice(){if(!ready)return;String[] labels=new String[voices.size()+1];labels[0]="Automatisch · markierte Stimmen";int checked=0;for(int i=0;i<voices.size();i++){labels[i+1]=voiceLabel(voices.get(i));if(voices.get(i).getName().equals(voiceName))checked=i+1;}choose("Deutsche Stimme",labels,checked,i->{voiceName=i==0?"":voices.get(i-1).getName();saveSettings();setupStatus.setText(selectedVoice()==null?"Keine Offline-Stimme installiert.":"Stimme ausgewählt.");refreshSetup();});}
    private void start(){if(closed||active||!ready||tts==null)return;Voice chosen=voiceName.isEmpty()?Listening.next(host,voices):selectedVoice();if(chosen==null)return;if(tts.setVoice(chosen)!=TextToSpeech.SUCCESS){setupStatus.setText("Stimme konnte nicht aktiviert werden.");return;}if(tts.setSpeechRate(RATES[rateIndex])!=TextToSpeech.SUCCESS){setupStatus.setText("Geschwindigkeit nicht unterstützt.");return;}tts.setPitch(1f);entry=entries[selected];seq=new SchreibenMaterial.Sequence(SchreibenMaterial.split(entry.text,modeIndex),Listening.teacher(host)?1:repeatIndex+1);
        replay=false;displayed=0;active=true;paused=false;pending=false;complete=false;remainingWait=0;pausedTotal=0;startedAt=SystemClock.elapsedRealtime();setup.setVisibility(View.GONE);session.setVisibility(View.VISIBLE);sessionAnswer.bind(prefs,answerKey(),true);sessionAnswer.configure(entry.task,entry.text,1);next.setVisibility(View.GONE);sessionTitle.setText(SchreibenMaterial.TITLES[category]+" · "+entry.title);body.setText("✎ Auf Papier oder digital schreiben\n\n"+entry.task+"\n\nDer Mustertext erscheint automatisch nach der letzten Schreibpause.");resultScroll.scrollTo(0,0);pause.setEnabled(true);pause.setText("Ⅱ Pause");stop.setText("■ Stop / Zurück");bar.setMax(seq.total());bar.setProgress(0);if(guidedMode()){stop.setText("■ Pause");host.guided().startClock();captureGuided();}speak();}
    private void listenAgain(int delta){
        if(closed||seq==null||!ready||tts==null||(!active&&!complete))return;
        int target=displayed+delta;
        if(target<0)return;
        if(target>=seq.parts.size()){if(active&&seq.finished())finishSession();return;}
        ++serial;currentId="";tts.stop();
        if(active&&paused)pausedTotal+=Math.max(0,SystemClock.elapsedRealtime()-pausedAt);
        paused=false;pending=false;displayed=target;
        if(active){
            seq.index=target;seq.repeat=0;seq.done=target*seq.repeats;
            pause.setText("Ⅱ Pause");
            if(guidedMode())host.guided().startClock();
        }
        replay=delta==0||complete;
        if(!replay){speak();return;}
        if(active)seq.repeat=seq.repeats-1;
        currentId="extra_"+serial;
        progress.setText("↻ Abschnitt "+(target+1)+" / "+seq.parts.size());
        sessionStatus.setText("Noch einmal …");
        if(Listening.dictate(host,tts,seq.parts.get(target),TextToSpeech.QUEUE_FLUSH,currentId)==TextToSpeech.ERROR)
            sessionStatus.setText("Audio nicht verfügbar");
    }
    private void speak(){if(!active||paused||closed)return;if(seq.finished()){finishSession();return;}replay=false;displayed=seq.index;pending=false;currentId="schreiben_"+(++serial);progress.setText((modeIndex==0?"Ganzer Text":"Abschnitt "+(seq.index+1)+" / "+seq.parts.size())+" · Wiederholung "+(seq.repeat+1)+" / "+seq.repeats);sessionStatus.setText("Audio läuft …");bar.setProgress(seq.done);if(Listening.dictate(host,tts,seq.current(),TextToSpeech.QUEUE_FLUSH,currentId)==TextToSpeech.ERROR)error("Audio konnte nicht gestartet werden.");}
    private void speechDone(String id){
        if(replay&&id.equals(currentId)&&!closed&&!paused){
            currentId="";replay=false;
            if(active){
                seq.done=displayed*seq.repeats+seq.repeats-1;
                seq.advance();bar.setProgress(seq.done);
                togglePause();
            }
            sessionStatus.setText("↻ Noch einmal oder Weiter ▶");return;
        }
        if(closed||!active||paused||!id.equals(currentId))return;currentId="";boolean repeat=seq.advance();bar.setProgress(seq.done);scheduleWait((repeat?REPEAT_PAUSES[repeatGapIndex]:WRITING_PAUSES[pauseIndex])*1000L);}
    private void scheduleWait(long duration){if(!active||paused)return;pending=true;waitUntil=SystemClock.elapsedRealtime()+duration;int gen=++serial;waitTick(gen);}
    private void waitTick(int gen){if(closed||!active||paused||gen!=serial||!pending)return;long left=Math.max(0,waitUntil-SystemClock.elapsedRealtime());if(left==0){pending=false;if(seq.finished())finishSession();else speak();return;}sessionStatus.setText((seq.finished()?"Letzte Schreibpause":seq.repeat>0?"Nächste Wiederholung":"Schreibpause")+" · "+((left+999)/1000)+" s");h.postDelayed(()->waitTick(gen),Math.min(250,left));}
    private void togglePause(){if(!active||closed)return;if(paused&&(!ready||tts==null||selectedVoice()==null)){sessionStatus.setText("Deutsche Stimme wird vorbereitet. Bitte erneut versuchen.");return;}if(!paused){paused=true;pausedAt=SystemClock.elapsedRealtime();remainingWait=pending?Math.max(0,waitUntil-pausedAt):0;++serial;currentId="";tts.stop();pause.setText("▶ Weiter");sessionStatus.setText(pending?"Pausiert · Schreibpause wird fortgesetzt":"Pausiert · aktueller Abschnitt wird wiederholt");if(guidedMode()){host.guided().pauseClock();captureGuided();}}else{pausedTotal+=Math.max(0,SystemClock.elapsedRealtime()-pausedAt);paused=false;pause.setText("Ⅱ Pause");if(guidedMode()){tts.setVoice(selectedVoice());tts.setSpeechRate(RATES[rateIndex]);tts.setPitch(1f);host.guided().startClock();}if(pending)scheduleWait(remainingWait);else speak();}}
    private void finishSession(){if(!active||complete||closed)return;StudyDayStats.record(host,category==0?LernplanEngine.Kind.FORUM:category==1?LernplanEngine.Kind.COMPLAINT:LernplanEngine.Kind.PRESENT,StudyDayStats.sentences(entry.text),-1);active=false;complete=true;paused=false;pending=false;currentId="";long seconds=Math.max(0,(SystemClock.elapsedRealtime()-startedAt-pausedTotal)/1000);String day=date();prefs.edit().putBoolean(key+"_done_"+selected,true).putInt(key+"_day_"+day,prefs.getInt(key+"_day_"+day,0)+1).putLong(key+"_seconds_"+day,prefs.getLong(key+"_seconds_"+day,0L)+seconds).putInt(key+"_attempts_"+selected,prefs.getInt(key+"_attempts_"+selected,0)+1).apply();progress.setText("✓ Diktat abgeschlossen · "+entry.wordCount()+" Wörter");bar.setProgress(seq.total());pause.setEnabled(false);sessionStatus.setText("Vergleiche den Mustertext mit deinen Notizen auf Papier.");stop.setText("← Zur Auswahl");body.setText("MUSTERLÖSUNG\n\n"+entry.text);resultScroll.post(()->resultScroll.scrollTo(0,0));next.setVisibility(View.VISIBLE);if(guidedMode()){stop.setText("← Lernplan");host.guided().review();captureGuided();}}
    private void cancel(){active=false;paused=false;pending=false;++serial;currentId="";h.removeCallbacksAndMessages(null);if(tts!=null)tts.stop();}
    private void error(String msg){if(guidedMode()){if(active&&!paused)togglePause();sessionStatus.setText(msg);return;}backToSetup();setupStatus.setText(msg);}
    private void backToSetup(){cancel();session.setVisibility(View.GONE);setup.setVisibility(View.VISIBLE);refreshSetup();}
    void onHostPause(){if(studio!=null)studio.silence();if(active&&!paused)togglePause();else if(complete&&replay)cancel();}
    void close(){if(!closed)dialog.dismiss();}
    private void dispose(){if(studio!=null)studio.dismiss();if(closed)return;closed=true;cancel();if(tts!=null){tts.shutdown();tts=null;}}

    void captureGuided(){if(!guidedMode())return;try{org.json.JSONObject j=new org.json.JSONObject();j.put("selected",selected);j.put("started",entry!=null&&(active||complete));j.put("complete",complete);j.put("mode",modeIndex);j.put("rate",rateIndex);j.put("repeat",repeatIndex);j.put("pause",pauseIndex);j.put("gap",repeatGapIndex);j.put("voice",voiceName);if(seq!=null){j.put("displayed",displayed);j.put("index",seq.index);j.put("rep",seq.repeat);j.put("done",seq.done);}j.put("pending",pending);j.put("remaining",pending?(paused?remainingWait:Math.max(0,waitUntil-SystemClock.elapsedRealtime())):0);j.put("activeMs",active?Math.max(0,(paused?pausedAt:SystemClock.elapsedRealtime())-startedAt-pausedTotal):0);j.put("scroll",resultScroll.getScrollY());host.guided().saveSnapshot(j);}catch(Exception ignored){}}
    private void restoreGuided(){org.json.JSONObject j=host.guided().snapshot();if(!j.optBoolean("started"))return;selected=clamp(j.optInt("selected",selected),entries.length);modeIndex=clamp(j.optInt("mode",modeIndex),MODES.length);rateIndex=clamp(j.optInt("rate",rateIndex),RATES.length);repeatIndex=clamp(j.optInt("repeat",repeatIndex),5);pauseIndex=clamp(j.optInt("pause",pauseIndex),WRITING_PAUSES.length);repeatGapIndex=clamp(j.optInt("gap",repeatGapIndex),REPEAT_PAUSES.length);voiceName=j.optString("voice",voiceName);entry=entries[selected];seq=new SchreibenMaterial.Sequence(SchreibenMaterial.split(entry.text,modeIndex),Listening.teacher(host)?1:repeatIndex+1);seq.index=Math.max(0,Math.min(seq.parts.size(),j.optInt("index")));displayed=clamp(j.optInt("displayed",seq.index),seq.parts.size());seq.repeat=Math.max(0,Math.min(seq.repeats-1,j.optInt("rep")));seq.done=Math.max(0,Math.min(seq.total(),j.optInt("done")));complete=j.optBoolean("complete");active=!complete;paused=active;pending=j.optBoolean("pending",false)&&active;remainingWait=j.optLong("remaining",0);pausedAt=SystemClock.elapsedRealtime();startedAt=pausedAt-j.optLong("activeMs",0);pausedTotal=0;setup.setVisibility(View.GONE);session.setVisibility(View.VISIBLE);sessionAnswer.bind(prefs,answerKey(),true);sessionAnswer.configure(entry.task,entry.text,1);sessionTitle.setText(SchreibenMaterial.TITLES[category]+" · "+entry.title);bar.setMax(seq.total());bar.setProgress(seq.done);if(complete){progress.setText("✓ Diktat abgeschlossen");body.setText("MUSTERLÖSUNG\n\n"+entry.text);pause.setEnabled(false);next.setVisibility(View.VISIBLE);stop.setText("← Lernplan");sessionStatus.setText("Korrektur fortsetzen · Fertig bestätigen");}else{body.setText("✎ Auf Papier oder digital schreiben\n\n"+entry.task+"\n\nDer Mustertext erscheint am Ende.");progress.setText("Abschnitt "+(displayed+1)+" / "+seq.parts.size()+" · Wiederholung "+(seq.repeat+1));pause.setEnabled(true);pause.setText("▶ Weiter");stop.setText("■ Pause");sessionStatus.setText("Gespeicherte Aufgabe · Weiter zum Fortsetzen");}int y=j.optInt("scroll",0);resultScroll.post(()->resultScroll.scrollTo(0,y));}

}
