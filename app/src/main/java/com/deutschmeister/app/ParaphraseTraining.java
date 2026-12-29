package com.deutschmeister.app;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/** Offline paper dictation and staged meaning reveal; checkpoints are local. */
final class ParaphraseTraining {
    private static final int BG=0xff121923, FG=0xfff0f3f8, GOLD=0xffffc76b, BLUE=0xff263649, RED=0xffff7979, GREEN=0xff69df91;
    private static final String FREE="paraphrase_free_v1";
    private static final float[] RATES={.65f,.75f,.85f,1f,1.15f,1.3f,1.5f,1.7f,2f,.5f};
    private final DiktatActivity host;
    private final GuidedLernplan coordinator;
    private final boolean guided,professional;
    private final ParaphraseLibrary library;
    private List<String[]> rows;
    private String freeKey(){return FREE+(professional?"_beruf":"");}
    private String lastKey(){return "para_last_"+(professional?"beruf":"b1b2");}
    private String categoryTitle(){return professional?"B2–B2 Beruf · Synonyme & Umformulierungen":"B1–B2 · Umformulierungen";}
    private String firstLabel(){return professional?"B2 · Gleichbedeutend":"B1 · Gleichbedeutend";}
    private String targetLabel(){return professional?"B2-Beruf":"B2";}
    private final SharedPreferences p;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Dialog dialog;
    private TextToSpeech tts;
    private TextView title, status, german, romanian;
    private Button play, stop, reveal, meaning, easyAudio, clockButton;
    private Button[] grades=new Button[3];
    private Button progressButton,importButton,exportButton;
    private RadioGroup spelling;
    private DigitalAnswer digitalAnswer;
    private int spellingGrade=-1;
    private boolean submitted;
    private Spinner speed, repetitions, voicePick;
    private final ArrayList<Voice> voiceOptions=new ArrayList<>();
    private String savedVoice="";
    private int index, phase, speedIndex, repeatIndex, remaining, generation;
    private boolean heard, ready, closed, speaking, b1Audio, programmaticClose, autoStartPending;
    private String currentId="";

    ParaphraseTraining(DiktatActivity a, GuidedLernplan c, boolean inPlan, boolean autoStart, boolean pro){
        host=a;coordinator=c;guided=inPlan;professional=pro;autoStartPending=autoStart;p=a.getSharedPreferences(LernplanTraining.STORE,Context.MODE_PRIVATE);library=new ParaphraseLibrary(a);rows=library.rows(pro);
        JSONObject state=guided?c.snapshot():read(p.getString(freeKey(),"{}"));
        if(state.has("paraphrase_professional")&&state.optBoolean("paraphrase_professional")!=professional)state=new JSONObject();
        if(professional&&!state.has("paraphrase_professional"))state=new JSONObject();
        index=state.optInt("paraphrase_index",library.choose(pro,p.getInt(lastKey(),-1)));
        if(index<0||index>=rows.size()){index=library.choose(pro,-1);state=new JSONObject();}
        phase=Math.max(0,Math.min(2,state.optInt("paraphrase_phase",0)));
        heard=state.optBoolean("paraphrase_heard",false)||phase>0;
        spellingGrade=state.optInt("paraphrase_spelling",-1);
        remaining=Math.max(0,Math.min(3,state.optInt("paraphrase_remaining",0)));b1Audio=state.optBoolean("paraphrase_b1",false);
        speedIndex=Math.max(0,Math.min(RATES.length-1,p.getInt("paraphrase_speed",2)));
        repeatIndex=Math.max(0,Math.min(2,p.getInt("paraphrase_repeat",1)));
        savedVoice=p.getString("paraphrase_voice_v2","");
        dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);build();
        dialog.setOnDismissListener(d->{dispose();if(!programmaticClose)coordinator.paraphraseDismissed(this,guided);});
        dialog.show();if(dialog.getWindow()!=null){dialog.getWindow().setLayout(-1,-1);dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        render();
        tts=new TextToSpeech(a,result->h.post(()->initVoice(result)));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            @Override public void onStart(String id){}
            @Override public void onDone(String id){h.post(()->audioDone(id));}
            @Override public void onError(String id){h.post(()->{if(!closed&&Listening.belongs(id,currentId))audioError();});}
        });
    }
    private static JSONObject read(String s){try{return new JSONObject(s);}catch(Exception e){return new JSONObject();}}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(LinearLayout l,String s,int size,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(6),0,dp(6));l.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button button(LinearLayout l,String s,Runnable action){Button b=new Button(host);b.setAllCaps(false);b.setText(s);b.setTextColor(FG);b.setBackgroundTintList(ColorStateList.valueOf(BLUE));l.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->action.run());return b;}
    private Spinner select(LinearLayout l,String[] labels,int chosen){Spinner s=new Spinner(host);ArrayAdapter<String> a=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,labels);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(chosen);l.addView(s,new LinearLayout.LayoutParams(-1,-2));return s;}
    private void build(){
        LinearLayout shell=col();shell.setBackgroundColor(BG);shell.setPadding(dp(14),dp(10),dp(14),dp(10));
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(14)+i.getSystemWindowInsetLeft(),dp(10)+i.getSystemWindowInsetTop(),dp(14)+i.getSystemWindowInsetRight(),dp(10)+i.getSystemWindowInsetBottom());return i;});
        dialog.setContentView(shell);Design.bind(dialog.getWindow());shell.setFocusableInTouchMode(true);shell.requestFocus();
        LinearLayout options=col();options.setPadding(dp(12),0,dp(12),dp(8));
        LinearLayout header=col();header.setOrientation(LinearLayout.HORIZONTAL);shell.addView(header,new LinearLayout.LayoutParams(-1,-2));
        Button back=button(header,guided?"← Lernplan":"← Lernbereich",dialog::dismiss);back.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        OwnMaterials.button(header,host,host.learningRoute().name(),professional?"PROFESSIONAL":"PARAPHRASE");Button config=button(header,"⚙ Einstellungen",()->FocusOptions.show(host,"Audio & Aufgaben",options));config.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        if(guided)coordinator.attachLabel(text(shell,"",13,GOLD));
        text(options,"Geschwindigkeit",14,FG);speed=select(options,new String[]{"0,65×","0,75×","0,85×","1,00×","1,15×","1,30×","1,50×","1,70×","2,00×","0,50×"},speedIndex);
        text(options,"Deutsche Stimme · Stimme auswählen",14,FG);
        button(options,"Lehrer · Schreibpausen",()->Listening.teacherDialog(host,null));
        button(options,"Stimmen verwalten",()->{if(!speaking)Listening.manage(host,tts,()->{savedVoice="";initVoice(TextToSpeech.SUCCESS);});});
        voicePick=select(options,new String[]{"Stimmen werden geladen …"},0);
        voicePick.setEnabled(false);
        text(options,"Offline ist Standard. Bei Auswahl einer Online-Stimme kann Übungstext an den Sprachdienst übertragen werden.",12,FG);
        text(options,"Wiederholungen",14,FG);repetitions=select(options,new String[]{"1×","2×","3×"},repeatIndex);
        Button own=new Button(host);own.setText("+ Eigene Aufgabe hinzufügen");own.setAllCaps(false);options.addView(own);own.setOnClickListener(v->ExerciseTools.add(host,professional?"BERUF":"B1_B2",professional?"PROFESSIONAL":"PARAPHRASE",()->{rows=library.rows(professional);render();FocusOptions.close(options);}));
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=col();scroll.addView(body);
        title=Design.coach(text(body,"",17,GOLD));title.setMaxLines(2);
        text(body,"Höre den "+targetLabel()+"-Satz und formuliere ihn um.",15,FG);
        LinearLayout playback=col();playback.setOrientation(LinearLayout.HORIZONTAL);body.addView(playback,new LinearLayout.LayoutParams(-1,-2));
        play=button(playback,"▶ Anhören",()->startAudio(false));play.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button again=button(playback,"↻ Noch einmal",()->{
            if(!ready||closed)return;
            halt();remaining=1;startAudio(b1Audio);
        });
        again.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        stop=button(playback,"Ⅱ Stop / Pause",this::pauseAudio);stop.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        digitalAnswer=new DigitalAnswer(body,host,"Eigene Mitschrift / Umformulierung …",4);
        digitalAnswer.retry(()->{halt();phase=0;heard=false;remaining=0;render();startAudio(false);});
        status=text(body,"Deutsche Offline-Stimme wird vorbereitet …",12,GOLD);status.setMaxLines(3);
        if(guided)clockButton=button(body,"▶ Lernzeit fortsetzen",()->{if(coordinator.isRunning())pauseAudio();else if(heard) {coordinator.startClock();render();}});
        reveal=button(body,professional?"Lösung anzeigen · B2 und B2-Beruf":"Lösung anzeigen · B2 und B1",()->{if(!heard||speaking)return;phase=Math.max(1,phase);capture();render();});
        german=text(body,"",20,FG);german.setTextIsSelectable(true);
        spelling=new RadioGroup(host);spelling.setOrientation(RadioGroup.VERTICAL);body.addView(spelling);
        for(int i=0;i<2;i++){RadioButton rb=new RadioButton(host);rb.setId(310+i);rb.setText(i==0?"Schreibweise · mit Fehlern":"Schreibweise · richtig");rb.setTextColor(FG);spelling.addView(rb);}
        if(spellingGrade==0||spellingGrade==1)spelling.check(310+spellingGrade);
        spelling.setOnCheckedChangeListener((group,id)->{spellingGrade=id>=310&&id<=311?id-310:-1;capture();});
        easyAudio=button(body,professional?"▶ B2-Alternative anhören":"▶ B1 anhören",()->startAudio(true));
        meaning=button(body,"Rumänische Bedeutung anzeigen",()->{if(phase<1||speaking)return;phase=2;if(guided)coordinator.review();capture();render();});
        romanian=text(body,"",19,FG);romanian.setTextIsSelectable(true);

        String[] labels={"🔴 Nicht verstanden · morgen","🟠 Teilweise verstanden · in 3 Tagen","🟢 Vollständig verstanden · in 7 Tagen"};
        for(int i=0;i<3;i++){final int grade=i;grades[i]=button(body,labels[i],()->finishItem(grade));}
        progressButton=button(options,"Themenstatus",this::showProgress);
        importButton=button(options,"Neue Sätze importieren",()->{pauseAudio();ParaphraseLibrary.chooseImport(host);});
        exportButton=button(options,"Lernfortschritt exportieren",()->{pauseAudio();ParaphraseLibrary.chooseExport(host);});
        shell.requestApplyInsets();
    }
    private Voice selectedVoice(){
        if(voicePick==null||voiceOptions.isEmpty())return null;
        int i=voicePick.getSelectedItemPosition();
        if(i>0&&i<voiceOptions.size())return voiceOptions.get(i);
        for(int n=1;n<voiceOptions.size();n++)if(!voiceOptions.get(n).isNetworkConnectionRequired())return voiceOptions.get(n);
        return null;
    }
    private void initVoice(int result){
        if(closed||tts==null)return;
        ArrayList<Voice> available=new ArrayList<>();
        try{if(result==TextToSpeech.SUCCESS&&tts.setLanguage(Locale.GERMANY)>=TextToSpeech.LANG_AVAILABLE){
            Set<Voice> voices=tts.getVoices();
            if(voices!=null)for(Voice v:voices)if(Listening.visible(host,v)&&"de".equals(v.getLocale().getLanguage())&&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled")))available.add(v);
        }}catch(Exception ignored){}
        available.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(Comparator.comparingInt(Voice::getQuality).reversed()).thenComparing(Voice::getName));
        voiceOptions.clear();voiceOptions.add(null);voiceOptions.addAll(available);
        ArrayList<String> names=new ArrayList<>();names.add("Automatisch · markierte Stimmen");int chosen=0,offline=0,online=0;
        for(int i=1;i<voiceOptions.size();i++){
            Voice v=voiceOptions.get(i);names.add((v.isNetworkConnectionRequired()?"Online "+(++online):"Offline "+(++offline))+" · "+v.getName());
            if(v.getName().equals(savedVoice))chosen=i;
        }
        ArrayAdapter<String> adapter=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        voicePick.setAdapter(adapter);voicePick.setSelection(chosen);
        ready=!available.isEmpty();
        status.setText(!ready?"Keine deutsche Stimme. Android-Text-in-Sprache prüfen.":selectedVoice()==null?"Keine Offline-Stimme. Bitte eine Online-Stimme auswählen oder Deutsch offline installieren.":"Bereit · Audio starten.");
        voicePick.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                if(closed||!ready||speaking)return;
                savedVoice=pos>0&&pos<voiceOptions.size()?voiceOptions.get(pos).getName():"";
                p.edit().putString("paraphrase_voice_v2",savedVoice).apply();
                if(selectedVoice()==null)status.setText("Bitte eine verfügbare deutsche Stimme auswählen.");
                else if(!heard)status.setText("Stimme ausgewählt · Audio starten.");
                render();
            }
        });
        render();if(autoStartPending&&ready&&selectedVoice()!=null&&phase==0){autoStartPending=false;startAudio(false);}
    }
    private void render(){if(closed)return;String[] row=rows.get(index);digitalAnswer.bind(p,"digital_para_"+professional+"_"+DigitalAnswer.id(row[1]),false);digitalAnswer.configure("Formuliere den Satz um: "+row[0],row[1],0);
        title.setText(categoryTitle()+"\nSatz "+(index+1)+" / "+rows.size()+ (library.early(professional,index)?" · Freie Wiederholung":""));
        progressButton.setText("Themenstatus · "+rows.size()+" Paare");
        german.setText(targetLabel()+" · Diktat\n"+row[1]+"\n\n"+firstLabel()+"\n"+row[0]);german.setVisibility(phase>=1?View.VISIBLE:View.GONE);spelling.setVisibility(phase>=1?View.VISIBLE:View.GONE);
        romanian.setText("ROMÂNĂ · "+targetLabel()+"\n"+row[4]+"\n\nROMÂNĂ · "+(professional?"B2":"B1")+"\n"+row[2]+"\n\nSPRACHLICHE STRUKTUR\n"+row[3]);romanian.setVisibility(phase>=2?View.VISIBLE:View.GONE);
        play.setEnabled(ready&&!speaking&&selectedVoice()!=null);voicePick.setEnabled(ready&&!speaking);stop.setEnabled(speaking||(guided&&coordinator.isRunning()));speed.setEnabled(!speaking);repetitions.setEnabled(!speaking);
        reveal.setEnabled(heard&&!speaking&&phase==0);meaning.setVisibility(phase>=1?View.VISIBLE:View.GONE);meaning.setEnabled(phase==1&&!speaking);easyAudio.setVisibility(phase>=1?View.VISIBLE:View.GONE);easyAudio.setEnabled(ready&&!speaking&&selectedVoice()!=null);for(Button b:grades){b.setVisibility(phase>=2?View.VISIBLE:View.GONE);b.setEnabled(phase==2&&!speaking&&!submitted);}importButton.setEnabled(!speaking);exportButton.setEnabled(!speaking);
        if(clockButton!=null){clockButton.setVisibility(heard?View.VISIBLE:View.GONE);clockButton.setText(coordinator.isRunning()?"Ⅱ Lernzeit pausieren":"▶ Lernzeit fortsetzen");}
    }
    private void startAudio(boolean simple){
        if(closed||!ready||speaking||(simple&&phase<1))return;
        Voice chosen=voicePick.getSelectedItemPosition()==0?Listening.next(host,voiceOptions):selectedVoice();if(chosen==null){status.setText("Bitte eine deutsche Stimme auswählen.");return;}
        if(tts.setVoice(chosen)!=TextToSpeech.SUCCESS){status.setText("Stimme nicht verfügbar. Bitte andere Stimme auswählen.");return;}
        autoStartPending=false;
        speedIndex=speed.getSelectedItemPosition();repeatIndex=repetitions.getSelectedItemPosition();
        p.edit().putInt("paraphrase_speed",speedIndex).putInt("paraphrase_repeat",repeatIndex).apply();
        if(Listening.teacher(host))remaining=1;
        else if(remaining<=0||b1Audio!=simple)remaining=simple?1:repeatIndex+1;
        b1Audio=simple;
        if(tts.setSpeechRate(RATES[speedIndex])!=TextToSpeech.SUCCESS){status.setText("Geschwindigkeit nicht verfügbar.");return;}
        speaking=true;generation++;render();speak();
    }
    private void speak(){if(closed||!speaking)return;currentId="paraphrase_"+(++generation);String sentence=rows.get(index)[b1Audio?0:1];
        if(Listening.dictate(host,tts,sentence,TextToSpeech.QUEUE_FLUSH,currentId)==TextToSpeech.ERROR){audioError();return;}
        if(guided)coordinator.startClock();status.setText("Audio läuft · hier oder auf Papier schreiben …");capture();render();
    }
    private void audioDone(String id){if(closed||!speaking||!id.equals(currentId))return;currentId="";if(--remaining>0){capture();final int gen=generation;status.setText("Wiederholung folgt …");h.postDelayed(()->{if(!closed&&speaking&&generation==gen)speak();},1500);return;}
        speaking=false;if(!b1Audio)heard=true;status.setText(phase==0?"Audio beendet · schreibe den Satz fertig und prüfe dann die Lösung.":"Audio beendet · vergleiche die Bedeutungen.");capture();render();
    }
    private void halt(){generation++;currentId="";speaking=false;h.removeCallbacksAndMessages(null);if(tts!=null)tts.stop();}
    private void audioError(){halt();if(guided)coordinator.pauseClock();status.setText("Audio konnte nicht abgespielt werden. Bitte erneut versuchen.");capture();render();}
    private void pauseAudio(){if(closed)return;autoStartPending=false;halt();if(guided)coordinator.pauseClock();status.setText("Pausiert · der aktuelle Satz bleibt erhalten.");capture();render();}
    void beforeBackground(){if(!closed)pauseAudio();}
    void capture(){if(closed)return;try{JSONObject j=new JSONObject();j.put("paraphrase_index",index);j.put("paraphrase_professional",professional);j.put("paraphrase_spelling",spellingGrade);j.put("paraphrase_phase",phase);j.put("paraphrase_heard",heard);j.put("paraphrase_remaining",remaining);j.put("paraphrase_b1",b1Audio);if(guided)coordinator.saveSnapshot(j);else p.edit().putString(freeKey(),j.toString()).commit();}catch(Exception ignored){}}
    void refreshLibrary(){if(closed)return;rows=library.rows(professional);render();}
    private void finishItem(int grade){if(closed||submitted||phase!=2||speaking)return;submitted=true;
        library.rate(professional,index,grade,spellingGrade);
        StudyDayStats.record(host,professional?LernplanEngine.Kind.PROFESSIONAL:LernplanEngine.Kind.PARAPHRASE,1,grade);
        StudyDayStats.spelling(host,professional?LernplanEngine.Kind.PROFESSIONAL:LernplanEngine.Kind.PARAPHRASE,spellingGrade);
        p.edit().putInt(lastKey(),index).remove(freeKey()).commit();
        if(guided){coordinator.confirmParaphrase();return;}
        int nextIndex=library.choose(professional,index);index=nextIndex;phase=0;heard=false;remaining=0;b1Audio=false;spellingGrade=-1;spelling.clearCheck();submitted=false;status.setText("Nächster Satz · Audio starten.");capture();render();if(ready)startAudio(false);
    }
    private void showProgress(){int n=rows.size();String[] items=new String[n];for(int i=0;i<n;i++){int g=library.grade(professional,i);long due=library.due(professional,i);String label=g==0?"🔴 Nicht verstanden":g==1?"🟠 Teilweise":g==2?"🟢 Verstanden":library.attempts(professional,i)>0?"✓ Früher bearbeitet":"⚪ Neu";items[i]=(i==index?"▶ ":"")+"Satz "+(i+1)+" · "+label+(due!=Long.MIN_VALUE?" · "+java.time.LocalDate.ofEpochDay(due):"");}new android.app.AlertDialog.Builder(host).setTitle(library.progress(professional)).setItems(items,null).setPositiveButton("OK",null).show();}
    void close(){programmaticClose=true;dispose();dialog.dismiss();}
    private void dispose(){if(closed)return;if(!submitted)capture();halt();closed=true;if(tts!=null){tts.shutdown();tts=null;}}
}
