package com.deutschmeister.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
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

/** Offline book-style training. No network, API or AI. */
public class LearningActivity extends Activity {
    private static final int BG=Color.rgb(12,23,43), CARD=Color.rgb(25,42,67);
    private static final int GOLD=Color.rgb(255,198,69), MUTED=Color.rgb(184,197,215);
    private static final int GREEN=Color.rgb(100,220,150), RED=Color.rgb(255,112,112);
    private static final int VOICE_REQUEST=447;
    private static final long DAY=86400000L;
    private LinearLayout root;
    private EditText input;
    private TextView promptText, guideText, feedback, helpText;
    private Button continueButton;
    private JSONArray lessons;
    private SharedPreferences memory;
    private String mode="A";
    private final ArrayList<JSONObject> batch=new ArrayList<>();
    private final Set<String> used=new HashSet<>();
    private int index=0, phase=0, passes=0, assisted=0, hintChars=0;
    // phase 0: visible trace, 1: recall with character hints, 2: independent test.
    private boolean completed=false, receivedHelp=false, showingFirstLetter=false;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        memory=getSharedPreferences("deutschmeister_lessons_v21",MODE_PRIVATE);
        try (InputStream in=getAssets().open("learning_path_v21.json");
             ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[4096]; int n;
            while((n=in.read(b))!=-1) out.write(b,0,n);
            lessons=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("lessons");
            if(getIntent().getBooleanExtra("review_only",false))start("R");
            else showMenu();
        } catch(Exception ex) {
            createScreen();label("Biblioteca nu poate fi încărcată: "+ex.getMessage(),17,RED);
        }
    }
    private void createScreen(){
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(24,32,24,45);
        sc.addView(root);setContentView(sc);
    }
    private TextView label(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(8,11,8,11);root.addView(t);return t;
    }
    private Button button(String name,View.OnClickListener listener){
        Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(ColorStateList.valueOf(CARD));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,8,0,8);
        root.addView(b,lp);b.setOnClickListener(listener);return b;
    }
    private void showMenu(){
        createScreen();label("DEUTSCHMEISTER",27,GOLD).setGravity(Gravity.CENTER);
        label("📖 Înveți → Scrii ghidat → Scrii singur → Repeți",17,Color.WHITE);
        label("Fără grabă. Totul funcționează offline. Alege o secțiune:",15,MUTED);
        button("A • Vocabular și gramatică",v->start("A"));
        button("B • Întrebări ușoare → dificile",v->start("B"));
        button("C • Forum / Redemittel / E-Mail",v->start("C"));
        button("🔄 Repetări din memorie",v->start("R"));
        button("📖 Reguli A1–C1 (catalog)",v->grammar());
        button("← Înapoi",v->finish());
    }
    private String id(JSONObject c){return c.optString("id");}
    private long due(JSONObject c){return memory.getLong("due_"+id(c),0);}
    private int streak(JSONObject c){return memory.getInt("success_"+id(c),0);}
    private void start(String m){mode=m;used.clear();newBatch();}
    private void newBatch(){
        batch.clear();index=0;phase=0;passes=0;assisted=0;
        long now=System.currentTimeMillis();
        // Reviews first, then new cards. Retain author-curated progression within a level.
        for(int pass=0;pass<2 && batch.size()<5;pass++){
            for(int i=0;i<lessons.length() && batch.size()<5;i++){
                JSONObject c=lessons.optJSONObject(i);if(c==null)continue;
                if(!mode.equals("R") && !mode.equals(c.optString("mode")))continue;
                if(mode.equals("R") && due(c)==0)continue;
                if(used.contains(id(c)) || (due(c)>now))continue;
                boolean old=due(c)>0;
                if((pass==0)!=old)continue;
                used.add(id(c));batch.add(c);
            }
        }
        if(batch.isEmpty()){
            createScreen();button("← Module",v->showMenu());
            label("✓ Nu există exerciții disponibile momentan.",21,GREEN);
            label("Cele bifate revin când le vine rândul. Poți alege alt modul.",16,MUTED);
        }else render();
    }
    private JSONObject card(){return batch.get(index);}
    private String model(){return card().optString("model");}
    private String normalize(String s){return (s==null?"":s).toLowerCase(Locale.GERMAN).trim()
        .replaceAll("[.!?,;:]+$","").replaceAll("\\s+"," ");}
    private boolean correct(String typed){
        if(normalize(typed).equals(normalize(model())))return true;
        JSONArray a=card().optJSONArray("accepted");
        if(a!=null)for(int i=0;i<a.length();i++)if(normalize(typed).equals(normalize(a.optString(i))))return true;
        return false;
    }
    private int commonPrefix(String typed,String expected){
        int n=Math.min(typed.length(),expected.length());int i=0;
        while(i<n && Character.toLowerCase(typed.charAt(i))==Character.toLowerCase(expected.charAt(i)))i++;
        return i;
    }
    private void render(){
        completed=false;receivedHelp=false;hintChars=0;showingFirstLetter=false;
        createScreen();button("← Module",v->showMenu());
        JSONObject c=card();
        label("DEUTSCHMEISTER",24,GOLD).setGravity(Gravity.CENTER);
        label("📘 "+c.optString("title"),22,Color.WHITE);
        label("Situație "+(index+1)+"/"+batch.size()+"  •  "+
            (phase==0?"1/3 • Cu model":phase==1?"2/3 • Cu ajutor":"3/3 • Din memorie"),16,GOLD);
        if(phase==0)label("Scrie propoziția de mai jos. Literele corecte devin verzi pe măsură ce tastezi.",16,MUTED);
        else if(phase==1)label("Încearcă din memorie. Apeși AJUTOR doar dacă te blochezi.",16,MUTED);
        else label("Verificarea finală: scrie fără să vezi modelul. Dacă folosești ajutor, o vei repeta.",16,MUTED);
        label("DEIN VOLLSTÄNDIGER SATZ:",16,GOLD);
        // The learner sees exactly ONE writing line. A transparent editor accepts text,
        // and a non-interactive label paints typed letters green/red over that editor.
        // Both children share the same font, spacing, padding and width.
        FrameLayout writingSurface=new FrameLayout(this);
        LinearLayout.LayoutParams surfaceParams=new LinearLayout.LayoutParams(-1,-2);
        surfaceParams.setMargins(8,8,8,8);
        root.addView(writingSurface,surfaceParams);
        input=new EditText(this);
        input.setTextSize(21);input.setTypeface(Typeface.DEFAULT);
        input.setTextColor(Color.TRANSPARENT);
        input.setHint("");
        input.setSingleLine(false);input.setMinLines(3);
        input.setGravity(Gravity.TOP|Gravity.START);
        input.setPadding(0,12,0,14);
        input.setIncludeFontPadding(true);
        input.setBackgroundTintList(ColorStateList.valueOf(GOLD));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHorizontallyScrolling(false);
        if(android.os.Build.VERSION.SDK_INT>=29){
            GradientDrawable cursor=new GradientDrawable();cursor.setColor(GOLD);
            cursor.setSize(3,48);input.setTextCursorDrawable(cursor);
        }
        writingSurface.addView(input,new FrameLayout.LayoutParams(-1,-2));
        promptText=new TextView(this);
        promptText.setTextSize(21);promptText.setTypeface(Typeface.DEFAULT);
        promptText.setGravity(Gravity.TOP|Gravity.START);
        promptText.setPadding(0,12,0,14);
        promptText.setIncludeFontPadding(true);
        promptText.setTextColor(MUTED);
        promptText.setClickable(false);promptText.setFocusable(false);
        // Draw the text in the same editor area, but let ALL touches reach EditText.
        writingSurface.addView(promptText,new FrameLayout.LayoutParams(-1,-2));
        promptText.setOnTouchListener((v,event)->false);
        promptText.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        helpText=label("",15,GOLD);
        helpText.setVisibility(View.GONE);
        input.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){refreshGuide();}
            @Override public void afterTextChanged(Editable e){}
        });
        button("🎤 Diktieren (offline)",v->voice());
        if(phase>0)button("💡 Hilfe • Nächster Buchstabe",v->help());
        feedback=label("",16,GOLD);feedback.setVisibility(View.GONE);
        continueButton=button("✓ Verifică propoziția",v->verify());
        refreshGuide();
    }
    private void refreshGuide(){
        if(promptText==null || input==null)return;
        String expected=model();
        String typed=input.getText().toString();
        SpannableStringBuilder out=new SpannableStringBuilder();
        if(phase==0){
            // Model text stays in its ONLY location, in gray. Each typed character
            // replaces its corresponding model position visually.
            int length=Math.max(expected.length(),typed.length());
            for(int i=0;i<length;i++){
                boolean hasTyped=i<typed.length();
                char shown=hasTyped?typed.charAt(i):expected.charAt(i);
                boolean right=hasTyped && i<expected.length() &&
                      Character.toLowerCase(shown)==Character.toLowerCase(expected.charAt(i));
                int color=hasTyped?(right?GREEN:RED):MUTED;
                appendCharacter(out,shown,color);
            }
        }else{
            // No ghost sentence in recall/test mode: only the learner's typed
            // letters are visible, in place, colored immediately.
            for(int i=0;i<typed.length();i++){
                char ch=typed.charAt(i);
                boolean right=i<expected.length() &&
                     Character.toLowerCase(ch)==Character.toLowerCase(expected.charAt(i));
                appendCharacter(out,ch,right?GREEN:RED);
            }
            // A small, explicit character clue is added only after tapping Hilfe.
            // It never reveals the whole solution and does not fill the editor.
            if(hintChars>0){
                int prefix=commonPrefix(typed,expected);
                if(prefix<expected.length()){
                    char next=expected.charAt(prefix);
                    helpText.setText("💡 Nächster Buchstabe: " +
                        (next==' ' ? "␣ (Leerzeichen)" : String.valueOf(next)));
                    helpText.setVisibility(View.VISIBLE);
                }else{
                    helpText.setVisibility(View.GONE);
                }
            }else{
                helpText.setVisibility(View.GONE);
            }
        }
        promptText.setText(out);
    }
    private void appendCharacter(SpannableStringBuilder out,char ch,int color){
        int from=out.length();out.append(ch);
        out.setSpan(new ForegroundColorSpan(color),from,out.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    private void help(){
        if(completed)return;
        receivedHelp=true;
        hintChars++;
        refreshGuide();
    }
    private void verify(){
        if(completed)return;
        String typed=input.getText().toString().trim();
        if(typed.isEmpty()){Toast.makeText(this,"Scrie mai întâi propoziția.",Toast.LENGTH_SHORT).show();return;}
        feedback.setVisibility(View.VISIBLE);
        if(!correct(typed)){
            receivedHelp=true;
            int p=commonPrefix(typed,model());
            String hint=p<model().length()?"La poziția "+(p+1)+" trebuie «"+model().charAt(p)+"». ":"";
            feedback.setText("Noch einmal! "+hint+"\nREGULĂ: "+card().optString("explain")+"\nTRADUCERE: "+card().optString("translation"));
            feedback.setTextColor(GOLD);
            refreshGuide();
            return;
        }
        completed=true;input.setEnabled(false);
        if(phase==2){
            if(!receivedHelp){passes++;save(true);feedback.setText("✅ Reușit FĂRĂ AJUTOR! Bifat și programat pentru repetare.");}
            else{assisted++;save(false);feedback.setText("✓ Corect, dar cu ajutor. Revine la antrenament, fără bifă finală.");}
        }else feedback.setText(phase==0?"✓ Copiat corect! Acum următoarea situație.":"✓ Corect! Continuăm, apoi verificăm din memorie.");
        feedback.setTextColor(GREEN);
        continueButton.setText("Weiter →");
        continueButton.setOnClickListener(v->advance());
    }
    private void advance(){
        index++;
        if(index>=batch.size()){
            index=0;phase++;
            if(phase>2){summary();return;}
        }
        render();
    }
    private void save(boolean independent){
        JSONObject c=card();
        int nextStreak=independent?Math.min(5,streak(c)+1):0;
        long delay=independent?(nextStreak==1?DAY:nextStreak==2?3*DAY:
                              nextStreak==3?7*DAY:nextStreak==4?14*DAY:30*DAY):0;
        memory.edit().putInt("success_"+id(c),nextStreak)
                .putLong("due_"+id(c),System.currentTimeMillis()+delay).apply();
    }
    private void summary(){
        createScreen();label("✅ Runda completă",25,GOLD);
        label("Scrise independent: "+passes+" / "+batch.size(),20,GREEN);
        label("Cu ajutor: "+assisted,18,Color.WHITE);
        label("Ce ai făcut singur revine după 1, 3, 7, 14 sau 30 de zile. Ce ai făcut cu ajutor revine în următoarea sesiune.",16,MUTED);
        button("→ Alte cinci situații",v->newBatch());
        button("← Module",v->showMenu());
    }
    private void grammar(){
        createScreen();button("← Module",v->showMenu());
        label("📖 Reguli A1–C1",23,GOLD);
        label("Catalogul actual cuprinde doar lecțiile deja scrise. Nu este încă o gramatică exhaustivă.",16,MUTED);
        for(String level:new String[]{"A1","A2","B1","B2","C1"}){
            label("NIVEL "+level,18,GOLD);
            for(int i=0;i<lessons.length();i++){
                JSONObject c=lessons.optJSONObject(i);
                if(c!=null && level.equals(c.optString("level")))
                    label("• "+c.optString("title")+"\n"+c.optString("explain"),15,Color.WHITE);
            }
        }
    }
    private void voice(){
        if(completed)return;
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"de-DE");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        try{startActivityForResult(i,VOICE_REQUEST);}catch(Exception ex){
            Toast.makeText(this,"Nu există motor de recunoaștere offline instalat.",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==VOICE_REQUEST && result==RESULT_OK && data!=null && input!=null && input.isEnabled()){
            ArrayList<String> found=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(found!=null && !found.isEmpty())input.setText(found.get(0));
        }
    }
}
