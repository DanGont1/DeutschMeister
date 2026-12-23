package com.deutschmeister.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.text.InputType;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;

/** Offline sentence generation from reviewed, slot-constrained templates.
 * No open-ended grammar inference or fabricated translations.
 * Source lexicon examples are copied unchanged, never freely recombined.
 */
public final class VerifiedSentenceTrainingActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105),
      WHITE=Color.rgb(239,243,249),MUTED=Color.rgb(174,189,206),GREEN=Color.rgb(113,204,167),RED=Color.rgb(238,125,132);
    private static final String MEMORY="deutschmeister_sentence_practice_v39";
    private final ArrayList<Card> cards=new ArrayList<>();
    private final Set<String> sessionSeen=new HashSet<>();
    private SharedPreferences memory;
    private LinearLayout panel;
    private ScrollView scroll;
    private EditText input;
    private TextView result;
    private Card current;
    private boolean answered=false,withModel=true;
    private int correct=0,wrong=0,assisted=0;
    private String levelFilter="Alle",registerFilter="Alle";

    private static final class Card {
       String id,level,register,grammar,sentence,translation,source;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(){GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(12));d.setStroke(dp(1),Color.rgb(63,82,108));return d;}
    private static String normalize(String s){return s.trim().replaceAll("\\s+"," ").replaceAll("[.!?]+$","");}
    private static String read(InputStream stream)throws Exception {
      try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>2_000_000)throw new Exception("Datei zu groß");}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
      }
    }
    @Override public void onCreate(Bundle state){super.onCreate(state);
      getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
      memory=getSharedPreferences(MEMORY,MODE_PRIVATE);load();showOptions();
    }
    private void load(){
      Set<String> unique=new HashSet<>();
      try {
        JSONObject catalog=new JSONObject(read(getAssets().open("verified_sentence_templates_v39.json")));
        JSONArray families=catalog.getJSONArray("families");
        for(int i=0;i<families.length();i++){
          JSONObject f=families.getJSONObject(i);JSONArray choices=f.getJSONArray("choices");
          for(int j=0;j<choices.length();j++){
            JSONObject slot=choices.getJSONObject(j);Card c=new Card();
            c.level=f.getString("level");c.register=f.getString("register");c.grammar=f.getString("grammar");
            c.sentence=f.getString("pattern").replace("{x}",slot.getString("de"));
            c.translation=f.getString("translation_pattern").replace("{x}",slot.getString("ro"));
            c.source="Geprüfte Vorlage";c.id="TPL39_"+i+"_"+j;
            if(unique.add(normalize(c.sentence).toLowerCase(Locale.GERMAN)))cards.add(c);
          }
        }
      }catch(Exception ignored){}
      // Existing downloaded lexicon entries are usable as attested examples only.
      // A missing RO translation is made explicit, rather than guessed.
      try {
        JSONArray entries=KnowledgeSyncEngine.snapshot(this).optJSONArray("entries");
        if(entries!=null)for(int i=0;i<entries.length();i++){
          JSONObject e=entries.optJSONObject(i);if(e==null)continue;
          String sentence=e.optString("example","").trim();if(sentence.isEmpty())continue;
          String key=normalize(sentence).toLowerCase(Locale.GERMAN);
          if(!unique.add(key))continue;
          Card c=new Card();c.id="LEX39_"+Integer.toHexString(key.hashCode());
          c.level=e.optString("level","B2");c.register="neutral";
          c.grammar="Wortschatz / gespeichertes Beispiel";
          c.sentence=sentence;c.translation=e.optString("translation","");c.source="Gespeichertes Lexikon";
          cards.add(c);
        }
      }catch(Exception ignored){}
    }
    private TextView label(String value,int size,int color,boolean bold){
      TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);
      if(bold)t.setTypeface(null,Typeface.BOLD);
      t.setPadding(dp(6),dp(9),dp(6),dp(9));panel.addView(t);return t;
    }
    private Button button(String caption,View.OnClickListener onClick){
      Button b=new Button(this);b.setText(caption);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(16);
      b.setBackgroundTintList(null);b.setBackground(bg());
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.setMargins(0,dp(5),0,dp(5));panel.addView(b,lp);
      b.setOnClickListener(onClick);return b;
    }
    private void screen(String heading){
      scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(false);
      panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(32),dp(18),dp(110));
      scroll.addView(panel);setContentView(scroll);
      label("DEUTSCHMEISTER",20,GOLD,true);
      label(heading,23,WHITE,true);
    }
    private Spinner spinner(String[] entries,int selected){
      Spinner s=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,entries){
        @Override public View getView(int p,View v,android.view.ViewGroup parent){TextView t=(TextView)super.getView(p,v,parent);t.setTextColor(WHITE);t.setTextSize(17);return t;}
        @Override public View getDropDownView(int p,View v,android.view.ViewGroup parent){TextView t=(TextView)super.getDropDownView(p,v,parent);t.setTextColor(Color.BLACK);t.setBackgroundColor(Color.WHITE);return t;}
      };
      ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(ad);
      panel.addView(s,new LinearLayout.LayoutParams(-1,dp(57)));s.setSelection(selected);return s;
    }
    private void showOptions(){
      screen("🧠 Satzgenerator & Register");
      label("Erzeugt Sätze aus überprüften grammatischen Mustern. Heruntergeladene Beispielsätze bleiben unverändert.",15,MUTED,false);
      label("Geprüfte Vorlagen: 48 Sätze · Lexikon-Beispiele: "+Math.max(0,cards.size()-48)+" · Insgesamt: "+cards.size(),16,GREEN,false);
      label("Niveau",17,GOLD,true);
      String[] levels={"Alle","A1","A2","B1","B2","C1"};Spinner lv=spinner(levels,find(levels,levelFilter));
      label("Register",17,GOLD,true);
      String[] registers={"Alle","neutral","formal","informal","umgangssprachlich"};Spinner rg=spinner(registers,find(registers,registerFilter));
      button("▶ Training starten",v->{levelFilter=levels[lv.getSelectedItemPosition()];registerFilter=registers[rg.getSelectedItemPosition()];sessionSeen.clear();next();});
      label("Umgangssprachlich = natürliche Alltagssprache, nicht automatisch regionale Dialekte oder Slang.",13,MUTED,false);
      button("← Zurück",v->finish());
    }
    private int find(String[] xs,String target){for(int i=0;i<xs.length;i++)if(xs[i].equals(target))return i;return 0;}
    private boolean eligible(Card c){return ("Alle".equals(levelFilter)||levelFilter.equals(c.level)) &&
       ("Alle".equals(registerFilter)||registerFilter.equals(c.register));}
    private void next(){
      ArrayList<Card> candidates=new ArrayList<>();long now=System.currentTimeMillis();
      for(Card c:cards)if(eligible(c)&&!sessionSeen.contains(c.id)&&memory.getLong("due_"+c.id,0)<=now)candidates.add(c);
      if(candidates.isEmpty()){
        screen("Übungsrunde abgeschlossen");
        label("✓ "+correct+"   ✗ "+wrong+"   ·   Mit Hilfe: "+assisted,19,GREEN,true);
        label("Keine weiteren fälligen Sätze für diese Auswahl. Du kannst ein anderes Niveau oder Register wählen.",16,MUTED,false);
        button("Neue Auswahl",v->showOptions());button("← Zurück",v->finish());return;
      }
      Collections.shuffle(candidates);
      Collections.sort(candidates,(a,b)->Integer.compare(memory.getInt("streak_"+a.id,0),memory.getInt("streak_"+b.id,0)));
      current=candidates.get(0);sessionSeen.add(current.id);answered=false;
      // First encounter with a template uses a model. Later repetitions train recall.
      withModel=memory.getInt("seen_"+current.id,0)==0;
      screen("✍ Satz schreiben");
      label("✓ "+correct+"   ✗ "+wrong+"   ·   "+current.level+" / "+current.register,16,GOLD,false);
      label(current.grammar+"  •  "+current.source,15,MUTED,false);
      label(withModel?"Lies die Vorlage und schreibe sie ab.":"Schreibe den gelernten Satz aus dem Gedächtnis. Du kannst Hilfe anfordern.",16,MUTED,false);
      if(withModel)label(current.sentence,22,WHITE,true);
      else label("Anfang: "+current.sentence.split("\\s+")[0]+"   ·   "+current.sentence.trim().split("\\s+").length+" Wörter",16,GOLD,false);
      input=new EditText(this);input.setSingleLine(false);input.setMinLines(1);input.setTextSize(21);input.setTextColor(WHITE);
      input.setHint("Dein vollständiger Satz …");input.setHintTextColor(MUTED);
      input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
      input.setBackgroundTintList(ColorStateList.valueOf(GOLD));panel.addView(input,new LinearLayout.LayoutParams(-1,-2));
      result=label("",16,MUTED,false);result.setVisibility(View.GONE);
      button("✓ Satz prüfen",v->check());
      button("💡 Lösung anzeigen",v->finishAnswer(false,true));
      button("← Auswahl",v->showOptions());
    }
    private void check(){if(answered||current==null)return;String a=input.getText().toString();
      if(a.trim().isEmpty()){result.setText("Bitte zuerst einen Satz schreiben.");result.setVisibility(View.VISIBLE);return;}
      finishAnswer(normalize(a).equals(normalize(current.sentence)),false);
    }
    private void finishAnswer(boolean ok,boolean help){
      if(answered||current==null)return;answered=true;if(input!=null)input.setEnabled(false);
      int seen=memory.getInt("seen_"+current.id,0)+1;
      int streak=(ok&&!withModel&&!help)?memory.getInt("streak_"+current.id,0)+1:0;
      long delay=(!ok||help||withModel)?0:(streak==1?86400000L:streak==2?3*86400000L:7*86400000L);
      memory.edit().putInt("seen_"+current.id,seen).putInt("streak_"+current.id,streak)
        .putLong("due_"+current.id,System.currentTimeMillis()+delay).apply();
      if(ok){correct++;}else if(help){assisted++;}else{wrong++;}
      String translation=current.translation.trim().isEmpty()?"Wird nach Antwort offline ergänzt, falls Sprachpaket installiert.":current.translation;
      result.setText((ok?"✓ Richtig!":help?"💡 Lösung angezeigt":"✗ Noch einmal üben")+
        "\nDeutsch: "+current.sentence+"\nRO: "+translation+"\nRegister: "+current.register+
        "\nGrammatik: "+current.grammar);
      result.setTextColor(ok?GREEN:GOLD);result.setVisibility(View.VISIBLE);
      if(current.translation.trim().isEmpty())OfflineRomanianTranslator.afterAnswer(this,current.sentence,"",result);
      button("Weiter →",v->next());
      if(!help){input.setEnabled(true);InlineEditor.check(input,current.sentence,1);}
      else if(scroll!=null)scroll.post(()->scroll.smoothScrollTo(0,result.getBottom()));
    }
}
