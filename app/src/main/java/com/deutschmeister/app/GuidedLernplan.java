package com.deutschmeister.app;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.*;

/** Local, resumable coordinator. Media engines keep their own checkpoint. */
final class GuidedLernplan {
    private static final String P="guided2_";
    private static final long BREAK_AFTER=45*60_000L, BREAK_LENGTH=15*60_000L;
    private final DiktatActivity host;
    private final SharedPreferences p;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ArrayList<TextView> labels=new ArrayList<>();
    private LocalDate date,anchor;
    private List<LernplanEngine.Block> blocks=Collections.emptyList();
    private int hours,index;
    private long elapsed,since,total,breakUntil,clock;
    private String stage="idle";
    private JSONObject snapshot=new JSONObject();
    private boolean attached,switching,dead;
    private Dialog internal;
    private ParaphraseTraining paraphrase;
    private boolean paraphraseAutoNext;
    private AlertDialog breakDialog;
    private TextView breakLabel;
    private Button breakContinue;
    private int card=-1,cardGrade=-1;
    private boolean cardRevealed;
    private final Runnable tick=new Runnable(){public void run(){if(dead)return;rollover();if(clock!=0){accrue();host.captureGuided();persist();}refreshLabels();refreshBreak();h.postDelayed(this,1000);}};

    GuidedLernplan(DiktatActivity a){host=a;p=a.getSharedPreferences(a.learningRoute().planStore(),Context.MODE_PRIVATE);date=LocalDate.now();anchor=parse(p.getString("anchor",null),date);if(!p.contains("anchor"))p.edit().putString("anchor",anchor.toString()).apply();restore();h.postDelayed(tick,1000);}
    private static LocalDate parse(String s,LocalDate fallback){try{return LocalDate.parse(s);}catch(Exception e){return fallback;}}
    private static JSONObject json(String s){try{return new JSONObject(s);}catch(Exception e){return new JSONObject();}}
    private String key(LernplanEngine.Kind k){return "log_"+date+"_"+k.name()+"_min";}
    private String exactKey(LernplanEngine.Kind k){return P+date+"_"+k.name()+"_ms";}
    private long savedMs(LernplanEngine.Kind k){return Math.max(p.getLong(exactKey(k),0),p.getInt(key(k),0)*60_000L);}
    private void restore(){if(!date.toString().equals(p.getString(P+"date","")))return;hours=p.getInt(P+"hours",4);blocks=LernplanEngine.plan(date,anchor,hours,host.learningRoute());index=p.getInt(P+"index",0);elapsed=p.getLong(P+"elapsed",0);since=p.getLong(P+"since",0);total=p.getLong(P+"total",0);breakUntil=p.getLong(P+"break_until",0);stage=p.getString(P+"stage","idle");snapshot=json(p.getString(P+"snapshot","{}"));if(index<0||index>=blocks.size()){stage="done";index=blocks.size();}else if(stage.equals("done")&&kind()==LernplanEngine.Kind.PARAPHRASE){elapsed=savedMs(kind());snapshot=new JSONObject();stage="ready";findNext();persist();}}
    private void rollover(){if(date.equals(LocalDate.now()))return;boolean show=attached||(breakDialog!=null&&breakDialog.isShowing());
        if(clock!=0)pauseClock();
        if(show){switching=true;attached=false;detachViews();host.guidedCloseViews();closeInternal();if(breakDialog!=null){breakDialog.dismiss();breakDialog=null;breakContinue=null;breakLabel=null;}switching=false;}
        date=LocalDate.now();stage="idle";blocks=Collections.emptyList();index=0;elapsed=since=total=breakUntil=clock=0;snapshot=new JSONObject();paraphraseAutoNext=false;
        if(show&&!dead)host.guidedShowPlan();
    }
    boolean hasPlan(){return date.equals(LocalDate.now())&&!stage.equals("idle")&&!stage.equals("done");}
    boolean owns(LernplanEngine.Kind k){return attached&&hasPlan()&&kind()==k;}
    boolean ownsWriting(int cat){return owns(cat==0?LernplanEngine.Kind.FORUM:cat==1?LernplanEngine.Kind.COMPLAINT:LernplanEngine.Kind.PRESENT);}
    boolean ownsPhone(){return owns(LernplanEngine.Kind.NAME)||owns(LernplanEngine.Kind.PHONE)||owns(LernplanEngine.Kind.NOTES);}
    boolean ownsDiktat(){return owns(LernplanEngine.Kind.DIKTAT)||owns(LernplanEngine.Kind.DTB);}
    boolean isSwitching(){return switching;}
    LernplanEngine.Kind kind(){return index>=0&&index<blocks.size()?blocks.get(index).kind:null;}
    JSONObject snapshot(){return snapshot;}
    String stage(){return stage;}
    boolean isRunning(){return clock!=0;}
    private long target(){return index<blocks.size()?blocks.get(index).minutes*60_000L:0;}
    private void accrue(){if(clock==0)return;long now=SystemClock.elapsedRealtime();long d=Math.max(0,now-clock);clock=now;elapsed+=d;since+=d;total+=d;}
    void startClock(){if(!attached||!hasPlan()||stage.equals("break"))return;if(clock==0)clock=SystemClock.elapsedRealtime();if(stage.equals("ready"))stage="exercise";persist();refreshLabels();}
    void pauseClock(){accrue();clock=0;persist();refreshLabels();}
    void review(){if(!attached)return;stage="review";persist();refreshLabels();}
    void saveSnapshot(JSONObject s){if(attached&&!switching&&hasPlan()&&s!=null){snapshot=s;persist();}}
    private void persist(){if(stage.equals("idle"))return;SharedPreferences.Editor ed=p.edit().putString(P+"date",date.toString()).putInt(P+"hours",hours).putInt(P+"index",index).putLong(P+"elapsed",elapsed).putLong(P+"since",since).putLong(P+"total",total).putLong(P+"break_until",breakUntil).putString(P+"stage",stage).putString(P+"snapshot",snapshot.toString());if(index<blocks.size()&&!stage.equals("done")){LernplanEngine.Kind k=kind();ed.putLong(exactKey(k),elapsed).putInt(key(k),(int)(elapsed/60_000L)).putBoolean("logged_"+date,true).putInt("hours_"+date,hours);}ed.commit();}
    private void completeLog(){if(kind()==null)return;p.edit().putLong(exactKey(kind()),elapsed).putInt(key(kind()),(int)(elapsed/60_000L)).putBoolean("logged_"+date,true).apply();}
    private void findNext(){while(index<blocks.size()){elapsed=savedMs(kind());if(elapsed<target())break;index++;}if(index>=blocks.size()){stage="done";elapsed=0;}}
    void startOrContinue(int requestedHours){rollover();if(!hasPlan()){if(stage.equals("done")&&date.toString().equals(p.getString(P+"date",""))){Toast.makeText(host,"Tagesplan bereits abgeschlossen.",Toast.LENGTH_LONG).show();return;}hours=requestedHours;blocks=LernplanEngine.plan(date,anchor,hours,host.learningRoute());index=0;total=0;for(LernplanEngine.Block b:blocks)total+=savedMs(b.kind);since=0;breakUntil=0;snapshot=new JSONObject();stage="ready";findNext();persist();}if(stage.equals("done")){host.guidedShowPlan();return;}if(stage.equals("break")){showBreak();return;}launch();}
    void confirm(){if(!attached||!hasPlan()||!stage.equals("review"))return;pauseClock();completeLog();snapshot=new JSONObject();stage="ready";if(elapsed>=target()){index++;findNext();}if(stage.equals("done")){persist();switching=true;attached=false;detachViews();closeInternal();switching=false;host.guidedShowPlan();new AlertDialog.Builder(host).setTitle("Tagesplan abgeschlossen").setMessage("Lernzeit: "+format(total)+". Gut gemacht!").setPositiveButton("OK",null).show();return;}if(since>=BREAK_AFTER){stage="break";breakUntil=System.currentTimeMillis()+BREAK_LENGTH;persist();showBreak();return;}persist();launch();}
    private void detachViews(){labels.clear();}
    private void launch(){if(!hasPlan()||stage.equals("break"))return;pauseClock();switching=true;attached=false;detachViews();host.guidedCloseViews();closeInternal();switching=false;attached=true;host.guidedLaunch(kind());if(attached&&hasPlan())startClock();}
    void leave(){if(switching||!attached)return;host.captureGuided();pauseClock();attached=false;detachViews();}
    void restartDiktat(){if(!ownsDiktat())return;pauseClock();snapshot=new JSONObject();stage="ready";persist();launch();}
    void returnToPlan(){leave();switching=true;closeInternal();switching=false;host.guidedShowPlan();}
    void beforeBackground(){if(paraphrase!=null)paraphrase.beforeBackground();if(!hasPlan()){if(clock!=0)pauseClock();return;}host.captureGuided();pauseClock();}
    void dispose(){beforeBackground();dead=true;h.removeCallbacksAndMessages(null);switching=true;closeInternal();if(breakDialog!=null)breakDialog.dismiss();}
    void attachLabel(TextView t){if(t==null)return;labels.add(t);t.setOnClickListener(v->{if(attached&&stage.equals("review")){if(isRunning())pauseClock();else startClock();}});refreshLabels();}
    private static String format(long ms){long s=Math.max(0,ms/1000);return String.format(Locale.ROOT,"%02d:%02d",s/60,s%60);}
    private void refreshLabels(){if(kind()==null)return;String line="Lernplan · "+kind().title+"\nBlock "+format(elapsed)+" / "+format(target())+" · Tag "+format(total)+" / "+LernplanEngine.totalMinutes(date,anchor,hours,host.learningRoute())+" min\n"+(since>=BREAK_AFTER?"Pause fällig · Aufgabe zuerst beenden": "Bis Pause: "+format(BREAK_AFTER-since));if(elapsed>=target())line+=" · Ziel erreicht";if(clock==0)line+=stage.equals("review")?"\nKorrektur pausiert · hier tippen zum Fortsetzen":"\nLernzeit pausiert";else if(stage.equals("review"))line+="\nKorrekturzeit läuft · hier tippen zum Pausieren";for(TextView t:labels)t.setText(line);}
    private void showBreak(){pauseClock();switching=true;attached=false;detachViews();host.guidedCloseViews();closeInternal();switching=false;LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.VERTICAL);v.setPadding(24,16,24,16);breakLabel=new TextView(host);breakLabel.setTextSize(20);v.addView(breakLabel);breakDialog=new AlertDialog.Builder(host).setTitle("15 Minuten Lernpause").setView(v).setPositiveButton("Weiterlernen",null).setNegativeButton("Später",(d,w)->host.guidedShowPlan()).create();breakDialog.setOnShowListener(d->{breakContinue=breakDialog.getButton(AlertDialog.BUTTON_POSITIVE);breakContinue.setOnClickListener(x->{if(System.currentTimeMillis()<breakUntil)return;breakDialog.dismiss();breakDialog=null;breakContinue=null;breakLabel=null;since=0;breakUntil=0;stage="ready";persist();launch();});refreshBreak();});breakDialog.setOnCancelListener(d->host.guidedShowPlan());breakDialog.show();}
    private void refreshBreak(){if(breakDialog==null||!breakDialog.isShowing()||breakLabel==null)return;long left=Math.max(0,breakUntil-System.currentTimeMillis());breakLabel.setText(left>0?"Noch "+format(left)+"\nDanach bitte selbst bestätigen.":"Pause beendet. Bereit? Drücke Weiterlernen.");if(breakContinue!=null)breakContinue.setEnabled(left==0);}
    private void closeInternal(){if(paraphrase!=null){ParaphraseTraining old=paraphrase;paraphrase=null;old.close();}if(internal!=null){Dialog old=internal;internal=null;old.dismiss();}}
    private Button button(LinearLayout l,String s,Runnable r){Button b=new Button(host);b.setAllCaps(false);b.setText(s);l.addView(b);b.setOnClickListener(v->r.run());return b;}
    private TextView text(LinearLayout l,String s,int size){TextView t=new TextView(host);t.setTextColor(Color.WHITE);t.setTextSize(size);t.setText(s);t.setPadding(8,12,8,12);l.addView(t);return t;}
    void openParaphrase(){boolean auto=paraphraseAutoNext;paraphraseAutoNext=false;paraphrase=new ParaphraseTraining(host,this,true,auto,kind()==LernplanEngine.Kind.PROFESSIONAL);paraphrase.capture();}
    void confirmParaphrase(){if(!(owns(LernplanEngine.Kind.PARAPHRASE)||owns(LernplanEngine.Kind.PROFESSIONAL))||!stage.equals("review"))return;pauseClock();paraphraseAutoNext=elapsed<target()&&since<BREAK_AFTER;confirm();}
    void openFreeParaphrase(){openFreeParaphrase(false);}
    void openFreeParaphrase(boolean professional){if(hasPlan()){Toast.makeText(host,"Lernplan aktiv · bitte Weiterlernen wählen.",Toast.LENGTH_LONG).show();if(attached)returnToPlan();else host.guidedShowPlan();return;}switching=true;host.guidedCloseViews();closeInternal();switching=false;paraphrase=new ParaphraseTraining(host,this,false,false,professional);paraphrase.capture();}
    void paraphraseDismissed(ParaphraseTraining source,boolean wasGuided){if(paraphrase!=source)return;if(wasGuided&&!switching)leave();paraphrase=null;if(!switching&&!dead)host.guidedShowPlan();}
    void openInternal(){LernplanEngine.Kind k=kind();if(k==null)return;String[][] cards=ExerciseTools.cards(host,k);card=snapshot.optInt("card",-1);if(card<0||card>=cards.length){int best=0;for(int i=1;i<cards.length;i++)if(p.getInt("card_"+k.name()+"_"+i+"_attempts",0)<p.getInt("card_"+k.name()+"_"+best+"_attempts",0))best=i;card=best;}cardRevealed=snapshot.optBoolean("revealed",false);cardGrade=snapshot.optInt("grade",-1);internal=new Dialog(host,android.R.style.Theme_Material_NoActionBar);LinearLayout shell=new LinearLayout(host);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(0xff121923);shell.setPadding(16,12,16,12);shell.setFitsSystemWindows(true);internal.setContentView(shell);Design.bind(internal.getWindow());shell.setFocusableInTouchMode(true);shell.requestFocus();LinearLayout top=new LinearLayout(host);top.setOrientation(LinearLayout.HORIZONTAL);shell.addView(top);Button back=button(top,"← Lernplan",this::returnToPlan);back.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));OwnMaterials.button(top,host,host.learningRoute().name(),k.name());Button pause=button(top,"▶ Lernen / Pause",()->{if(isRunning())pauseClock();else startClock();});pause.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));TextView clockLabel=Design.coach(text(shell,"",14));attachLabel(clockLabel);ScrollView sc=new ScrollView(host);shell.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);sc.addView(body);text(body,k.title+" · Aufgabe "+(card+1)+" / "+cards.length,18);TextView prompt=text(body,cards[card][0],18);FocusOptions.prompt(host,prompt,"Vollständige Aufgabe",3);DigitalAnswer answer=new DigitalAnswer(body,host,"Eigene Antwort auf Deutsch …",4);answer.bind(p,"digital_card_"+k.name()+"_"+DigitalAnswer.id(cards[card][0]),true);answer.configure(cards[card][0],cards[card][1],0);button(body,"+ Eigene Aufgabe hinzufügen",()->ExerciseTools.add(host,host.learningRoute().name(),k.name(),()->{}));TextView sol=text(body,"MUSTERLÖSUNG\n\n"+cards[card][1]+"\n\n"+cards[card][2],19);sol.setVisibility(cardRevealed?View.VISIBLE:View.GONE);LinearLayout grades=new LinearLayout(host);grades.setOrientation(LinearLayout.VERTICAL);body.addView(grades);grades.setVisibility(cardRevealed?View.VISIBLE:View.GONE);Button reveal=button(body,"Musterlösung anzeigen",()->{cardRevealed=true;answer.showFeedback();sol.setVisibility(View.VISIBLE);grades.setVisibility(View.VISIBLE);review();captureInternal();});reveal.setEnabled(!cardRevealed);answer.retry(()->{cardRevealed=false;sol.setVisibility(View.GONE);grades.setVisibility(View.GONE);reveal.setEnabled(true);sc.scrollTo(0,0);captureInternal();});for(int g=0;g<3;g++){final int value=g;button(grades,new String[]{"Schwer · Fertig – Weiter","Mittel · Fertig – Weiter","Einfach · Fertig – Weiter"}[g],()->{cardGrade=value;String key="card_"+k.name()+"_"+card;int level=LernplanEngine.nextLevel(p.getInt(key+"_level",0),value);p.edit().putInt(key+"_level",level).putString(key+"_due",date.plusDays(LernplanEngine.delay(level)).toString()).putInt(key+"_attempts",p.getInt(key+"_attempts",0)+1).putInt("cards_"+date,p.getInt("cards_"+date,0)+1).apply();StudyDayStats.record(host,k,0,-1);confirm();});}internal.setOnDismissListener(d->{if(d==internal&&!switching&&attached){captureInternal();leave();internal=null;host.guidedShowPlan();}});internal.show();if(internal.getWindow()!=null){internal.getWindow().setLayout(-1,-1);internal.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);internal.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}captureInternal();}
    void refreshParaphraseLibrary(){if(paraphrase!=null)paraphrase.refreshLibrary();}
    void captureInternal(){if(paraphrase!=null&&(owns(LernplanEngine.Kind.PARAPHRASE)||owns(LernplanEngine.Kind.PROFESSIONAL))){paraphrase.capture();return;}if(!attached||kind()==null||!LernplanEngine.internal(kind())||card<0)return;try{JSONObject j=new JSONObject();j.put("card",card);j.put("revealed",cardRevealed);j.put("grade",cardGrade);saveSnapshot(j);}catch(Exception ignored){}}
}
