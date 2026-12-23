package com.deutschmeister.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.text.InputType;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Completely offline fill-in-the-word practice using cached, curated sentences.
 * Never generates an unverified German sentence or changes the saved lexicon.
 * Recall history is saved separately and can be exported with LocalBackup.
 */
public final class OfflineLexiconTrainingActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31), CARD=Color.rgb(29,43,63),
            GOLD=Color.rgb(215,177,105), WHITE=Color.rgb(239,243,249),
            MUTED=Color.rgb(174,189,206), GREEN=Color.rgb(113,204,167),
            RED=Color.rgb(238,125,132);
    private static final String PREFS="deutschmeister_lexicon_practice_v38";
    private static final long DAY=86400000L;
    private final ArrayList<Item> available=new ArrayList<>();
    private final Set<String> used=new HashSet<>();
    private SharedPreferences memory;
    private ScrollView sc;
    private LinearLayout panel;
    private EditText answer;
    private TextView message;
    private Item current;
    private int correct=0,wrong=0;
    private boolean completed=false;
    private int levelFilter=0; // 0=all,1=B2,2=C1
    private final Random random=new Random();

    private static final class Item {
        String term,example,translation,level,category,key,blank;
    }
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable card(){GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(12));d.setStroke(dp(1),Color.rgb(63,82,108));return d;}
    private String norm(String s){return s==null?"":s.trim().toLowerCase(Locale.GERMAN).replaceAll("\\s+"," ");}
    private void load(){
        JSONObject db=KnowledgeSyncEngine.snapshot(this);
        JSONArray entries=db.optJSONArray("entries");
        if(entries==null)return;
        Set<String> unique=new HashSet<>();
        for(int i=0;i<entries.length();i++){
            JSONObject e=entries.optJSONObject(i);if(e==null)continue;
            String term=e.optString("term","").trim(),example=e.optString("example","").trim();
            String level=e.optString("level","");
            if(term.isEmpty()||example.isEmpty()||(!"B2".equals(level)&&!"C1".equals(level)))continue;
            if(levelFilter==1&&!"B2".equals(level))continue;
            if(levelFilter==2&&!"C1".equals(level))continue;
            Matcher matcher=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])"+Pattern.quote(term)+"(?![\\p{L}\\p{M}])").matcher(example);
            if(!matcher.find())continue; // no guessing: only exact attested forms
            String key=norm(term)+"|"+norm(example);
            if(!unique.add(key))continue;
            Item item=new Item();item.term=example.substring(matcher.start(),matcher.end());
            item.example=example;item.translation=e.optString("translation","");
            item.level=level;item.category=e.optString("wortart","Wortschatz");
            item.blank=example.substring(0,matcher.start())+"________"+example.substring(matcher.end());
            item.key=Integer.toHexString(key.hashCode());
            available.add(item);
        }
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        memory=getSharedPreferences(PREFS,MODE_PRIVATE);
        levelFilter=getIntent().getIntExtra("level_filter",0);
        load();next();
    }
    private TextView text(String content,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(content);t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        t.setPadding(dp(7),dp(8),dp(7),dp(8));panel.addView(t);return t;
    }
    private Button button(String caption,View.OnClickListener fn){
        Button b=new Button(this);b.setText(caption);b.setAllCaps(false);b.setTextColor(WHITE);
        b.setTextSize(16);b.setBackgroundTintList(null);b.setBackground(card());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.setMargins(0,dp(6),0,dp(6));
        panel.addView(b,lp);b.setOnClickListener(fn);return b;
    }
    private void screen(){
        sc=new ScrollView(this);sc.setFillViewport(false);sc.setBackgroundColor(BG);
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(24),dp(18),dp(120));sc.addView(panel);setContentView(sc);
        text("DEUTSCHMEISTER",20,GOLD,true);
        text("📚 Offline-Wortschatztraining",23,WHITE,true);
        text("Bisher: ✓ "+correct+"   ✗ "+wrong+"   ·   "+available.size()+" Übungspaare",15,MUTED,false);
    }
    private long due(Item x){return memory.getLong("due_"+x.key,0L);}
    private void next(){
        completed=false;answer=null;message=null;screen();
        if(available.isEmpty()){
            text("Noch keine geeigneten Übungssätze gespeichert. Aktualisiere zuerst das Lexikon. Nur Beispiele mit dem tatsächlich enthaltenen Lernwort werden verwendet.",17,MUTED,false);
            button("← Zurück",v->finish());return;
        }
        long now=System.currentTimeMillis();
        ArrayList<Item> candidates=new ArrayList<>();
        for(Item item:available)if(!used.contains(item.key)&&due(item)<=now)candidates.add(item);
        if(candidates.isEmpty()){
            text("Für diese Runde gibt es keine weiteren fälligen Karten. Gelernte Wörter erscheinen bei einer späteren Wiederholung erneut.",17,GREEN,false);
            button("↻ Runde neu prüfen",v->{used.clear();next();});
            button("← Zurück",v->finish());return;
        }
        Collections.shuffle(candidates,random);
        Collections.sort(candidates,(a,b)->Integer.compare(memory.getInt("streak_"+a.key,0),memory.getInt("streak_"+b.key,0)));
        current=candidates.get(0);
        used.add(current.key);
        text(current.level+" · "+current.category,17,GOLD,true);
        text("Ergänze das fehlende Wort. Die Übersetzung erscheint erst nach der Kontrolle.",15,MUTED,false);
        text(current.blank,22,WHITE,true);
        answer=new EditText(this);answer.setTextColor(WHITE);answer.setHintTextColor(MUTED);
        answer.setHint("Fehlendes Wort …");answer.setTextSize(20);answer.setSingleLine(true);
        answer.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        answer.setBackgroundTintList(ColorStateList.valueOf(GOLD));
        panel.addView(answer,new LinearLayout.LayoutParams(-1,dp(62)));
        message=text("",16,MUTED,false);message.setVisibility(View.GONE);
        button("✓ Wort prüfen",v->check());
        button("💡 Lösung anzeigen (als Hilfe)",v->reveal());
        button("← Zurück",v->finish());
    }
    private boolean same(String entered,String expected){
        return entered.trim().replaceAll("\\s+"," ").equals(expected.trim().replaceAll("\\s+"," "));
    }
    private void check(){
        if(completed||current==null||answer==null)return;
        String attempt=answer.getText().toString();
        if(attempt.trim().isEmpty()){message.setText("Bitte zuerst ein Wort eingeben.");message.setVisibility(View.VISIBLE);return;}
        finishAnswer(same(attempt,current.term),false);
    }
    private void reveal(){if(!completed&&current!=null)finishAnswer(false,true);}
    private void finishAnswer(boolean ok,boolean helped){
        completed=true;answer.setEnabled(false);
        int streak=ok?memory.getInt("streak_"+current.key,0)+1:0;
        long delay=ok?DAY*(streak==1?1:streak==2?3:streak==3?7:14):0L;
        memory.edit().putInt("streak_"+current.key,streak)
                .putLong("due_"+current.key,System.currentTimeMillis()+delay)
                .putInt("ok_"+current.key,memory.getInt("ok_"+current.key,0)+(ok?1:0))
                .putInt("wrong_"+current.key,memory.getInt("wrong_"+current.key,0)+(ok?0:1)).apply();
        if(ok)correct++;else wrong++;
        String info=(ok?"✓ Richtig!":"✗ "+(helped?"Lösung angezeigt":"Noch einmal lernen"))+"\n"+
                "Deutsch: "+current.example+"\n"+
                (current.translation.trim().isEmpty()?"Übersetzung: noch nicht verfügbar":("RO: "+current.translation))+"\n"+
                "Lernwort: "+current.term;
        message.setText(info);message.setTextColor(ok?GREEN:GOLD);message.setVisibility(View.VISIBLE);
        if(current.translation.trim().isEmpty())OfflineRomanianTranslator.afterAnswer(this,current.example,"",message);
        button("Weiter →",v->next());
        if(!helped){answer.setEnabled(true);InlineEditor.check(answer,current.term,1);}
        else if(sc!=null)sc.post(()->sc.smoothScrollTo(0,message.getBottom()));
    }
}
