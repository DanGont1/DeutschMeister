package com.deutschmeister.app;

import android.app.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.speech.tts.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.*;
import java.io.InputStream;
import java.util.Locale;

final class StudioDialog extends Dialog {
    private final Activity host;
    private final SentenceStudio lesson;
    private final String title;
    private final Voice choice;
    private final float speed;
    private final Runnable clock;
    private LinearLayout body;
    private TextView heading,help,feedback,points,warning,full;
    private ProgressBar bar;
    private EditText answer;
    private Button action,play;
    private Scene scene;
    private Bitmap landscape;
    private TextToSpeech speech;
    private String current;
    private int serial,ink,bg,accent,red;
    private boolean ready,night,adjusting;
    private int lastSentence=-1;

    static StudioDialog open(Activity host,String module,String title,String script,Voice choice,float speed,Runnable clock){
        try{
            SentenceStudio lesson=new SentenceStudio(host.getFilesDir(),module,script);
            StudioDialog d=new StudioDialog(host,lesson,title,choice,speed,clock);
            d.show();
            return d;
        }catch(Exception e){
            Toast.makeText(host,"Satztraining konnte nicht geladen werden.",Toast.LENGTH_LONG).show();
            return null;
        }
    }
    private StudioDialog(Activity a,SentenceStudio s,String name,Voice voice,float rate,Runnable resume){
        super(a,android.R.style.Theme_Material_NoActionBar);
        host=a;lesson=s;title=name;choice=voice;speed=rate;clock=resume;
        setOwnerActivity(a);
        try(InputStream in=a.getAssets().open("studio.jpg")){landscape=BitmapFactory.decodeStream(in);}
        catch(Exception ignored){}
        build();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        speech=new TextToSpeech(a,result->a.runOnUiThread(()->{
            if(speech==null)return;
            ready=result==TextToSpeech.SUCCESS&&speech.setLanguage(Locale.GERMANY)>=0;
            play.setEnabled(ready);
            if(!ready)help.setText("Deutsche Stimme nicht verfügbar.");
        }));
        speech.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            public void onDone(String id){a.runOnUiThread(()->{if(id.equals(current))end(false);});}
            public void onError(String id){a.runOnUiThread(()->{if(Listening.belongs(id,current))end(true);});}
        });
    }
    private void end(boolean error){
        current=null;play.setText("▶ Satz hören");
        if(error)help.setText("Stimme nicht verfügbar. Einstellungen im klassischen Modus prüfen.");
    }
    void silence(){if(speech!=null)speech.stop();end(false);}
    @Override protected void onStop(){
        silence();if(speech!=null){speech.shutdown();speech=null;}
        super.onStop();
    }
    private void listen(){
        if(current!=null){silence();return;}
        if(!ready||speech==null)return;
        if(lastSentence!=lesson.index()){
            boolean ok=choice==null?Listening.apply(host,speech):speech.setVoice(choice)==TextToSpeech.SUCCESS;
            if(!ok){end(true);return;}
            lastSentence=lesson.index();
        }
        if(speech.setSpeechRate(speed)!=TextToSpeech.SUCCESS){end(true);return;}
        clock.run();current="studio-"+(++serial);
        play.setText("Stopp");help.setText(lesson.help());
        if(Listening.dictate(host,speech,lesson.expected(),TextToSpeech.QUEUE_FLUSH,current)==TextToSpeech.ERROR)end(true);
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;
    }
    private TextView label(String t,int size,int color){
        TextView v=new TextView(host);v.setText(t);v.setTextColor(color);v.setTextSize(size);v.setPadding(0,dp(6),0,dp(6));body.addView(v);return v;
    }
    private Button button(LinearLayout box,String text,Runnable run,boolean primary){
        Button b=new Button(host);b.setText(text);b.setTextSize(15);b.setAllCaps(false);
        b.setBackground(shape(primary?accent:bg));b.setTextColor(primary?bg:accent);
        b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams lp=box==body?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1);
        lp.topMargin=dp(4);box.addView(b,lp);return b;
    }
    private void build(){
        night=lesson.theme()==1||lesson.theme()==2&&(host.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=night?0xff101f2d:0xfff5ecd9;ink=night?0xfff0e5cf:0xff143b40;
        accent=night?0xff9dddc4:0xff116b62;red=night?0xffff9a88:0xffb33529;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        ScrollView scroll=new ScrollView(host);scroll.setFitsSystemWindows(true);scroll.setBackgroundColor(bg);
        body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(8),dp(18),dp(32));scroll.addView(body);
        LinearLayout top=new LinearLayout(host);body.addView(top);
        button(top,"← Klassisch",this::dismiss,false);
        button(top,"Design · "+SentenceStudio.THEMES[lesson.theme()],()->{
            silence();
            if(!lesson.theme((lesson.theme()+1)%3))Toast.makeText(host,"Design wurde nicht gespeichert.",Toast.LENGTH_SHORT).show();
            else Design.refresh(host);
            build();
        },false);
        label(title,23,ink).setTypeface(Typeface.SERIF,Typeface.BOLD);
        points=label("",15,accent);
        bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        body.addView(bar,new LinearLayout.LayoutParams(-1,dp(9)));
        scene=new Scene();body.addView(scene,new LinearLayout.LayoutParams(-1,dp(148)));
        heading=label("",22,ink);heading.setTypeface(Typeface.SERIF,Typeface.BOLD);
        help=label("",16,ink);
        play=button(body,"▶ Satz hören",this::listen,false);play.setEnabled(ready);
        answer=new EditText(host);answer.setHint("Dein Satz");answer.setGravity(Gravity.TOP);
        answer.setTextSize(20);answer.setTextColor(ink);answer.setHintTextColor(night?0xffa3bbc4:0xff516c70);
        answer.setMinLines(2);answer.setSingleLine(false);answer.setPadding(dp(14),dp(12),dp(14),dp(12));
        GradientDrawable card=shape(night?0xff192e40:0xfffff6e5);card.setStroke(dp(1),accent);answer.setBackground(card);
        body.addView(answer);
        answer.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                if(adjusting)return;
                lesson.edit(s.toString());refresh(false);
            }
        });
        feedback=label("",19,ink);feedback.setBackground(shape(night?0xff192e40:0xfffff6e5));feedback.setPadding(dp(14),dp(12),dp(14),dp(12));full=label("",19,ink);full.setTextIsSelectable(true);
        warning=label("Nicht gespeichert. Speicherplatz prüfen.",14,red);
        action=button(body,"Prüfen",()->{
            silence();
            if(lesson.state()==SentenceStudio.RETRY){
                lesson.correct();refresh(true);
                answer.requestFocus();answer.setSelection(lesson.correctionOffset());
                answer.post(()->((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                    .showSoftInput(answer,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));
            }else{lesson.act();refresh(true);}
            if(lesson.state()==SentenceStudio.RIGHT)heading.announceForAccessibility(lesson.heading());
        },true);
        setContentView(scroll);refresh(true);
    }
    private void refresh(boolean load){
        int state=lesson.state();
        points.setText("Level "+lesson.level()+"   ·   "+lesson.xp()+" XP   ·   Satz "+(lesson.index()+1)+" von "+lesson.count());
        bar.setProgress(Math.round(1000*lesson.progress()));
        heading.setText(lesson.heading());help.setText(lesson.help());
        boolean done=state==SentenceStudio.DONE;
        full.setVisibility(done?View.VISIBLE:View.GONE);if(done)full.setText(lesson.assembled());
        play.setVisibility(done?View.GONE:View.VISIBLE);
        answer.setVisibility(done||state==SentenceStudio.RETRY?View.GONE:View.VISIBLE);
        answer.setEnabled(state<SentenceStudio.RIGHT);
        answer.setTextColor(state==SentenceStudio.RIGHT?accent:ink);
        if(load){
            adjusting=true;answer.setText(lesson.draft());answer.setSelection(answer.length());adjusting=false;
            scene.since=SystemClock.uptimeMillis();
        }
        feedback.setVisibility(state==SentenceStudio.RETRY?View.VISIBLE:View.GONE);
        if(state==SentenceStudio.RETRY){
            InlineReview review=lesson.feedback();
            SpannableString marked=new SpannableString(lesson.expected());
            for(int i=0;i<marked.length();i++)if(review.color(i)==InlineReview.WRONG)
                marked.setSpan(new ForegroundColorSpan(red),i,i+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            feedback.setText(marked);
        }
        warning.setVisibility(lesson.failed()?View.VISIBLE:View.GONE);
        action.setText(lesson.button());action.setEnabled(done||!lesson.draft().trim().isEmpty());
        action.setAlpha(action.isEnabled()?1f:.55f);
    }
    private final class Scene extends View {
        long since;
        Canvas target;
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final Path path=new Path();
        final StudioPortrait portrait=new StudioPortrait(){
            protected void fill(int color,float[] xy){
                brush.setColor(color);path.reset();path.moveTo(xy[0],xy[1]);
                for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
                path.close();target.drawPath(path,brush);
            }
        };
        Scene(){super(StudioDialog.this.host);setBackground(shape(bg));setClipToOutline(true);}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(h<1)return;
            if(landscape!=null){
                int width=landscape.getWidth(),half=landscape.getHeight()/2,top=night?half:0;
                int sw=Math.min(width,half*w/h);
                c.drawBitmap(landscape,new Rect(width-sw,top,width,top+half),new Rect(0,0,w,h),brush);
            }
            c.save();c.translate(w*.045f,0);c.scale(h/200f,h/200f);
            long now=SystemClock.uptimeMillis();
            target=c;portrait.paint(now/1000.,lesson.state(),(now-since)/1000.,current!=null);target=null;c.restore();
            if(isShown())postInvalidateDelayed(40);
        }
    }
}
