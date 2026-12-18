package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** New learning front end. Existing assets, database and backup remain intact. */
public class MainActivity extends Activity {
    private static final int BG=0xff101b2b, PANEL=0xff22344b, TEXT=0xfff0f4fa, MUTED=0xffb6c4d5, GOLD=0xffe6bd77, GREEN=0xff82d7ac, RED=0xffffa7a7;
    private static final long DAY=86400000L;
    private static final int[] INTERVAL={0,1,3,7,14,30};
    private static final String[] MODES={"Forum","Beschwerde","Wortschatz","Sprachbausteine","Hören","Forum · Satztraining","Beschwerde · Satztraining","Grammatik · Satztraining"};
    private boolean quizActive;
    private boolean adaptive, b2Menu, levelPage;
    private com.deutschmeister.core.StudyLevel activeLearningLevel;
    private int[] adaptiveStages;
    private int totalRounds=3;
    private JSONObject adaptiveData, examBlocks;
    private final Map<String,Integer> stageByKey=new HashMap<>();
    private int quizMode, quizIndex, quizQuestion, quizScore;
    private JSONObject quizSet;
    private boolean quizAnswered;
    private LinearLayout root;
    private SharedPreferences memory;
    private PersonalLibraryDatabase database;
    private TextToSpeech tts;
    private AppUpdate appUpdate;
    private boolean voiceReady, inSession, atHome;
    private int mode, round, position, remembered;
    private boolean[] missed;
    private List<Card> session=new ArrayList<>();
    private final Random rng=new Random();
    private static class Card {
        final String de, ro, cue, example, key;
        Card(String de,String ro,String cue,String example,String key){this.de=de;this.ro=ro;this.cue=cue;this.example=example;this.key=key;}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);
        memory=getSharedPreferences("deutschmeister_lernsystem_2",MODE_PRIVATE);
        database=new PersonalLibraryDatabase(this);
        if(!memory.getBoolean("started",false)){
            getSharedPreferences("deutschmeister_settings",MODE_PRIVATE).edit().putBoolean("notifications",false).apply();
            NotificationScheduler.scheduleAll(this);
            memory.edit().putBoolean("started",true).apply();
        }
        tts=new TextToSpeech(this,status->{
            if(status!=TextToSpeech.SUCCESS||tts==null)return;
            try {
                Set<Voice> voices=tts.getVoices();
                if(voices!=null){for(Voice v:voices){if("de".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()&&tts.setVoice(v)==TextToSpeech.SUCCESS){voiceReady=true;break;}}}
                if(voiceReady)tts.setSpeechRate(0.92f);
            }catch(Exception ignored){}
        });
        // Restore the existing library's daily job and launch-time check.
        // Do not change the user's saved update or Wi-Fi preferences.
        try {
            android.app.job.JobScheduler jobs=(android.app.job.JobScheduler)getSystemService(JOB_SCHEDULER_SERVICE);
            if(jobs==null || jobs.getPendingJob(36061)==null || !KnowledgeSyncEngine.options(this).getBoolean("enabled",true))
                KnowledgeSyncScheduler.schedule(this);
            KnowledgeSyncEngine.maybeSync(this);
        }catch(RuntimeException e){android.util.Log.w("DeutschMeister","Bibliothek-Update konnte nicht gestartet werden",e);}
        try{adaptiveData=asset("dm25_adaptive.json");}catch(Exception e){android.util.Log.w("DeutschMeister","Adaptive Sätze fehlen",e);}
        try{examBlocks=asset("dm26_pruefungsbloecke.json");}catch(Exception e){android.util.Log.w("DeutschMeister","Prüfungsblöcke fehlen",e);}
        appUpdate=new AppUpdate(this);
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        if(b==null && cm!=null && !cm.isActiveNetworkMetered()){
            File sharedRoot=new File(getFilesDir(),"practice-v3");
            new Thread(()->{
                try{com.deutschmeister.core.SharedLibrary.sync(sharedRoot,false);}
                catch(Exception error){android.util.Log.w("DeutschMeister","Bibliothek offline",error);}
            },"dm-library").start();
        }
        showHome();
        if (b == null && Intent.ACTION_MAIN.equals(getIntent().getAction())
                && memory.getBoolean("intro_enabled",true)) showStartupIntro();
        else appUpdate.check(false);
    }
    private android.app.Dialog introDialog;
    private void showStartupIntro(){
        final android.app.Dialog dialog = new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        introDialog = dialog;
        FrameLayout layer = new FrameLayout(this);
        layer.setBackgroundColor(Color.BLACK);
        VideoView movie = new VideoView(this);
        layer.addView(movie,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        Button skip = new Button(this);
        skip.setText("Überspringen  ›");
        skip.setTextColor(Color.WHITE);
        skip.setBackground(shape(0xcc202945));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
        params.setMargins(dp(20),dp(20),dp(20),dp(48));
        layer.addView(skip,params);
        dialog.setContentView(layer);
        Runnable timeout = dialog::dismiss;
        dialog.setOnDismissListener(d->{
            movie.removeCallbacks(timeout);
            movie.stopPlayback();
            introDialog=null;
            if(!isFinishing() && !isDestroyed() && !isChangingConfigurations()) appUpdate.check(false);
        });
        skip.setOnClickListener(v->dialog.dismiss());
        movie.setOnCompletionListener(mp->dialog.dismiss());
        movie.setOnErrorListener((mp,what,extra)->{dialog.dismiss();return true;});
        try {
            dialog.show();
            dialog.getWindow().setLayout(-1,-1);
            movie.setVideoURI(android.net.Uri.parse("android.resource://"+getPackageName()+"/"+R.raw.dm_intro));
            movie.postDelayed(timeout,8000);
            movie.start();
        } catch(RuntimeException error) { dialog.dismiss(); }
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;}
    private void screen(){
        atHome=false;levelPage=false;
        ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(20),dp(20),dp(24));s.addView(root);setContentView(s);
        final LinearLayout content=root;
        s.setOnApplyWindowInsetsListener((v,i)->{content.setPadding(dp(20)+i.getSystemWindowInsetLeft(),dp(20)+i.getSystemWindowInsetTop(),dp(20)+i.getSystemWindowInsetRight(),dp(24)+i.getSystemWindowInsetBottom());return i;});
        s.requestApplyInsets();
    }
    private TextView label(String t,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(8),0,dp(8));if(bold)v.setTypeface(null,Typeface.BOLD);root.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
    private Button makeButton(String title,int color){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(17);b.setTextColor(TEXT);b.setMinHeight(dp(52));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setBackgroundTintList(null);b.setBackground(shape(color));return b;}
    private Button button(String t,View.OnClickListener action){Button b=makeButton(t,PANEL);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(6),0,dp(6));root.addView(b,p);b.setOnClickListener(action);return b;}
    private void speak(String t){if(voiceReady){tts.speak(t,TextToSpeech.QUEUE_FLUSH,null,"dm2");}else{Toast.makeText(this,"Deutsche Offline-Stimme fehlt. Bitte in Android die Sprachausgabe installieren.",Toast.LENGTH_LONG).show();}}
    private void stopVoice(){if(tts!=null)tts.stop();}
    private void openDiktat(String module,String level){stopVoice();Intent i=new Intent(this,DiktatActivity.class);i.putExtra("dm_module",module);i.putExtra("dm_level",level);startActivity(i);}
    private Button colorButton(String title,int color,View.OnClickListener action){Button b=button(title,action);b.setBackground(shape(color));return b;}
    private void showHome(){inSession=false;quizActive=false;adaptive=false;b2Menu=false;stopVoice();screen();atHome=true;activeLearningLevel=null;label("DeutschMeister",30,GOLD,true);label("Willkommen! Wähle deinen Lernbereich.",17,MUTED,false);
        for(com.deutschmeister.core.StudyLevel level:com.deutschmeister.core.StudyLevel.categories())colorButton(level.title,level.accent(),v->showLevel(level)).setMinHeight(dp(78));
        colorButton("Mein Lerntagebuch · KI-Sprachtrainer",0xff9a5c32,v->startActivity(new Intent(this,JournalActivity.class))).setMinHeight(dp(78));
        colorButton("Meine Datenbank · Bestand / KI / Backup",0xff385d68,v->startActivity(new Intent(this,JournalActivity.class).putExtra("library",true)));
        label("Verwaltung",17,MUTED,true);colorButton("Bibliothek & Einstellungen",0xff36465d,v->showLibrary());colorButton("App-Update prüfen",0xff3d5965,v->{if(appUpdate!=null)appUpdate.check(true);});
    }
    private void levelButton(com.deutschmeister.core.StudyLevel level,String id,String title,View.OnClickListener action){colorButton(title,com.deutschmeister.core.StudyLevel.moduleAccent(id),v->{if(level.supports(id))action.onClick(v);else if(java.util.Arrays.asList(com.deutschmeister.core.Practice.IDS).contains(id))OwnMaterials.open(this,level.name(),id);else new AlertDialog.Builder(this).setTitle(title).setMessage("Für diesen Lernbereich sind noch keine geprüften Materialien vorhanden. Sie werden bei der Bibliotheksanalyse ergänzt. Andere Niveaus werden nicht beigemischt.").setPositiveButton("OK",null).show();});}
    private void showLevel(com.deutschmeister.core.StudyLevel level){inSession=false;quizActive=false;adaptive=false;b2Menu=false;stopVoice();screen();activeLearningLevel=level;levelPage=true;button("← Start",v->showHome());label(level.title,26,GOLD,true);
        // DM_PRACTICE_V3
        button("+ Material hinzufügen",v->OwnMaterials.choose(this,level.name()));
        android.content.SharedPreferences lp=getSharedPreferences(level.planStore(),MODE_PRIVATE);String stage=lp.getString("guided2_stage","idle");boolean resume=java.time.LocalDate.now().toString().equals(lp.getString("guided2_date",""))&&!stage.equals("idle")&&!stage.equals("done");String id=level.name();
        colorButton(resume?"▶ Lernplan fortsetzen":"▶ Lernplan starten",level.accent(),v->openDiktat("plan",id));
        PlanProgressView.add(this,root,level,java.time.LocalDate.now(),false);
        PlanProgressView.add(this,root,level,java.time.LocalDate.now().minusDays(1),false);
        label("Hören & Sprechen",17,MUTED,true);
        levelButton(level,"DIKTAT","Diktat",v->openDiktat("audio",id));
        levelButton(level,"HOEREN","Hören",v->openDiktat("listen",id));
        levelButton(level,"NAME","Buchstabieren",v->openDiktat("name",id));
        levelButton(level,"PHONE","Telefonnummern",v->openDiktat("number",id));
        levelButton(level,"NOTES","Telefonnotizen",v->openDiktat("phone",id));
        levelButton(level,"PRESENT","Präsentation",v->openDiktat("present",id));
        label("Sprache & Schreiben",17,MUTED,true);
        levelButton(level,"WORDS","Wortschatz",v->{if(level==com.deutschmeister.core.StudyLevel.BERUF)new AlertDialog.Builder(this).setTitle("Übungsart").setItems(new String[]{"Schreiben und wiederholen","Bisheriges Training","+ Material hinzufügen"},(dialog,choice)->{if(choice==0)openDiktat("words",id);else if(choice==1)start(2);else OwnMaterials.open(this,id,"WORDS");}).show();else openDiktat("words",id);});
        levelButton(level,"GRAMMAR","Grammatik",v->{if(level==com.deutschmeister.core.StudyLevel.BERUF)new AlertDialog.Builder(this).setTitle("Übungsart").setItems(new String[]{"Schreiben und wiederholen","Bisheriges Training","+ Material hinzufügen"},(dialog,choice)->{if(choice==0)openDiktat("grammar",id);else if(choice==1)start(7);else OwnMaterials.open(this,id,"GRAMMAR");}).show();else openDiktat("grammar",id);});
        levelButton(level,"SENTENCE","Satzbau",v->openDiktat("sentence",id));
        levelButton(level,"PARAPHRASE","Synonyme & Umformulierungen",v->{if(level==com.deutschmeister.core.StudyLevel.BERUF)new AlertDialog.Builder(this).setTitle("Synonyme & Umformulierungen").setItems(new String[]{"B1–B2","B2 Beruf"},(d,w)->openDiktat(w==0?"para":"pro",id)).show();else openDiktat("para",id);});
        levelButton(level,"FORUM","Forumsbeitrag",v->new AlertDialog.Builder(this).setTitle("Forumsbeitrag").setItems(new String[]{"Modelltexte","Prüfungsblöcke","Satztraining"},(d,w)->{if(w==0)openDiktat("forum",id);else start(w==1?0:5);}).show());
        levelButton(level,"COMPLAINT","Beschwerde",v->new AlertDialog.Builder(this).setTitle("Beschwerde").setItems(new String[]{"Modelltexte","Prüfungsblöcke","Satztraining"},(d,w)->{if(w==0)openDiktat("complaint",id);else start(w==1?1:6);}).show());
        levelButton(level,"DTB","Prüfung & Materialien",v->showB2());
        colorButton("Geprüfte KI-Sätze · Diktat / Nachschreiben",0xff385d68,v->startActivity(new Intent(this,JournalActivity.class).putExtra("route",id)));
    }
    private void returnToLearning(){if(activeLearningLevel!=null)showLevel(activeLearningLevel);else showHome();}
    private void materials(String category){Intent i=new Intent(this,StudyMaterialsActivity.class);i.putExtra("dm_category",category);startActivity(i);}
    private void showB2(){inSession=false;quizActive=false;adaptive=false;stopVoice();screen();b2Menu=true;button("← Lernbereich",v->returnToLearning());label("B2 Beruf",28,GOLD,true);label("Deine Prüfungsmaterialien · getrennt nach Bereich",16,MUTED,false);
        button("Hören",v->materials("hoeren"));button("Lesen",v->materials("lesen"));button("Sprachbausteine",v->materials("sprachbausteine"));button("Forum · Aufgaben",v->materials("forum"));button("Beschwerde · Aufgaben",v->materials("beschwerde"));
        button("Prüfung · Simulation",v->showExamPlan());button("Materialien · Import / Export",v->materials("all"));
        label("Eigene Materialien und Lernpakete können bereits verwendet werden. PDF-Auswertung und automatische Prüfung werden später ergänzt.",14,MUTED,false);
    }
    private void showExamPlan(){screen();button("← B2 Beruf",v->showB2());label("Prüfung · B2 Beruf",26,GOLD,true);label("Vorbereitung: Lege eigene Aufgaben in den drei Bereichen ab. Die automatische Zusammenstellung und Bewertung einer Prüfung folgt später.",17,MUTED,false);button("Hören · Materialien",v->materials("hoeren"));button("Lesen · Materialien",v->materials("lesen"));button("Sprachbausteine · Materialien",v->materials("sprachbausteine"));}
    private int maxStage(Card c,int m,int index){if(m==2){if(c.example.isEmpty()||key(c.example).equals(key(c.de)))return 0;return adaptiveData!=null&&adaptiveData.optJSONObject("wortschatz")!=null&&adaptiveData.optJSONObject("wortschatz").has(c.de)?2:1;}JSONArray a=adaptiveData==null?null:adaptiveData.optJSONArray(m==0?"forum":"beschwerde");return a!=null&&a.optJSONObject(index)!=null?2:(!c.example.isEmpty()?1:0);}
    private Card adaptiveVariant(Card c,int m,int index,int stage){String de=c.de,ro=c.ro,cue=c.cue;String example="";
        if(stage>0){ro="";if(m==2){de=c.example;if(stage==2&&adaptiveData!=null){JSONObject words=adaptiveData.optJSONObject("wortschatz");if(words!=null)de=words.optString(c.de,de);}}
        else{JSONArray a=adaptiveData==null?null:adaptiveData.optJSONArray(m==0?"forum":"beschwerde");JSONObject row=a==null?null:a.optJSONObject(index);if(stage==1){de=c.example.isEmpty()?(row==null?c.de:row.optString("medium",c.de)):c.example;}else if(row!=null)de=row.optString("advanced",c.de);}
        if(de.trim().isEmpty())de=c.de;if(de.equals(c.de))ro=c.ro;}
        if(m==2&&stage==0)example=c.example;return new Card(de,ro,cue,example,"a25_"+c.key);
    }
    private JSONArray blockFamilies(int m){return examBlocks==null?null:examBlocks.optJSONArray(m==0?"forum":"beschwerde");}
    private void startBlocks(int m){
        inSession=false;quizActive=false;stopVoice();adaptive=true;mode=m;totalRounds=2;stageByKey.clear();
        List<Card> due=new ArrayList<>(),all=new ArrayList<>();long now=System.currentTimeMillis();
        JSONArray families=blockFamilies(m);
        if(families!=null)for(int i=0;i<families.length();i++){
            JSONObject row=families.optJSONObject(i);if(row==null)continue;JSONArray stages=row.optJSONArray("stages");
            if(stages==null||stages.length()==0||row.optString("id").isEmpty())continue;
            String k="b26_"+row.optString("id");int max=stages.length()-1;
            int st=Math.max(0,Math.min(max,memory.getInt("stage_"+k,0)));JSONObject item=stages.optJSONObject(st);
            if(item==null||item.optString("de").isEmpty()||item.optString("ro").isEmpty())continue;
            stageByKey.put(k,max);
            Card c=new Card(item.optString("de"),item.optString("ro"),row.optString("title")+"\nUtilizare: "+row.optString("usage_ro"),"",k);
            all.add(c);if(memory.getLong("due_"+k,0)<=now)due.add(c);
        }
        // A broad foundation before extensions. Within each stage, rotate older attempts first.
        Comparator<Card> priority=Comparator.comparingInt((Card c)->memory.getInt("stage_"+c.key,0))
            .thenComparingLong(c->memory.getLong("last_"+c.key,0));
        due.sort(priority);
        if(all.isEmpty()){screen();label("Prüfungsblöcke konnten nicht geladen werden.",20,RED,true);button("← Start",v->showHome());return;}
        if(due.isEmpty()){screen();label(MODES[m]+" · Prüfungsblöcke",26,GOLD,true);label("Alle fälligen Blöcke sind wiederholt.",19,GREEN,true);button("Frei wiederholen",v->{all.sort(Comparator.comparingLong(c->memory.getLong("due_"+c.key,0)));begin(all);});button("← Start",v->showHome());return;}
        begin(due);
    }
    private void startAdaptive(int m){if(m<=1){startBlocks(m);return;}inSession=false;quizActive=false;stopVoice();adaptive=true;mode=m;totalRounds=2;stageByKey.clear();List<Card> base=cards(m);List<Card> due=new ArrayList<>(),all=new ArrayList<>();long now=System.currentTimeMillis();for(int i=0;i<base.size();i++){Card c=base.get(i);String k="a25_"+c.key;int max=maxStage(c,m,i);int stage=Math.min(max,memory.getInt("stage_"+k,0));stageByKey.put(k,max);Card variant=adaptiveVariant(c,m,i,stage);all.add(variant);if(memory.getLong("due_"+k,0)<=now)due.add(variant);}
        Comparator<Card> priority=Comparator.comparingInt((Card c)->memory.getBoolean("retry_"+c.key,false)?0:memory.contains("stage_"+c.key)?1:2).thenComparingLong(c->memory.getLong("last_"+c.key,0));due.sort(priority);if(due.isEmpty()){screen();label(MODES[m],26,GOLD,true);label("Alle fälligen Karten sind wiederholt.",19,GREEN,true);button("Frei wiederholen",v->{all.sort(Comparator.comparingLong(c->memory.getLong("due_"+c.key,0)));begin(all);});button("← Start",v->showHome());return;}begin(due);
    }
    private String dayKey(){return new java.text.SimpleDateFormat("yyyyMMdd",Locale.GERMANY).format(new Date());}
    private String normal(String x){return Normalizer.normalize(x.trim(),Normalizer.Form.NFC).replaceAll("\\s+"," ");}
    private String key(String x){return normal(x).toLowerCase(Locale.GERMAN);}
    private JSONObject asset(String filename)throws Exception{try(InputStream in=getAssets().open(filename);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)o.write(b,0,n);return new JSONObject(o.toString(StandardCharsets.UTF_8.name()));}}
    private void put(Map<String,Card> out,String prefix,String de,String ro,String cue,String ex){de=de.trim();if(de.isEmpty())return;String k=prefix+key(de);if(!out.containsKey(k))out.put(k,new Card(de,ro.trim(),cue.trim(),ex.trim(),k));}
    private List<Card> cards(int m){Map<String,Card> out=new LinkedHashMap<>();
        if(m>=5){loadGenerated(out,m);return new ArrayList<>(out.values());}
        if(m==2){
            // User-entered words retain the original SQLite records. Meanings/examples are optional metadata.
            try(Cursor c=database.getAllMaterials()){int col=c.getColumnIndexOrThrow("content");while(c.moveToNext()){String d=c.getString(col);String k="v_"+key(d);put(out,"v_",d,memory.getString("ro_"+k,""),"Eigenes Wort / eigener Satz",memory.getString("ex_"+k,""));}}
            catch(Exception e){Toast.makeText(this,"Persönliche Bibliothek konnte nicht gelesen werden.",Toast.LENGTH_LONG).show();}
            String[][] seeds={
                {"erreichbar sein","a putea fi contactat; a fi disponibil","Ich bin telefonisch erreichbar."},
                {"die Fachkraft","lucrător calificat; specialist","Wir suchen dringend qualifizierte Fachkräfte."},
                {"genehmigt werden","a fi aprobat","Der Antrag muss genehmigt werden."},
                {"besonders","în special; deosebit de","Das ist besonders wichtig."},
                {"zusätzlich","suplimentar; în plus","Wir benötigen zusätzliches Personal."},
                {"das Quartal","trimestru (3 luni)","Im nächsten Quartal findet eine Schulung statt."},
                {"die Schnelligkeit","rapiditate; viteză","Bei dieser Aufgabe kommt es auf Schnelligkeit an."},
                {"sicherstellen","a se asigura că","Wir müssen sicherstellen, dass alle informiert sind."},
                {"berücksichtigen","a lua în considerare","Das sollten wir berücksichtigen."},
                {"unverändert","neschimbat","Die Arbeitszeiten bleiben unverändert."},
                {"abgeschafft werden","a fi desființat","Die Regelung soll abgeschafft werden."},
                {"der Zuschuss","subvenție; contribuție financiară","Die Firma zahlt einen Zuschuss."},
                {"darüber hinaus","în plus; pe lângă aceasta","Darüber hinaus bieten wir Schulungen an."},
                {"abgestimmt","coordonat; convenit (în acest context)","Der Termin wurde mit dem Team abgestimmt."}
            };
            Map<String,Card> personal=new LinkedHashMap<>(out);out.clear();
            for(String[] a:seeds){String k="v_"+key(a[0]);Card previous=personal.get(k);if(previous!=null&&!previous.ro.isEmpty())out.put(k,previous);else out.put(k,new Card(a[0],memory.getString("ro_"+k,a[1]),"Lernwort",memory.getString("ex_"+k,a[2]),k));}
            for(Map.Entry<String,Card> e:personal.entrySet())out.putIfAbsent(e.getKey(),e.getValue());
            // The old seed's translation translates the entire example, not the term.
            // Prefer downloaded definitions to duplicate bundled seed entries.
            try{addLexicon(out,KnowledgeSyncEngine.snapshot(this).optJSONArray("entries"));}catch(Exception ignored){}
            for(String file:new String[]{"daily_knowledge_seed_v37.json","daily_knowledge_seed_v36.json"})try{addLexicon(out,asset(file).optJSONArray("entries"));}catch(Exception ignored){}
        }else{
            String[][] forum={
                {"Zu diesem Thema möchte ich meine Meinung äußern.","Despre acest subiect aș dori să-mi exprim părerea.","Einleitung",""},
                {"Ich bin der Ansicht, dass","Sunt de părere că","Meinung","Ich bin der Ansicht, dass flexible Arbeitszeiten sinnvoll sind."},
                {"Ein großer Vorteil besteht darin, dass","Un avantaj important constă în faptul că","Vorteil","Ein großer Vorteil besteht darin, dass wir Zeit sparen können."},
                {"Ein weiterer Vorteil besteht darin, dass","Un alt avantaj constă în faptul că","Weiterer Vorteil","Ein weiterer Vorteil besteht darin, dass die Mitarbeiter flexibler arbeiten können."},
                {"Ein möglicher Nachteil wäre, dass","Un posibil dezavantaj ar fi că","Nachteil","Ein möglicher Nachteil wäre, dass zusätzliche Kosten entstehen."},
                {"Allerdings sollte man auch berücksichtigen, dass","Totuși, ar trebui să luăm în considerare și faptul că","Einwand","Allerdings sollte man auch berücksichtigen, dass nicht alle Mitarbeiter damit einverstanden sind."},
                {"Ich würde deshalb vorschlagen, dass","De aceea aș propune ca","Vorschlag","Ich würde deshalb vorschlagen, dass die Geschäftsleitung zunächst eine Umfrage durchführt."},
                {"Zusammenfassend lässt sich sagen, dass","În concluzie, se poate spune că","Fazit","Zusammenfassend lässt sich sagen, dass die Vorteile überwiegen."},
                {"Was haltet ihr davon?","Ce părere aveți despre asta?","Diskussion abschließen",""}
            };
            String[][] complaint={
                {"Vielen Dank für Ihre Nachricht.","Vă mulțumim pentru mesajul dumneavoastră.","Einleitung",""},
                {"Wir möchten uns für die entstandenen Unannehmlichkeiten entschuldigen.","Dorim să ne cerem scuze pentru inconvenientele create.","Entschuldigung","Wir möchten uns für die verspätete Lieferung entschuldigen."},
                {"Wir bedauern sehr, dass","Regretăm foarte mult că","Bedauern","Wir bedauern sehr, dass Sie mit unserem Service nicht zufrieden waren."},
                {"Der Grund dafür ist, dass","Motivul este că","Ursache","Der Grund dafür ist, dass es zu einem Missverständnis gekommen ist."},
                {"Wir werden uns umgehend darum kümmern.","Ne vom ocupa imediat de acest lucru.","Lösung",""},
                {"Selbstverständlich werden wir Ihnen","Desigur, vă vom","Lösung anbieten","Selbstverständlich werden wir Ihnen den Betrag erstatten."},
                {"Damit sich ein solcher Fehler nicht wiederholt,","Pentru ca o asemenea greșeală să nu se repete,","Vorbeugung","Damit sich ein solcher Fehler nicht wiederholt, werden wir unsere Abläufe überprüfen."},
                {"Wir bitten Sie um Ihr Verständnis.","Vă rugăm să ne acordați înțelegerea dumneavoastră.","Verständnis",""},
                {"Für weitere Fragen stehen wir Ihnen gerne zur Verfügung.","Pentru alte întrebări vă stăm cu plăcere la dispoziție.","Abschluss",""}
            };
            String prefix=m==0?"f_":"b_";for(String[] a:m==0?forum:complaint)put(out,prefix,a[0],a[1],a[2],a[3]);
            String[][] extraForum={
                {"Meiner Meinung nach","După părerea mea","Meinung","Meiner Meinung nach ist diese Maßnahme sinnvoll."},
                {"Ich halte es nicht für sinnvoll,","Nu consider util să","Ablehnung","Ich halte es nicht für sinnvoll, die Pausen zu verkürzen."},
                {"Das liegt vor allem daran, dass","Acest lucru se datorează în primul rând faptului că","Begründung","Das liegt vor allem daran, dass viele Mitarbeiter lange Arbeitswege haben."},
                {"Ein gutes Beispiel dafür ist","Un exemplu bun în acest sens este","Beispiel","Ein gutes Beispiel dafür ist die Einführung flexibler Arbeitszeiten."},
                {"Ich würde vorschlagen, dass","Aș propune ca","Vorschlag","Ich würde vorschlagen, dass wir eine Umfrage durchführen."},
                {"Eine mögliche Alternative wäre,","O alternativă posibilă ar fi să","Alternative","Eine mögliche Alternative wäre, die Arbeitszeiten anzupassen."},
                {"Vorausgesetzt, dass","Cu condiția ca","Bedingung","Vorausgesetzt, dass alle zustimmen, können wir morgen beginnen."},
                {"Das könnte dazu führen, dass","Aceasta ar putea duce la faptul că","Folge","Das könnte dazu führen, dass zusätzliche Kosten entstehen."},
                {"Wie seht ihr das?","Cum vedeți voi acest lucru?","Diskussion abschließen",""},
                {"Ich persönlich bin der Meinung, dass","Personal, sunt de părere că","Meinung","Ich persönlich bin der Meinung, dass wir flexibel bleiben sollten."},
                {"Darüber hinaus sollte man bedenken, dass","În plus, ar trebui să ținem cont de faptul că","Ergänzung","Darüber hinaus sollte man bedenken, dass die Umsetzung Zeit benötigt."},
                {"Aus diesem Grund halte ich es für sinnvoll,","Din acest motiv consider util să","Begründeter Vorschlag","Aus diesem Grund halte ich es für sinnvoll, eine Umfrage durchzuführen."},
                {"Einerseits ist das eine gute Idee.","Pe de o parte, este o idee bună.","Gegensatz","Einerseits ist das eine gute Idee. Andererseits entstehen zusätzliche Kosten."},
                {"Andererseits darf man nicht vergessen, dass","Pe de altă parte, nu trebuie uitat că","Gegensatz","Andererseits darf man nicht vergessen, dass nicht alle teilnehmen können."},
                {"Ein entscheidender Nachteil besteht darin, dass","Un dezavantaj decisiv constă în faptul că","Nachteil","Ein entscheidender Nachteil besteht darin, dass die Kosten steigen."},
                {"Abschließend möchte ich betonen, dass","În încheiere, aș dori să subliniez că","Fazit","Abschließend möchte ich betonen, dass eine gemeinsame Lösung wichtig ist."}
            };
            String[][] extraComplaint={
                {"Wir entschuldigen uns für","Ne cerem scuze pentru","Entschuldigung","Wir entschuldigen uns für die Verspätung."},
                {"Wir können gut nachvollziehen, dass","Putem înțelege foarte bine că","Verständnis","Wir können gut nachvollziehen, dass Sie enttäuscht sind."},
                {"Wir werden den Vorfall umgehend prüfen.","Vom verifica imediat incidentul.","Prüfung",""},
                {"Wir werden uns darum kümmern, dass","Ne vom ocupa ca","Lösung","Wir werden uns darum kümmern, dass Sie die Ware rechtzeitig erhalten."},
                {"Selbstverständlich erstatten wir Ihnen","Desigur, vă restituim","Erstattung","Selbstverständlich erstatten wir Ihnen den Betrag."},
                {"Wir möchten Ihnen folgenden Termin anbieten:","Dorim să vă oferim următoarea programare:","Termin","Wir möchten Ihnen folgenden Termin anbieten: Montag um zehn Uhr."},
                {"Wir bitten Sie noch um etwas Geduld.","Vă rugăm să mai aveți puțină răbdare.","Geduld",""},
                {"Für die weitere Bearbeitung benötigen wir","Pentru procesarea în continuare avem nevoie de","Unterlagen","Für die weitere Bearbeitung benötigen wir Ihre Bestellnummer."},
                {"Damit sich dieser Fehler nicht wiederholt,","Pentru ca această eroare să nu se repete,","Vorbeugung","Damit sich dieser Fehler nicht wiederholt, werden wir zusätzliche Kontrollen durchführen."},
                {"Wir bitten um Ihr Verständnis.","Vă rugăm să ne înțelegeți.","Verständnis",""},
                {"Vielen Dank für Ihren Hinweis.","Vă mulțumim pentru sesizare.","Einleitung",""},
                {"Leider ist es zu einem Missverständnis gekommen.","Din păcate, a avut loc o neînțelegere.","Ursache",""},
                {"Wir haben bereits folgende Maßnahmen ergriffen:","Am luat deja următoarele măsuri:","Maßnahme","Wir haben bereits folgende Maßnahmen ergriffen: zusätzliche Kontrollen und Schulungen."},
                {"Gerne bieten wir Ihnen eine Ersatzlieferung an.","Vă oferim cu plăcere o livrare de înlocuire.","Ersatz",""},
                {"Wir werden alles daransetzen,","Vom face tot posibilul să","Vorbeugung","Wir werden alles daransetzen, solche Fehler künftig zu vermeiden."},
                {"Wir danken Ihnen für Ihre Geduld.","Vă mulțumim pentru răbdare.","Abschluss",""}
            };
            for(String[] a:m==0?extraForum:extraComplaint)put(out,prefix,a[0],a[1],a[2],a[3]);
        }
        return new ArrayList<>(out.values());
    }
    private void addLexicon(Map<String,Card> out,JSONArray a){if(a==null)return;for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j==null)continue;String de=j.optString("term").trim(),ex=j.optString("example").trim();if(de.isEmpty()||ex.isEmpty())continue;String k="v_"+key(de);String ro=memory.getString("ro_"+k,"");String meaning=j.optString("kurzbedeutung");String cue=meaning.isEmpty()?"":("Bedeutung (DE): "+meaning);String translation=j.optString("translation");if(!translation.isEmpty())cue+=(cue.isEmpty()?"":"\n")+"Beispielsatz (RO): "+translation;
        Card old=out.get(k);if(old==null)put(out,"v_",de,ro,cue,memory.getString("ex_"+k,ex));else if(old.ro.isEmpty()&&old.example.isEmpty())out.put(k,new Card(old.de,ro,cue,ex,k));}}
    private void start(int m){if(m<=2){startAdaptive(m);return;}adaptive=false;totalRounds=2;mode=m;List<Card> all=cards(m);long now=System.currentTimeMillis();List<Card> due=new ArrayList<>();for(Card c:all)if(memory.getLong("due_"+c.key,0)<=now)due.add(c);
        // Failed cards first, then due learned cards, then unseen in curated order.
        due.sort(Comparator.comparingInt(c->memory.getBoolean("retry_"+c.key,false)?0:memory.contains("due_"+c.key)?1:2));
        if(due.isEmpty()){screen();label(MODES[m],26,GOLD,true);label("Für heute ist alles wiederholt.",19,GREEN,true);button("Frei wiederholen",v->{all.sort(Comparator.comparingLong(c->memory.getLong("due_"+c.key,0)));begin(all);});button("Zurück",v->showHome());return;}begin(due);
    }
    private void begin(List<Card> all){if(all.isEmpty()){Toast.makeText(this,"Keine Karten verfügbar",Toast.LENGTH_SHORT).show();showHome();return;}session=new ArrayList<>(all.subList(0,Math.min(5,all.size())));missed=new boolean[session.size()];adaptiveStages=new int[session.size()];for(int i=0;i<session.size();i++)adaptiveStages[i]=Math.min(stageByKey.getOrDefault(session.get(i).key,0),memory.getInt("stage_"+session.get(i).key,0));round=0;position=0;remembered=0;inSession=true;showCard();}
    private void header(){screen();button("← Start",v->exitSession());label(MODES[mode]+"  ·  "+(round+1)+" / "+totalRounds,18,GOLD,true);ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(session.size()*totalRounds);p.setProgress(round*session.size()+position);p.setProgressTintList(ColorStateList.valueOf(GREEN));root.addView(p,new LinearLayout.LayoutParams(-1,dp(8)));label("Karte "+(position+1)+" von "+session.size(),14,MUTED,false);}
    private void showCard(){stopVoice();header();Card c=session.get(position);
        if(adaptive){int st=adaptiveStages[position];label("Stufe "+(st+1)+" · "+(c.key.startsWith("b26_")?(st==0?"Kernblock":st==1?"Erweiterter Block":"Situationsvariante"):mode==2?(st==0?"Wort / Ausdruck":st==1?"Beispielsatz":"Komplexer Satz"):(st==0?"Redemittel":st==1?"Vollständiger Satz":"Komplexer B2–C1-Satz")),15,GOLD,true);if(round==0|| (c.ro.isEmpty()&&memory.getString("auto_ro_"+key(c.de),"").isEmpty()))dictation(c);else adaptiveRecall(c);return;}
        if(round==0)dictation(c);
        else if(c.ro.isEmpty()&&memory.getString("auto_ro_"+key(c.de),"").isEmpty())dictation(c);
        else adaptiveRecall(c);
    }
    private void listenCard(Card c){label("Hören & erinnern",22,TEXT,true);label("Was bedeutet das Wort?",18,MUTED,false);if(voiceReady){button("🔊 Noch einmal hören",v->speak(c.de));speak(c.de);}else{label(c.de,27,TEXT,true);label("Offline-Stimme nicht verfügbar – Lesetraining.",15,MUTED,false);}button("Aufdecken",v->{stopVoice();header();label(c.de,27,TEXT,true);if(!c.ro.isEmpty())label(c.ro,20,GREEN,false);if(!c.example.isEmpty())label(c.example,18,TEXT,false);if(!c.cue.isEmpty())label(c.cue,16,MUTED,false);if(c.ro.isEmpty()&&c.cue.isEmpty())label("Keine Bedeutung gespeichert. Bitte ergänzen.",16,RED,false);if(c.ro.isEmpty())button("Bedeutung ergänzen",w->addWord(c));button("Wusste ich",w->advance(!c.ro.isEmpty()||c.cue.startsWith("Bedeutung (DE):")||c.cue.contains("Beispielsatz (RO):")));button("Noch nicht",w->advance(false));});}
    private void assemble(Card c){label("Baue die Formel",22,TEXT,true);label(c.cue,16,MUTED,false);if(!c.ro.isEmpty())label(c.ro,18,GREEN,false);List<String> original=Arrays.asList(c.de.split("\\s+"));List<String> tokens=new ArrayList<>(original);Collections.shuffle(tokens,rng);if(tokens.equals(original)&&tokens.size()>1)Collections.rotate(tokens,1);List<Integer> selected=new ArrayList<>();List<Button> choices=new ArrayList<>();TextView answer=label("…",24,TEXT,true);LinearLayout row=null;
        for(int i=0;i<tokens.size();i++){if(i%2==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);root.addView(row,new LinearLayout.LayoutParams(-1,-2));}final int index=i;Button b=makeButton(tokens.get(i),PANEL);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(b,p);choices.add(b);b.setOnClickListener(v->{selected.add(index);b.setEnabled(false);b.setAlpha(.35f);answer.setText(join(tokens,selected));});}
        button("Letztes Wort zurück",v->{if(!selected.isEmpty()){int i=selected.remove(selected.size()-1);choices.get(i).setEnabled(true);choices.get(i).setAlpha(1);answer.setText(join(tokens,selected));}});button("Prüfen",v->{if(selected.size()!=tokens.size()){Toast.makeText(this,"Bitte alle Wörter verwenden.",Toast.LENGTH_SHORT).show();return;}feedback(c,join(tokens,selected));});button("Ich weiß es nicht",v->feedback(c,join(tokens,selected)));
    }
    private String join(List<String> tokens,List<Integer> selected){StringBuilder s=new StringBuilder();for(int i:selected){if(s.length()>0)s.append(' ');s.append(tokens.get(i));}return s.toString();}
    private void recall(Card c){label(mode==2?"Aus dem Gedächtnis":"Schreibe die Formel",22,TEXT,true);
        String automatic=mode==2?memory.getString("auto_ro_"+key(c.de),""):"";
        if(!c.ro.isEmpty())label(c.ro,20,GREEN,false);else if(!automatic.isEmpty())label("RO · automatisch: "+automatic,20,GREEN,false);else if(mode!=2&&!c.cue.isEmpty())label(c.cue,18,MUTED,false);
        if(mode!=2&&!c.cue.isEmpty()&&!c.ro.isEmpty())label(c.cue,15,MUTED,false);
        if(mode==2&&c.ro.isEmpty()&&automatic.isEmpty()){
            if(voiceReady){button("🔊 Anhören",v->speak(c.de));speak(c.de);}else{label("Ohne Übersetzung und Offline-Stimme nicht prüfbar.",17,RED,false);button("Bedeutung ergänzen",v->addWord(c));button("Später wiederholen",v->advance(false));return;}}
        EditText field=new EditText(this);field.setTextColor(TEXT);field.setHintTextColor(MUTED);field.setHint("Auf Deutsch …");field.setTextSize(21);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setMinLines(2);root.addView(field,new LinearLayout.LayoutParams(-1,-2));
        button("Prüfen",v->{String value=field.getText().toString();if(value.trim().isEmpty()){Toast.makeText(this,"Bitte zuerst schreiben.",Toast.LENGTH_SHORT).show();return;}((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);feedback(c,value);});button("Lösung anzeigen",v->{((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);feedback(c,field.getText().toString());});
    }
    private void dictation(Card c){
        label("Diktat · Hören und schreiben",22,TEXT,true);
        label("Höre den Ausdruck. Schreibe genau, was du hörst. Die Lösung bleibt verborgen.",16,MUTED,false);
        button("🔊 Anhören / wiederholen",v->speak(c.de));
        if(!voiceReady){label("Falls keine Stimme hörbar ist, installiere eine deutsche Offline-Stimme in Android. Der Text bleibt verborgen.",15,MUTED,false);}
        else speak(c.de);
        EditText field=new EditText(this);field.setTextColor(TEXT);field.setHintTextColor(MUTED);field.setHint("Was hörst du?");field.setTextSize(21);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setMinLines(c.key.startsWith("b26_")?4:2);root.addView(field,new LinearLayout.LayoutParams(-1,-2));
        button("Prüfen",v->{String value=field.getText().toString();if(value.trim().isEmpty()){Toast.makeText(this,"Bitte zuerst schreiben.",Toast.LENGTH_SHORT).show();return;}hideKeyboard(field);stopVoice();feedback(c,value);});
        button("Lösung anzeigen",v->{hideKeyboard(field);stopVoice();feedback(c,field.getText().toString());});
    }
    private void adaptiveRecall(Card c){label("Aus dem Gedächtnis schreiben",22,TEXT,true);String ro=c.ro.isEmpty()?memory.getString("auto_ro_"+key(c.de),""):c.ro;label(c.ro.isEmpty()?"RO · automatisch: "+ro:ro,19,GREEN,false);label("Schreibe die geübte deutsche Form. Hilfe: Du kannst sie erneut anhören.",15,MUTED,false);
        button("🔊 Anhören",v->speak(c.de));EditText field=new EditText(this);field.setTextColor(TEXT);field.setHintTextColor(MUTED);field.setHint("Auf Deutsch …");field.setTextSize(21);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setMinLines(2);root.addView(field,new LinearLayout.LayoutParams(-1,-2));button("Prüfen",v->{if(field.getText().toString().trim().isEmpty()){field.setError("Bitte schreiben");return;}hideKeyboard(field);stopVoice();feedback(c,field.getText().toString());});button("Ich weiß es nicht",v->{hideKeyboard(field);stopVoice();feedback(c,field.getText().toString());});}
    private void hideKeyboard(EditText field){InputMethodManager im=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(im!=null)im.hideSoftInputFromWindow(field.getWindowToken(),0);}
    private String errorHint(String a,String b){
        if(a.equalsIgnoreCase(b)&&!a.equals(b))return "Groß- und Kleinschreibung beachten.";
        if(a.replaceAll("[\\p{P}]","").equals(b.replaceAll("[\\p{P}]","")))return "Satzzeichen beachten. Beim Hören sind Satzzeichen nicht direkt hörbar.";
        if(a.replace('ä','a').replace('ö','o').replace('ü','u').replace('Ä','A').replace('Ö','O').replace('Ü','U').equals(b.replace('ä','a').replace('ö','o').replace('ü','u').replace('Ä','A').replace('Ö','O').replace('Ü','U')))return "Umlaut beachten: ä, ö, ü.";
        if(Arrays.asList("der","die","das","den","dem","des","ein","eine","einen","einem","einer","eines").contains(a.toLowerCase(Locale.GERMAN))&&Arrays.asList("der","die","das","den","dem","des","ein","eine","einen","einem","einer","eines").contains(b.toLowerCase(Locale.GERMAN)))return "Artikel prüfen: Genus, Kasus und Numerus beachten.";
        return "";
    }
    private void loadGenerated(Map<String,Card> out,int m){
        try{JSONArray families=asset(m==7?"verified_sentence_templates_v39.json":"dm23_grammar_templates.json").getJSONArray("families");for(int i=0;i<families.length();i++){
            JSONObject f=families.getJSONObject(i);if(m!=7&&!(m==5?"forum":"beschwerde").equals(f.optString("mode")))continue;
            String pattern=f.getString("pattern"),translation=f.optString("translation_pattern"),cue=f.optString("cue",f.optString("grammar"));JSONArray choices=f.getJSONArray("choices");
            for(int j=0;j<choices.length();j++){JSONObject slot=choices.getJSONObject(j);String de=pattern.replace("{x}",slot.getString("de"));String ro=translation.isEmpty()?"":translation.replace("{x}",slot.optString("ro"));put(out,"g_"+m+"_",de,ro,cue,"");}
        }}catch(Exception e){android.util.Log.w("DeutschMeister","Satzvorlagen nicht lesbar",e);}
        // Existing 120 original complete exam sentences remain accessible as additional sentence practice.
        if(m==5||m==6)try{JSONArray a=asset("exam_speed_v50.json").getJSONArray(m==5?"forum":"email");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);put(out,"g_"+m+"_",j.optString("model"),j.optString("translation"),j.optString("explain"),"");}}catch(Exception e){android.util.Log.w("DeutschMeister","Prüfungssätze nicht lesbar",e);}
    }
    private void translationSettings(){screen();button("← Bibliothek",v->showLibrary());label("Offline-Übersetzung DE → RO",25,GOLD,true);label("Geprüfte Übersetzungen bleiben erhalten. Unbekannte Wörter werden bei Bedarf auf dem Gerät automatisch übersetzt. Automatische Bedeutungen können vom Kontext abweichen.",17,MUTED,false);
        TextView status=label("Sprachpaket wird geprüft …",16,MUTED,false);OfflineRomanianTranslator.status(this,status::setText);
        button("Sprachpaket über WLAN installieren",v->{v.setEnabled(false);status.setText("Download läuft …");OfflineRomanianTranslator.install(this,msg->{status.setText(msg);v.setEnabled(true);});});
    }
    private void showAutoTranslation(String german){
        if(german==null||german.trim().isEmpty())return;
        TextView target=label("RO · automatisch: …",17,MUTED,false);String cacheKey="auto_ro_"+key(german);String cached=memory.getString(cacheKey,"");if(!cached.isEmpty()){target.setText("RO · automatisch: "+cached);return;}
        final com.google.mlkit.nl.translate.Translator client=com.google.mlkit.nl.translate.Translation.getClient(new com.google.mlkit.nl.translate.TranslatorOptions.Builder().setSourceLanguage(com.google.mlkit.nl.translate.TranslateLanguage.GERMAN).setTargetLanguage(com.google.mlkit.nl.translate.TranslateLanguage.ROMANIAN).build());
        client.translate(german).addOnSuccessListener(value->{client.close();if(value!=null&&!value.trim().isEmpty()){memory.edit().putString(cacheKey,value).apply();target.setText("RO · automatisch (Kontext prüfen): "+value);}else target.setText("RO · keine Übersetzung verfügbar.");}).addOnFailureListener(e->{client.close();target.setText("RO · Offline-Übersetzung nicht verfügbar. Sprachpaket in der Bibliothek prüfen.");});
    }
    private String quizKey(){return quizMode==4?"hoeren":"sprachbausteine";}
    private void startQuiz(int m){inSession=false;quizActive=true;quizMode=m;stopVoice();try{JSONArray sets=asset("dm23_exam_original.json").getJSONArray(quizKey());if(sets.length()==0)throw new IOException("Keine Aufgaben");quizIndex=Math.floorMod(memory.getInt("quiz_next_"+quizKey(),0),sets.length());quizSet=sets.getJSONObject(quizIndex);quizQuestion=0;quizScore=0;quizAnswered=false;showQuizQuestion();}catch(Exception e){quizActive=false;screen();label("Aufgaben konnten nicht geladen werden.",20,RED,true);button("← Start",v->showHome());}}
    private void quizHeader(){screen();button("← Start",v->exitQuiz());label(MODES[quizMode]+" · Mini-Test "+(quizIndex+1)+" / 25",18,GOLD,true);label(quizSet.optString("title")+" · Aufgabe "+(quizQuestion+1)+" / "+quizSet.optJSONArray("questions").length(),15,MUTED,false);}
    private void showQuizQuestion(){quizAnswered=false;stopVoice();quizHeader();JSONObject q=quizSet.optJSONArray("questions").optJSONObject(quizQuestion);if(q==null){showHome();return;}
        label(q.optString("prompt"),23,TEXT,true);
        if(quizMode==4){label("Lies die Frage und die Antworten. Höre dann den Text.",15,MUTED,false);button("🔊 Text anhören",v->speak(quizSet.optString("audio")));if(!voiceReady)label("Falls kein Ton hörbar ist, installiere eine deutsche Offline-Stimme in Android.",14,MUTED,false);}
        JSONArray a=q.optJSONArray("choices");List<Integer> order=new ArrayList<>();for(int i=0;i<a.length();i++)order.add(i);Collections.shuffle(order,rng);
        for(int i:order)button(a.optString(i),v->quizFeedback(q,i));
    }
    private String fillGaps(String prompt,String answer){String result=prompt;String[] parts=answer.split(" / ",-1);for(String part:parts)result=result.replaceFirst("___",java.util.regex.Matcher.quoteReplacement(part));return result.replaceAll(" +([,.!?])","$1");}
    private void quizFeedback(JSONObject q,int chosen){if(quizAnswered)return;quizAnswered=true;stopVoice();int correct=q.optInt("correct");boolean ok=chosen==correct;if(ok)quizScore++;quizHeader();label(ok?"Richtig!":"Noch einmal merken",24,ok?GREEN:RED,true);JSONArray opts=q.optJSONArray("choices");label("Deine Antwort: "+opts.optString(chosen),19,ok?GREEN:RED,true);label("Richtig: "+opts.optString(correct),19,GREEN,true);if(quizMode==3)label(fillGaps(q.optString("prompt"),opts.optString(correct)),21,TEXT,true);label(q.optString("explain"),17,MUTED,false);
        // Do not reveal the transcript before the last listening question.
        boolean last=quizQuestion+1>=quizSet.optJSONArray("questions").length();
        if(quizMode==4){if(last)label(quizSet.optString("audio"),18,TEXT,false);button("🔊 Text noch einmal hören",v->speak(quizSet.optString("audio")));}
        button(last?"Ergebnis":"Nächste Frage",v->{if(last)finishQuiz();else{quizQuestion++;showQuizQuestion();}});
    }
    private void finishQuiz(){stopVoice();quizActive=false;screen();int count=quizSet.optJSONArray("questions").length();label("Mini-Test abgeschlossen",27,GOLD,true);label(quizScore+" / "+count+" richtig",25,quizScore==count?GREEN:RED,true);memory.edit().putInt("quiz_next_"+quizKey(),quizIndex+1).putInt("quiz_best_"+quizKey()+"_"+quizIndex,Math.max(quizScore,memory.getInt("quiz_best_"+quizKey()+"_"+quizIndex,0))).apply();if(quizScore<count)button("Diesen Test wiederholen",v->{quizQuestion=0;quizScore=0;quizActive=true;showQuizQuestion();});button("Nächster Mini-Test",v->startQuiz(quizMode));button("← Start",v->showHome());}
    private void exitQuiz(){new AlertDialog.Builder(this).setTitle("Mini-Test verlassen?").setMessage("Der Test kann später von vorne begonnen werden.").setPositiveButton("Verlassen",(d,w)->returnToLearning()).setNegativeButton("Weiterlernen",null).show();}
    /** Word alignment prevents one omitted word from marking the whole sentence wrong. */
    private static final class Difference {
        final String actual, expected;
        Difference(String a,String e){actual=a;expected=e;}
        boolean same(){return actual.equals(expected);}
    }
    private static List<Difference> alignWords(String actual,String expected){
        String[] a=actual.isEmpty()?new String[0]:actual.split("\\s+");
        String[] b=expected.isEmpty()?new String[0]:expected.split("\\s+");
        List<Difference> out=new ArrayList<>();
        // Bound the matrix if a very large text was pasted into the field.
        if(a.length>500||b.length>500){out.add(new Difference(actual,expected));return out;}
        int[][] cost=new int[a.length+1][b.length+1];
        for(int i=0;i<=a.length;i++)cost[i][0]=i;
        for(int j=0;j<=b.length;j++)cost[0][j]=j;
        for(int i=1;i<=a.length;i++)for(int j=1;j<=b.length;j++){
            cost[i][j]=Math.min(cost[i-1][j]+1,Math.min(cost[i][j-1]+1,cost[i-1][j-1]+(a[i-1].equals(b[j-1])?0:1)));
        }
        int i=a.length,j=b.length;
        while(i>0||j>0){
            if(i>0&&j>0&&a[i-1].equals(b[j-1])&&cost[i][j]==cost[i-1][j-1]){out.add(new Difference(a[--i],b[--j]));}
            else if(i>0&&j>0&&cost[i][j]==cost[i-1][j-1]+1){out.add(new Difference(a[--i],b[--j]));}
            else if(j>0&&cost[i][j]==cost[i][j-1]+1){out.add(new Difference("",b[--j]));}
            else{out.add(new Difference(a[--i],""));}
        }
        Collections.reverse(out);return out;
    }
    private void colored(SpannableStringBuilder line,String text,int color,boolean underline){
        int start=line.length();line.append(text);
        if(line.length()>start){line.setSpan(new ForegroundColorSpan(color),start,line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(underline)line.setSpan(new UnderlineSpan(),start,line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
    }
    private void appendWord(SpannableStringBuilder line,String word,String other,int color){
        if(word.isEmpty())return;
        if(line.length()>0)line.append(' ');
        if(word.equals(other)){line.append(word);return;}
        // Keep the common prefix/suffix neutral, highlight the changed letters.
        int prefix=0,suffix=0;
        while(prefix<word.length()&&prefix<other.length()&&word.charAt(prefix)==other.charAt(prefix))prefix++;
        while(suffix<word.length()-prefix&&suffix<other.length()-prefix&&word.charAt(word.length()-1-suffix)==other.charAt(other.length()-1-suffix))suffix++;
        // A missing character may leave no changed letters in this row: mark the word instead.
        if(prefix+suffix==word.length()){colored(line,word,color,true);return;}
        line.append(word.substring(0,prefix));colored(line,word.substring(prefix,word.length()-suffix),color,true);line.append(word.substring(word.length()-suffix));
    }
    private void showDifferences(String actual,String expected){
        label("Deine Antwort",15,MUTED,true);
        SpannableStringBuilder user=new SpannableStringBuilder(),correct=new SpannableStringBuilder();
        List<Difference> differences=alignWords(actual,expected);
        for(Difference d:differences){appendWord(user,d.actual,d.expected,RED);appendWord(correct,d.expected,d.actual,GREEN);}
        TextView given=label("",24,TEXT,true);given.setText(user.length()==0?"—":user);
        label("Richtige Lösung",15,MUTED,true);label("",26,TEXT,true).setText(correct);
        if(actual.isEmpty()){label("Keine Antwort eingegeben.",16,MUTED,false);return;}
        label("Das war anders:",16,MUTED,true);
        for(Difference d:differences){if(d.same())continue;
            SpannableStringBuilder note=new SpannableStringBuilder();
            if(d.actual.isEmpty()){note.append("Fehlt: ");colored(note,d.expected,GREEN,false);}
            else if(d.expected.isEmpty()){note.append("Zu viel: ");colored(note,d.actual,RED,false);}
            else{colored(note,d.actual,RED,false);note.append("  →  ");colored(note,d.expected,GREEN,false);}
            label("",17,TEXT,false).setText(note);
            if(!d.actual.isEmpty()&&!d.expected.isEmpty()){String hint=errorHint(d.actual,d.expected);if(!hint.isEmpty())label(hint,14,MUTED,false);}
        }
    }
    private void feedback(Card c,String entered){String actual=normal(entered),expected=normal(c.de);boolean ok=actual.equals(expected);header();label(ok?"Richtig!":"Noch einmal merken",24,ok?GREEN:RED,true);if(ok)label(c.de,26,TEXT,true);else showDifferences(actual,expected);if(!c.ro.isEmpty())label("RO · "+c.ro,18,MUTED,false);else showAutoTranslation(c.de);if((adaptive||mode>=5)&&!c.cue.isEmpty())label(c.cue,16,GOLD,false);if(!c.example.isEmpty())label(c.example,18,TEXT,false);if(adaptive&&mode==2&&stageByKey.getOrDefault(c.key,0)==0)label("Weitere Stufe: Ergänze bei Bedarf einen Beispielsatz über + Neues Wort / Eigene Wörter & Sätze.",14,MUTED,false);button("🔊 Anhören",v->speak(c.de));button("Weiter",v->advance(ok));}
    private void advance(boolean ok){if(!ok)missed[position]=true;Card c=session.get(position);if(adaptive&&round==totalRounds-1){saveAdaptive(c,!missed[position]);}else if(!adaptive&&round==totalRounds-1){int old=memory.getInt("level_"+c.key,0);boolean good=!missed[position];int next=good?Math.min(INTERVAL.length-1,old+1):0;long due=good?System.currentTimeMillis()+DAY*INTERVAL[next]:0;SharedPreferences.Editor ed=memory.edit().putInt("level_"+c.key,next).putLong("due_"+c.key,due).putBoolean("retry_"+c.key,!good);if(good){remembered++;ed.putInt("count_"+dayKey(),memory.getInt("count_"+dayKey(),0)+1);}ed.apply();}position++;if(position>=session.size()){position=0;round++;}if(round>=totalRounds){finishSession();return;}showCard();}
    private void saveAdaptive(Card c,boolean good){int stage=adaptiveStages[position],max=stageByKey.getOrDefault(c.key,stage);int wins=memory.getInt("wins_"+c.key,0),fail=memory.getInt("fail_"+c.key,0);AdaptivePolicy.Result r=AdaptivePolicy.next(stage,max,wins,fail,good);long now=System.currentTimeMillis();SharedPreferences.Editor ed=memory.edit().putInt("stage_"+c.key,r.stage).putInt("wins_"+c.key,r.wins).putInt("fail_"+c.key,r.fail).putLong("last_"+c.key,now).putLong("due_"+c.key,r.days==0?0:now+DAY*r.days).putBoolean("retry_"+c.key,!good);if(good){remembered++;ed.putInt("count_"+dayKey(),memory.getInt("count_"+dayKey(),0)+1);}ed.apply();}
    private void finishSession(){inSession=false;stopVoice();screen();label("Einheit geschafft",28,GOLD,true);label(remembered+" von "+session.size()+" sicher in dieser Einheit",23,GREEN,true);label((session.size()-remembered)+" zur erneuten Wiederholung. "+(adaptive?"Zwei richtige schriftliche Antworten schalten die nächste Stufe frei. Auf der höchsten Stufe folgen zeitversetzte Wiederholungen.":"Richtige Karten kommen an späteren Tagen zurück."),16,MUTED,false);button("Weiterlernen",v->start(mode));if(!adaptive&&(mode==0||mode==1))button("Formeln in ganzen Sätzen üben",v->start(mode+5));button("Fertig für jetzt",v->returnToLearning());}
    private void exitSession(){new AlertDialog.Builder(this).setTitle("Einheit verlassen?").setMessage("Bereits abgeschlossene Karten bleiben gespeichert.").setPositiveButton("Verlassen",(d,w)->returnToLearning()).setNegativeButton("Weiterlernen",null).show();}
    private void addWord(Card c){LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(8),dp(20),dp(8));EditText de=new EditText(this),ro=new EditText(this),ex=new EditText(this);de.setHint("Wort / Ausdruck (DE)");ro.setHint("Bedeutung (RO), optional");ex.setHint("Beispielsatz (DE), optional");for(EditText f:new EditText[]{de,ro,ex})fields.addView(f,new LinearLayout.LayoutParams(-1,-2));if(c!=null){de.setText(c.de);de.setEnabled(false);ro.setText(c.ro);ex.setText(c.example);}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mein Lernwort").setView(fields).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String word=de.getText().toString().trim();if(word.isEmpty()){de.setError("Bitte ein Wort eingeben");return;}try{if(database.findDuplicate(word)==null&&database.addMaterial(word)<0){de.setError("Speichern fehlgeschlagen");return;}String k="v_"+key(word);String meaning=ro.getText().toString().trim(),example=ex.getText().toString().trim();memory.edit().putString("ro_"+k,meaning).putString("ex_"+k,example).putLong("due_"+k,0).putBoolean("retry_"+k,true).apply();if(c!=null&&inSession){session.set(position,new Card(word,meaning,c.cue,example,k));dialog.dismiss();showCard();}else{dialog.dismiss();showHome();}Toast.makeText(this,"Gespeichert",Toast.LENGTH_SHORT).show();}catch(Exception e){de.setError("Speichern fehlgeschlagen");}}));dialog.show();
    }
    private void showLibrary(){inSession=false;screen();label("Bibliothek & Einstellungen",28,GOLD,true);
        colorButton("Satzbibliothek · nach Niveau",0xff385d68,v->startActivity(new Intent(this,JournalActivity.class).putExtra("library",true).putExtra("section","sentences")));
        for(com.deutschmeister.core.StudyLevel l:com.deutschmeister.core.StudyLevel.categories())colorButton(l.title,l.accent(),v->showLibraryLevel(l));
        colorButton("Grammatik & Wissen",0xff397054,v->startActivity(new Intent(this,KnowledgeLibraryActivity.class)));
        colorButton("Audio verwalten · Import / Niveau",0xff356e75,v->openDiktat("manage","ALL"));
        Switch startupSwitch=new Switch(this);
        startupSwitch.setText("Intro beim Start anzeigen");
        startupSwitch.setTextColor(Color.WHITE);
        startupSwitch.setMinHeight(dp(48));
        startupSwitch.setChecked(memory.getBoolean("intro_enabled",true));
        startupSwitch.setOnCheckedChangeListener((control,value)->memory.edit().putBoolean("intro_enabled",value).apply());
        root.addView(startupSwitch);
        colorButton("Einstellungen",0xff36465d,v->startActivity(new Intent(this,SettingsActivity.class)));
        button("DE → RO · Offline-Sprachpaket",v->translationSettings());
        button("← Start",v->showHome());
    }
    private void showLibraryLevel(com.deutschmeister.core.StudyLevel l){screen();label(l.title,25,GOLD,true);
        colorButton("Geprüfte Sätze ansehen",l.accent(),v->startActivity(new Intent(this,JournalActivity.class).putExtra("library",true).putExtra("section","sentences").putExtra("browse_route",l.name())));
        if(l==com.deutschmeister.core.StudyLevel.BERUF){button("Prüfungsblöcke · DE / RO",v->showBlocksIndex());button("Redemittel",v->showRedemittel());}
        button("Audio- und Textmaterial ansehen",v->openDiktat("manage",l.name()));
        button("Grammatik & Wissen",v->startActivity(new Intent(this,KnowledgeLibraryActivity.class)));
        button("← Bibliothek",v->showLibrary());
    }
    private void showBlocksIndex(){inSession=false;stopVoice();screen();label("Prüfungsblöcke · DE / RO",25,GOLD,true);button("Forum · 15 Kernblöcke",v->showBlocksLibrary(0));button("Beschwerde · 15 Kernblöcke",v->showBlocksLibrary(1));button("← Bibliothek",v->showLibrary());}
    private void showBlocksLibrary(int m){showBlocksLibrary(m,false);}
    private void showBlocksLibrary(int m,boolean expanded){stopVoice();screen();button("← Prüfungsblöcke",v->showBlocksIndex());label(MODES[m]+" · Prüfungsblöcke",25,GOLD,true);label("Kernblöcke zuerst lernen. Beispiele nur passend zur Aufgabenstellung verwenden.",15,MUTED,false);button(expanded?"Nur Kernblöcke anzeigen":"Erweiterungen & Varianten anzeigen",v->showBlocksLibrary(m,!expanded));
        JSONArray families=blockFamilies(m);if(families==null){label("Datei fehlt",18,RED,true);return;}
        for(int i=0;i<families.length();i++){JSONObject row=families.optJSONObject(i);if(row==null)continue;JSONArray stages=row.optJSONArray("stages");if(stages==null)continue;label((i+1)+". "+row.optString("title"),20,GOLD,true);for(int j=0;j<(expanded?stages.length():Math.min(1,stages.length()));j++){JSONObject item=stages.optJSONObject(j);if(item==null)continue;String de=item.optString("de");if(expanded)label(j==0?"Kernblock":j==1?"Erweiterter Block":"Situationsvariante",14,GOLD,true);label(de,19,TEXT,true);label("RO · "+item.optString("ro"),17,MUTED,false);button("🔊 Anhören",v->speak(de));}label("Utilizare: "+row.optString("usage_ro"),15,MUTED,false);}
        button("← Prüfungsblöcke",v->showBlocksIndex());
    }
    private void showRedemittel(){screen();button("← Bibliothek",v->showLibrary());label("B2-Beruf · Redemittel",25,GOLD,true);try{JSONArray a=asset("library_b2.json").getJSONArray("units");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);label(j.optString("title"),20,GOLD,true);label(j.optString("structure"),19,TEXT,true);label(j.optString("example"),17,MUTED,false);}}catch(Exception e){label("Bibliothek konnte nicht gelesen werden.",17,RED,false);}}
    @Override public void onBackPressed(){if(quizActive)exitQuiz();else if(inSession)exitSession();else if(atHome)super.onBackPressed();else if(levelPage)showHome();else returnToLearning();}
    @Override protected void onResume(){super.onResume();if(levelPage&&activeLearningLevel!=null&&!inSession&&!quizActive)showLevel(activeLearningLevel);}
    @Override protected void onPause(){if(introDialog!=null)introDialog.dismiss();stopVoice();super.onPause();}
    @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}if(database!=null)database.close();super.onDestroy();}
}
