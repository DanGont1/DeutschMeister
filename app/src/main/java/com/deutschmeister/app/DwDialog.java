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
    private LinearLayout box;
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
        if(plan!=null&&plan.isRunning())plan.pauseClock();
        generation++;
        pauseMedia();
        if(player!=null)player.stopPlayback();
        player=null;
        ScrollView scroll=new ScrollView(host);
        scroll.setBackgroundColor(0xff111a25);scroll.setFitsSystemWindows(true);
        box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(12),dp(14),dp(40));
        scroll.addView(box);setContentView(scroll);
    }
    void pauseMedia(){if(player!=null&&player.isPlaying())player.pause();}
    @Override protected void onStop(){generation++;if(player!=null)player.stopPlayback();super.onStop();}
    private TextView text(String s){
        TextView t=new TextView(host);t.setText(s);t.setTextColor(0xffe6eef7);
        t.setTextSize(17);t.setPadding(0,dp(8),0,dp(8));box.addView(t);return t;
    }
    private EditText input(String hint,int lines){
        EditText e=new EditText(host);e.setHint(hint);e.setMinLines(lines);
        e.setGravity(Gravity.TOP);e.setTextColor(Color.WHITE);e.setHintTextColor(0xffaec2d5);
        box.addView(e);return e;
    }
    private Button btn(String label,Runnable action){
        Button b=new Button(host);b.setText(label);b.setAllCaps(false);OwnMaterials.tint(b,label);
        b.setOnClickListener(v->action.run());box.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private void info(String s){Toast.makeText(host,s,Toast.LENGTH_LONG).show();}
    void open(boolean practice){
        show();
        try{cards=new Dw.Cards(host.getFilesDir());}
        catch(Exception e){info("Wortschatz konnte nicht geladen werden.");dismiss();return;}
        if(practice)review(0);else home();
    }
    private void home(){
        clear();btn("← Zurück",this::dismiss);
        text("Diktat · DW Deutsch lernen · B2–C1").setTextColor(0xffffca76);
        text("Online · Wiedergabe über DW. Das Manuskript erscheint am Ende.");
        for(int i=0;i<3;i++){int index=i;btn(Dw.sections[i]+" · aktuell",()->load(index));}
        entries=Arrays.asList(Dw.sample(false),Dw.sample(true));
        btn("09.12.2026 · Nachrichten",()->lesson(0));
        btn("Im Weihnachtsstress",()->lesson(1));
        if(plan==null)btn("Wortschatz · Wiederholen ("+cards.due().size()+")",()->review(0));
    }
    private void load(int section){
        clear();btn("← DW",this::home);TextView state=text("Lade Beiträge …");
        int token=generation;
        new Thread(()->{
            try{
                List<Dw> list=Dw.list(section);
                host.runOnUiThread(()->{
                    if(token!=generation)return;
                    entries=list;state.setText(Dw.sections[section]);
                    for(int i=0;i<list.size();i++){int n=i;btn(list.get(i).title,()->lesson(n));}
                });
            }catch(Exception e){host.runOnUiThread(()->state.setText("DW nicht erreichbar. Bitte Verbindung prüfen."));}
        }).start();
    }
    private void lesson(int index){
        clear();btn("← DW",this::home);
        if(plan!=null)plan.attachLabel(text(""));
        Dw item=entries.get(index);text(item.title).setTextColor(0xffffca76);
        int token=generation;TextView state=text("Lade Manuskript …");
        new Thread(()->{
            try{
                String script=item.transcript();
                host.runOnUiThread(()->{if(token==generation)play(index,item,script,state);});
            }catch(Exception e){host.runOnUiThread(()->state.setText("Manuskript fehlt. Bitte anderen Beitrag wählen."));}
        }).start();
    }
    private void play(int index,Dw item,String script,TextView state){
        state.setText("Verbinde mit DW …");
        VideoView video=new VideoView(host);player=video;
        box.addView(video,new LinearLayout.LayoutParams(-1,dp(item.video?210:2)));
        MediaController controls=new MediaController(host);video.setMediaController(controls);
        Button toggle=btn("▶ Start / Pause",()->{
            if(video.isPlaying())video.pause();
            else{video.start();if(plan!=null)plan.startClock();}
        });
        toggle.setEnabled(false);
        btn("↶ 5 Sekunden",()->video.seekTo(Math.max(0,video.getCurrentPosition()-5000)));
        EditText draft=input("Meine Mitschrift",5);
        TextView feedback=text("");
        TextView original=new TextView(host);
        original.setTextIsSelectable(true);original.setTextSize(18);original.setTextColor(0xffd0eedc);
        Runnable reveal=()->{
            original.setText(script);state.setText("Manuskript unten · Text zum Speichern markieren");
            if(plan!=null)plan.startClock();
        };
        Button speed=btn("Tempo · 1×",()->{});
        speed.setEnabled(false);
        video.setOnPreparedListener(mp->{
            speed.setEnabled(true);
            speed.setOnClickListener(v->{
                try{
                    boolean playing=video.isPlaying();
                    float next=mp.getPlaybackParams().getSpeed()<1f?1f:0.75f;
                    mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(next));
                    if(!playing)video.pause();
                    speed.setText("Tempo · "+next+"×");
                }catch(RuntimeException e){info("Tempo nicht verfügbar");}
            });
            toggle.setEnabled(true);state.setText("Bereit · "+mp.getDuration()/1000+" s");});
        video.setOnCompletionListener(mp->{if(player==video)reveal.run();});
        video.setOnErrorListener((mp,w,e)->{state.setText("Wiedergabe fehlgeschlagen · Manuskript über Prüfen");return true;});
        btn("Mitschrift prüfen · Manuskript anzeigen",()->{
            reveal.run();feedback.setText(Dw.check(draft.getText().toString(),script));
        });
        String[] parts=Dw.portions(script);
        if(parts.length>1){
            String[] labels=new String[parts.length];
            for(int i=0;i<parts.length;i++)labels[i]="Meldung "+(i+1);
            btn("Nur eine Meldung prüfen",()->new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setItems(labels,(d,i)->{
                    video.pause();feedback.setText(Dw.check(draft.getText().toString(),parts[i]));
                    original.setText(parts[i]);
                }).show());
        }
        Button save=btn("Nicht verstanden · Wort / Satz speichern",()->{
            int a=original.getSelectionStart(),b=original.getSelectionEnd();
            EditText field=new EditText(host);field.setHint("Wort oder Wendung");
            if(a>=0&&b>a)field.setText(original.getText().subSequence(a,b));
            new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Wortschatz · B2 Beruf")
                .setView(field).setPositiveButton("Speichern",(d,w)->{
                    try{info(cards.add(field.getText().toString(),script));}catch(Exception e){info("Speichern fehlgeschlagen");}
                }).setNegativeButton("Abbrechen",null).show();
        });
        btn("Fragen · Selbstkontrolle",()->{
            EditText response=new EditText(host);response.setMinLines(4);
            response.setText(answers);response.setHint("1. …");
            new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Hörverstehen")
                .setMessage(item.questions()).setView(response).setPositiveButton("Mit Manuskript vergleichen",(d,w)->{
                    answers=response.getText().toString();reveal.run();feedback.setText(item.questions()+"\n"+answers);
                }).show();
        });
        answers="";
        if(index+1<entries.size())btn("Nächstes Thema →",()->lesson(index+1));
        if(plan!=null)btn("Fertig · zurück zum Lernplan",()->{done=true;dismiss();});
        text("Manuskript · Deutsche Welle");box.addView(original);
        btn("Markierung im Wortschatz speichern",save::performClick);
        video.setVideoPath(item.media);
    }
    private String answers="";
    private void review(int i){
        clear();btn("← Zurück",this::dismiss);
        List<String> due=cards.due();text("Wortschatz · DW · "+due.size()+" fällig");
        if(due.isEmpty()){text("Heute ist alles erledigt.");return;}
        String term=due.get(i%due.size());
        text(cards.prompt(term));EditText answer=input("Wort oder Wendung",1);
        TextView response=text("");
        btn("Antwort prüfen",()->{
            response.setText(Dw.check(answer.getText().toString(),term)+"\nLösung · "+term);
            if(box.findViewWithTag("again")!=null)return;
            btn("Noch einmal",()->rate(term,false,i+1)).setTag("again");
            btn("Gewusst · später wiederholen",()->rate(term,true,i));
        });
    }
    private void rate(String t,boolean known,int i){
        try{cards.rate(t,known);review(i);}catch(Exception e){info("Speichern fehlgeschlagen");}
    }
}
