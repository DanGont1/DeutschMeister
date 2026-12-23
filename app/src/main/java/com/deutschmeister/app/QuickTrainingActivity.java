package com.deutschmeister.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.os.SystemClock;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.content.Context;
import android.graphics.Rect;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.os.Build;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.media.SoundPool;
import android.media.AudioAttributes;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout.LayoutParams;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.Random;

/** Offline timed practice, never requires a network connection. */
public class QuickTrainingActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31), CARD=Color.rgb(29,43,63), GOLD=Color.rgb(215,177,105);
    private static final int BORDER=Color.rgb(63,82,108), WHITE=Color.rgb(239,243,249), ACCENT=Color.rgb(104,160,205);
    private static final int GREEN=Color.rgb(113,204,167), RED=Color.rgb(238,125,132), MUTED=Color.rgb(174,189,206);
    private static final long LONG_SESSION_MS=20*60*1000L;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayList<JSONObject> cards=new ArrayList<>();
    private SharedPreferences progress,settings;
    private LinearLayout root;
    private ScrollView exerciseScroll;
    private View scoreBar;
    private TextView scoreCaption, coinCaption;
    private final ArrayList<View> compactWhenKeyboard=new ArrayList<>();
    private boolean keyboardVisible=false;
    private int wrongCount=0;
    private boolean sessionStarted=false;
    private int selectedTest=0;
    private LinearLayout mainContainer;
    private View answerFrame;
    private Button toolbarHelp, toolbarStop;
    private EditText input;
    private TextView painted,clock,questionClock,feedback,helpLabel,streakLabel;
    private Button check,help;
    private CountDownTimer globalTimer,perQuestionTimer;
    private ToneGenerator tone;
    private SoundPool typingPool;
    private int typingSoundId=0;
    private boolean typingSoundReady=false;
    private TextToSpeech speech;
    private boolean ttsReady=false,finished=false,assisted=false,questionEnded=false,withModel=false;
    private int questionIndex=0,correctCount=0,cleanCount=0,highWater=0,bonusSeconds=0,currentSeconds=0,lastBeep=-1;
    private int baseSeconds=10;
    private long remainingSession=LONG_SESSION_MS,questionEndsAt=0;
    private boolean manuallyStopped=false;
    private int testNumber=1,testCount=4;
    private int[] testPalette={Color.rgb(108,180,158),Color.rgb(111,169,211),Color.rgb(215,177,105),Color.rgb(204,128,139)};
    private final ArrayList<JSONObject> testCards=new ArrayList<>();
    private final Map<String,Integer> missedInSession=new HashMap<>();
    private AdaptiveStudyEngine adaptive;
    private CoinEconomy coins;
    private final ArrayList<String> recentIds=new ArrayList<>();
    private JSONObject activeCard;
    private long questionStartAt=0;
    private boolean timersInitialized=false, timerPaused=false;
    private long pausedQuestionRemaining=0;
    private String expected="";
    private boolean freeMode=false;
    private static final String FREE_PROGRESS="deutschmeister_free_skill_v50";
    private final Random random=new Random();

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        KnowledgeSyncScheduler.schedule(this);
        KnowledgeSyncEngine.maybeSync(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(true);
        progress=getSharedPreferences("deutschmeister_quick_v25",MODE_PRIVATE);
        settings=getSharedPreferences("deutschmeister_settings",MODE_PRIVATE);
        adaptive=new AdaptiveStudyEngine(this);
        coins=new CoinEconomy(this);
        try(InputStream in=getAssets().open("learning_path_v21.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            JSONArray all=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("lessons");
            for(int i=0;i<all.length();i++){
                JSONObject c=all.optJSONObject(i);if(c!=null && !c.optString("model").isEmpty())cards.add(c);
            }

        }catch(Exception e){makeScreen();label("Die Übungen konnten nicht geladen werden.",20,RED);return;}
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
                cards.add(exercise);
            }
        }catch(Exception ignored){}
        PersonalKnowledgeEngine personalEngine=new PersonalKnowledgeEngine(this);
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(this);android.database.Cursor cur=db.getAllMaterials()){
            int idCol=cur.getColumnIndexOrThrow("id"),contentCol=cur.getColumnIndexOrThrow("content");
            while(cur.moveToNext()){
                for(JSONObject personal:personalEngine.cards(cur.getLong(idCol),cur.getString(contentCol)))cards.add(personal);
            }
        }catch(Exception ignored){}
        // Two original DTB B2 speed-training pools (separate from free sentence tests).
        try(InputStream in=getAssets().open("exam_speed_v50.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int count;while((count=in.read(buf))!=-1)out.write(buf,0,count);
            JSONObject exam=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            for(String key:new String[]{"forum","email"}){
                JSONArray array=exam.getJSONArray(key);
                for(int i=0;i<array.length();i++)cards.add(array.getJSONObject(i));
            }
        }catch(Exception ignored){}
        if(cards.isEmpty()){makeScreen();label("Keine Übungen verfügbar.",20,RED);return;}
        if(settings.getBoolean("sound",true)||settings.getBoolean("feedback_sound",true)){
            try{tone=new ToneGenerator(AudioManager.STREAM_MUSIC,45);}catch(Exception ignored){}
        }
        // A preloaded micro-click allows quick keystrokes without restarting a phone-tone generator.
        try{
            AudioAttributes attrs=new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            typingPool=new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(attrs).build();
            typingPool.setOnLoadCompleteListener((pool,sample,status)->typingSoundReady=(status==0));
            typingSoundId=typingPool.load(this,R.raw.dm_typing_tick,1);
        }catch(Exception ignored){typingSoundReady=false;}
        initializeSpeech();
        configureTest();
        showStartScreen();
    }
    /** User explicitly chooses a test and starts both clocks. */
    private void showStartScreen(){
        sessionStarted=false;
        makeScreen();
        label("TRAINING VORBEREITEN",22,GOLD);
        label("Wähle den Schwierigkeitsgrad. Die Zeit beginnt erst mit ▶ Test starten.",16,MUTED);
        String[] choices={"Test 1 · Aufwärmen · A1–B1 · 5 Min.",
            "Test 2 · Grundlagen · A2–B1 · 20 Min.",
            "Test 3 · Fortschritt · B1–B2 · 20 Min.",
            "Test 4 · Herausforderung · B2–C1 · 20 Min.",
            "Test 5 · Forumsbeitrag B2-Beruf · 20 Min.",
            "Test 6 · Beschwerde-E-Mail B2-Beruf · 20 Min.",
            "Test 7 · Gemischtes Zusatztraining · 20 Min."};
        Spinner pick=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,choices){
            @Override public View getView(int position,View convert,android.view.ViewGroup parent){
                TextView t=(TextView)super.getView(position,convert,parent);t.setTextColor(WHITE);t.setTextSize(16);t.setPadding(dp(10),dp(14),dp(10),dp(14));return t;
            }
            @Override public View getDropDownView(int position,View convert,android.view.ViewGroup parent){
                TextView t=(TextView)super.getDropDownView(position,convert,parent);t.setTextColor(WHITE);t.setBackgroundColor(CARD);t.setPadding(dp(12),dp(16),dp(12),dp(16));return t;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        pick.setAdapter(adapter);pick.setSelection(Math.max(0,Math.min(3,testNumber-1)));
        LinearLayout choiceRow=new LinearLayout(this);
        choiceRow.setGravity(Gravity.CENTER_VERTICAL);
        choiceRow.setBackground(shape(CARD,GOLD,12));
        LinearLayout.LayoutParams choiceParams=new LinearLayout.LayoutParams(-1,dp(65));
        choiceParams.setMargins(0,dp(10),0,dp(10));root.addView(choiceRow,choiceParams);
        choiceRow.addView(pick,new LinearLayout.LayoutParams(0,-1,1f));
        TextView arrow=new TextView(this);arrow.setText("▼");arrow.setTextColor(WHITE);
        arrow.setTextSize(20);arrow.setGravity(Gravity.CENTER);
        choiceRow.addView(arrow,new LinearLayout.LayoutParams(dp(42),-1));
        arrow.setOnClickListener(v->pick.performClick());
        button("▶ Test starten",v->{
            selectedTest=pick.getSelectedItemPosition()+1;
            testNumber=selectedTest;
            if(testNumber>testCount)testCount=testNumber;
            remainingSession=(testNumber==1?5:20)*60*1000L;
            selectEligibleCards();
            if(testCards.isEmpty()){noExercisesForLevel();return;}
            questionIndex=correctCount=wrongCount=cleanCount=0;
            recentIds.clear();missedInSession.clear();
            finished=false;manuallyStopped=false;timerPaused=false;
            sessionStarted=true;timersInitialized=true;
            startSessionTimer();nextQuestion();
        });
        label("Alle Übungen funktionieren offline. Du kannst jederzeit pausieren.",14,MUTED);
    }
    private String today(){return new java.text.SimpleDateFormat("yyyyMMdd",Locale.GERMAN).format(new java.util.Date());}
    private int colorForTest(){return testPalette[Math.min(3,testNumber-1)];}
    /** A selected difficulty is strict: never fill it with A1 cards. */
    private boolean allowed(JSONObject c,int n){
        String lvl=c.optString("level", "").trim();
        if(!lvl.matches("A1|A2|B1|B2|C1"))return false;
        int level=rank(lvl);
        String exam=c.optString("exam","");
        if(n==5)return "forum".equals(exam);
        if(n==6)return "email".equals(exam);
        if(!exam.isEmpty())return false; // exam-specific texts never leak into normal tests
        if(n==1)return level<=2;
        if(n==2)return level>=1 && level<=2;
        if(n==3)return level>=2 && level<=3;
        if(n==4){
            if(level<3)return false;
            // B2-C1 focuses on argumentation, Redemittel, professional writing
            // and actual advanced grammatical constructions. Short elementary
            // sentences are excluded even when misclassified in user data.
            String mode=c.optString("mode", "");
            String title=c.optString("title", "").toLowerCase(Locale.GERMAN);
            String model=c.optString("model", "").trim();
            if(model.split("\\s+").length<5)return false;
            if(model.matches("(?iu)^(ich (bin|heiße|habe|wohne|lerne)|du (bist|hast)|das ist)\\b.*")
                    && !model.matches("(?iu).*(weil|obwohl|während|damit|dass|falls|würde|hätte|wäre|aufgrund|trotz|indem)\\b.*"))return false;
            return "C".equals(mode) ||
                    title.matches(".*(konjunktiv|passiv|nominal|relativ|partizip|genitiv|präposition|indirekt|redemittel|argument|beschwerde|forum|satzverknüpf|funktionsverb|attribut|konsekutiv).*" ) ||
                    model.matches("(?iu).*(obwohl|während|damit|aufgrund|ungeachtet|sofern|indem|folglich|dennoch|meiner meinung nach|einerseits|andererseits|in betracht|dass).*" );
        }
        return true; // supplementary mixed practice only
    }
    private void selectEligibleCards(){
        testCards.clear();
        for(JSONObject c:cards)if(allowed(c,testNumber))testCards.add(c);
    }
    private void noExercisesForLevel(){
        makeScreen();
        label("Für dieses Niveau sind momentan keine passenden Übungen verfügbar.",20,GOLD);
        label("Bitte wähle ein anderes Niveau oder ergänze die Bibliothek. Leichte Sätze werden hier nicht als Ersatz angezeigt.",15,MUTED);
        button("← Schwierigkeit wählen",v->showStartScreen());
    }
    private void configureTest(){
        testCount=Math.max(4,Math.min(8,settings.getInt("daily_tests",4)));
        String date=today();
        testNumber=Math.min(testCount,progress.getInt("completed_"+date,0)+1);
        remainingSession=(testNumber==1?5:20)*60*1000L;
        selectEligibleCards();
        // Order is determined on every question by the adaptive scheduler.
        // No static sort: missed units become eligible again after several other questions.
        // No cross-level fallback: absence is reported instead.
    }
    private int priority(JSONObject c){
        String id=c.optString("id");
        int miss=progress.getInt("miss_"+id,0);
        int recalled=progress.getInt("clean_"+id,0);
        return Math.min(25,miss)*3-Math.min(25,recalled)*2+(progress.getInt("ok_"+id,0)==0?5:0);
    }
    private int rank(String l){if(l.startsWith("A1"))return 0;if(l.startsWith("A2"))return 1;if(l.startsWith("B1"))return 2;if(l.startsWith("B2"))return 3;return 4;}
    private GradientDrawable shape(int fill,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private int dp(int px){return Math.round(px*getResources().getDisplayMetrics().density);}
    private void makeScreen(){
        compactWhenKeyboard.clear();keyboardVisible=false;
        LinearLayout outer=new LinearLayout(this);mainContainer=outer;
        outer.setOrientation(LinearLayout.VERTICAL);outer.setBackgroundColor(BG);
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14),dp(25),dp(14),dp(12));
        TextView brand=new TextView(this);brand.setText("DEUTSCHMEISTER");brand.setTextColor(GOLD);
        brand.setTextSize(17);brand.setTypeface(null,Typeface.BOLD);brand.setLetterSpacing(0.025f);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(brand,new LinearLayout.LayoutParams(0,dp(50),1f));
        toolbarHelp=smallIcon("💡","Nächster Buchstabe",v->showHelp());
        Button toolbarSettings=smallIcon("⚙","Einstellungen",v->startActivity(new Intent(this,SettingsActivity.class)));
        Button toolbarMenu=smallIcon("☰","Menü",v->startActivity(new Intent(this,LearningActivity.class)));
        toolbarStop=smallIcon(manuallyStopped?"▶":"⏸","Training pausieren oder fortsetzen",v->toggleStop());
        for(Button b:new Button[]{toolbarStop,toolbarHelp,toolbarSettings,toolbarMenu}){
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(35),dp(37));
            bp.setMargins(dp(5),0,0,0);header.addView(b,bp);
        }
        outer.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scoreBar=new View(this){
            final Paint paint=new Paint(3);
            @Override protected void onDraw(Canvas canvas){
                super.onDraw(canvas);
                float w=getWidth(),h=getHeight();int total=correctCount+wrongCount;
                paint.setColor(BORDER);canvas.drawRect(0,0,w,h,paint);
                if(total>0){float green=w*correctCount/total;
                    paint.setColor(GREEN);canvas.drawRect(0,0,green,h,paint);
                    paint.setColor(RED);canvas.drawRect(green,0,w,h,paint);}
            }
        };
        outer.addView(scoreBar,new LinearLayout.LayoutParams(-1,dp(6)));
        scoreCaption=new TextView(this);scoreCaption.setTextSize(12);
        scoreCaption.setGravity(Gravity.END);scoreCaption.setPadding(dp(16),dp(2),dp(16),dp(1));
        // Keep coin balance visible without enlarging the title toolbar.
        LinearLayout scoreRow=new LinearLayout(this);
        scoreRow.setOrientation(LinearLayout.HORIZONTAL);
        scoreRow.setGravity(Gravity.CENTER_VERTICAL);
        coinCaption=new TextView(this);
        coinCaption.setTextSize(14);coinCaption.setTextColor(GOLD);
        coinCaption.setTypeface(null,Typeface.BOLD);
        coinCaption.setPadding(dp(16),dp(2),0,dp(2));
        scoreRow.addView(coinCaption,new LinearLayout.LayoutParams(0,-2,1f));
        scoreRow.addView(scoreCaption,new LinearLayout.LayoutParams(0,-2,1f));
        outer.addView(scoreRow,new LinearLayout.LayoutParams(-1,-2));updateScoreBar();
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.setClipToPadding(false);
        exerciseScroll=sc;
        sc.setVerticalScrollBarEnabled(false);
        sc.setDescendantFocusability(android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS);
        sc.setFocusableInTouchMode(true);
        outer.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.TOP);root.setPadding(dp(18),dp(12),dp(18),dp(90));
        sc.addView(root);setContentView(outer);
        // IME-aware layout on Samsung, Gboard and smaller displays.
        // Hide metadata while typing; keep the answer at the top and avoid a scroll on every key.
        outer.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            if(exerciseScroll!=sc || mainContainer!=outer)return;
            Rect rect=new Rect();outer.getWindowVisibleDisplayFrame(rect);
            int hidden=Math.max(outer.getRootView().getHeight()-rect.bottom,
                    getResources().getDisplayMetrics().heightPixels-rect.bottom);
            boolean open=hidden>dp(150);
            if(Build.VERSION.SDK_INT>=30){WindowInsets wi=outer.getRootWindowInsets();
                if(wi!=null)open |= wi.getInsets(WindowInsets.Type.ime()).bottom>
                        wi.getInsets(WindowInsets.Type.navigationBars()).bottom+dp(100);
            }
            if(open!=keyboardVisible){
                keyboardVisible=open;
                for(View v:compactWhenKeyboard)if(v!=null)v.setVisibility(open?View.GONE:View.VISIBLE);
                if(open)sc.postDelayed(()->ensureAnswerVisible(),80);
            }
        });
        if(Build.VERSION.SDK_INT>=30){
            outer.setOnApplyWindowInsetsListener((view,insets)->{
                int bottom=insets.getInsets(WindowInsets.Type.ime()).bottom;
                int nav=insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                Rect available=new Rect();outer.getWindowVisibleDisplayFrame(available);
                boolean open=bottom>nav+dp(100) ||
                    getResources().getDisplayMetrics().heightPixels-available.bottom>dp(150);
                // Apply additional bottom scroll capacity only if the IME overlays the app.
                Rect bounds=new Rect();outer.getWindowVisibleDisplayFrame(bounds);
                int covered=Math.max(0,outer.getBottom()-bounds.bottom);
                int extra=open && covered<dp(60)?Math.max(0,bottom-nav):0;
                if(sc.getPaddingBottom()!=extra)sc.setPadding(0,0,0,extra);
                if(open!=keyboardVisible){keyboardVisible=open;
                    for(View v:compactWhenKeyboard)if(v!=null)v.setVisibility(open?View.GONE:View.VISIBLE);
                    if(open)sc.postDelayed(()->ensureAnswerVisible(),80);
                }
                return view.onApplyWindowInsets(insets);
            });
        }
    }
    private void updateScoreBar(){
        if(scoreBar!=null)scoreBar.invalidate();
        if(coinCaption!=null && coins!=null)coinCaption.setText("🪙 "+coins.balance());
        if(scoreCaption!=null){
            SpannableStringBuilder counts=new SpannableStringBuilder("✓ "+correctCount+"    ✕ "+wrongCount);
            int cross=counts.toString().indexOf('✕');
            counts.setSpan(new ForegroundColorSpan(GREEN),0,cross,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            counts.setSpan(new ForegroundColorSpan(RED),cross,counts.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            scoreCaption.setText(counts);
        }
    }
    private TextView compactLabel(String value,int size,int color){
        TextView t=label(value,size,color);compactWhenKeyboard.add(t);return t;
    }
    private TextView label(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(5),dp(7),dp(5),dp(7));root.addView(t);return t;
    }
    private Button button(String name,View.OnClickListener fn){
        Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(15);
        b.setBackgroundTintList(null);b.setBackground(shape(CARD,BORDER,12));b.setMinHeight(dp(49));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(49));p.setMargins(0,dp(6),0,dp(6));
        root.addView(b,p);b.setOnClickListener(fn);return b;
    }
    private Button smallIcon(String symbol,String description,View.OnClickListener fn){
        Button b=new Button(this);b.setText(symbol);b.setContentDescription(description);b.setAllCaps(false);
        b.setTextColor(WHITE);b.setTextSize(19);b.setBackgroundTintList(null);
        b.setBackground(shape(CARD,BORDER,12));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(0,0,0,0);b.setOnClickListener(fn);return b;
    }
    private void startSessionTimer(){
        if(globalTimer!=null)globalTimer.cancel();
        if(remainingSession<=0){finishSession(true);return;}
        globalTimer=new CountDownTimer(remainingSession,1000){
            @Override public void onTick(long ms){remainingSession=ms;if(clock!=null)clock.setText("⏱ Training: "+fmt(ms));}
            @Override public void onFinish(){remainingSession=0;finishSession(true);}
        }.start();
    }
    private String fmt(long ms){long sec=Math.max(0,(ms+999)/1000);return String.format(Locale.GERMAN,"%02d:%02d",sec/60,sec%60);}
    private JSONObject card(){return activeCard;}
    private int calculateBaseSeconds(JSONObject c){
        // Time increases with sentence length and level, then is clamped.
        int level=rank(c.optString("level"));int words=c.optString("model").trim().split("\\s+").length;
        if(freeMode)return Math.min(110,Math.max(55,35+level*12+Math.max(0,words-5)*2));
        return Math.min(65,10+level*5+Math.max(0,words-4)*2);
    }
    private void nextQuestion(){
        if(finished)return;
        if(perQuestionTimer!=null)perQuestionTimer.cancel();
        activeCard=adaptive.choose(testCards,recentIds,testNumber);
        if(activeCard!=null && !allowed(activeCard,testNumber)){
            // Defensive check: never show a lower-level card in B2-C1.
            testCards.remove(activeCard);
            activeCard=adaptive.choose(testCards,recentIds,testNumber);
        }
        if(activeCard==null){
            if(questionIndex==0){
                if(globalTimer!=null)globalTimer.cancel();
                noExercisesForLevel();
            }else finishSession(false);
            return;
        }
        String currentId=activeCard.optString("id");
        recentIds.add(currentId);
        if(recentIds.size()>3)recentIds.remove(0);
        expected=card().optString("model");
        withModel=adaptive.needsModel(currentId);
        // Model -> exact independent recall -> later an independent sentence on the same rule.
        // DTB Forumsbeitrag / E-Mail remain deliberately exact Redemittel recall.
        freeMode=(testNumber!=5 && testNumber!=6) && !withModel &&
            adaptive.state(currentId).independent>0;
        questionStartAt=SystemClock.elapsedRealtime();
        baseSeconds=calculateBaseSeconds(card());
        bonusSeconds=0;highWater=0;lastBeep=-1;assisted=false;questionEnded=false;
        makeScreen();
        compactLabel("TEST "+testNumber+"   •   "+testLevelName()+"   •   "+(testNumber==1?"5":"20")+" Min.",17,colorForTest());
        int due=adaptive.dueCount(testCards);
        compactLabel("🧠 Wiederholen: "+due+"  •  Gezieltes Lernen",13,MUTED);
        clock=compactLabel("⏱ Training  •  "+fmt(remainingSession),17,GOLD);
        questionClock=label("⏳ Antwortzeit  "+baseSeconds+" s",18,WHITE);
        streakLabel=compactLabel("Aufgabe "+(questionIndex+1)+"  •  Richtig: "+correctCount+"  •  Ohne Hilfe: "+cleanCount,14,MUTED);
        label("📘 "+(freeMode?FreeSentenceChecker.prompt(card()):card().optString("title").replace("prezent","Präsens").replace("trecut","Vergangenheit")),20,WHITE);
        compactLabel(freeMode?"Freie Satzbildung: Deine eigene Formulierung zählt. Du musst nicht den Mustersatz wiederholen.":
            withModel?"Neue Aufgabe: Schreibe die graue Vorlage ab. Danach übst du ohne Vorlage.":
            "Schreibe den Satz aus dem Gedächtnis. Tippe auf 💡, wenn du Hilfe brauchst.",15,MUTED);
        if(!withModel && !freeMode){
            String[] words=expected.trim().split("\\s+");
            label("Startwort: "+(words.length>0?words[0]:"–")+"  ·  "+words.length+" Wörter",14,ACCENT);
        }
        label("DEIN SATZ",14,GOLD);
        FrameLayout frame=new FrameLayout(this);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.setMargins(6,6,6,12);root.addView(frame,fp);answerFrame=frame;
        painted=new TextView(this);painted.setTextSize(22);painted.setTypeface(Typeface.DEFAULT);
        painted.setGravity(Gravity.TOP|Gravity.START);painted.setPadding(0,12,0,16);
        painted.setMinLines(1);painted.setTextColor(MUTED);
        frame.addView(painted,new FrameLayout.LayoutParams(-1,-2));
        if(freeMode)painted.setVisibility(View.GONE);
        input=new EditText(this);input.setTextSize(22);input.setTypeface(Typeface.DEFAULT);
        input.setTextColor(freeMode?WHITE:Color.TRANSPARENT);
        input.setHint(freeMode?"Schreibe deinen eigenen Satz …":"");input.setMinLines(1);input.setSingleLine(false);
        input.setGravity(Gravity.TOP|Gravity.START);input.setPadding(0,12,0,16);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setBackgroundTintList(ColorStateList.valueOf(GOLD));
        frame.addView(input,new FrameLayout.LayoutParams(-1,-2));
        // Keep the editable sentence visible after the IME resizes the screen.
        input.setOnFocusChangeListener((v, focused) -> {
            if(focused)exerciseScroll.postDelayed(()->ensureAnswerVisible(),220);
        });
        if (exerciseScroll != null) {
            exerciseScroll.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
                if (input != null && input.hasFocus() && (bottom-top)!=(oldBottom-oldTop)) {
                    ensureAnswerVisible();
                }
            });
        }
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int cnt,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int cnt){
                if(!freeMode&&!questionEnded)updateLetters(s.toString());
                // Do not beep on deletion, programmatic changes or pasted passages.
                if(cnt==1 && before==0 && input!=null && input.hasFocus())typingTick();
                // No scrolling on every character: doing so bounces on some OEM keyboards.
                if(input!=null && input.hasFocus() && keyboardVisible && (s.length()%55==0)){
                    input.post(()->input.bringPointIntoView(input.getSelectionStart()));
                }}
            public void afterTextChanged(Editable e){}
        });
        // Actions remain in the fixed header and do not take space from the exercise.
        help=toolbarHelp;
        helpLabel=label("",15,GOLD);helpLabel.setVisibility(View.GONE);
        feedback=label("",17,GOLD);feedback.setVisibility(View.GONE);
        check=button("✓ Satz prüfen",v->verify());
        if(!freeMode)updateLetters("");
        if(sessionStarted && !manuallyStopped)runQuestionTimer();
    }
    /** Scrolls the active answer above the software keyboard without moving the fixed header. */
    private void ensureAnswerVisible(){
        final ScrollView scroll=exerciseScroll;
        final EditText editor=input;
        if(scroll==null || editor==null)return;
        scroll.postDelayed(()->{
            if(editor!=input || !editor.hasFocus() || editor.getWindowToken()==null)return;
            android.graphics.Rect area=new android.graphics.Rect(0,0,
                    Math.max(1,editor.getWidth()),Math.max(dp(60),editor.getHeight()));
            scroll.requestChildRectangleOnScreen(editor,area,true);
        },120);
    }

    private String testLevelName(){
        switch(testNumber){case 1:return "Aufwärmen · A1–B1";case 2:return "A2–B1";case 3:return "B1–B2";
            case 4:return "B2–C1";case 5:return "Forum B2-Beruf";case 6:return "E-Mail B2-Beruf";
            default:return "Gemischte Wiederholung";}
    }
    private void toggleStop(){
        if(finished)return;
        if(!manuallyStopped){
            manuallyStopped=true;
            timerPaused=true;
            if(globalTimer!=null)globalTimer.cancel();
            if(perQuestionTimer!=null){pausedQuestionRemaining=Math.max(0,questionEndsAt-SystemClock.elapsedRealtime());perQuestionTimer.cancel();}
            Toast.makeText(this,"Training angehalten. Mit ▶ fortsetzen.",Toast.LENGTH_SHORT).show();
        }else{
            manuallyStopped=false;timerPaused=false;
            startSessionTimer();
            if(!questionEnded){if(pausedQuestionRemaining<=0)timeout();else startQuestionCountdown(pausedQuestionRemaining);}
        }
        if(toolbarStop!=null)toolbarStop.setText(manuallyStopped?"▶":"⏸");
    }
    private int prefix(String s){
        int n=Math.min(s.length(),expected.length()),i=0;
        while(i<n && s.charAt(i)==expected.charAt(i))i++;
        return i;
    }
    // Smooth, short click from a preloaded PCM sample; each actual keystroke gets its own tick.
    // Unlike ToneGenerator.startTone, this does not restart or cut off the preceding sound.
    private void typingTick(){
        if(typingPool==null || !typingSoundReady || settings==null || questionEnded || finished
                || manuallyStopped || !sessionStarted)return;
        if(!settings.getBoolean("feedback_sound",true))return;
        try{typingPool.play(typingSoundId,0.12f,0.12f,1,0,1f);}catch(Exception ignored){}
    }

    private void updateLetters(String typed){
        if(painted==null || finished)return;
        SpannableStringBuilder s=new SpannableStringBuilder();
        for(int i=0;i<typed.length();i++){
            char ch=typed.charAt(i);int color=i<expected.length()&&ch==expected.charAt(i)?GREEN:RED;
            int p=s.length();s.append(ch);s.setSpan(new ForegroundColorSpan(color),p,s.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if(withModel){
            for(int i=typed.length();i<expected.length();i++){int from=s.length();s.append(expected.charAt(i));s.setSpan(new ForegroundColorSpan(MUTED),from,s.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
        }
        painted.setText(s);
        int p=prefix(typed);
        if(p>highWater){
            int gained=Math.min(20,p)-Math.min(20,highWater);
            if(gained>0 && !questionEnded){bonusSeconds+=gained;questionEndsAt+=gained*1000L;flashGain(gained);}
            highWater=p;
        }
    }
    private void flashGain(int gain){
        if(!settings.getBoolean("animations",true)||questionClock==null)return;
        questionClock.setTextColor(GREEN);
        handler.postDelayed(()->{if(questionClock!=null)questionClock.setTextColor(Color.WHITE);},250);
    }
    private void runQuestionTimer(){
        if(perQuestionTimer!=null)perQuestionTimer.cancel();
        pausedQuestionRemaining=baseSeconds*1000L;
        startQuestionCountdown(pausedQuestionRemaining);
    }
    private void startQuestionCountdown(long remaining){
        if(questionEnded||finished)return;
        questionEndsAt=SystemClock.elapsedRealtime()+Math.max(1,remaining);
        perQuestionTimer=new CountDownTimer(Math.max(1,remaining)+25000L,200){
            @Override public void onTick(long ignored){
                if(questionEnded||finished){cancel();return;}
                long left=questionEndsAt-android.os.SystemClock.elapsedRealtime();
                int secs=(int)Math.max(0,(left+999)/1000);
                if(questionClock!=null)questionClock.setText("⏳ Antwortzeit  "+secs+" s  •  Bonus +"+bonusSeconds+" s");
                if(secs<=5 && secs>0 && secs!=lastBeep){lastBeep=secs;beep();}
                if(left<=0){cancel();timeout();}
            }
            @Override public void onFinish(){if(!questionEnded&&!finished)timeout();}
        }.start();
    }
    private void beep(){
        if(settings.getBoolean("sound",true)&&tone!=null)try{tone.startTone(ToneGenerator.TONE_PROP_BEEP,100);}catch(Exception ignored){}
    }
    private void initializeSpeech(){
        if(speech!=null || !settings.getBoolean("voice",true))return;
        speech=new TextToSpeech(this,status->{
            if(status==TextToSpeech.SUCCESS && speech!=null){
                ttsReady=speech.setLanguage(Locale.GERMAN)>=TextToSpeech.LANG_AVAILABLE;
                applyVoiceSettings();
            }
        });
    }
    private void applyVoiceSettings(){
        if(speech==null||!ttsReady)return;
        String choice=settings.getString("voice_name","");
        Listening.apply(this,speech);
        if(!choice.isEmpty() && speech.getVoices()!=null){
            for(Voice voice:speech.getVoices()){
                if(Listening.visible(this,voice)&&choice.equals(voice.getName()) && !voice.isNetworkConnectionRequired()
                    && "de".equals(voice.getLocale().getLanguage())){
                    speech.setVoice(voice);break;
                }
            }
        }
        speech.setSpeechRate(settings.getInt("voice_speed",112)/100f);
        speech.setPitch(settings.getInt("voice_pitch",105)/100f);
    }
    private void speak(String phrase){
        if(settings.getBoolean("voice",true)&&ttsReady&&speech!=null){
            applyVoiceSettings();
            speech.speak(phrase,TextToSpeech.QUEUE_FLUSH,null,"dm_quick");
        }
    }
    private void showHelp(){
        if(questionEnded||finished||input==null||manuallyStopped)return;
        assisted=true;
        if(freeMode){
            helpLabel.setText("💡 Geprüftes Beispiel: "+expected+"\nSchreibe anschließend einen eigenen Satz.");
            helpLabel.setVisibility(View.VISIBLE);return;
        }
        int p=prefix(input.getText().toString());
        if(p>=expected.length()){helpLabel.setText("Der Satz ist vollständig.");}
        else {char ch=expected.charAt(p);helpLabel.setText("💡 Nächster Buchstabe: "+(ch==' '?'␣':ch));}
        helpLabel.setVisibility(View.VISIBLE);
    }
    private String norm(String s){return s.trim().replaceAll("[.!?,;:]+$","").replaceAll("\\s+"," ");}
    private boolean accepted(String s){
        if(norm(s).equals(norm(expected)))return true;
        JSONArray a=card().optJSONArray("accepted");if(a!=null)for(int i=0;i<a.length();i++)if(norm(s).equals(norm(a.optString(i))))return true;
        return false;
    }
    private void verify(){
        if(questionEnded||finished||manuallyStopped)return;
        String answer=input.getText().toString();
        if(answer.trim().isEmpty()){Toast.makeText(this,"Bitte schreibe zuerst einen Satz.",Toast.LENGTH_SHORT).show();return;}
        if(freeMode){
            FreeSentenceChecker.Result result=FreeSentenceChecker.check(card(),answer,cards);
            if(result.state==FreeSentenceChecker.INVALID){
                Toast.makeText(this,result.message,Toast.LENGTH_LONG).show();return;
            }
            if(result.state==FreeSentenceChecker.UNCERTAIN){unverifiedFreeAnswer(answer,result.message);return;}
            // A verified alternative counts; never compare it with the original example.
            endQuestion(true,false);return;
        }
        endQuestion(accepted(answer),false);
    }
    private void unverifiedFreeAnswer(String answer,String reason){
        questionEnded=true;
        if(perQuestionTimer!=null)perQuestionTimer.cancel();
        if(input!=null){
            android.view.inputmethod.InputMethodManager ime=(android.view.inputmethod.InputMethodManager)
                getSystemService(Context.INPUT_METHOD_SERVICE);
            if(ime!=null)ime.hideSoftInputFromWindow(input.getWindowToken(),0);
            input.setEnabled(false);
        }
        if(help!=null)help.setEnabled(false);
        if(check!=null)check.setEnabled(false);
        feedback.setText("◌ Zur Prüfung vorgemerkt (ohne Punktabzug).\n"+reason+
            "\nDein Satz: "+answer+"\nBeispiel zum Vergleichen: "+expected);
        feedback.setTextColor(GOLD);feedback.setVisibility(View.VISIBLE);
        // Store uncertain answers without inflating success metrics or repeating them immediately.
        getSharedPreferences(FREE_PROGRESS,MODE_PRIVATE).edit().putString(
            "unverified."+System.currentTimeMillis(),FreeSentenceChecker.skill(card())+" | "+answer).apply();
        testCards.remove(activeCard); // revisit during a later training session, not after three questions
        TextView ro=label("",15,GREEN);
        OfflineRomanianTranslator.afterAnswerInto(this,answer,"",ro,"Dein Satz (automatisch)");
        button("Weiter →",v->{questionIndex++;nextQuestion();});
    }
    private void timeout(){if(!questionEnded&&!finished)endQuestion(false,true);}
    private void endQuestion(boolean ok,boolean timedOut){
        questionEnded=true;if(perQuestionTimer!=null)perQuestionTimer.cancel();
        if(input!=null){
            android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        }
        if(input!=null)input.setEnabled(false);if(help!=null)help.setEnabled(false);if(check!=null)check.setEnabled(false);
        String id=card().optString("id");
        String answerText=input==null?"":input.getText().toString();
        adaptive.record(id,ok,assisted,withModel,timedOut,
                (int)((SystemClock.elapsedRealtime()-questionStartAt)/1000L),
                answerText,freeMode?answerText:expected,card().optString("title"),card().optString("level"));
        String phraseForTranslation="";
        if(testNumber!=5 && testNumber!=6){
            String skill=FreeSentenceChecker.skill(card());
            if(!skill.isEmpty()){
                SharedPreferences sp=getSharedPreferences(FREE_PROGRESS,MODE_PRIVATE);
                String key="skill."+skill+"."+(ok && !withModel && !assisted?"independent":ok?"guided":"missed");
                sp.edit().putInt(key,sp.getInt(key,0)+1).apply();
            }
        }
        if(ok){
            correctCount++;playFeedback(true);if(!assisted&&!withModel){cleanCount++;progress.edit().putInt("clean_"+id,progress.getInt("clean_"+id,0)+1).apply();}
            progress.edit().putInt("ok_"+id,progress.getInt("ok_"+id,0)+1).apply();
            feedback.setText(withModel?"✓ Gut abgeschrieben! Beim nächsten Mal ohne Vorlage.":assisted?"✓ Richtig! Mit Hilfe gelernt.":"✓ Super! Sehr gut gemacht!");
            feedback.setTextColor(GREEN);
            String phrase=FunnyFeedback.next(this,true,false,withModel,assisted,card().optString("level"));
            feedback.append("\n🎙 "+phrase);
            speak(phrase);
            phraseForTranslation=phrase;
        }else{
            wrongCount++;playFeedback(false);
            missedInSession.put(id,missedInSession.getOrDefault(id,0)+1);
            progress.edit().putInt("miss_"+id,progress.getInt("miss_"+id,0)+1).apply();
            feedback.setText((timedOut?"⏰ Die Zeit ist abgelaufen. ":"Noch einmal üben. ")+
                "\nMusterlösung: "+expected+
                "\n"+explanation());
            feedback.setTextColor(GOLD);
            String phrase=FunnyFeedback.next(this,false,timedOut,withModel,assisted,card().optString("level"));
            feedback.append("\n🎙 "+phrase);
            speak(phrase);
            phraseForTranslation=phrase;
        }
        int coinChange=coins.apply(card(),ok,assisted,withModel,timedOut,
                missedInSession.getOrDefault(id,0));
        if(coinChange!=0){
            String amount=coinChange>0?"+"+coinChange:String.valueOf(coinChange);
            feedback.append("\n🪙 "+amount+" Münzen · Kontostand: "+coins.balance());
            if(coinCaption!=null && settings.getBoolean("animations",true)){
                coinCaption.animate().cancel();
                coinCaption.setScaleX(1.25f);coinCaption.setScaleY(1.25f);
                coinCaption.animate().scaleX(1f).scaleY(1f).setDuration(240).start();
                if(coinChange>0)animateFlyingCoin();
            }
        }
        updateScoreBar();
        feedback.setVisibility(View.VISIBLE);
        // Separate outputs. Async translations REPLACE their own loading indicators rather than
        // appending two identical status messages in the main feedback block.
        TextView sentenceRo=label("",15,GREEN);
        TextView spokenRo=label("",15,MUTED);
        OfflineRomanianTranslator.afterAnswerInto(this,freeMode?answerText:expected,
                freeMode?"":card().optString("translation",""),sentenceRo,"Satz");
        OfflineRomanianTranslator.afterAnswerInto(this,phraseForTranslation,
                "",spokenRo,"Spruch");
        button("Weiter →",v->{questionIndex++;nextQuestion();});
        if(!freeMode&&!timedOut&&input!=null){
            painted.setVisibility(View.GONE);input.setEnabled(true);input.setTextColor(WHITE);
            InlineEditor.check(input,expected,1);
        }
        // Manual Weiter avoids advancing while a menu or settings screen is open.
    }
    /** A small coin flies from the answer area to the visible balance. */
    private void animateFlyingCoin(){
        if(coinCaption==null || mainContainer==null)return;
        mainContainer.post(()->{
            if(coinCaption==null || mainContainer==null || isFinishing())return;
            final android.view.ViewGroup decor=(android.view.ViewGroup)getWindow().getDecorView();
            final TextView flying=new TextView(this);
            flying.setText("🪙");flying.setTextSize(27);flying.setGravity(Gravity.CENTER);
            int sz=dp(44);flying.measure(View.MeasureSpec.makeMeasureSpec(sz,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(sz,View.MeasureSpec.EXACTLY));
            flying.layout(0,0,sz,sz);
            int[] top=new int[2],target=new int[2],source=new int[2];
            decor.getLocationOnScreen(top);coinCaption.getLocationOnScreen(target);
            if(answerFrame!=null)answerFrame.getLocationOnScreen(source);
            else mainContainer.getLocationOnScreen(source);
            float x=source[0]-top[0]+dp(28), y=source[1]-top[1]+dp(30);
            flying.setX(x);flying.setY(y);
            decor.getOverlay().add(flying);
            flying.animate().x(target[0]-top[0]).y(target[1]-top[1])
                    .alpha(0.85f).scaleX(0.7f).scaleY(0.7f).setDuration(430)
                    .withEndAction(()->decor.getOverlay().remove(flying)).start();
        });
    }
    private void playFeedback(boolean correct){
        if(settings.getBoolean("feedback_sound",true) && tone!=null){
            int style=settings.getInt(correct?"success_tone":"error_tone",0);
            int sound=correct?
                (style==1?ToneGenerator.TONE_PROP_ACK:style==2?ToneGenerator.TONE_DTMF_3:ToneGenerator.TONE_PROP_BEEP2):
                (style==1?ToneGenerator.TONE_PROP_NACK:style==2?ToneGenerator.TONE_DTMF_0:ToneGenerator.TONE_PROP_BEEP);
            try{tone.startTone(sound,correct?160:230);}catch(Exception ignored){}
        }
        if(!correct){
            if(settings.getBoolean("error_vibrate",true)){
                try{Vibrator vib=(Vibrator)getSystemService(Context.VIBRATOR_SERVICE);
                    if(vib!=null && vib.hasVibrator()){
                        if(Build.VERSION.SDK_INT>=26)vib.vibrate(VibrationEffect.createOneShot(180,150));
                        else vib.vibrate(180);
                    }
                }catch(Exception ignored){}
                if(answerFrame!=null)answerFrame.performHapticFeedback(
                        android.view.HapticFeedbackConstants.LONG_PRESS,
                        android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            }
            if(settings.getBoolean("error_animation",true) && answerFrame!=null){
                answerFrame.animate().translationX(dp(6)).setDuration(55).withEndAction(()->{
                    if(answerFrame!=null)answerFrame.animate().translationX(0).setDuration(100).start();
                }).start();
            }
        }
    }
    private String explanation(){
        String lang=settings.getString("translation","de");
        if("ro".equals(lang))return card().optString("explain")+"\nTraducere: "+card().optString("translation");
        if("en".equals(lang))return "Compare the model answer. The German explanation remains available in the grammar section.";
        return "Vergleiche deine Antwort mit der Musterlösung und wiederhole den Satz.";
    }
    private void finishSession(boolean elapsed){
        if(finished)return;finished=true;
        // Both timed and completely learned sessions count as finished tests.
        {String d=today();int done=progress.getInt("completed_"+d,0);
            SharedPreferences.Editor editor=progress.edit().putBoolean("finished_"+d+"_"+testNumber,true);
            // An independently chosen hard test must not mark earlier tests as passed.
            if(done+1==testNumber)editor.putInt("completed_"+d,testNumber);
            editor.apply();}
        if(globalTimer!=null)globalTimer.cancel();if(perQuestionTimer!=null)perQuestionTimer.cancel();
        makeScreen();
        label(elapsed?"🏁 Test "+testNumber+" abgeschlossen!":"✓ Alle aktuell passenden Übungen erledigt",24,GREEN);
        label("Aufgaben: "+(questionIndex+(questionEnded?1:0))+
                "\nRichtige Antworten: "+correctCount+"\nOhne Hilfe: "+cleanCount,20,Color.WHITE);
        boolean perfect=elapsed && cleanCount==questionIndex+(questionEnded?1:0) && cleanCount>0;
        if(perfect){
            label("🎉 Großartig! Alles ohne Hilfe!",24,GOLD);
            if(settings.getBoolean("animations",true))root.addView(new CelebrationView());
            speak("Fantastisch! Du hast es geschafft!");
        }
        button("☰ Menü",v->startActivity(new Intent(this,LearningActivity.class)));
        button("Neuen Test wählen →",v->{startActivity(new Intent(this,QuickTrainingActivity.class));finish();});
    }
    private class CelebrationView extends View{
        private final Paint paint=new Paint(3);private final int[] colors={GOLD,GREEN,RED,Color.CYAN,Color.MAGENTA};
        private final float[] xs=new float[85],ys=new float[85];
        CelebrationView(){super(QuickTrainingActivity.this);for(int i=0;i<xs.length;i++){xs[i]=random.nextFloat();ys[i]=random.nextFloat();}}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),220);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);for(int i=0;i<xs.length;i++){
            paint.setColor(colors[i%colors.length]);c.drawCircle(xs[i]*getWidth(),ys[i]*getHeight(),3+(i%4),paint);
            ys[i]+=0.008f;if(ys[i]>1)ys[i]=0;
        }postInvalidateDelayed(45);}
    }
    @Override protected void onPause(){
        if(timersInitialized && !finished && !timerPaused){
            timerPaused=true;
            if(globalTimer!=null)globalTimer.cancel();
            if(perQuestionTimer!=null){
                pausedQuestionRemaining=Math.max(0,questionEndsAt-SystemClock.elapsedRealtime());
                perQuestionTimer.cancel();
            }
        }
        if(speech!=null)speech.stop();
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();
        settings=getSharedPreferences("deutschmeister_settings",MODE_PRIVATE);
        initializeSpeech();
        if(ttsReady)applyVoiceSettings();
        if(sessionStarted && timersInitialized && timerPaused && !finished && !manuallyStopped){
            timerPaused=false;
            startSessionTimer();
            if(!questionEnded){
                if(pausedQuestionRemaining<=0)timeout();
                else startQuestionCountdown(pausedQuestionRemaining);
            }
        }
    }
    @Override protected void onDestroy(){finished=true;if(globalTimer!=null)globalTimer.cancel();if(perQuestionTimer!=null)perQuestionTimer.cancel();handler.removeCallbacksAndMessages(null);
        if(typingPool!=null){typingPool.release();typingPool=null;}if(tone!=null)tone.release();if(speech!=null){speech.stop();speech.shutdown();}super.onDestroy();}
}
