package com.deutschmeister.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import com.deutschmeister.core.JournalStore;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Private dated notebook and the restored library hub. Network calls are explicit. */
public final class JournalActivity extends Activity {
    private static final int BG=0xff121923, FG=0xfff0f3f8, GOLD=0xffffc76b, GREEN=0xff76dc93, RED=0xffff7979, PANEL=0xff263649;
    private static final int EXPORT=7210, IMPORT=7211;
    private JournalStore store; private LocalDate day=LocalDate.now(); private LinearLayout body; private TextView status; private EditText draft;
    private boolean library,busy; private String route=""; private int practiceIndex; private final Handler handler=new Handler(Looper.getMainLooper()); private Runnable pendingSave;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){super.onCreate(state);store=JournalStore.open(new File(getNoBackupFilesDir(),"dm_journal_v1.properties").toPath());route=getIntent().getStringExtra("route");if(route==null)route="";library=getIntent().getBooleanExtra("library",false);if(state!=null){try{day=LocalDate.parse(state.getString("date"));}catch(Exception ignored){}library=state.getBoolean("library",library);}render();}
    @Override protected void onSaveInstanceState(Bundle out){flush();out.putString("date",day.toString());out.putBoolean("library",library);super.onSaveInstanceState(out);}
    @Override protected void onPause(){flush();SatzIntelligence.onHostPause(this);super.onPause();}
    @Override protected void onDestroy(){flush();SatzIntelligence.onHostDestroy(this);super.onDestroy();}
    private void flush(){if(pendingSave!=null){handler.removeCallbacks(pendingSave);Runnable r=pendingSave;pendingSave=null;r.run();}}
    private void err(Exception e){if(status!=null)status.setText("Fehler: "+(e.getMessage()==null?"Speichern / Verbindung prüfen":e.getMessage()));}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(6),0,dp(6));body.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;}
    private Button btn(LinearLayout parent,String title,Runnable run,boolean weight){Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextColor(FG);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PANEL));LinearLayout.LayoutParams lp=weight?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(2),dp(2),dp(2));parent.addView(b,lp);b.setEnabled(!busy);b.setOnClickListener(v->run.run());return b;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);body.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;}
    private void init(){ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(16),dp(16),dp(24));sc.addView(body);setContentView(sc);draft=null;}
    private void navigate(LocalDate next){flush();day=next;render();}
    private void render(){if(isFinishing()||isDestroyed())return;flush();init();if(!route.isEmpty()){try{renderPractice();}catch(Exception e){text("Fehler: "+e.getMessage(),15,RED);}return;}LinearLayout bar=row();btn(bar,"← Start",this::finish,true);btn(bar,library?"Tagebuch":"Bibliothek",()->{library=!library;render();},true);text(library?"Satzbibliothek · Updates & Statistik":"Mein Lerntagebuch · KI-Sprachtrainer",25,GOLD).setTypeface(null,Typeface.BOLD);status=text(busy?"KI prüft … Zwischenergebnisse werden gespeichert.":"Lokal gespeichert · Online nur auf Wunsch",14,GREEN);try{if(library)renderLibrary();else renderDiary();}catch(Exception e){err(e);}}
    private void renderPractice()throws Exception{
        btn(body,"← Lernbereich",this::finish,false);text("Eigene KI-Sätze · Nachschreiben",24,GOLD);
        String[] levels=route.equals("A1_A2")?new String[]{"A1","A2"}:route.equals("B1_B2")?new String[]{"B1","B2"}:new String[]{"B2 Beruf","C1","C2"};List<String> rows=store.practiceTexts(levels,10000);
        if(rows.isEmpty()){text("Noch keine doppelt geprüften Sätze dieses Niveaus. Im Tagebuch oder in der Satzbibliothek prüfen lassen.",16,FG);return;}
        practiceIndex=Math.floorMod(practiceIndex,rows.size());String expected=rows.get(practiceIndex);text((practiceIndex+1)+" / "+rows.size()+" · "+String.join(" / ",levels),16,GOLD);TextView target=text(expected,21,FG);EditText input=new EditText(this);input.setTextColor(FG);input.setHint("Genau nachschreiben …");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);body.addView(input,new LinearLayout.LayoutParams(-1,-2));TextView mark=text("",14,GREEN);input.addTextChangedListener(watch(v->paint(target,mark,expected,v)));LinearLayout r=row();btn(r,"← Satz",()->{practiceIndex--;render();},true);btn(r,"Nächster Satz →",()->{practiceIndex++;render();},true);
    }
    private void renderDiary()throws Exception{
        LinearLayout dates=row();btn(dates,"◀",()->navigate(day.minusDays(1)),true);btn(dates,"Heute",()->navigate(LocalDate.now()),true);btn(dates,"▶",()->navigate(day.plusDays(1)),true);
        btn(body,day.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY)),()->new DatePickerDialog(this,(v,y,m,d)->navigate(LocalDate.of(y,m+1,d)),day.getYear(),day.getMonthValue()-1,day.getDayOfMonth()).show(),false);
        text("Schreibe frei auf Deutsch. Notizen und Original bleiben erhalten.",15,FG);draft=new EditText(this);draft.setTextColor(FG);draft.setHintTextColor(0xffaebdcc);draft.setHint("Heute habe ich …");draft.setGravity(Gravity.TOP);draft.setMinLines(7);draft.setMaxLines(15);draft.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);draft.setText(store.text(day));draft.setEnabled(!busy);body.addView(draft,new LinearLayout.LayoutParams(-1,-2));
        final LocalDate date=day;draft.addTextChangedListener(watch(typed->{if(pendingSave!=null)handler.removeCallbacks(pendingSave);pendingSave=()->{try{store.text(date,typed);status.setText("Entwurf lokal gespeichert");}catch(Exception e){err(e);}};handler.postDelayed(pendingSave,250);}));
        LinearLayout controls=row();btn(controls,"Speichern",()->{flush();status.setText("Tag gespeichert");},true);btn(controls,"Text überprüfen · KI",()->{flush();consent(false,false);},true);
        List<JournalStore.Review> reviews=store.reviews(day);int complete=0;for(JournalStore.Review r:reviews)if(r.complete())complete++;text(reviews.size()+" geprüft · "+complete+" nachgeschrieben · "+store.pending(day).size()+" offen",16,GOLD);
        for(JournalStore.Review r:reviews){text("Original: "+r.original,16,FG);if(!r.approved){text("Offen · "+r.explanation,15,GOLD);continue;}text("Korrektur · "+r.level+" (geschätzt)",15,GOLD);TextView target=text("",20,FG);EditText input=new EditText(this);input.setTextColor(FG);input.setHintTextColor(0xffaebdcc);input.setHint("Schreibe die Korrektur genau nach …");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);input.setText(r.typed);input.setEnabled(!busy);body.addView(input,new LinearLayout.LayoutParams(-1,-2));TextView mark=text("",13,GREEN);paint(target,mark,r.corrected,r.typed);input.addTextChangedListener(watch(value->{paint(target,mark,r.corrected,value);try{store.practice(date,r.original,value);}catch(Exception e){err(e);}}));text(r.explanation,14,FG);}
        if(reviews.stream().anyMatch(r->!r.approved))btn(body,"Offene KI-Entscheidungen erneut prüfen",()->consent(false,true),false);
        if(!busy)btn(body,"Tag speichern",()->{flush();status.setText("Alle Texte und Korrekturfortschritte lokal gespeichert.");},false);
    }
    private static TextWatcher watch(java.util.function.Consumer<String> action){return new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){action.accept(s.toString());}public void afterTextChanged(Editable s){}};}
    private void paint(TextView target,TextView mark,String expected,String typed){SpannableString s=new SpannableString(expected);int n=JournalStore.prefix(expected,typed);if(n>0)s.setSpan(new ForegroundColorSpan(GREEN),0,n,0);if(n<expected.length()&&typed.length()>n)s.setSpan(new ForegroundColorSpan(RED),n,n+1,0);target.setText(s);mark.setText(expected.equals(typed)?"✓ Genau nachgeschrieben · gespeichert":n+" / "+expected.length()+" Zeichen richtig"+(typed.length()>n?" · Fehler korrigieren":""));}
    private void renderLibrary()throws Exception{
        try(SatzCorpus db=new SatzCorpus(this)){text("Gesamte Satzbibliothek: "+db.stats(),17,GREEN);}
        Map<String,Integer> counts=store.counts();text("KI-Niveauindex · Schätzungen",19,GOLD);for(String level:JournalStore.LEVELS)btn(body,level+" · "+counts.get(level)+" Sätze",()->{try{List<String> values=store.library(level,200);new AlertDialog.Builder(this).setTitle(level+" · bis zu 200 Einträge").setMessage(values.isEmpty()?"Noch keine Einträge.":String.join("\n\n",values)).setPositiveButton("OK",null).show();}catch(Exception e){err(e);}},false);
        text("Fehlerprofil: "+store.errors(),15,FG);
        btn(body,"Bibliothek nach Niveau prüfen · nächste 5 Sätze",()->consent(true,false),false);
        btn(body,"Bibliothek online aktualisieren · B2 / C1",()->startActivity(new Intent(this,KnowledgeSyncActivity.class)),false);
        btn(body,"Offline-Lexikon · Wörter, Quellen & Bestand",()->startActivity(new Intent(this,LibraryInventoryActivity.class)),false);
        btn(body,"Eigene Wörter & Sätze",()->startActivity(new Intent(this,PersonalLibraryActivity.class)),false);
        btn(body,"KI-Chat & bisherige Satzbibliothek",()->SatzIntelligence.open(this,""),false);
        btn(body,"Audio & Vollbackup · bisherige Datensicherung",()->startActivity(new Intent(this,FullBackupActivity.class)),false);
        btn(body,"Journal + Niveauindex exportieren (privat)",()->pick(EXPORT),false);btn(body,"Journal + Niveauindex zusammenführen",()->pick(IMPORT),false);
        if(!store.conflicts().isEmpty())btn(body,"Konflikte aus Backup ansehen",()->{try{new AlertDialog.Builder(this).setTitle("Importierte Tagesentwürfe").setMessage(String.join("\n\n",store.conflicts())).setPositiveButton("OK",null).show();}catch(Exception e){err(e);}},false);
        btn(body,"Groq API-Schlüssel einstellen",()->keyDialog(null),false);
    }
    private void keyDialog(Runnable next){EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setHint("gsk_…");new AlertDialog.Builder(this).setTitle("Groq API-Schlüssel").setMessage("Der Schlüssel wird lokal verschlüsselt gespeichert, nie exportiert. Leer lassen und speichern zum Entfernen.").setView(input).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",(d,w)->{try{SatzKeyStore.save(this,input.getText().toString().trim());if(next!=null)next.run();}catch(Exception e){err(e);}}).show();}
    private void consent(boolean archive,boolean retry){if(busy)return;new AlertDialog.Builder(this).setTitle("Online-KI nutzen?").setMessage((archive?"Bis zu 5 Sätze aus der bestehenden Bibliothek":"Bis zu 5 neue oder ausgewählte offene Sätze dieses Tages")+" werden an Groq gesendet. Keine weiteren Tage, kein Chatverlauf. Nur Inhalte senden, die du weitergeben darfst. Zwei Modelle prüfen; CEFR bleibt eine Schätzung. Je nach API-Tarif können Kosten entstehen.").setNegativeButton("Abbrechen",null).setPositiveButton("Jetzt prüfen",(d,w)->runAI(archive,retry)).show();}
    private void runAI(boolean archive,boolean retry){if(busy)return;final String key;try{key=SatzKeyStore.load(this);}catch(Exception e){err(e);return;}if(key.isEmpty()){keyDialog(()->consent(archive,retry));return;}flush();busy=true;render();final LocalDate date=day;SatzCorpus.IO.execute(()->{int done=0;String msg="";try(SatzCorpus db=new SatzCorpus(this)){
        List<String> candidates=new ArrayList<>();if(archive){Set<String> seen=store.classifiedKeys();try(Cursor c=db.getReadableDatabase().rawQuery("SELECT content FROM sentences ORDER BY k",null)){while(c.moveToNext()&&candidates.size()<5){String s=c.getString(0);if(s.length()<=3000&&seen.add(JournalStore.key(s)))candidates.add(s);}}}else{if(retry){for(JournalStore.Review r:store.reviews(date))if(!r.approved)candidates.add(r.original);}else candidates.addAll(store.pending(date));}
        for(String s:candidates.subList(0,Math.min(5,candidates.size()))){JournalStore.Review r=JournalAI.check(key,s);if(archive){store.classify(s,r.approved&&r.corrected.equals(r.original)?r.level:"Offen",r.approved&&r.corrected.equals(r.original)?"KI geprüft · Altbibliothek":"Nicht freigegeben · Altbibliothek");}else{store.putReview(date,r);if(r.approved)db.ingestChecked(Collections.singletonList(new SatzCorpus.Source(r.corrected,"KI-Tagebuch · "+r.level,SatzCorpus.AI)));}done++;}msg=done+" Sätze verarbeitet. Weitere können separat geprüft werden.";
    }catch(Exception e){msg=done+" gespeichert · "+(e.getMessage()==null?"KI nicht verfügbar":e.getMessage());}final String result=msg;runOnUiThread(()->{busy=false;if(!isFinishing()&&!isDestroyed()){render();status.setText(result);}});});}
    private void pick(int code){Intent i=new Intent(code==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);i.setType(code==EXPORT?"application/octet-stream":"*/*");i.addCategory(Intent.CATEGORY_OPENABLE);if(code==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister-Journal.properties");startActivityForResult(i,code);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(SatzIntelligence.onVoiceResult(this,request,result,data))return;if(result!=RESULT_OK||data==null||data.getData()==null)return;try{flush();if(request==EXPORT){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Datei nicht verfügbar");store.exportTo(out);}status.setText("Private Sicherung exportiert.");}else if(request==IMPORT){int n;try(InputStream in=getContentResolver().openInputStream(data.getData())){if(in==null)throw new IOException("Datei nicht verfügbar");n=store.importFrom(in);}render();status.setText(n+" Felder ergänzt · bestehende Entwürfe behalten.");}}catch(Exception e){err(e);}}
}
