package com.deutschmeister.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** A completely local study-book workflow: see, copy, hide, recall, spaced review. */
public class LearningActivity extends Activity {
    private static final int BG=Color.rgb(12,23,43), CARD=Color.rgb(25,42,67);
    private static final int GOLD=Color.rgb(255,198,69), MUTED=Color.rgb(184,197,215);
    private static final int GREEN=Color.rgb(100,220,150), RED=Color.rgb(255,120,120);
    private static final int VOICE_REQUEST=447;
    private static final long DAY=86400000L;
    private LinearLayout root;
    private EditText answerField;
    private TextView resultText;
    private JSONArray lessons;
    private SharedPreferences memory;
    private String mode="A";
    private final ArrayList<JSONObject> batch=new ArrayList<>();
    private final Set<String> used=new HashSet<>();
    private int position=0, phase=0, passed=0, attempted=0;
    // phase 0 = study, 1 = copy with model, 2 = independent recall.
    private boolean checked=false, answerShown=false;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        memory=getSharedPreferences("deutschmeister_lessons_v21",MODE_PRIVATE);
        try (InputStream in=getAssets().open("learning_path_v21.json");
             ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[4096]; int n;
            while((n=in.read(b))!=-1)out.write(b,0,n);
            lessons=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("lessons");
            showMenu();
        } catch (Exception ex) { startScreen(); text("Nu pot încărca biblioteca: "+ex.getMessage(),18,RED); }
    }
    private void startScreen(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,28,24,50);
        scroll.addView(root);setContentView(scroll);
    }
    private TextView text(String value,int size,int color){
        TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(8,11,8,11);root.addView(v);return v;
    }
    private Button button(String value,View.OnClickListener action){
        Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(ColorStateList.valueOf(CARD));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,7,0,7);
        root.addView(b,p);b.setOnClickListener(action);return b;
    }
    private void showMenu(){
        startScreen();text("DEUTSCHMEISTER",27,GOLD).setGravity(Gravity.CENTER);
        text("📖 Învață • Copiază • Scrie fără ajutor • Repetă",17,Color.WHITE);
        text("O carte interactivă, fără internet și fără AI. Progresul este salvat local.",15,MUTED);
        button("A • Vocabular și gramatică",v->start("A"));
        button("B • Întrebări simple → medii → grele",v->start("B"));
        button("C • Forum, Redemittel, E-Mail",v->start("C"));
        button("🔄 Repetări programate",v->start("R"));
        button("📖 Catalog gramatical A1–C1",v->showGrammar());
        text("În fiecare rundă studiezi până la 5 situații, apoi revii la ele fără model. Dacă uiți, vezi răspunsul și încerci din nou.",15,MUTED);
    }
    private String key(JSONObject card){return card.optString("id");}
    private int success(JSONObject card){return memory.getInt("success_"+key(card),0);}
    private long due(JSONObject card){return memory.getLong("due_"+key(card),0);}
    private boolean eligible(JSONObject card,long now){
        long dueTime=due(card);return dueTime==0 || dueTime<=now;
    }
    private void start(String selected){mode=selected;used.clear();loadBatch();}
    private void loadBatch(){
        batch.clear();position=0;phase=0;passed=0;attempted=0;
        long now=System.currentTimeMillis();
        // First select revisions; then new items, preserving easy-to-hard order within each group.
        for(int pass=0;pass<2 && batch.size()<5;pass++){
            for(int i=0;i<lessons.length() && batch.size()<5;i++){
                JSONObject card=lessons.optJSONObject(i);if(card==null)continue;
                if(!mode.equals("R") && !mode.equals(card.optString("mode")))continue;
                if(mode.equals("R") && due(card)==0)continue;
                if(used.contains(key(card)) || !eligible(card,now))continue;
                boolean old=due(card)>0;
                if((pass==0)!=old)continue;
                batch.add(card);used.add(key(card));
            }
        }
        if(batch.isEmpty()){
            startScreen();button("← Meniu",v->showMenu());
            text("Nu mai sunt exerciții scadente în acest modul.",21,GREEN);
            text("Cele învățate vor reveni la intervalul programat. Poți alege alt modul.",16,MUTED);
        }else render();
    }
    private JSONObject card(){return batch.get(position);}
    private String currentModel(){return card().optString("model");}
    private void render(){
        checked=false;answerShown=false;answerField=null;resultText=null;
        startScreen();button("← Module",v->showMenu());
        JSONObject c=card();
        text("📘 "+c.optString("title"),23,GOLD);
        text("Situația "+(position+1)+"/"+batch.size()+" • "+(phase==0?"1. Înțelege":phase==1?"2. Copiază modelul":"3. Din memorie"),16,MUTED);
        text("EXPLICAȚIE",14,GOLD);
        text(c.optString("explain"),16,Color.WHITE);
        if(phase==0){
            text("MODEL ÎN GERMANĂ",14,GOLD);text(currentModel(),22,GREEN);
            text(c.optString("translation"),17,MUTED);
            text("Citește și înțelege propoziția. În următorul pas o vei scrie cu modelul vizibil.",16,Color.WHITE);
            button("Am înțeles → Copiez",v->{phase=1;render();});
            return;
        }
        if(phase==1){
            text("MODEL VIZIBIL",14,GOLD);text(currentModel(),21,GREEN);
            text(c.optString("translation"),16,MUTED);
            text("Copiază exact propoziția de mai sus. Nu este un test.",16,Color.WHITE);
        } else {
            text("ACUM FĂRĂ MODEL",15,GOLD);
            text(c.optString("translation"),18,Color.WHITE);
            text("Scrie propoziția în germană, fără să te uiți la model.",16,MUTED);
        }
        answerField=new EditText(this);answerField.setTextColor(Color.WHITE);
        answerField.setHintTextColor(MUTED);answerField.setHint("Scrie răspunsul aici...");
        answerField.setMinLines(3);answerField.setSingleLine(false);
        answerField.setInputType(android.text.InputType.TYPE_CLASS_TEXT|
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        root.addView(answerField);
        button("🎤 Dictează (dacă este disponibil offline)",v->voice());
        resultText=text("",16,Color.WHITE);resultText.setVisibility(View.GONE);
        button("✓ Verifică",v->check());
        if(phase==2)button("👀 Nu-mi amintesc • Arată modelul",v->reveal());
    }
    private String normalize(String s){
        return (s==null?"":s).toLowerCase(Locale.GERMAN).trim()
                .replaceAll("[.!?,;:]+$","").replaceAll("\\s+"," ");
    }
    private boolean matches(String response,JSONObject item){
        if(normalize(response).equals(normalize(item.optString("model"))))return true;
        JSONArray alternatives=item.optJSONArray("accepted");
        if(alternatives!=null)for(int i=0;i<alternatives.length();i++)
            if(normalize(response).equals(normalize(alternatives.optString(i))))return true;
        return false;
    }
    private void check(){
        if(checked || answerField==null)return;
        String response=answerField.getText().toString().trim();
        if(response.isEmpty()){Toast.makeText(this,"Scrie propoziția sau folosește microfonul.",Toast.LENGTH_SHORT).show();return;}
        boolean correct=matches(response,card());
        resultText.setVisibility(View.VISIBLE);
        if(correct){
            checked=true;answerField.setEnabled(false);
            if(phase==1){
                resultText.setTextColor(GREEN);resultText.setText("✓ Copiat corect. Următoarea situație!");
                button("Continuă →",v->advanceCopy());
            }else{
                resultText.setTextColor(GREEN);
                if(answerShown){
                    resultText.setText("✓ Ai reușit după ajutor. Repetăm fără model într-o rundă viitoare.");
                    schedule(false);
                }else{
                    resultText.setText("✓ Bravo! Scris corect din memorie. Lecția este bifată.");
                    schedule(true);
                }
                attempted++;
                button("Continuă →",v->advanceRecall());
            }
        }else{
            resultText.setTextColor(GOLD);
            resultText.setText("Nu coincide cu modelul salvat. Compară atent: "+currentModel()+
                "\n\nDacă ai scris altă propoziție corectă, aplicația offline nu o poate confirma întotdeauna. Poți corecta și verifica din nou.");
            answerShown=true; // Showing a correction means this is not independent recall.
        }
    }
    private void reveal(){
        answerShown=true;resultText.setVisibility(View.VISIBLE);resultText.setTextColor(GOLD);
        resultText.setText("MODEL: "+currentModel()+"\n\n"+card().optString("explain")+
                "\n\nRescrie acum propoziția. Nu este o penalizare.");
    }
    private void advanceCopy(){
        position++;
        if(position>=batch.size()){phase=2;position=0;}
        render();
    }
    private void advanceRecall(){
        position++;
        if(position>=batch.size())showResults();else render();
    }
    private void schedule(boolean independent){
        JSONObject c=card();int streak=independent?Math.min(5,success(c)+1):0;
        long delay=independent?(streak==1?DAY:streak==2?3*DAY:streak==3?7*DAY:14*DAY):0;
        // When assisted, schedule for next session, but not in the current batch.
        long next=System.currentTimeMillis()+delay;
        memory.edit().putInt("success_"+key(c),streak)
                .putLong("due_"+key(c),next).apply();
        if(independent)passed++;
    }
    private void showResults(){
        startScreen();text("✅ Runda terminată",25,GOLD);
        text("Scrise independent: "+passed+" din "+attempted,20,GREEN);
        text("Propozițiile bifate revin după 1, 3, 7 sau 14 zile. Cele făcute cu ajutor revin în sesiunea următoare.",16,MUTED);
        button("→ Alte 5 situații",v->loadBatch());
        button("← Module",v->showMenu());
    }
    private void showGrammar(){
        startScreen();button("← Meniu",v->showMenu());
        text("📖 Gramatică A1–C1",24,GOLD);
        text("Catalog de teme și reguli incluse în lecțiile offline. Lista este o bază inițială, nu un manual complet C1.",16,MUTED);
        for(String level:new String[]{"A1","A2","B1","B2","C1"}){
            text("NIVEL "+level,19,GOLD);
            for(int i=0;i<lessons.length();i++){
                JSONObject o=lessons.optJSONObject(i);
                if(o!=null && level.equals(o.optString("level")))
                    text("• "+o.optString("title")+"\n"+o.optString("explain"),15,Color.WHITE);
            }
        }
    }
    private void voice(){
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"de-DE");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        try{startActivityForResult(i,VOICE_REQUEST);}catch(Exception e){
            Toast.makeText(this,"Motor vocal offline indisponibil pe acest telefon.",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request==VOICE_REQUEST && code==RESULT_OK && data!=null && answerField!=null && answerField.isEnabled()){
            ArrayList<String> heard=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(heard!=null&&!heard.isEmpty())answerField.setText(heard.get(0));
        }
    }
}
