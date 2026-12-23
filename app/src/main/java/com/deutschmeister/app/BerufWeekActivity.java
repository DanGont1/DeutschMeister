package com.deutschmeister.app;

import android.app.*;
import android.content.*;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.tts.*;
import android.widget.*;
import android.view.*;
import android.text.*;
import com.deutschmeister.core.BerufWeek;
import java.io.*;
import java.util.*;

public final class BerufWeekActivity extends Activity {
    private LinearLayout box;
    private SharedPreferences progress;
    private TextToSpeech tts;
    private MediaPlayer player;
    private boolean ready;
    private int generation;
    private BerufWeek session;
    private TextView status;
    private EditText answer;
    private final List<Voice> voices=new ArrayList<>();
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private void screen(){
        stop();generation++;answer=null;
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff111a25);scroll.setFitsSystemWindows(true);
        box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18),dp(18),dp(18),dp(32));scroll.addView(box);setContentView(scroll);
    }
    private TextView label(String s){
        TextView v=new TextView(this);v.setTextSize(17);v.setTextColor(0xffe6eef7);
        v.setText(s);v.setPadding(0,dp(6),0,dp(6));box.addView(v);return v;
    }
    private void title(String s){TextView v=label(s);v.setTextColor(0xffffca76);v.setTextSize(23);}
    private Button btn(String s,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);OwnMaterials.tint(b,s);b.setOnClickListener(v->action.run());box.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        progress=getSharedPreferences("beruf_week",0);
        tts=new TextToSpeech(this,result->{
            if(result!=TextToSpeech.SUCCESS||tts==null)return;
            ready=tts.setLanguage(Locale.GERMANY)>=0;
            if(ready&&tts.getVoices()!=null)for(Voice v:tts.getVoices())
                if(!v.isNetworkConnectionRequired()&&v.getLocale().equals(Locale.GERMANY))voices.add(v);
        });
        int mode=getIntent().getIntExtra("mode",-1);
        int day=BerufWeek.today();
        if(mode==2)imports(true,true);
        else if(mode>=0)start(day%5,mode==0?0:6,null);
        else menu();
    }
    @Override public void onBackPressed(){if(session==null)finish();else menu();}
    private void menu(){
        session=null;screen();
        btn("← Lernplan",this::finish);
        title("Hörübungen · B2 Beruf");
        label("Mo–Fr · 45 Min. als Richtwert\n10 Min. Diktat · 10 Min. Dialog · 10 Min. Sprache · 15 Min. Schreiben und Sprechen");
        for(int i=0;i<5;i++){
            int day=i,step=progress.getInt(BerufWeek.key(i),0);
            btn((i==BerufWeek.today()?"Heute · ":"")+BerufWeek.label(i)+(step>=17?" ✓ · wiederholen":step>0?" · fortsetzen":""),
                ()->start(day,step>=17?0:step,null));
        }
        title("Sa / So · Prüfungstraining");
        btn("TELC / DTB · Originalaudio",()->imports(true,true));
        btn("Eigene Diktate",()->imports(false,false));
        btn("Eigene Dialoge",()->imports(false,true));
        btn("Audio-Bibliothek · verwalten",()->startActivity(new Intent(this,DiktatActivity.class).putExtra("dm_module","manage").putExtra("dm_level","ALL")));
    }
    private void imports(boolean exam,boolean listen){
        session=null;screen();btn("← Hörübungen",this::menu);
        title(exam?"TELC / DTB · Importe":listen?"Hören · Meine Übungen":"Diktat · Meine Übungen");
        if(!exam)btn("+ Material",()->OwnMaterials.open(this,"BERUF",listen?"HOEREN":"DIKTAT"));
        else btn("Audio-Bibliothek · Import / Player",()->startActivity(new Intent(this,DiktatActivity.class).putExtra("dm_module","manage").putExtra("dm_level","ALL")));
        btn("Aktualisieren",()->imports(exam,listen));
        status=label("Laden …");int token=generation;
        new Thread(()->{
            try{
                List<BerufWeek.Track> all=new ArrayList<>();
                if(exam)PublishingSources.scan(this,(name,text,level,file)->{
                    if(file!=null||!text.isEmpty())all.add(new BerufWeek.Track(name,text,file,null,true));
                });
                else all.addAll(BerufWeek.own(new File(getFilesDir(),"practice-v3"),listen));
                runOnUiThread(()->{
                    if(token!=generation)return;
                    status.setText(all.isEmpty()?"Keine passenden Importe.":all.size()+" · Importierte Materialien, keine offizielle Auswertung");
                    for(BerufWeek.Track track:all)btn((track.file==null?"[TTS] ":"")+track.title,()->start(exam?Math.max(5,BerufWeek.today()):BerufWeek.today()%5,listen?6:0,track));
                });
            }catch(Exception e){runOnUiThread(()->{if(token==generation)status.setText(e.getMessage());});}
        }).start();
    }
    private void start(int day,int step,BerufWeek.Track track){session=new BerufWeek(day,step,track);lesson();}
    private void lesson(){
        screen();
        BerufWeek w=session;
        btn("← Hörübungen",this::menu);
        title(w.heading());
        label(w.prompt());
        if(w.complete()){
            if(w.track==null&&w.day<4)btn("Nächster Lerntag",()->start(w.day+1,0,null));
            if(w.track!=null)btn("Weitere Aufnahmen",()->imports(w.track.exam,w.step==12));
            return;
        }
        if(w.step<12){
            if(w.track==null){
                btn("+ Material · Meine Übungen · Admin",()->OwnMaterials.open(this,"BERUF",w.listening()?"HOEREN":"DIKTAT"));
                btn("Eigene Aufnahmen öffnen",()->imports(false,w.listening()));
            }else label(w.track.title);
            btn("Stimmen verwalten",()->{stop();Listening.manage(this,tts,()->{});});btn("Sprechtempo",()->Listening.tempo(this));
            btn("▶ Anhören",()->play(false));btn("Stopp",this::stop);
            if(!w.original()&&!w.parts().isEmpty()){
                btn("◀ Vorheriger Satz",()->{if(w.part>0){w.part--;play(true);}});
                btn("Satz wiederholen",()->play(true));
                btn("Nächster Satz →",()->{if(w.part+1<w.parts().size()){w.part++;play(true);}});
            }
        }
        status=label("");
        if(w.step==6){
            label("Hör zuerst zu. Halte wichtige Informationen auf Papier fest.");
            btn("Zu den fünf Fragen →",()->{w.next();lesson();});
            return;
        }
        answer=new EditText(this);answer.setHint("Deine Antwort");answer.setHintTextColor(0xffa7bacc);
        answer.setTextColor(0xffffffff);answer.setBackgroundColor(0xff203044);answer.setPadding(dp(12),dp(12),dp(12),dp(12));
        answer.setGravity(Gravity.TOP|Gravity.START);FocusOptions.editor(answer,1);
        box.addView(answer);
        TextView feedback=label("");
        btn("Antwort prüfen · Vergleich",()->{if(w.check(InlineEditor.answer(answer))&&!w.reference().trim().isEmpty()&&!(w.question()&&w.track!=null)){
            InlineEditor.check(answer,w.reference(),w.step==0?1:0);feedback.setText("");
        }else feedback.setText(w.feedback);});
        if(w.aiAllowed())btn("KI-Korrektur · Groq",()->confirmAI(w,feedback));
        btn("Noch einmal versuchen",()->{w.edit();feedback.setText("");answer.requestFocus();answer.setSelection(0);});
        btn(w.step==16?"Abschließen":"Weiter →",()->{
            if(!w.reviewed){feedback.setText("Bitte zuerst die Antwort prüfen.");return;}
            w.next();
            if(w.track==null){
                String key=BerufWeek.key(w.day);
                progress.edit().putInt(key,w.checkpoint(progress.getInt(key,0))).apply();
            }
            lesson();
        });
        answer.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){if(!InlineEditor.active(answer)){w.edit();feedback.setText("");}}
            public void afterTextChanged(Editable s){}
        });
    }
    private void confirmAI(BerufWeek w,TextView feedback){
        String input=InlineEditor.answer(answer);
        if(input.trim().isEmpty()){feedback.setText("Bitte zuerst antworten.");return;}
        new AlertDialog.Builder(this).setTitle("Online prüfen?")
            .setMessage("Aufgabe, Referenz, ggf. Transkript und Antwort an Groq senden? Nur freigegebene Texte. Kosten möglich.")
            .setNegativeButton("Abbrechen",null).setPositiveButton("Senden",(d,i)->{
                int token=generation;String task=w.aiTask(),ref=w.reference();
                feedback.setText("KI prüft …");
                new Thread(()->{
                    try{
                        String[] result=JournalAI.checkExercise(SatzKeyStore.load(this),task,ref,input);
                        runOnUiThread(()->{if(token==generation&&input.equals(InlineEditor.answer(answer))){w.evaluation(result);feedback.setText(w.feedback);}});
                    }catch(Exception e){runOnUiThread(()->{if(token==generation)feedback.setText("KI: "+e.getMessage());});}
                }).start();
            }).show();
    }
    private void play(boolean single){
        stop();
        if(session.original()){
            try{
                player=new MediaPlayer();player.setDataSource(session.track.file.getAbsolutePath());
                player.setOnPreparedListener(p->{if(player==p){p.start();try{p.setPlaybackParams(new android.media.PlaybackParams().setSpeed(Listening.speed(this)));}catch(Exception e){status.setText("Tempo nicht verfügbar");}}});
                player.setOnErrorListener((p,a,b)->{status.setText("Audio nicht abspielbar");return true;});
                player.prepareAsync();
            }catch(Exception e){stop();status.setText("Audio nicht verfügbar");}
            return;
        }
        if(!ready){status.setText("Deutsche Stimme fehlt oder lädt noch.");return;}
        Voice primary=Listening.next(this,voices);
        Voice secondary=Listening.next(this,voices);
        if(primary==null&&!Listening.apply(this,tts))return;
        tts.setSpeechRate(Listening.speed(this));
        List<String> parts=session.parts();
        int run=audioRun;
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){
                if(!id.startsWith("week"+run+"_"))return;
                int current=Integer.parseInt(id.split("_")[1]);
                runOnUiThread(()->{
                    if(audioRun!=run)return;
                    session.part=current;
                    status.setText("Satz "+(current+1)+" / "+parts.size());
                });
            }
            public void onDone(String id){}
            public void onError(String id){}
        });
        if(single)status.setText("Satz "+(session.part+1)+" / "+parts.size());
        for(int i=0;i<parts.size();i++){
            if(single&&i!=session.part)continue;
            String line=parts.get(i);
            if(primary!=null)tts.setVoice(line.startsWith("B:")&&secondary!=null?secondary:primary);

            line=line.replaceFirst("^[AB]: *","");
            for(int j=0;j<line.length();j+=3000)Listening.dictate(this,tts,line.substring(j,Math.min(j+3000,line.length())),TextToSpeech.QUEUE_ADD,"week"+run+"_"+i+"_"+j);
        }
    }
    private int audioRun;
    private void stop(){audioRun++;if(tts!=null)tts.stop();if(player!=null){player.release();player=null;}}
    @Override protected void onPause(){stop();super.onPause();}
    @Override protected void onDestroy(){generation++;stop();if(tts!=null)tts.shutdown();tts=null;super.onDestroy();}
}
