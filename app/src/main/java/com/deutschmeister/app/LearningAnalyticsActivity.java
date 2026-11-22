package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.drawable.GradientDrawable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.Map;

/** Deterministic dashboard for known answers. Scores are observations, not CEFR certification. */
public final class LearningAnalyticsActivity extends Activity {
    static final int BG=Color.rgb(10,17,31), PANEL=Color.rgb(29,43,63), GOLD=Color.rgb(215,177,105), WHITE=Color.rgb(239,243,249), MUTED=Color.rgb(174,189,206), GREEN=Color.rgb(113,204,167), RED=Color.rgb(238,125,132), BLUE=Color.rgb(104,160,205);
    private SharedPreferences mem;
    private LinearLayout root;
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private String day(int ago){Calendar c=Calendar.getInstance();c.add(Calendar.DAY_OF_YEAR,-ago);return new SimpleDateFormat("yyyyMMdd",Locale.GERMAN).format(c.getTime());}
    private String shortDay(int ago){Calendar c=Calendar.getInstance();c.add(Calendar.DAY_OF_YEAR,-ago);return new SimpleDateFormat("dd.MM",Locale.GERMAN).format(c.getTime());}
    private int stat(String date,String level,String type){return mem.getInt("daily."+date+"."+level+"."+type,0);}
    private TextView t(String s,int size,int col){TextView v=new TextView(this);v.setText(s);v.setTextColor(col);v.setTextSize(size);v.setPadding(dp(6),dp(9),dp(6),dp(9));root.addView(v);return v;}
    private Button button(String title,Runnable action){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(15);GradientDrawable bg=new GradientDrawable();bg.setColor(PANEL);bg.setCornerRadius(dp(12));b.setBackground(bg);root.addView(b,new LinearLayout.LayoutParams(-1,dp(54)));b.setOnClickListener(v->action.run());return b;}
    @Override public void onCreate(Bundle saved){super.onCreate(saved);mem=getSharedPreferences("deutschmeister_adaptive_v31",MODE_PRIVATE);show();}
    private void show(){ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(19),dp(23),dp(19),dp(36));scroll.addView(root);setContentView(scroll);
        t("DEUTSCHMEISTER",17,GOLD).setGravity(Gravity.CENTER);t("📊 Lernfortschritt",24,WHITE);
        t("Letzte 7 Tage • Aufgaben nach Datum",16,MUTED);
        int[] totals=new int[7];for(int i=0;i<7;i++)totals[i]=mem.getInt("daily."+day(6-i)+".total",0);
        root.addView(new Bars(totals),new LinearLayout.LayoutParams(-1,dp(210)));
        t("NIVEAUS • Letzte 7 Tage",17,GOLD);
        for(String level:new String[]{"A1","A2","B1","B2","C1"}){
            int independent=0,copies=0,help=0,errors=0;
            for(int i=0;i<7;i++){String date=day(i);independent+=stat(date,level,"independent");copies+=stat(date,level,"copied");help+=stat(date,level,"assisted");errors+=stat(date,level,"errors");}
            int total=independent+copies+help+errors;
            t(level+"  •  "+total+" Aufgaben",18,WHITE);
            t("Ohne Hilfe: "+independent+"  |  Abgeschrieben: "+copies+"  |  Mit Hilfe: "+help+"  |  Fehler: "+errors,13,MUTED);
            root.addView(new Horizontal(independent,copies,help,errors),new LinearLayout.LayoutParams(-1,dp(16)));
        }
        t("HÄUFIGE SCHWIERIGKEITEN",17,GOLD);
        List<Map.Entry<String,?>> weak=new ArrayList<>();for(Map.Entry<String,?> e:mem.getAll().entrySet())if((e.getKey().startsWith("weak_word_")||e.getKey().startsWith("weak_topic_"))&&e.getValue() instanceof Integer)weak.add(e);
        Collections.sort(weak,(a,b)->Integer.compare((Integer)b.getValue(),(Integer)a.getValue()));
        if(weak.isEmpty())t("Noch keine Fehlerdaten. Trainiere zuerst einige Sätze.",14,MUTED);
        for(int i=0;i<Math.min(10,weak.size());i++){Map.Entry<String,?> e=weak.get(i);String key=e.getKey().replace("weak_word_","Wort: ").replace("weak_topic_","Thema: ");t(key+"  •  "+e.getValue()+" Fehler",15,WHITE);}
        t("Hinweis: Die Grafik zeigt gespeicherte Trainingsereignisse ab dieser Version. Sie misst keine offizielle Sprachkompetenz. Alte Daten bleiben erhalten.",13,MUTED);
        button("← Zurück",()->finish());
    }
    private final class Bars extends View {final int[] totals;Paint p=new Paint(3);Bars(int[] t){super(LearningAnalyticsActivity.this);totals=t;}protected void onDraw(Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight();int max=1;for(int v:totals)max=Math.max(max,v);float gap=w/7;for(int i=0;i<7;i++){float x=i*gap+gap*.2f;float barH=(h-dp(40))*(float)totals[i]/max;p.setColor(BLUE);canvas.drawRoundRect(x,h-dp(28)-barH,x+gap*.6f,h-dp(28),dp(4),dp(4),p);p.setColor(MUTED);p.setTextSize(dp(10));canvas.drawText(shortDay(6-i),i*gap+dp(1),h-dp(8),p);p.setColor(WHITE);canvas.drawText(String.valueOf(totals[i]),x,h-dp(33)-barH,p);}} }
    private final class Horizontal extends View {final int[] v;Paint p=new Paint(3);int[] c={GREEN,BLUE,GOLD,RED};Horizontal(int a,int b,int d,int e){super(LearningAnalyticsActivity.this);v=new int[]{a,b,d,e};}protected void onDraw(Canvas canvas){super.onDraw(canvas);float w=getWidth(),x=0;int total=0;for(int n:v)total+=n;if(total==0){p.setColor(PANEL);canvas.drawRoundRect(0,0,w,getHeight(),dp(5),dp(5),p);return;}for(int i=0;i<4;i++){p.setColor(c[i]);float dx=w*v[i]/total;canvas.drawRect(x,0,x+dx,getHeight(),p);x+=dx;}}}
}
