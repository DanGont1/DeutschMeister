package com.deutschmeister.app;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.Window;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Calendar, manual study log and spaced recall. Does not count idle time as study. */
final class LernplanTraining {
    static final String STORE="lernplan_v1";
    private static final int BG=0xff121923, FG=0xfff0f3f8, SUB=0xffaebdcc, GOLD=0xffffc76b, BLUE=0xff263649, GREEN=0xff69df91, RED=0xffff7979;
    private final DiktatActivity host;
    private final Dialog dialog;
    private final SharedPreferences p;
    private final LocalDate anchor;
    private LocalDate day;
    private YearMonth month;
    private LinearLayout shell,body;
    private ScrollView scroll;
    private boolean closed, monthExpanded;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY);
    LernplanTraining(DiktatActivity h){host=h;p=h.getSharedPreferences(h.learningRoute().planStore(),Context.MODE_PRIVATE);anchor=readDate(p.getString("anchor",null),LocalDate.now());p.edit().putString("anchor",anchor.toString()).apply();day=LocalDate.now();month=YearMonth.from(day);dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar);dialog.setOnDismissListener(d->closed=true);build();dialog.show();Window w=dialog.getWindow();if(w!=null){w.setLayout(-1,-1);w.setStatusBarColor(BG);w.setNavigationBarColor(BG);}render();}
    private static LocalDate readDate(String s,LocalDate fallback){try{return LocalDate.parse(s);}catch(Exception e){return fallback;}}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private LinearLayout column(LinearLayout parent){LinearLayout c=new LinearLayout(host);c.setOrientation(LinearLayout.VERTICAL);parent.addView(c,new LinearLayout.LayoutParams(-1,-2));return c;}
    private LinearLayout row(LinearLayout parent){LinearLayout r=new LinearLayout(host);r.setOrientation(LinearLayout.HORIZONTAL);parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private TextView text(LinearLayout parent,String s,int size,int color){TextView t=new TextView(host);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));parent.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button btn(LinearLayout parent,String s,Runnable run,boolean weight,int bg){Button b=new Button(host);b.setText(s);b.setTextSize(13);b.setAllCaps(false);b.setTextColor(bg==GOLD||bg==GREEN?BG:FG);b.setBackgroundTintList(ColorStateList.valueOf(bg));LinearLayout.LayoutParams lp=weight?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(2),dp(2),dp(2));parent.addView(b,lp);b.setOnClickListener(v->run.run());return b;}
    private void build(){shell=new LinearLayout(host);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(BG);shell.setPadding(dp(12),dp(8),dp(12),dp(8));shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),dp(8)+i.getSystemWindowInsetTop(),dp(12)+i.getSystemWindowInsetRight(),dp(8)+i.getSystemWindowInsetBottom());return i;});dialog.setContentView(shell);Design.bind(dialog.getWindow());LinearLayout top=row(shell);btn(top,"← Diktat",this::close,true,BLUE);btn(top,"+ Material",()->OwnMaterials.choose(host,host.learningRoute().name()),true,BLUE);btn(top,"Heute",()->{day=LocalDate.now();month=YearMonth.from(day);render();},true,BLUE);text(shell,"Lernplan · "+host.learningRoute().title,24,GOLD).setTypeface(null,Typeface.BOLD);scroll=new ScrollView(host);scroll.setFillViewport(true);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));}
    private int hours(LocalDate d){int v=p.getInt("hours_"+d,p.getInt("default_hours",4));if(d.isBefore(LocalDate.now())||anyLog(d)||(d.equals(LocalDate.now())&&host.guided().hasPlan()))return v;return LernplanEngine.adaptiveBudget(v,host.learningRoute());}
    private boolean editable(LocalDate d){return !d.isBefore(LocalDate.now())&&!anyLog(d)&&!(d.equals(LocalDate.now())&&host.guided().hasPlan());}
    private void saveBudget(int minutes,boolean week){SharedPreferences.Editor ed=p.edit();for(int i=0;i<(week?7:1);i++){LocalDate d=day.plusDays(i);if(editable(d))ed.putInt("hours_"+d,1000+minutes);}ed.apply();render();}
    private List<LernplanEngine.Block> blocks(LocalDate d){return LernplanEngine.plan(d,anchor,hours(d),host.learningRoute());}
    private String prefix(LocalDate d,LernplanEngine.Kind k){return "log_"+d+"_"+k.name();}
    private int minutes(LocalDate d,LernplanEngine.Kind k){return p.getInt(prefix(d,k)+"_min",0);}
    private boolean anyLog(LocalDate d){return p.getBoolean("logged_"+d,false);}
    private int sum(LocalDate d){int n=0;for(LernplanEngine.Kind k:LernplanEngine.Kind.values())n+=minutes(d,k);return n;}
    private int done(LocalDate d){int n=0;for(LernplanEngine.Block b:blocks(d))if(minutes(d,b.kind)>=b.minutes)n++;return n;}
    private boolean future(){return day.isAfter(LocalDate.now());}
    private String gradeLabel(int g){return g==0?"Schwer":g==1?"Mittel":g==2?"Einfach":"Nicht bewertet";}
    private boolean details;
    private void render(){if(closed)return;body.removeAllViews();
        btn(body,details?"▴ Kalender & Statistik":"▾ Kalender & Statistik",()->{details=!details;render();},false,BLUE);
        if(details)compactCalendar();Design.coach(text(body,day.format(DATE),19,GOLD)).setTypeface(null,Typeface.BOLD);
        int target=LernplanEngine.totalMinutes(day,anchor,hours(day),host.learningRoute()), actual=sum(day), n=done(day), total=blocks(day).size();text(body,actual+" / "+target+" min · "+n+" / "+total+" Lernblöcke",16,actual>=target&&n==total?GREEN:FG);
        if(details)PlanProgressView.add(host,body,host.learningRoute(),day,false);
        LinearLayout profiles=row(body);for(int h:new int[]{1,2,4,6}){Button b=btn(profiles,h+" Std.",()->saveBudget(h*60,false),true,h*60==target?GOLD:BLUE);b.setEnabled(editable(day));}
        LinearLayout budgetActions=row(body);btn(budgetActions,"Eigene Lernzeit",()->customTime(false),true,BLUE).setEnabled(editable(day));btn(budgetActions,"7 Tage planen",()->customTime(true),true,BLUE).setEnabled(editable(day));
        text(body,"Automatische Aufgabenrotation · Lernzeit ohne Pausen · Diktat täglich. Laufende Tage bleiben unverändert.",13,SUB);
        if(day.equals(LocalDate.now())){btn(body,host.guided().hasPlan()?"▶ Weiterlernen":"▶ Lernen starten",()->host.guided().startOrContinue(hours(day)),false,GREEN);}
        if(host.learningRoute()==com.deutschmeister.core.StudyLevel.BERUF)
            btn(body,"Hörtexte & Dialoge · Fragen / TELC",()->host.startActivity(new android.content.Intent(host,BerufWeekActivity.class)),false,0xff215c65);
        if(future())text(body,"Geplanter Tag · Training am gewählten Datum möglich.",14,GOLD);
        if(day.isBefore(anchor))text(body,"Vor dem Start des Lernplans.",13,SUB);
        if(details&&!future()){
            text(body,"Tagesübersicht · Statistik",19,GOLD).setTypeface(null,Typeface.BOLD);
            text(body,"Lernzeit im Plan: "+(actual/60)+" Std. "+(actual%60)+" Min. · "+n+" / "+total+" Blöcke",16,FG);
            if(host.learningRoute()==com.deutschmeister.core.StudyLevel.BERUF)text(body,"Gesamtstatistik: "+StudyDayStats.summary(host,day),14,SUB);
            for(LernplanEngine.Kind k:LernplanEngine.Kind.values()){String detail=host.learningRoute()==com.deutschmeister.core.StudyLevel.BERUF?StudyDayStats.detail(host,day,k):"";int m=minutes(day,k);if(m>0||!detail.isEmpty())text(body,k.title+" · "+m+" min"+(detail.isEmpty()?"":"\n"+detail),13,FG);}
            if(day.equals(LocalDate.now())&&host.learningRoute()!=com.deutschmeister.core.StudyLevel.A1_A2){btn(body,"Neue Satzpakete importieren",()->ParaphraseLibrary.chooseImport(host),false,BLUE);btn(body,"Lernfortschritt exportieren",()->ParaphraseLibrary.chooseExport(host),false,BLUE);}
        }
        if(day.isBefore(LocalDate.now()))return;
        text(body,"Tagesprogramm",19,GOLD).setTypeface(null,Typeface.BOLD);
        List<Boolean> finished=new ArrayList<>();
        for(LernplanEngine.Block b:blocks(day)){
            long ms=p.getLong("guided2_"+day+"_"+b.kind.name()+"_ms",0);
            finished.add(minutes(day,b.kind)>=b.minutes||ms>=60000L*b.minutes);
        }
        Design.path(body,finished);
        int step=1;for(LernplanEngine.Block b:blocks(day))addBlock(b,step++);
        if(!future()&&!day.isBefore(anchor))reviewSection();
        LocalDate today=LocalDate.now();int weekly=0;for(int i=0;i<7;i++)weekly+=sum(today.minusDays(i));text(body,"Letzte 7 Tage: "+weekly+" min bestätigte Lernzeit · Heute "+p.getInt("cards_"+today,0)+" bewertete Karten",15,GOLD);
        text(body,"Schwer → morgen; Mittel → 3 Tage (Karten: bis 7); Einfach → 7 Tage (Karten: bis 60). Freie Sätze können mehrere richtige Lösungen haben. Keine automatische Bewertung der Handschrift.",12,SUB);
    }
    private void customTime(boolean week){
        EditText input=new EditText(host);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setText(String.valueOf(LernplanEngine.totalMinutes(day,anchor,hours(day),host.learningRoute())));input.setHint("30–720 Minuten");
        AlertDialog a=new AlertDialog.Builder(host).setTitle(week?"7 Tage ab "+day.format(DATE):"Lernzeit für "+day.format(DATE)).setMessage(week?"Gleiches Zeitbudget für sieben Tage; bereits begonnene Tage bleiben unverändert.":"Lernzeit für diesen Tag. Die Aufgaben werden automatisch verteilt.").setView(input).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        a.setOnShowListener(d->a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int m;try{m=Integer.parseInt(input.getText().toString());}catch(Exception e){m=0;}if(m<30||m>720){input.setError("30–720 Minuten");return;}a.dismiss();saveBudget(m,week);}));a.show();
    }
    private void compactCalendar(){
        LinearLayout nav=row(body);btn(nav,"◀",()->{day=day.minusDays(7);month=YearMonth.from(day);render();},true,BLUE);btn(nav,monthExpanded?"Monat schließen":"Monat öffnen",()->{monthExpanded=!monthExpanded;month=YearMonth.from(day);render();},true,BLUE);btn(nav,"▶",()->{day=day.plusDays(7);month=YearMonth.from(day);render();},true,BLUE);
        LocalDate first=day.minusDays(day.getDayOfWeek().getValue()-1);LinearLayout week=row(body);
        for(int i=0;i<7;i++){LocalDate d=first.plusDays(i);int target=LernplanEngine.totalMinutes(d,anchor,hours(d),host.learningRoute());String label=d.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT,Locale.GERMANY)+"\n"+d.getDayOfMonth()+"\n"+target+"m";Button b=btn(week,label,()->{day=d;month=YearMonth.from(day);render();},true,d.equals(day)?GOLD:sum(d)>0?0xff365b71:BLUE);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);b.setTextSize(10);}
        if(monthExpanded)calendar();
    }
    private void calendar(){LinearLayout nav=row(body);btn(nav,"◀",()->{month=month.minusMonths(1);render();},true,BLUE);TextView title=new TextView(host);title.setGravity(android.view.Gravity.CENTER);title.setTextColor(FG);title.setTextSize(16);title.setText(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.GERMANY)));nav.addView(title,new LinearLayout.LayoutParams(0,dp(46),3));btn(nav,"▶",()->{month=month.plusMonths(1);render();},true,BLUE);
        LinearLayout header=row(body);for(String s:new String[]{"Mo","Di","Mi","Do","Fr","Sa","So"}){TextView t=new TextView(host);t.setText(s);t.setGravity(android.view.Gravity.CENTER);t.setTextColor(SUB);header.addView(t,new LinearLayout.LayoutParams(0,-2,1));}
        LocalDate start=month.atDay(1).minusDays(month.atDay(1).getDayOfWeek().getValue()-1);int rows=(month.atDay(1).getDayOfWeek().getValue()-1+month.lengthOfMonth()+6)/7;
        for(int w=0;w<rows;w++){LinearLayout line=row(body);for(int c=0;c<7;c++){LocalDate d=start.plusDays(w*7+c);if(!YearMonth.from(d).equals(month)){View v=new View(host);line.addView(v,new LinearLayout.LayoutParams(0,dp(40),1));continue;}boolean complete=done(d)==blocks(d).size();Button b=new Button(host);b.setText(""+d.getDayOfMonth());b.setTextSize(12);b.setPadding(0,0,0,0);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);int bg=d.equals(day)?GOLD:complete?GREEN:sum(d)>0?0xff365b71:BLUE;b.setBackgroundTintList(ColorStateList.valueOf(bg));b.setTextColor(bg==GOLD||bg==GREEN?BG:FG);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(39),1);lp.setMargins(dp(1),0,dp(1),0);line.addView(b,lp);b.setOnClickListener(v->{day=d;render();});}}
    }
    private void addBlock(LernplanEngine.Block b,int step){LinearLayout card=column(body);card.setPadding(dp(8),dp(6),dp(8),dp(5));android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(0xff1e2a36);bg.setCornerRadius(dp(8));bg.setStroke(dp(1),com.deutschmeister.core.StudyLevel.moduleAccent(b.kind.name()));card.setBackground(bg);int m=minutes(day,b.kind);int grade=p.getInt(prefix(day,b.kind)+"_grade",-1);text(card,step+". "+(m>=b.minutes?"✓ ":"")+b.kind.title+"  ·  "+m+" / "+b.minutes+" min",16,m>=b.minutes?GREEN:GOLD).setTypeface(null,Typeface.BOLD);text(card,b.kind==LernplanEngine.Kind.DIKTAT&&host.learningRoute()==com.deutschmeister.core.StudyLevel.BERUF?"Berufsdiktat · B1 bis B2+":b.kind.method,13,SUB);
        if(grade>=0)text(card,"Selbstbewertung: "+gradeLabel(grade),12,grade==0?RED:grade==2?GREEN:GOLD);
        String note=p.getString(prefix(day,b.kind)+"_note","");if(!note.isEmpty())text(card,"Fehler / Notiz: "+note,12,SUB);
        int due=countDue(b.kind,LocalDate.now());if(LernplanEngine.internal(b.kind))text(card,due+" Karten heute fällig oder neu",12,GOLD);
        LinearLayout actions=row(card);Button start=btn(actions,"▶ Üben",()->launch(b.kind),true,com.deutschmeister.core.StudyLevel.moduleAccent(b.kind.name()));Button log=btn(actions,"Zeit / Ergebnis",()->log(b.kind,b.minutes),true,BLUE);start.setEnabled(day.equals(LocalDate.now())&&!host.guided().hasPlan());log.setEnabled(!future()&&!day.isBefore(anchor)&&!(day.equals(LocalDate.now())&&host.guided().hasPlan()));
        View divider=new View(host);divider.setBackgroundColor(0xff263649);body.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void reviewSection(){LocalDate now=LocalDate.now();text(body,"Fällige Wiederholungen",18,GOLD);boolean found=false;for(LernplanEngine.Kind k:LernplanEngine.Kind.values()){if(LernplanEngine.internal(k)||!host.learningRoute().supports(k.name()))continue;String date=p.getString("due_"+k.name(),null);if(date==null||readDate(date,now.plusDays(1)).isAfter(now))continue;found=true;LinearLayout r=row(body);text(r,k.title+" · "+date,13,SUB).setLayoutParams(new LinearLayout.LayoutParams(0,-2,2));Button b=btn(r,"Üben",()->launch(k),true,BLUE);b.setEnabled(day.equals(now));Button l=btn(r,"Zeit",()->log(k,10),true,BLUE);l.setEnabled(day.equals(now));}if(!found)text(body,"Keine zusätzlichen Wiederholungen fällig.",13,SUB);else text(body,"Fällige Bereiche möglichst in einem passenden Lernblock wiederholen; bei Bedarf zusätzlich üben. Zeit separat bestätigen.",12,SUB);}
    private void launch(LernplanEngine.Kind k){if(!day.equals(LocalDate.now()))return;if(host.guided().hasPlan()){new AlertDialog.Builder(host).setTitle("Geführter Lernplan läuft").setMessage("Mit Weiterlernen setzt du den gespeicherten Block fort.").setPositiveButton("OK",null).show();return;}if(LernplanEngine.internal(k)){practice(k);return;}close();host.launchLernplan(k);}
    private void log(LernplanEngine.Kind k,int target){LocalDate d=day;String pre=prefix(d,k);LinearLayout view=new LinearLayout(host);view.setOrientation(LinearLayout.VERTICAL);view.setPadding(dp(20),dp(6),dp(20),dp(6));TextView msg=new TextView(host);msg.setText("Gesamte tatsächlich gelernte Minuten heute (nicht zusätzlich). Ziel: "+target+" min.");view.addView(msg);EditText min=new EditText(host);min.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);min.setText(String.valueOf(minutes(d,k)));view.addView(min);RadioGroup quality=new RadioGroup(host);String[] grades={"Schwer","Mittel","Einfach"};int saved=p.getInt(pre+"_grade",-1);for(int i=0;i<3;i++){RadioButton b=new RadioButton(host);b.setId(100+i);b.setText(grades[i]);quality.addView(b);if(saved==i)b.setChecked(true);}view.addView(quality);EditText note=new EditText(host);note.setHint("Fehler / Wörter / kurze Notiz (optional)");note.setText(p.getString(pre+"_note",""));view.addView(note);AlertDialog a=new AlertDialog.Builder(host).setTitle(k.title).setView(view).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();a.setOnShowListener(x->a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{int m;try{m=Integer.parseInt(min.getText().toString());}catch(Exception e){min.setError("Minuten eingeben");return;}if(m<0||m>1440){min.setError("0–1440");return;}int g=quality.getCheckedRadioButtonId()-100;if(g<0||g>2)g=-1;SharedPreferences.Editor ed=p.edit().putInt(pre+"_min",m).putInt(pre+"_grade",g).putString(pre+"_note",note.getText().toString().trim()).putBoolean("logged_"+d,true).putInt("hours_"+d,hours(d));if(g>=0&&m>0&&!d.isBefore(readDate(p.getString("rated_"+k.name(),null),LocalDate.MIN))){ed.putString("rated_"+k.name(),d.toString()).putString("due_"+k.name(),d.plusDays(g==0?1:g==1?3:7).toString());}ed.apply();a.dismiss();render();}));a.show();}
    private String cardKey(LernplanEngine.Kind k,int i){return "card_"+k.name()+"_"+i;}
    private int countDue(LernplanEngine.Kind k,LocalDate now){if(!LernplanEngine.internal(k))return 0;int count=0;int size=ExerciseTools.cards(host,k).length;for(int i=0;i<size;i++){String key=cardKey(k,i);if(!readDate(p.getString(key+"_due",null),now).isAfter(now))count++;}return count;}
    private int selectCard(LernplanEngine.Kind k,LocalDate today){String[][] a=ExerciseTools.cards(host,k);int best=-1;LocalDate bestDate=LocalDate.MAX;for(int i=0;i<a.length;i++){String raw=p.getString(cardKey(k,i)+"_due",null);if(raw==null)continue;LocalDate date=readDate(raw,today);if(!date.isAfter(today)&&date.isBefore(bestDate)){best=i;bestDate=date;}}if(best>=0)return best;for(int i=0;i<a.length;i++)if(!p.contains(cardKey(k,i)+"_due"))return i;return -1;}
    private void practice(LernplanEngine.Kind k){LocalDate today=LocalDate.now();String[][] cards=ExerciseTools.cards(host,k);int index=selectCard(k,today);boolean extra=index<0;if(extra){new AlertDialog.Builder(host).setTitle(k.title).setMessage("Alle fälligen Karten sind bearbeitet. Freies Wiederholen ist möglich, ohne den Wiederholungsplan zu ändern.").setPositiveButton("Freies Wiederholen",(d,w)->{int i=new Random().nextInt(cards.length);showCard(k,i,true);}).setNegativeButton("Zurück",null).show();return;}showCard(k,index,false);}
    private void showCard(LernplanEngine.Kind k,int index,boolean extra){String[] card=ExerciseTools.cards(host,k)[index];LinearLayout view=new LinearLayout(host);view.setOrientation(LinearLayout.VERTICAL);view.setPadding(dp(18),dp(8),dp(18),dp(10));view.setBackgroundColor(BG);text(view,extra?"Freies Wiederholen":"Karte "+(index+1)+" / "+ExerciseTools.cards(host,k).length,13,SUB);text(view,k==LernplanEngine.Kind.SENTENCE?"Bilde einen Satz.":k==LernplanEngine.Kind.WORDS?"Übersetze und bilde eigene Sätze.":"Löse die Aufgabe.",13,FG);TextView prompt=text(view,card[0],18,GOLD);prompt.setTypeface(null,Typeface.BOLD);FocusOptions.prompt(host,prompt,"Vollständige Aufgabe",3);if(k==LernplanEngine.Kind.WORDS){text(view,card[1].split("[.] ",2)[0],17,FG);Listening.examples(view,card[0]);}host.cardAudio(view,card[1]);DigitalAnswer answer=new DigitalAnswer(view,host,"Eigene Antwort auf Deutsch …",4);answer.bind(p,"digital_card_"+k.name()+"_"+DigitalAnswer.id(card[0]),true);answer.configure(card[0],card[1],0);TextView solution=text(view,"",17,FG);solution.setVisibility(View.GONE);LinearLayout marks=row(view);marks.setVisibility(View.GONE);ScrollView sc=new ScrollView(host);sc.addView(view);Dialog a=new Dialog(host,android.R.style.Theme_Material_NoActionBar);LinearLayout frame=new LinearLayout(host);frame.setOrientation(LinearLayout.VERTICAL);frame.setBackgroundColor(BG);frame.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(12),dp(10)+i.getSystemWindowInsetTop(),dp(12),dp(8)+i.getSystemWindowInsetBottom());return i;});frame.setFocusableInTouchMode(true);frame.requestFocus();sc.setFillViewport(true);LinearLayout top=row(frame);btn(top,"← "+k.title,a::dismiss,true,BLUE);LinearLayout options=new LinearLayout(host);options.setOrientation(LinearLayout.VERTICAL);options.setPadding(dp(12),0,dp(12),dp(8));OwnMaterials.button(top,host,host.learningRoute().name(),k.name());btn(top,"⚙ Aufgaben",()->FocusOptions.show(host,k.title+" · Aufgaben",options),true,BLUE);frame.addView(sc,new LinearLayout.LayoutParams(-1,0,1));a.setContentView(frame);Design.bind(a.getWindow());btn(options,"+ Eigene Aufgabe hinzufügen",()->ExerciseTools.add(host,host.learningRoute().name(),k.name(),()->{FocusOptions.close(options);a.dismiss();String[][] updated=ExerciseTools.cards(host,k);showCard(k,updated.length-1,true);}),false,BLUE);btn(options,"Aufgabe auswählen ▾",()->{String[][] updated=ExerciseTools.cards(host,k);String[] labels=new String[updated.length];int builtIn=LernplanMaterial.forKind(k,host.learningRoute()).length;for(int i=0;i<updated.length;i++)labels[i]=(i>=builtIn?"Eigene · ":"")+(i+1)+". "+updated[i][0];new AlertDialog.Builder(host).setTitle(k.title).setItems(labels,(d,w)->{FocusOptions.close(options);a.dismiss();showCard(k,w,true);}).setNegativeButton("Zurück",null).show();},false,BLUE);if(k==LernplanEngine.Kind.SENTENCE)btn(options,"Eigenen Satz mit AI / offline prüfen",()->SatzIntelligence.open(host,card[0]),false,BLUE);answer.retry(()->{solution.setVisibility(View.GONE);marks.setVisibility(View.GONE);sc.scrollTo(0,0);});Button reveal=btn(view,"Musterlösung anzeigen",()->{solution.setText("MUSTERLÖSUNG\n\n"+card[1]+"\n\nERKLÄRUNG / TRANSFER\n"+card[2]);solution.setVisibility(View.VISIBLE);answer.showFeedback();marks.setVisibility(View.VISIBLE);},false,BLUE);for(int g=0;g<3;g++){final int grade=g;btn(marks,gradeLabel(g),()->{if(!extra){String key=cardKey(k,index);int level=LernplanEngine.nextLevel(p.getInt(key+"_level",0),grade);LocalDate date=LocalDate.now();p.edit().putInt(key+"_level",level).putString(key+"_due",date.plusDays(LernplanEngine.delay(level)).toString()).putInt(key+"_attempts",p.getInt(key+"_attempts",0)+1).putInt("cards_"+date,p.getInt("cards_"+date,0)+1).apply();}StudyDayStats.record(host,k,0,-1);a.dismiss();render();if(!extra)practice(k);},true,g==2?GREEN:g==1?GOLD:0xff803f48);}a.show();Window window=a.getWindow();if(window!=null){window.setLayout(-1,-1);window.setStatusBarColor(BG);window.setNavigationBarColor(BG);window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}}
    void openFreeCard(LernplanEngine.Kind k){if(LernplanEngine.internal(k))practice(k);}
    void close(){if(!closed)dialog.dismiss();}
}
