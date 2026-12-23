package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.graphics.Rect;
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
    private static final int BG=Color.rgb(10,17,31), CARD=Color.rgb(29,43,63);
    private static final int GOLD=Color.rgb(215,177,105), MUTED=Color.rgb(174,189,206);
    private static final int GREEN=Color.rgb(113,204,167), RED=Color.rgb(238,125,132);
    private static final int VOICE_REQUEST=447;
    private static final long DAY=86400000L;
    private LinearLayout root;
    private ScrollView learningScroll;
    private boolean learningKeyboardVisible=false;
    private final ArrayList<View> learningKeyboardCompact=new ArrayList<>();
    private static final int BORDER=Color.rgb(63,82,108), WHITE=Color.rgb(239,243,249);
    private boolean menuVisible=true;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));d.setStroke(dp(1),BORDER);return d;}
    private void backToQuick(){finish();}
    @Override public void onBackPressed(){if(menuVisible)backToQuick();else showMenu();}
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
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(true);
        memory=getSharedPreferences("deutschmeister_lessons_v21",MODE_PRIVATE);
        try (InputStream in=getAssets().open("learning_path_v21.json");
             ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[4096]; int n;
            while((n=in.read(b))!=-1) out.write(b,0,n);
            lessons=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("lessons");
        try(InputStream gi=getAssets().open("grammar_cases_v34.json");ByteArrayOutputStream go=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int count;while((count=gi.read(buf))!=-1)go.write(buf,0,count);
            JSONArray rules=new JSONObject(new String(go.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("entries");
            for(int k=0;k<rules.length();k++){
                JSONObject rule=rules.optJSONObject(k);if(rule==null)continue;
                JSONObject exercise=new JSONObject();
                exercise.put("id","RULE34_"+rule.optString("id"));
                exercise.put("mode","A");exercise.put("level",rule.optString("level"));
                exercise.put("title",rule.optString("title"));exercise.put("explain",rule.optString("explain"));
                exercise.put("model",rule.optString("example"));exercise.put("translation","");
                exercise.put("accepted",new JSONArray());
                lessons.put(exercise);
            }
        }catch(Exception ignored){}
            PersonalKnowledgeEngine personalEngine=new PersonalKnowledgeEngine(this);
            try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(this);android.database.Cursor cur=db.getAllMaterials()){
                int idCol=cur.getColumnIndexOrThrow("id"),contentCol=cur.getColumnIndexOrThrow("content");
                while(cur.moveToNext()){
                    for(JSONObject personal:personalEngine.cards(cur.getLong(idCol),cur.getString(contentCol)))lessons.put(personal);
                }
            }catch(Exception ignored){}
            if(getIntent().getBooleanExtra("review_only",false))start("R");
            else if(getIntent().hasExtra("practice_card_id"))startSelected(getIntent().getStringExtra("practice_card_id"));
            else showMenu();
        } catch(Exception ex) {
            createScreen();label("Die Lernbibliothek konnte nicht geladen werden: "+ex.getMessage(),17,RED);
        }
    }
    private void createScreen(){
        learningKeyboardCompact.clear();learningKeyboardVisible=false;
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.setBackgroundColor(BG);
        learningScroll=sc;
        sc.setVerticalScrollBarEnabled(false);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(12),dp(18),dp(26));sc.addView(root);setContentView(sc);
        sc.setFocusableInTouchMode(true);
        final int threshold=dp(120);
        sc.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            if(learningScroll!=sc)return;
            Rect visible=new Rect();sc.getWindowVisibleDisplayFrame(visible);
            int height=getResources().getDisplayMetrics().heightPixels;
            boolean open=height-visible.bottom>threshold;
            if(Build.VERSION.SDK_INT>=30){WindowInsets wi=sc.getRootWindowInsets();
                if(wi!=null)open |= wi.getInsets(WindowInsets.Type.ime()).bottom>
                    wi.getInsets(WindowInsets.Type.navigationBars()).bottom+threshold;
            }
            applyLearningKeyboard(open);
        });
        if(Build.VERSION.SDK_INT>=30){
            sc.setOnApplyWindowInsetsListener((v,insets)->{
                int ime=insets.getInsets(WindowInsets.Type.ime()).bottom;
                int nav=insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                Rect visible=new Rect();sc.getWindowVisibleDisplayFrame(visible);
                boolean open=ime>nav+threshold ||
                    getResources().getDisplayMetrics().heightPixels-visible.bottom>threshold;
                applyLearningKeyboard(open);
                return v.onApplyWindowInsets(insets);
            });
        }
    }
    private void applyLearningKeyboard(boolean open){
        if(open==learningKeyboardVisible)return;
        learningKeyboardVisible=open;
        for(View item:learningKeyboardCompact)item.setVisibility(open?View.GONE:View.VISIBLE);
        if(open && learningScroll!=null)learningScroll.postDelayed(()->ensureWritingVisible(),90);
    }
    private TextView compactLearningLabel(String text,int size,int color){
        TextView label=label(text,size,color);learningKeyboardCompact.add(label);return label;
    }
    private TextView label(String text,int size,int color){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(5),dp(9),dp(5),dp(9));root.addView(t);return t;
    }
    private Button button(String text,View.OnClickListener listener){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(16);
        b.setTextColor(WHITE);b.setBackgroundTintList(null);b.setBackground(bg(CARD));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));
        p.setMargins(0,dp(7),0,dp(7));root.addView(b,p);b.setOnClickListener(listener);return b;
    }
    private void bottomBack(View.OnClickListener listener){
        View spacer=new View(this);root.addView(spacer,new LinearLayout.LayoutParams(1,dp(20)));
        button("← Zurück",listener);
    }
    private void showMenu(){
        menuVisible=true;createScreen();label("DEUTSCHMEISTER",27,GOLD).setGravity(Gravity.CENTER);
        label("📖 Lernen → Abschreiben → Selbst schreiben → Wiederholen",17,Color.WHITE);
        label("Lerne in deinem Tempo. Alle Übungen funktionieren offline. Wähle einen Bereich:",15,MUTED);
        button("A • Wortschatz und Grammatik",v->start("A"));
        button("B • Fragen: leicht → schwierig",v->start("B"));
        button("C • Forum / Redemittel / E-Mail",v->start("C"));
        button("🔄 Wiederholen und festigen",v->start("R"));
        button("📚 Grammatik / Verben / Wortschatz / Redemittel",v->startActivity(new Intent(this,KnowledgeLibraryActivity.class)));
        button("🌐 Bibliothek-Updates",v->startActivity(new Intent(this,KnowledgeSyncActivity.class)));
        button("📊 Offline-Bibliothek & Bestand",v->startActivity(new Intent(this,LibraryInventoryActivity.class)));
        button("⚖ Kasus, Artikel & Satzbau",v->{Intent i=new Intent(this,KnowledgeLibraryActivity.class);i.putExtra("open_cases",true);startActivity(i);});
        button("➕ Eigene Wörter und Sätze",v->startActivity(new Intent(this,PersonalLibraryActivity.class)));
        button("🧩 Offline-Wortschatztraining",v->startActivity(new Intent(this,OfflineLexiconTrainingActivity.class)));
        button("🧠 Satzgenerator & Register",v->startActivity(new Intent(this,VerifiedSentenceTrainingActivity.class)));
        button("📊 Lernfortschritt und Fehleranalyse",v->startActivity(new Intent(this,LearningAnalyticsActivity.class)));
        button("💾 Vollbackup • Export / Import",v->startActivity(new Intent(this,FullBackupActivity.class)));
        bottomBack(v->backToQuick());
    }
    private String germanTitle(String t){
        if("locul verbului".equalsIgnoreCase(t))return "Verbstellung im Hauptsatz";
        return t;
    }
    private String id(JSONObject c){return c.optString("id");}
    private long due(JSONObject c){return memory.getLong("due_"+id(c),0);}
    private int streak(JSONObject c){return memory.getInt("success_"+id(c),0);}
    private void startSelected(String cardId){
        for(int i=0;i<lessons.length();i++){
            JSONObject c=lessons.optJSONObject(i);
            if(c!=null&&cardId.equals(c.optString("id"))){
                mode=c.optString("mode","A");used.clear();batch.clear();batch.add(c);
                index=0;phase=0;passes=0;assisted=0;render();return;
            }
        }
        showMenu();
    }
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
            menuVisible=false;createScreen();
            label("✓ Zurzeit sind keine Übungen verfügbar.",21,GREEN);
            label("Gelernte Sätze werden später wiederholt. Du kannst einen anderen Bereich wählen.",16,MUTED);
            bottomBack(v->showMenu());
        }else render();
    }
    private JSONObject card(){return batch.get(index);}
    private String model(){return card().optString("model");}
    private String normalize(String s){return (s==null?"":s).trim()
        .replaceAll("[.!?,;:]+$","").replaceAll("\\s+"," ");}
    private boolean correct(String typed){
        if(normalize(typed).equals(normalize(model())))return true;
        JSONArray a=card().optJSONArray("accepted");
        if(a!=null)for(int i=0;i<a.length();i++)if(normalize(typed).equals(normalize(a.optString(i))))return true;
        return false;
    }
    private int commonPrefix(String typed,String expected){
        int n=Math.min(typed.length(),expected.length());int i=0;
        while(i<n && typed.charAt(i)==expected.charAt(i))i++;
        return i;
    }
    private void render(){
        menuVisible=false;completed=false;receivedHelp=false;hintChars=0;showingFirstLetter=false;
        createScreen();
        JSONObject c=card();
        compactLearningLabel("DEUTSCHMEISTER",24,GOLD).setGravity(Gravity.CENTER);
        label("📘 "+germanTitle(c.optString("title")),22,WHITE);
        compactLearningLabel("Aufgabe "+(index+1)+"/"+batch.size()+"  •  "+
            (phase==0?"1/3 • Mit Vorlage":phase==1?"2/3 • Mit Hilfe":"3/3 • Aus dem Gedächtnis"),16,GOLD);
        if(phase==0)compactLearningLabel("Schreibe den Satz ab. Richtige Buchstaben werden grün, falsche rot.",16,MUTED);
        else if(phase==1)compactLearningLabel("Schreibe aus dem Gedächtnis. Wenn du nicht weiterweißt, tippe auf Hilfe.",16,MUTED);
        else compactLearningLabel("Abschlusstest: Schreibe ohne Vorlage. Mit Hilfe wird der Satz erneut geübt.",16,MUTED);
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
        input.setSingleLine(false);input.setMinLines(1);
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
        input.setOnFocusChangeListener((v,focused)->{if(focused)learningScroll.postDelayed(()->ensureWritingVisible(),210);});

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
        button("🎤 Satz diktieren (offline)",v->voice());
        if(phase>0)button("💡 Hilfe • Nächster Buchstabe",v->help());
        feedback=label("",16,GOLD);feedback.setVisibility(View.GONE);
        continueButton=button("✓ Satz prüfen",v->verify());
        refreshGuide();
        bottomBack(v->showMenu());
    }
    /** Repositions the answer when the keyboard appears, without hiding the prompt. */
    private void ensureWritingVisible(){
        final EditText editor=input;final ScrollView scroll=learningScroll;
        if(editor==null || scroll==null)return;
        scroll.postDelayed(()->{
            if(editor!=input || !editor.hasFocus() || editor.getWindowToken()==null)return;
            android.graphics.Rect area=new android.graphics.Rect(0,0,
                    Math.max(1,editor.getWidth()),Math.max(dp(65),editor.getHeight()));
            scroll.requestChildRectangleOnScreen(editor,area,true);
        },120);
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
                     ch==expected.charAt(i);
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
        String typed=InlineEditor.answer(input).trim();
        if(typed.isEmpty()){Toast.makeText(this,"Schreibe zuerst einen Satz.",Toast.LENGTH_SHORT).show();return;}
        feedback.setVisibility(View.VISIBLE);
        promptText.setVisibility(View.GONE);input.setTextColor(Color.WHITE);
        InlineEditor.check(input,model(),1);
        if(!correct(typed)){
            receivedHelp=true;
            int p=commonPrefix(typed,model());
            String hint=p<model().length()?"An Position "+(p+1)+" steht «"+model().charAt(p)+"». ":"";
            feedback.setText("Noch einmal! "+hint+"\nREGEL: "+card().optString("explain"));
            feedback.setTextColor(GOLD);
            OfflineRomanianTranslator.afterAnswer(this,model(),card().optString("translation",""),feedback);
            refreshGuide();
            return;
        }
        completed=true;
        if(phase==2){
            if(!receivedHelp){passes++;save(true);feedback.setText("✅ Ohne Hilfe geschafft! Die Wiederholung ist geplant.");}
            else{assisted++;save(false);feedback.setText("✓ Richtig, aber mit Hilfe. Der Satz kommt noch einmal.");}
        }else feedback.setText(phase==0?"✓ Richtig abgeschrieben! Weiter zur nächsten Aufgabe.":"✓ Richtig! Danach überprüfen wir dein Gedächtnis.");
        feedback.setTextColor(GREEN);
        OfflineRomanianTranslator.afterAnswer(this,model(),card().optString("translation",""),feedback);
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
        menuVisible=false;createScreen();label("✅ Übungsrunde abgeschlossen",25,GOLD);
        label("Ohne Hilfe geschrieben: "+passes+" / "+batch.size(),20,GREEN);
        label("Mit Hilfe: "+assisted,18,Color.WHITE);
        label("Selbstständig gelöste Sätze kommen nach 1, 3, 7, 14 oder 30 Tagen wieder. Sätze mit Hilfe übst du erneut.",16,MUTED);
        button("→ Fünf weitere Aufgaben",v->newBatch());
        bottomBack(v->showMenu());
    }
    private void grammar(){startActivity(new Intent(this,KnowledgeLibraryActivity.class));}
    private void voice(){
        if(completed)return;
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"de-DE");
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,"de-DE");
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
        try {startActivityForResult(i,VOICE_REQUEST);} catch(Exception ex) {
            Toast.makeText(this,"Keine Offline-Spracherkennung verfügbar. Deutsches Sprachpaket prüfen.",Toast.LENGTH_LONG).show();
        }
    }
    /** Speech-to-text is an estimate, not a reliable assessment of pronunciation.
        Show alternatives and let the learner confirm what was actually said. */
    private void chooseSpeechResult(ArrayList<String> raw){
        ArrayList<String> options=new ArrayList<>();
        for(String s:raw){
            if(s==null||s.trim().isEmpty())continue;
            boolean duplicate=false;
            for(String old:options)if(normalize(old).equals(normalize(s)))duplicate=true;
            if(!duplicate)options.add(s.trim());
        }
        if(options.isEmpty())return;
        // Matching a saved answer is used only to prioritize a speech hypothesis;
        // never silently replace the user's speech by the model answer.
        int matching=-1;
        for(int n=0;n<options.size();n++)if(correct(options.get(n))){matching=n;break;}
        if(matching>0){String candidate=options.remove(matching);options.add(0,candidate);}
        String[] choices=options.toArray(new String[0]);
        new AlertDialog.Builder(this)
            .setTitle("Was wurde erkannt?")
            .setMessage("Die Spracherkennung kann Fehler machen. Wähle deinen gesprochenen Satz. Du kannst den Text danach korrigieren.")
            .setSingleChoiceItems(choices,0,(dialog,which)->{
                // The selection itself does not grade anything.
                input.setText(choices[which]);
                input.setSelection(input.length());
                dialog.dismiss();
                Toast.makeText(this,"Text prüfen oder korrigieren, dann auf „Satz prüfen“ tippen.",Toast.LENGTH_LONG).show();
            })
            .setNegativeButton("Abbrechen",(dialog,which)->dialog.dismiss())
            .show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==VOICE_REQUEST && result==RESULT_OK && data!=null && input!=null && input.isEnabled()){
            ArrayList<String> found=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(found!=null && !found.isEmpty())chooseSpeechResult(found);
        }
    }
}
