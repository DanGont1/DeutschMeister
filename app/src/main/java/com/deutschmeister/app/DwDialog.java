package com.deutschmeister.app;

import android.app.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.Dw;
import java.util.*;

final class DwDialog extends Dialog {
    private final Activity host;
    private final GuidedLernplan plan;
    private LinearLayout box,transport,optionsPanel;
    private VideoView player;
    private int generation;
    private boolean done;
    private List<Dw> entries;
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
        generation++;
        pauseMedia();finishSpeech=null;
        if(player!=null)player.stopPlayback();
        player=null;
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
        setContentView(frame);
    }
    void pauseMedia(){stopSpeech();if(player!=null&&player.isPlaying())player.pause();}
    @Override protected void onStop(){if(optionsPanel!=null)FocusOptions.close(optionsPanel);generation++;stopSpeech();if(speech!=null){speech.shutdown();speech=null;voiceReady=false;}if(player!=null)player.stopPlayback();super.onStop();}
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
    private boolean topic;
    private void home(){
        clear();btn("← Zurück",this::dismiss);
        text("Diktat · B2 Beruf").setTextColor(0xffffca76);
        btn(Dw.sections[0],()->load(0));
        btn(Dw.sections[1],()->load(1));
    }
    private void load(int section){
        topic=section==1;
        clear();btn("← Diktat",this::home);
        TextView state=text("Lade aktuelle Ausgabe …");
        int token=generation;
        new Thread(()->{
            try{
                List<Dw> list=Dw.list(section);
                host.runOnUiThread(()->{
                    if(token!=generation)return;
                    entries=list;lesson(0);
                });
            }catch(Exception e){host.runOnUiThread(()->state.setText("DW nicht erreichbar. Bitte Verbindung prüfen."));}
        }).start();
    }
    private void lesson(int index){
        clear();btn("← Diktat",this::home);
        if(plan!=null){plan.attachLabel(text(""));plan.startClock();}
        Dw item=entries.get(index);text(item.title).setTextColor(0xffffca76);
        int token=generation;TextView state=text("Lade …");
        boolean withTest=topic;
        new Thread(()->{
            try{
                Dw.Lesson data=item.lesson(withTest);
                host.runOnUiThread(()->{if(token==generation)play(index,item,data,state);});
            }catch(Exception e){host.runOnUiThread(()->{
                if(token==generation){state.setText("DW-Beitrag nicht verfügbar.");next(index);}
            });}
        }).start();
    }
    private void next(int index){
        if(!topic)btn("Weiter · Alltagsdeutsch →",()->load(1));
        if(index+1<entries.size())btn(topic?"Nächstes Thema →":"Ältere Ausgabe →",()->lesson(index+1));
        if(plan!=null)btn("Fertig · Lernplan",()->{done=true;dismiss();});
    }
    private android.speech.tts.TextToSpeech speech;
    private boolean voiceReady;
    private int speechToken;
    private Runnable resetButton,finishSpeech;
    private void stopSpeech(){
        speechToken++;
        if(speech!=null)speech.stop();
        if(resetButton!=null){resetButton.run();resetButton=null;}
    }
    private boolean automatic,oneShot,hasVoice;
    private SeekBar sentences;
    private void say(List<String> lines,Dw.Sequence cursor,int[] index,int[] repeat,Button play,int token){
        if(token!=speechToken||speech==null)return;
        index[0]=cursor.index;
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
                        if(finishSpeech!=null)finishSpeech.run();
                    }else box.postDelayed(()->say(lines,cursor,index,repeat,play,token),wait);
                });
            }
        });
        if(Listening.dictate(host,speech,lines.get(cursor.index),android.speech.tts.TextToSpeech.QUEUE_FLUSH,current)==android.speech.tts.TextToSpeech.ERROR){
            stopSpeech();info("Deutsche Stimme nicht verfügbar");
        }
    }
    private void controls(VideoView media,Button toggle,String script,TextView state){
        int token=generation;
        SeekBar seek=new SeekBar(host);box.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){stopSpeech();}
            public void onProgressChanged(SeekBar s,int p,boolean user){}
            public void onStopTrackingTouch(SeekBar s){media.seekTo(s.getProgress());}
        });
        seek.post(new Runnable(){public void run(){
            if(generation!=token)return;
            int len=media.getDuration(),at=Math.max(0,media.getCurrentPosition());
            if(len>0&&!seek.isPressed()){
                seek.setMax(len);seek.setProgress(at);
                state.setText("DW  "+Dw.time(at/1000)+" / "+Dw.time(len/1000));
            }
            seek.postDelayed(this,450);
        }});
        option(text("Satzweise · deutsche Stimme"));
        List<String> lines=Dw.sentences(script);
        if(lines.isEmpty())return;
        if(speech==null)speech=new android.speech.tts.TextToSpeech(host,result->host.runOnUiThread(()->{
            if(speech!=null&&result==0){voiceReady=speech.setLanguage(Locale.GERMANY)>=0;}
        }));
        option(btn("Stimmen verwalten",()->{stopSpeech();Listening.manage(host,speech,()->hasVoice=false);}));
        option(btn("Lehrer · Schreibpausen",()->{stopSpeech();if(media.isPlaying()){media.pause();toggle.setText("▶ Weiter");}Listening.teacherDialog(host,null);}));
        option(btn("Sprechtempo",()->{stopSpeech();if(media.isPlaying()){media.pause();toggle.setText("▶ Weiter");}Listening.tempo(host);}));
        hasVoice=false;
        int[] index={0},repeat={2};
        LinearLayout row=new LinearLayout(host);box.addView(row);
        Button play=btn("Satz 1 / "+lines.size(),()->{}),times=btn("2×",()->{}),prev=btn("◀",()->{}),next=btn("▶",()->{});
        Button settings=btn("⚙",()->FocusOptions.show(host,"Einstellungen",optionsPanel));
        settings.setContentDescription("Einstellungen");settings.setTextSize(22);
        option(times);times.setText("Wiederholungen · 2×");
        for(Button b:new Button[]{prev,play,next,settings}){
            box.removeView(b);b.setPadding(0,0,0,0);row.addView(b,new LinearLayout.LayoutParams(0,-2,b==play?2.5f:1f));
        }
        times.setOnClickListener(v->{stopSpeech();repeat[0]=repeat[0]%4+1;times.setText("Wiederholungen · "+repeat[0]+"×");});
        sentences=new SeekBar(host);
        sentences.setMax(lines.size()-1);
        box.addView(sentences);
        sentences.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){stopSpeech();}
            public void onStopTrackingTouch(SeekBar s){}
            public void onProgressChanged(SeekBar s,int pos,boolean user){
                if(user){stopSpeech();index[0]=pos;play.setText("▶ Satz "+(pos+1)+" / "+lines.size());}
            }
        });
        CheckBox auto=new CheckBox(host);auto.setText("Auto ▶");auto.setTextColor(Color.WHITE);auto.setChecked(automatic);
        auto.setOnCheckedChangeListener((b,on)->{stopSpeech();automatic=on;});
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
            if(media.isPlaying())media.pause();toggle.setText("▶ DW");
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
    private void play(int index,Dw item,Dw.Lesson data,TextView state){
        state.setText("Verbinde mit DW …");
        VideoView media=new VideoView(host);player=media;
        box.addView(media,new LinearLayout.LayoutParams(-1,dp(2)));
        LinearLayout row=new LinearLayout(host);box.addView(row);
        Button toggle=btn("▶ DW",()->{}),rewind=btn("↶ 5 s",()->media.seekTo(Math.max(0,media.getCurrentPosition()-5000)));
        for(Button b:new Button[]{toggle,rewind}){
            box.removeView(b);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setEnabled(false);
        }
        android.media.MediaPlayer[] prepared={null};
        controls(media,toggle,data.script,state);
        toggle.setOnClickListener(v->{
            stopSpeech();
            if(media.isPlaying()){media.pause();toggle.setText("▶ Weiter");}
            else{media.start();try{prepared[0].setPlaybackParams(new android.media.PlaybackParams().setSpeed(Listening.speed(host)));}catch(Exception e){state.setText("Tempo nicht verfügbar");}toggle.setText("Ⅱ Pause");if(plan!=null)plan.startClock();}
        });
        String[] parts=Dw.portions(data.script);
        Spinner scope=new Spinner(getContext());scope.setPopupBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xff223448));
        if(!topic&&parts.length>1){
            List<String> options=new ArrayList<>();options.add("Ganze Ausgabe");
            for(int i=1;i<=parts.length;i++)options.add("Meldung "+i);
            scope.setAdapter(new ArrayAdapter<>(getContext(),android.R.layout.simple_spinner_dropdown_item,options));optionsPanel.addView(scope);
        }
        EditText draft=input("Meine Mitschrift",4);
        draft.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        List<CheckBox> checks=new ArrayList<>();
        List<EditText> blanks=new ArrayList<>();
        if(topic){
            text(data.instruction());
            for(int i=0;i<data.test.size();i++){
                if(data.generated){text(data.prompt(i));blanks.add(input("Antwort",1));}
                else{
                    CheckBox b=new CheckBox(getContext());b.setText(data.prompt(i));
                    b.setTextColor(Color.WHITE);b.setTextSize(16);box.addView(b);checks.add(b);
                }
            }
        }

        TextView original=text("");original.setTextIsSelectable(true);original.setTextColor(0xffc7e9d8);
        Button check=btn(topic?"Test prüfen":"Mitschrift prüfen",()->{});
        TextView feedback=text("");
        Button save=btn("Nicht verstanden · Wort / Satz speichern",()->{
            int a=original.getSelectionStart(),b=original.getSelectionEnd();
            EditText field=new EditText(getContext());field.setHint("Wort oder Wendung");
            if(a>=0&&b>a)field.setText(original.getText().subSequence(a,b));
            new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Wortschatz · B2 Beruf")
                .setView(field).setPositiveButton("Speichern",(d,w)->{
                    try{info(cards.add(field.getText().toString(),data.script));}catch(Exception e){info("Speichern fehlgeschlagen");}
                }).setNegativeButton("Abbrechen",null).show();
        });
        box.removeView(save);box.addView(save,box.indexOfChild(draft)+1);
        box.removeView(original);box.addView(original);
        btn("Manuskript anzeigen / verbergen",()->{
            int pos=scope.getSelectedItemPosition();
            original.setText(original.length()==0?(pos>0?parts[pos-1]:data.script):"");
        });
        int[] lastScope={0};
        scope.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(position==lastScope[0])return;
                lastScope[0]=position;
                InlineEditor.reset(draft);original.setText("");
            }
        });
        check.setOnClickListener(v->{
            original.setText("");
            if(!topic){
                int pos=scope.getSelectedItemPosition();
                InlineEditor.check(draft,pos>0?parts[pos-1]:data.script,1);
            }else{
                List<String> values=new ArrayList<>();
                for(int i=0;i<blanks.size();i++){
                    EditText b=blanks.get(i);values.add(InlineEditor.answer(b));
                    InlineEditor.check(b,data.solution(i),2,false);
                }
                for(CheckBox b:checks)values.add(b.isChecked()?"Ja":"Nein");
                String grade=data.grade(values);
                feedback.setText(data.generated?grade.split("\n",2)[0]:grade);
            }
        });
        if(topic){
            Button compare=btn("Mitschrift prüfen",()->{
                original.setText("");InlineEditor.check(draft,data.script,1);
            });
            box.removeView(compare);box.addView(compare,box.indexOfChild(draft)+1);
        }
        else{box.removeView(check);box.addView(check,box.indexOfChild(draft)+1);}
        next(index);
        media.setOnPreparedListener(mp->{prepared[0]=mp;toggle.setEnabled(true);rewind.setEnabled(true);state.setText("DW · "+mp.getDuration()/1000+" s");});
        finishSpeech=()->{if(player==media)toggle.setText("▶ DW");};
        media.setOnCompletionListener(mp->{if(player==media)finishSpeech.run();});
        media.setOnErrorListener((mp,w,e)->{state.setText("Wiedergabe fehlgeschlagen · Manuskript über Prüfen");return true;});
        media.setVideoPath(item.media);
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
