package com.deutschmeister.app;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.*;
import java.io.InputStream;
import java.time.*;
import java.util.*;

public final class Design extends Application implements Application.ActivityLifecycleCallbacks {
    private static final Set<Window> windows=Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean night;
    private static Bitmap landscape;
    private static int mode;
    private static SharedPreferences profile;
    static boolean isNight(){return night;}
    static int bg(){return night?0xff101f2d:0xfff5ecd9;}
    static int ink(){return night?0xfff0e5cf:0xff143b40;}
    static int panel(){return night?0xff192e40:0xfffff8ec;}
    static int green(){return night?0xff9dddc4:0xff116b62;}
    static int gold(){return night?0xffffc76b:0xff894c15;}
    static int red(){return night?0xffff9a88:0xffad3229;}
    static int muted(){return night?0xffb4c6cf:0xff4c6567;}
    static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    @Override public void onCreate(){
        super.onCreate();
        profile=getSharedPreferences("meister_design",MODE_PRIVATE);
        refresh(this);
        registerActivityLifecycleCallbacks(this);
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);refresh(this);}
    static void refresh(Context c){
        mode=SentenceStudio.readTheme(c.getFilesDir());
        night=mode==1||mode==2&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        for(Window w:new ArrayList<>(windows))if(w!=null)apply(w);
    }
    static void bind(Window w){
        if(w==null)return;
        if(windows.add(w)){
            View content=w.findViewById(android.R.id.content);
            if(content!=null)content.getViewTreeObserver().addOnGlobalLayoutListener(()->style(content));
        }
        apply(w);
    }
    private static void apply(Window w){
        w.setStatusBarColor(bg());w.setNavigationBarColor(bg());
        View v=w.getDecorView();
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        v.setSystemUiVisibility((v.getSystemUiVisibility()&~flags)|(night?0:flags));
        View root=w.findViewById(android.R.id.content);
        if(root!=null){style(root);root.invalidate();}
    }
    // Keep source colors so switching back and forth doesn't erode feedback and selection states.
    private static final WeakHashMap<View,Tone> tones=new WeakHashMap<>();
    private static final class Tone {int fill,lastFill,text,lastText;}
    private static int textColor(int c){
        int r=Color.red(c),g=Color.green(c),b=Color.blue(c);
        if(r>g+50&&g<b+24)return red();
        if(r>b+55&&g>b+20)return gold();
        if(g>r+42&&g>=b)return green();
        return r<200&&b>r?muted():ink();
    }
    private static void style(View v){
        if(v instanceof android.webkit.WebView||v instanceof ProgressBar||v instanceof ImageView)return;
        Drawable d=v.getBackground();
        int color=0;
        if(d instanceof ColorDrawable)color=((ColorDrawable)d).getColor();
        if(d instanceof GradientDrawable){
            android.content.res.ColorStateList list=((GradientDrawable)d).getColor();
            if(list!=null&&!list.isStateful())color=list.getDefaultColor();
        }
        boolean button=v instanceof Button&&!(v instanceof CompoundButton);
        if(v instanceof TextView||Color.alpha(color)==255){
            Tone t=tones.computeIfAbsent(v,k->new Tone());
            if(color!=t.lastFill)t.fill=color;
            boolean custom=Color.alpha(color)==255;
            if(custom&&(v instanceof ViewGroup||v instanceof TextView)){
                int fill=Color.red(t.fill)<26&&Color.green(t.fill)<40?bg():panel();
                if(button)fill=Color.green(t.fill)>Color.red(t.fill)+36&&Color.green(t.fill)>Color.blue(t.fill)?0xff126457:
                    Color.red(t.fill)>Color.blue(t.fill)+32?0xff884b32:night?0xff284759:0xffe1ebe4;
                if(color!=fill){
                    if(d instanceof GradientDrawable)((GradientDrawable)d.mutate()).setColor(fill);
                    else ((ColorDrawable)d.mutate()).setColor(fill);
                }
                t.lastFill=fill;
            }else t.lastFill=color;
            if(v instanceof TextView){
                TextView tv=(TextView)v;
                int original=tv.getCurrentTextColor();
                if(original!=t.lastText)t.text=original;
                int next=button&&custom?(t.lastFill==0xff126457||t.lastFill==0xff884b32?0xfffff8ec:ink()):textColor(t.text);
                if(original!=next&&(!tv.getTextColors().isStateful()||tv instanceof EditText||tv instanceof RadioButton&&tv.getParent() instanceof RadioGroup))tv.setTextColor(next);
                t.lastText=next;
                if(tv instanceof EditText&&tv.getCurrentHintTextColor()!=muted())tv.setHintTextColor(muted());
            }
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)style(group.getChildAt(i));
        }
    }
    public void onActivityCreated(Activity a,Bundle b){}
    public void onActivityResumed(Activity a){bind(a.getWindow());}
    public void onActivityStarted(Activity a){bind(a.getWindow());}
    public void onActivityPaused(Activity a){}
    public void onActivityStopped(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
    public void onActivityDestroyed(Activity a){windows.remove(a.getWindow());}

    private static TextView label(LinearLayout parent,String text,int size,int color){
        Context c=parent.getContext();
        TextView t=new TextView(c);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,dp(c,4),0,dp(c,4));
        if(size>=21)t.setTypeface(Typeface.SERIF);
        parent.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    static void settings(Activity a,LinearLayout pane){
        label(pane,"Design",19,0xffffc76b);
        RadioGroup group=new RadioGroup(a);group.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=0;i<3;i++){
            RadioButton b=new RadioButton(a);b.setId(View.generateViewId());
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff438b7b));b.setText(SentenceStudio.THEMES[i]);b.setTextColor(ink());
            group.addView(b);b.setChecked(i==mode);
        }
        pane.addView(group);
        group.setOnCheckedChangeListener((g,id)->{
            int i=g.indexOfChild(g.findViewById(id));
            if(SentenceStudio.saveTheme(a.getFilesDir(),i))refresh(a);
            else Toast.makeText(a,"Design konnte nicht gespeichert werden.",Toast.LENGTH_SHORT).show();
        });
        EditText name=new EditText(a);name.setSingleLine();name.setTextColor(ink());
        name.setHint("Dein Vorname (optional)");name.setText(profile.getString("name",""));
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        name.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int x,int y,int z){}
            public void onTextChanged(CharSequence s,int x,int y,int z){profile.edit().putString("name",s.toString()).apply();}
            public void afterTextChanged(android.text.Editable s){}
        });
        pane.addView(name,new LinearLayout.LayoutParams(-1,-2));
    }
    static void rememberLevel(StudyLevel level){profile.edit().putString("area",level.name()).apply();}
    static StudyLevel last(){return StudyLevel.parse(profile.getString("area",""));}
    static void dashboard(Activity a,LinearLayout parent){
        label(parent,LearningOverview.greeting(profile.getString("name",""),LocalTime.now().getHour()),24,0xfff0f4fa);
        hero(a,parent,136);
        TextView today=label(parent,"Lernzeit …",17,0xff82d7ac);
        TextView month=label(parent,"",14,0xffe6bd77);
        LinearLayout week=new LinearLayout(a);week.setGravity(Gravity.BOTTOM);
        parent.addView(week,new LinearLayout.LayoutParams(-1,-2));
        new Thread(()->{
            LearningOverview s=new LearningOverview(LocalDate.now());
            for(StudyLevel l:StudyLevel.categories()){
                for(Map.Entry<String,?> entry:a.getSharedPreferences(l.planStore(),0).getAll().entrySet())
                    if(entry.getValue() instanceof Number)s.add(l.name(),entry.getKey(),((Number)entry.getValue()).longValue());
            }
            s.readStudio(a.getFilesDir());
            a.runOnUiThread(()->{
                if(a.isDestroyed()||today.getParent()!=parent)return;
                today.setText("Heute  "+s.minutes(0)+" min   ·   "+s.summary());
                month.setText(s.month()+"\nLetzte 7 Tage in Minuten");
                long peak=1;for(int i=0;i<7;i++)peak=Math.max(peak,s.minutes(i));
                for(int i=6;i>=0;i--){
                    LinearLayout col=new LinearLayout(a);col.setOrientation(LinearLayout.VERTICAL);
                    week.addView(col,new LinearLayout.LayoutParams(0,-2,1));
                    long n=s.minutes(i);
                    label(col,Long.toString(n),12,0xffb6c4d5).setGravity(Gravity.CENTER);
                    View bar=new View(a);bar.setBackgroundColor(n==0?0xff819493:0xff379b85);
                    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(a,3+(int)(20*n/peak)));
                    p.setMargins(3,0,3,6);col.addView(bar,p);
                }
            });
        },"meister-overview").start();
    }
    static void path(LinearLayout parent,List<Boolean> done){
        Context a=parent.getContext();
        HorizontalScrollView scroll=new HorizontalScrollView(a);
        LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);scroll.addView(row);
        parent.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<done.size();i++){
            if(i>0){View line=new View(a);line.setBackgroundColor(0xff709387);row.addView(line,dp(a,16),dp(a,2));}
            TextView dot=label(row,done.get(i)?"✓":Integer.toString(i+1),15,done.get(i)?0xff82d7ac:0xfff0f4fa);
            dot.setGravity(Gravity.CENTER);dot.setLayoutParams(new LinearLayout.LayoutParams(dp(a,34),dp(a,34)));
            GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);
            circle.setStroke(dp(a,2),i==done.indexOf(false)?0xffbf8444:0xff379b85);
            dot.setBackground(circle);
        }
    }
    static void hero(Context c,LinearLayout parent,int height){
        if(landscape==null)try(InputStream in=c.getAssets().open("studio.jpg")){landscape=BitmapFactory.decodeStream(in);}
        catch(java.io.IOException ignored){}
        parent.addView(new Banner(c),new LinearLayout.LayoutParams(-1,dp(c,height)));
    }
    static TextView coach(TextView title){
        Coach icon=new Coach();
        int size=dp(title.getContext(),36);
        icon.setBounds(0,0,size,size);
        title.setCompoundDrawablePadding(dp(title.getContext(),8));
        title.setCompoundDrawables(icon,null,null,null);
        return title;
    }
    private static final class Coach extends Drawable implements Runnable {
        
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
        public void run(){invalidateSelf();}
        public void draw(Canvas c){
            Rect box=getBounds();
            c.save();c.clipRect(box);c.translate(box.left,box.top);
            c.scale(box.width()/210f,box.height()/200f);
            target=c;portrait.paint(SystemClock.uptimeMillis()/1000.,0,0,false);target=null;c.restore();
            if(getCallback()!=null){unscheduleSelf(this);scheduleSelf(this,SystemClock.uptimeMillis()+66);}
        }
        public void setAlpha(int a){brush.setAlpha(a);}
        public void setColorFilter(ColorFilter f){brush.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    private static final class Banner extends View {
        final Coach teacher=new Coach();
        Banner(Context c){super(c);GradientDrawable d=new GradientDrawable();d.setColor(bg());d.setCornerRadius(dp(c,16));setBackground(d);setClipToOutline(true);}
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(h<1)return;
            if(landscape!=null){
                int width=landscape.getWidth(),half=landscape.getHeight()/2,top=night?half:0;
                int sw=Math.min(width,half*w/h);
                c.drawBitmap(landscape,new Rect(width-sw,top,width,top+half),new Rect(0,0,w,h),null);
            }
            int x=Math.round(w*.045f);
            teacher.setBounds(x,0,x+Math.round(h*1.05f),h);teacher.draw(c);
            if(isShown())postInvalidateDelayed(40);
        }
    }
}
