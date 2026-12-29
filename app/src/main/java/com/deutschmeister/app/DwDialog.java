package com.deutschmeister.app;

import android.app.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.Dw;
import com.deutschmeister.core.BerufDiktat;
import com.deutschmeister.core.DiktatProgress;
import java.util.*;

final class DwDialog extends Dialog {
    private final Activity host;
    private final GuidedLernplan plan;
    private LinearLayout box,transport,optionsPanel;


    private boolean done;

    private StudioDialog studio;
    private Dw.Cards cards;

    DwDialog(Activity host,GuidedLernplan plan){
        super(host,android.R.style.Theme_Material_NoActionBar);
        this.host=host;this.plan=plan;
        setOwnerActivity(host);
        setOnDismissListener(d->{
            if(plan!=null && !host.isFinishing() && !host.isDestroyed()){
                plan.pauseClock();
                if(done){plan.review();plan.confirm();}
                else plan.returnToPlan();
            }
        });
    }
    private int dp(int x){return Math.round(x*host.getResources().getDisplayMetrics().density);}
    private void clear(){

        if(optionsPanel!=null)FocusOptions.close(optionsPanel);
        optionsPanel=new LinearLayout(host);optionsPanel.setOrientation(LinearLayout.VERTICAL);
        optionsPanel.setPadding(dp(12),dp(8),dp(12),dp(8));

        pauseMedia();

        session=null;
        ScrollView scroll=new ScrollView(host);
        scroll.setBackgroundColor(0xff111a25);scroll.setFitsSystemWindows(true);
        box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(12),dp(14),dp(40));
        scroll.addView(box);
        LinearLayout frame=new LinearLayout(host);frame.setOrientation(LinearLayout.VERTICAL);
        frame.setBackgroundColor(0xff111a25);frame.setFitsSystemWindows(true);
        scroll.setFitsSystemWindows(false);
        transport=new LinearLayout(host);transport.setOrientation(LinearLayout.VERTICAL);
        frame.addView(transport,new LinearLayout.LayoutParams(-1,-2));
        frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(frame);Design.bind(getWindow());
    }
    void pauseMedia(){if(studio!=null)studio.silence();stopSpeech();}
    @Override protected void onStop(){if(studio!=null)studio.dismiss();if(optionsPanel!=null)FocusOptions.close(optionsPanel);stopSpeech();if(speech!=null){speech.shutdown();speech=null;voiceReady=false;}super.onStop();}
    private TextView text(String s){
        TextView t=new TextView(host);t.setText(s);t.setTextColor(0xffe6eef7);
        t.setTextSize(17);t.setPadding(0,dp(8),0,dp(8));box.addView(t);return t;
    }
    private EditText input(String hint,int lines){
        EditText e=new EditText(host);e.setHint(hint);e.setSingleLine(false);FocusOptions.editor(e,1);
        e.setGravity(Gravity.TOP);e.setTextColor(Color.WHITE);e.setHintTextColor(0xffaec2d5);
        box.addView(e);return e;
    }
    private Button btn(String label,Runnable action){
        Button b=new Button(host);b.setText(label);b.setAllCaps(false);OwnMaterials.tint(b,label);
        b.setOnClickListener(v->action.run());box.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void option(View v){
        box.removeView(v);optionsPanel.addView(v,new LinearLayout.LayoutParams(-1,-2));
    }
    private void info(String s){Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
    void open(boolean practice){
        show();getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        try{cards=new Dw.Cards(host.getFilesDir());}
        catch(Exception e){info("Wortschatz konnte nicht geladen werden.");dismiss();return;}
        if(practice)review(0);else home();
    }

    private DiktatProgress store;
    private DiktatProgress.Session session;
    private TextView warning;
    private void saveProgress(){
        if(session!=null)warning.setVisibility(session.save()?View.GONE:View.VISIBLE);
    }
    private void home(){
        clear();btn("← Zurück",this::dismiss);
        store=new DiktatProgress(host.getFilesDir());
        text("Berufsdiktat · Niveau wählen").setTextColor(0xffffca76);
        int last=store.last();
        if(last>=0)btn("▶ Fortsetzen · "+BerufDiktat.title(last),()->lesson(last));
        for(int i=0;i<BerufDiktat.LEVELS.length;i++){
            int l=i;
            btn(BerufDiktat.LEVELS[i]+" · 10 Themen · 250 Texte",()->topics(l));
        }
    }
    private void topics(int l){
        clear();btn("← Niveau",this::home);
        text("Berufsdiktat · "+BerufDiktat.LEVELS[l]);
        for(int i=0;i<BerufDiktat.TOPICS.length;i++){
            int t=i;
            btn(BerufDiktat.TOPICS[t]+" · 25 Texte",()->texts(l,t));
        }
    }
    private void texts(int l,int t){
        clear();btn("← Themen",()->topics(l));
        for(int i=0;i<BerufDiktat.COUNT;i++){
            int id=BerufDiktat.id(l,t,i);
            btn(BerufDiktat.title(id)+(store.started(id)?" · Fortsetzen":""),()->lesson(id));
        }
    }
    private void lesson(int id){
        DiktatProgress.Session current;
        try{current=store.open(id);}catch(Exception e){info("Mitschrift konnte nicht geladen werden.");return;}
        clear();session=current;
        btn("← Texte",()->texts(BerufDiktat.level(id),BerufDiktat.topic(id)));
        Design.coach(text(BerufDiktat.title(id))).setTextColor(0xffffca76);
        warning=text("Nicht gespeichert! Bitte freien Speicher prüfen.");
        warning.setTextColor(0xffff8888);warning.setVisibility(View.GONE);
        if(store.started(id))saveProgress();
        automatic=current.automatic;
        btn("Satz für Satz · Mit Lehrer üben",()->{
            stopSpeech();
            studio=StudioDialog.open(host,"DIKTAT",BerufDiktat.title(id),current.script,null,
                Listening.speed(host),()->{if(plan!=null)plan.startClock();});
        });
        controls(current.script);
        EditText draft=input("Meine Mitschrift",1);
        draft.setText(current.draft);draft.setSelection(draft.length());
        draft.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                if(session==current&&!InlineEditor.active(draft)){
                    current.draft=s.toString();saveProgress();
                }
            }
        });
        TextView original=text("");original.setTextIsSelectable(true);
        btn("Mitschrift prüfen",()->{
            original.setText("");
            InlineEditor.check(draft,current.script,1);
            InlineEditor.onAnswer(draft,value->{if(session==current){current.draft=value;saveProgress();}});
        });
        btn("Manuskript anzeigen / verbergen",()->original.setText(original.length()==0?current.script:""));
        btn("Nicht verstanden · Wort / Satz speichern",()->{
            int a=original.getSelectionStart(),b=original.getSelectionEnd();
            EditText field=new EditText(getContext());field.setHint("Wort oder Wendung");
            if(a>=0&&b>a)field.setText(original.getText().subSequence(a,b));
            new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Wortschatz · B2 Beruf")
                .setView(field).setPositiveButton("Speichern",(d,w)->{
                    try{info(cards.add(field.getText().toString(),current.script));}catch(Exception e){info("Speichern fehlgeschlagen");}
                }).setNegativeButton("Abbrechen",null).show();
        });

        box.removeView(original);box.addView(original);
        if(id%BerufDiktat.COUNT<BerufDiktat.COUNT-1)btn("Nächster Text →",()->lesson(id+1));
        if(plan!=null)btn("Fertig · Lernplan",()->{done=true;dismiss();});
    }
    private android.speech.tts.TextToSpeech speech;
    private boolean voiceReady;
    private int speechToken;
    private Runnable resetButton;
    private void stopSpeech(){
        speechToken++;
        if(speech!=null)speech.stop();
        if(resetButton!=null){resetButton.run();resetButton=null;}
    }
    private boolean automatic,oneShot,hasVoice;
    private SeekBar sentences;
    private void say(List<String> lines,Dw.Sequence cursor,int[] index,int[] repeat,Button play,int token){
        if(token!=speechToken||speech==null)return;
        index[0]=cursor.index;session.sentence=index[0];saveProgress();
        sentences.setProgress(index[0]);
        play.setText("Ⅱ Satz "+(index[0]+1)+" / "+lines.size());
        String current=token+"-"+index[0]+"-"+cursor.played;
        speech.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
            public void onStart(String id){}
            public void onError(String id){
                if(Listening.belongs(id,current))host.runOnUiThread(()->{
                    if(token==speechToken){stopSpeech();info("Sprachausgabe fehlgeschlagen · deutsche Stimme prüfen");}
                });
            }
            public void onDone(String id){
                if(!current.equals(id))return;
                host.runOnUiThread(()->{
                    if(token!=speechToken)return;
                    int wait=cursor.afterPlayback(Listening.teacher(host)?1:repeat[0],automatic,oneShot);
                    if(wait==Dw.Sequence.HOLD){
                        stopSpeech();
                        return;
                    }
                    if(wait<0){
                        stopSpeech();
                    }else box.postDelayed(()->say(lines,cursor,index,repeat,play,token),wait);
                });
            }
        });
        if(Listening.dictate(host,speech,lines.get(cursor.index),android.speech.tts.TextToSpeech.QUEUE_FLUSH,current)==android.speech.tts.TextToSpeech.ERROR){
            stopSpeech();info("Deutsche Stimme nicht verfügbar");
        }
    }
    private void controls(String script){
        option(text("Satzweise · deutsche Stimme"));
        List<String> lines=Dw.sentences(script);
        if(lines.isEmpty())return;
        if(speech==null)speech=new android.speech.tts.TextToSpeech(host,result->host.runOnUiThread(()->{
            if(speech!=null&&result==0){voiceReady=speech.setLanguage(Locale.GERMANY)>=0;}
        }));
        option(btn("Stimmen verwalten",()->{stopSpeech();Listening.manage(host,speech,()->hasVoice=false);}));
        option(btn("Lehrer · Schreibpausen",()->{stopSpeech();Listening.teacherDialog(host,null);}));
        option(btn("Sprechtempo",()->{stopSpeech();Listening.tempo(host);}));
        hasVoice=false;
        int[] index={session.sentence},repeat={session.repeats};
        LinearLayout row=new LinearLayout(host);box.addView(row);
        Button play=btn("Satz "+(index[0]+1)+" / "+lines.size(),()->{}),times=btn("2×",()->{}),prev=btn("◀",()->{}),next=btn("▶",()->{});
        Button settings=btn("⚙",()->FocusOptions.show(host,"Einstellungen",optionsPanel));
        settings.setContentDescription("Einstellungen");settings.setTextSize(22);
        option(times);times.setText("Wiederholungen · "+repeat[0]+"×");
        for(Button b:new Button[]{prev,play,next,settings}){
            box.removeView(b);b.setPadding(0,0,0,0);row.addView(b,new LinearLayout.LayoutParams(0,-2,b==play?2.5f:1f));
        }
        times.setOnClickListener(v->{stopSpeech();repeat[0]=repeat[0]%4+1;session.repeats=repeat[0];saveProgress();times.setText("Wiederholungen · "+repeat[0]+"×");});
        sentences=new SeekBar(host);
        sentences.setMax(lines.size()-1);sentences.setProgress(index[0]);
        box.addView(sentences);
        sentences.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){stopSpeech();}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int pos,boolean user){
                if(user){stopSpeech();index[0]=pos;session.sentence=pos;saveProgress();play.setText("▶ Satz "+(pos+1)+" / "+lines.size());}
            }
        });
        CheckBox auto=new CheckBox(host);auto.setText("Auto ▶");auto.setTextColor(Color.WHITE);auto.setChecked(automatic);
        auto.setOnCheckedChangeListener((b,on)->{stopSpeech();automatic=on;session.automatic=on;saveProgress();});
        Button again=btn("↻ Noch einmal",()->{});
        box.removeView(again);
        LinearLayout more=new LinearLayout(host);box.addView(more);
        more.addView(again,new LinearLayout.LayoutParams(0,-2,1));
        optionsPanel.addView(auto,new LinearLayout.LayoutParams(-1,-2));
        if(host.getResources().getConfiguration().orientation!=android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            for(View control:new View[]{row,sentences,more}){
                box.removeView(control);
                transport.addView(control,new LinearLayout.LayoutParams(-1,-2));
            }
        }
        Runnable begin=()->{
            if(!voiceReady||speech==null||((!oneShot||!hasVoice)&&!Listening.apply(host,speech))){info("Bitte deutsche Sprachausgabe prüfen.");return;}
            if(oneShot)speech.setSpeechRate(Listening.speed(host));
            stopSpeech();hasVoice=true;if(plan!=null)plan.startClock();
            play.setText("Satz "+(index[0]+1)+" / "+lines.size());
            resetButton=()->play.setText("▶ Satz "+(index[0]+1)+" / "+lines.size());
            say(lines,new Dw.Sequence(lines.size(),index[0]),index,repeat,play,speechToken);
        };
        play.setOnClickListener(v->{
            if(resetButton!=null){stopSpeech();return;}
            oneShot=false;begin.run();
        });
        again.setOnClickListener(v->{stopSpeech();oneShot=true;begin.run();});
        prev.setOnClickListener(v->{stopSpeech();if(index[0]>0){index[0]--;play.performClick();}});
        next.setOnClickListener(v->{stopSpeech();if(index[0]+1<lines.size()){index[0]++;play.performClick();}});
    }
    private void review(int i){
        clear();btn("← Zurück",this::dismiss);
        List<String> due=cards.due();text("Wortschatz · DW · "+due.size()+" fällig");
        if(due.isEmpty()){text("Heute ist alles erledigt.");return;}
        String term=due.get(i%due.size());
        text(cards.prompt(term));EditText answer=input("Wort oder Wendung",1);
        btn("Antwort prüfen",()->{
            InlineEditor.check(answer,term,1);
            if(box.findViewWithTag("again")!=null)return;
            Listening.examples(box,term);
            btn("Noch einmal",()->rate(term,false,i+1)).setTag("again");
            btn("Gewusst · später wiederholen",()->rate(term,true,i));
        });
    }
    private void rate(String t,boolean known,int i){
        try{cards.rate(t,known);review(i);}catch(Exception e){info("Speichern fehlgeschlagen");}
    }
}
