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
import java.util.Locale;

/** Offline, rule-and-content-based lessons. No network or AI services. */
public class LearningActivity extends Activity {
    private static final int BG = Color.rgb(12,23,43), CARD = Color.rgb(25,42,67);
    private static final int GOLD = Color.rgb(255,198,69), MUTED = Color.rgb(184,197,215);
    private static final int GREEN = Color.rgb(100,220,150), RED = Color.rgb(255,120,120);
    private static final int VOICE_REQUEST = 447;
    private LinearLayout root;
    private EditText input;
    private TextView feedback;
    private JSONArray lessons;
    private SharedPreferences memory;
    private JSONObject current;
    private String mode = "A";
    private int stage = 0, currentIndex = -1, sessionCount = 0;
    private boolean checked = false;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        memory = getSharedPreferences("deutschmeister_lessons_v2", MODE_PRIVATE);
        try {
            InputStream in = getAssets().open("learning_path_v2.json");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int count;
            while ((count = in.read(buf)) != -1) out.write(buf, 0, count);
            in.close();
            lessons = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("lessons");
            showModes();
        } catch (Exception e) { setup(); label("Eroare la încărcarea lecțiilor: " + e.getMessage(), 17, RED); }
    }
    private void setup() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        root = new LinearLayout(this); root.setPadding(24,30,24,40); root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root); setContentView(scroll);
    }
    private TextView label(String value, int size, int color) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size); v.setTextColor(color);
        v.setPadding(8,11,8,11); root.addView(v); return v;
    }
    private Button button(String value, View.OnClickListener click) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(ColorStateList.valueOf(CARD));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,7,0,7);
        root.addView(b,p); b.setOnClickListener(click); return b;
    }
    private void showModes() {
        setup();
        button("← Înapoi", v -> finish());
        TextView title = label("📚 DeutschMeister • Învățare", 25, GOLD); title.setGravity(Gravity.CENTER);
        label("Alegi ce vrei să exersezi. Fără cronometru și fără penalizare pentru pauze.", 16, MUTED);
        button("A • Vocabular și propoziții", v -> begin("A"));
        button("B • Întrebări ușor → mediu → greu", v -> begin("B"));
        button("C • Redemittel, Forum și Beschwerde", v -> begin("C"));
        button("🔄 Repetă ce încă nu stăpânești", v -> begin("R"));
        label("Progresul este stocat exclusiv pe telefon. Vorbirea prin microfon depinde de disponibilitatea recunoașterii offline pe dispozitiv.", 14, MUTED);
    }
    private void begin(String m) { mode=m; sessionCount=0; next(); }
    private String id(JSONObject o) { return o.optString("id"); }
    private long due(JSONObject o) { return memory.getLong("due_"+id(o),0); }
    private int mastery(JSONObject o) { return memory.getInt("mastery_"+id(o),0); }
    private int score(JSONObject o) { return mastery(o); }
    private void next() {
        long now=System.currentTimeMillis(); int best=-1, rank=Integer.MAX_VALUE;
        for (int i=0;i<lessons.length();i++) {
            JSONObject o=lessons.optJSONObject(i); if(o==null)continue;
            String kind=o.optString("mode");
            if (mode.equals("R")) { if (mastery(o)<=0 || due(o)>now) continue; }
            else if (!mode.equals(kind)) continue;
            int s=score(o);
            // Select due material first, then new material, and eventually revisit mastered material.
            int r=(due(o)>0 && due(o)<=now ? -1000 : 0) + s*100;
            // Within this session avoid drilling the identical card immediately when alternatives exist.
            if (sessionCount>0 && currentIndex==i) r+=500;
            if (r<rank) {rank=r;best=i;}
        }
        if (best<0) { setup(); button("← Module",v->showModes()); label(mode.equals("R") ? "Nu ai repetări programate acum." : "Nu sunt lecții disponibile.",20,GREEN);return; }
        currentIndex=best; current=lessons.optJSONObject(best);
        stage=memory.getInt("stage_"+id(current),0);
        if(stage>2) stage=2;
        render();
    }
    private void render() {
        checked=false; setup();
        button("← Module", v->showModes());
        label("📘 " + current.optString("title"),23,GOLD);
        label("Progres: " + mastery(current) + "/3 • Etapa " + (stage+1) + "/3",14,MUTED);
        label("EXPLICAȚIE ÎN ROMÂNĂ",14,GOLD);
        label(current.optString("explain"),17,Color.WHITE);
        label("MODEL",14,GOLD);
        label(current.optString("model")+"\n"+current.optString("translation"),18,GREEN);
        JSONArray tasks=current.optJSONArray("tasks"); JSONObject task=tasks==null?null:tasks.optJSONObject(stage);
        if(task==null) {label("Exercițiul nu există.",17,RED);return;}
        label("EXERCIȚIU: " + (stage==0?"Completează":stage==1?"Construiește":"Aplică"),14,GOLD);
        label(task.optString("prompt"),18,Color.WHITE);
        String choices=task.optString("choices"); if(!choices.isEmpty())label("Variante: "+choices,16,MUTED);
        input=new EditText(this); input.setHint("Răspunsul tău în germană..."); input.setTextColor(Color.WHITE);
        input.setHintTextColor(MUTED); input.setMinLines(2); input.setSingleLine(false);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        root.addView(input);
        button("🎤 Dictează răspunsul",v->voice());
        feedback=label("",16,Color.WHITE); feedback.setVisibility(View.GONE);
        button("✓ Verifică",v->check(task));
        button("💡 Arată modelul / Nu înțeleg",v->{
            feedback.setVisibility(View.VISIBLE);
            feedback.setText("Model: " + task.optString("answer") + "\n\n"+current.optString("explain")+"\n\nPoți repeta fără penalizare.");
        });
        button("→ Alt exercițiu",v->{ sessionCount++; next(); });
    }
    private String norm(String s) { return (s==null?"":s).toLowerCase(Locale.GERMAN).trim().replaceAll("[.!?,;:]+$", "").replaceAll("\\s+", " "); }
    private void check(JSONObject task) {
        if(checked)return;
        String answer=input.getText().toString().trim();
        if(answer.isEmpty()) {Toast.makeText(this,"Scrie sau dictează un răspuns.",Toast.LENGTH_SHORT).show();return;}
        String expected=task.optString("answer"); boolean correct=norm(answer).equals(norm(expected));
        JSONArray alternatives=task.optJSONArray("accepted");
        if(alternatives!=null)for(int i=0;i<alternatives.length();i++)if(norm(answer).equals(norm(alternatives.optString(i))))correct=true;
        feedback.setVisibility(View.VISIBLE);
        if(correct) {
            int newStage=stage+1;
            if(newStage>=3) {
                int newMastery=Math.min(3,mastery(current)+1);
                long days=newMastery==1?1:newMastery==2?3:7;
                memory.edit().putInt("mastery_"+id(current),newMastery)
                        .putLong("due_"+id(current),System.currentTimeMillis()+days*86400000L)
                        .putInt("stage_"+id(current),0).apply();
                feedback.setText("✓ Corect! Lecție consolidată. Revine peste "+days+" zi(le).\n\nModel: "+expected);
            } else {
                memory.edit().putInt("stage_"+id(current),newStage).apply();
                feedback.setText("✓ Corect! Ai deblocat etapa "+(newStage+1)+".\n\nModel: "+expected);
            }
            feedback.setTextColor(GREEN);
        } else {
            memory.edit().putLong("due_"+id(current),System.currentTimeMillis()).apply();
            feedback.setText("Nu coincide cu răspunsurile-model. Asta NU înseamnă automat că propoziția ta este greșită.\n\nModel: "+expected+"\n\nExplicație: "+current.optString("explain")+"\n\nCompară și încearcă din nou.");
            feedback.setTextColor(GOLD);
        }
        checked=correct; // Allow correction and retry after nonmatching response.
        if(correct) { input.setEnabled(false); button("Continuă →",v->{sessionCount++;next();}); }
    }
    private void voice() {
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"de-DE");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        try {startActivityForResult(i,VOICE_REQUEST);}catch(Exception e){Toast.makeText(this,"Recunoașterea vocală nu este instalată pe telefon.",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==VOICE_REQUEST && resultCode==RESULT_OK && data!=null && input!=null) {
            ArrayList<String> list=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(list!=null&&!list.isEmpty())input.setText(list.get(0));
        }
    }
}
