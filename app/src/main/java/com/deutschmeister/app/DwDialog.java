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
        if(plan!=null)plan.attachLabel(text(""));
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
        if(index+1<entries.size())btn(topic?"Nächstes Thema →":"Ältere Ausgabe →",()->lesson(index+1));
        if(plan!=null)btn("Fertig · Lernplan",()->{done=true;dismiss();});
    }
    private void play(int index,Dw item,Dw.Lesson data,TextView state){
        state.setText("Verbinde mit DW …");
        VideoView media=new VideoView(host);player=media;
        box.addView(media,new LinearLayout.LayoutParams(-1,dp(2)));
        LinearLayout row=new LinearLayout(host);box.addView(row);
        Button toggle=btn("▶ Start",()->{}),rewind=btn("↶ 5 s",()->media.seekTo(Math.max(0,media.getCurrentPosition()-5000)));
        for(Button b:new Button[]{toggle,rewind}){
            box.removeView(b);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setEnabled(false);
        }
        toggle.setOnClickListener(v->{
            if(media.isPlaying()){media.pause();toggle.setText("▶ Weiter");}
            else{media.start();toggle.setText("Ⅱ Pause");if(plan!=null)plan.startClock();}
        });
        String[] parts=Dw.portions(data.script);
        Spinner scope=new Spinner(host);
        if(!topic&&parts.length>1){
            List<String> options=new ArrayList<>();options.add("Ganze Ausgabe");
            for(int i=1;i<=parts.length;i++)options.add("Meldung "+i);
            scope.setAdapter(new ArrayAdapter<>(getContext(),android.R.layout.simple_spinner_dropdown_item,options));box.addView(scope);
        }
        EditText draft=topic?null:input("Meine Mitschrift",8);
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
        Button check=btn(topic?"Test prüfen":"Mitschrift prüfen",()->{});
        TextView feedback=text("");
        TextView original=text("");original.setTextIsSelectable(true);original.setTextColor(0xffc7e9d8);
        Button save=btn("Nicht verstanden · Wort / Satz speichern",()->{
            int a=original.getSelectionStart(),b=original.getSelectionEnd();
            EditText field=new EditText(getContext());field.setHint("Wort oder Wendung");
            if(a>=0&&b>a)field.setText(original.getText().subSequence(a,b));
            new AlertDialog.Builder(host,AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Wortschatz · B2 Beruf")
                .setView(field).setPositiveButton("Speichern",(d,w)->{
                    try{info(cards.add(field.getText().toString(),data.script));}catch(Exception e){info("Speichern fehlgeschlagen");}
                }).setNegativeButton("Abbrechen",null).show();
        });
        save.setVisibility(View.GONE);
        Runnable reveal=()->{
            original.setText(data.script);save.setVisibility(View.VISIBLE);state.setText("Manuskript unten · DW");
        };
        check.setOnClickListener(v->{
            reveal.run();
            if(topic){
                List<String> values=new ArrayList<>();
                for(EditText b:blanks)values.add(b.getText().toString());
                for(CheckBox b:checks)values.add(b.isChecked()?"Ja":"Nein");
                feedback.setText(data.grade(values));
            }else{
                int pos=scope.getSelectedItemPosition();
                feedback.setText(Dw.check(draft.getText().toString(),pos>0?parts[pos-1]:data.script));
            }
        });
        next(index);
        media.setOnPreparedListener(mp->{toggle.setEnabled(true);rewind.setEnabled(true);state.setText("DW · "+mp.getDuration()/1000+" s");});
        media.setOnCompletionListener(mp->{if(player==media){toggle.setText("▶ Start");reveal.run();}});
        media.setOnErrorListener((mp,w,e)->{state.setText("Wiedergabe fehlgeschlagen · Manuskript über Prüfen");return true;});
        media.setVideoPath(item.media);
    }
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
