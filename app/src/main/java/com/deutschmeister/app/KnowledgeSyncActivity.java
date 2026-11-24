package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Single-screen offline cache, progress, source attribution and training links. */
public final class KnowledgeSyncActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105),
        WHITE=Color.rgb(239,243,249),MUTED=Color.rgb(174,189,206),GREEN=Color.rgb(113,204,167);
    private LinearLayout pane;
    private TextView status;
    private boolean showAll=false;
    private static final int EXPORT=3101,IMPORT=3102;
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable panel(){GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(12));return d;}
    @Override public void onCreate(Bundle saved){super.onCreate(saved);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);render();KnowledgeSyncScheduler.schedule(this);
        KnowledgeSyncEngine.run(this,false,message->{if(!isFinishing()){render();status.setText(message);}});}
    private TextView text(String value,int sp,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(sp);
        t.setPadding(dp(8),dp(9),dp(8),dp(9));pane.addView(t);return t;
    }
    private Button button(String caption,View.OnClickListener click){
        Button b=new Button(this);b.setText(caption);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(16);
        b.setBackgroundTintList(null);b.setBackground(panel());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));lp.setMargins(0,dp(6),0,dp(6));pane.addView(b,lp);b.setOnClickListener(click);return b;
    }
    private void render(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(BG);
        pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(dp(18),dp(48),dp(18),dp(36));scroll.addView(pane);setContentView(scroll);
        TextView title=text("DEUTSCHMEISTER",20,GOLD);title.setTypeface(null,Typeface.BOLD);
        text("📚 Bibliothek-Updates",24,WHITE).setTypeface(null,Typeface.BOLD);
        text("Online ergänzen · offline nutzen. Das ist ein Lexikon-Cache, kein automatisch geprüfter Grammatiklehrer.",15,MUTED);
        JSONObject db=KnowledgeSyncEngine.snapshot(this);JSONArray arr=db.optJSONArray("entries");int total=arr==null?0:arr.length();
        String last=db.optString("last_run","Noch keine Aktualisierung");
        text("Gespeichert offline: "+total+" Wörter / Lexik-Einträge",19,GREEN);
        JSONObject levels=db.optJSONObject("last_by_level");
        if(levels!=null)text("Letztes Update: B2 +"+levels.optInt("B2")+" · C1 +"+levels.optInt("C1"),16,GOLD);
        text("Ziel: bis zu 25 B2-Beruf + 25 C1 täglich. Tatsächliche Ergebnisse hängen von Quelle und Kandidaten ab.",13,MUTED);
        text("Letzte Prüfung: "+last+"\nNeu beim letzten Lauf: "+db.optInt("last_added",0)+
             " · Geprüft: "+db.optInt("last_tried",0)+" · Fehler: "+db.optInt("last_failed",0),15,MUTED);
        if(!db.optString("last_topics","").isEmpty())text("Neu: "+db.optString("last_topics"),15,GOLD);
        status=text("Die Aktualisierung benötigt eine Internetverbindung.",14,MUTED);
        button("🔄 Heute prüfen / fortsetzen",v->fetch());
        button("📊 Bibliotheksbestand & Tagesbericht",v->startActivity(new Intent(this,LibraryInventoryActivity.class)));
        button("🧩 Offline-Wortschatztraining",v->startActivity(new Intent(this,OfflineLexiconTrainingActivity.class)));
        CheckBox enabled=new CheckBox(this);enabled.setText("Tägliche Updates aktivieren");enabled.setTextColor(WHITE);
        enabled.setChecked(KnowledgeSyncEngine.options(this).getBoolean("enabled",true));pane.addView(enabled);
        enabled.setOnCheckedChangeListener((b,on)->{
            KnowledgeSyncEngine.options(this).edit().putBoolean("enabled",on).apply();KnowledgeSyncScheduler.schedule(this);
        });
        CheckBox wifi=new CheckBox(this);wifi.setText("Nur über WLAN ohne Datenlimit");wifi.setTextColor(WHITE);
        wifi.setChecked(KnowledgeSyncEngine.options(this).getBoolean("wifi_only",true));pane.addView(wifi);
        wifi.setOnCheckedChangeListener((b,on)->{
            KnowledgeSyncEngine.options(this).edit().putBoolean("wifi_only",on).apply();KnowledgeSyncScheduler.schedule(this);
        });
        text("QUELLEN UND SICHERHEIT",15,GOLD).setTypeface(null,Typeface.BOLD);
        text("Quelle: de.wiktionary.org · CC BY-SA. Autorinnen und Autoren: Versionsgeschichte der verlinkten Artikel. "+
             "Nur Wörter aus der mitgelieferten Lernliste werden nachgeschlagen. Persönliche Sätze werden NICHT an die Quelle gesendet. "+
             "Die CEFR-Angabe bezeichnet das Niveau des hinterlegten Übungssatzes, nicht automatisch das Niveau des Wortes.",13,MUTED);
        button("💾 Lexikon exportieren",v->{
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,"DeutschMeister_Wissensbibliothek.json");
            startActivityForResult(intent,EXPORT);
        });
        button("📂 Lexikon importieren / zusammenführen",v->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");startActivityForResult(intent,IMPORT);
        });
        button(showAll?"Weniger anzeigen":"📖 Gespeicherte Einträge anzeigen",v->{showAll=!showAll;render();});
        if(showAll&&arr!=null){
            int shown=Math.min(total,60);
            for(int i=total-1;i>=Math.max(0,total-shown);i--){
                JSONObject e=arr.optJSONObject(i);if(e==null)continue;
                text(e.optString("term")+" · Beispielniveau "+e.optString("level")+" · "+e.optString("wortart","Wort"),17,GOLD);
                if(!e.optString("kurzbedeutung","").isEmpty())text(e.optString("kurzbedeutung"),14,MUTED);
                text("Beispiel: "+e.optString("example")+"\nRO: "+e.optString("translation"),15,WHITE);
                final String id=e.optString("lesson_id");
                button("✍ Beispielsatz üben",v->{
                    Intent intent=new Intent(this,LearningActivity.class);
                    intent.putExtra("practice_card_id",id);startActivity(intent);
                });
                final String url=e.optString("source_url");
                if(url.startsWith("https://de.wiktionary.org/"))button("🔗 Quelle / Mitwirkende",v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))));
            }
        }
        button("← Zurück",v->finish());
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{
            if(request==EXPORT){
                try(java.io.OutputStream stream=getContentResolver().openOutputStream(uri)){
                    if(stream==null)throw new Exception("Datei nicht beschreibbar");
                    KnowledgeSyncEngine.exportKnowledge(this,stream);
                }
                new AlertDialog.Builder(this).setMessage("Lexikon erfolgreich exportiert.").setPositiveButton("OK",null).show();
            }else if(request==IMPORT){
                try(java.io.InputStream stream=getContentResolver().openInputStream(uri)){
                    if(stream==null)throw new Exception("Datei kann nicht gelesen werden");
                    int added=KnowledgeSyncEngine.importKnowledge(this,stream);
                    render();new AlertDialog.Builder(this).setMessage(added+" neue Einträge zusammengeführt.").setPositiveButton("OK",null).show();
                }
            }
        }catch(Exception ex){new AlertDialog.Builder(this).setTitle("Fehler").setMessage(ex.getMessage()).setPositiveButton("OK",null).show();}
    }
    private void fetch(){
        status.setText("Online-Prüfung läuft …");
        KnowledgeSyncEngine.run(this,true,message->{if(isFinishing()||isDestroyed())return;render();status.setText(message);});
    }
}
