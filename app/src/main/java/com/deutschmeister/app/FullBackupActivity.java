package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Existing backup entry point; now supports portable learning libraries and full ZIP snapshots. */
public final class FullBackupActivity extends Activity {
    private static final int EXPORT_FULL=9401, IMPORT_LEGACY=9402, EXPORT_MATERIALS=9403, IMPORT_MATERIALS=9404, IMPORT_FULL=9405;
    private final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105),WHITE=Color.rgb(239,243,249);
    private final ArrayList<Button> controls=new ArrayList<>();private TextView status;private boolean busy;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button button(LinearLayout root,String title,android.view.View.OnClickListener l){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(17);b.setTextColor(WHITE);
        GradientDrawable bg=new GradientDrawable();bg.setColor(CARD);bg.setCornerRadius(dp(13));bg.setStroke(dp(1),Color.rgb(74,95,120));b.setBackground(bg);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);b.setMinHeight(dp(56));p.setMargins(0,dp(6),0,dp(6));root.addView(b,p);controls.add(b);b.setOnClickListener(v->{if(!busy)l.onClick(v);});return b;
    }
    private TextView label(LinearLayout root,String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(7),0,dp(9));root.addView(t);return t;}
    @Override public void onCreate(Bundle state){super.onCreate(state);
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);
        LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(20),dp(22),dp(20),dp(28));sc.addView(p);setContentView(sc);
        label(p,"DEUTSCHMEISTER",21,GOLD);label(p,"Bibliothek & Datensicherung",25,WHITE);
        label(p,"1 · Lernbibliothek teilen",20,GOLD);
        label(p,"Audio, Hörtexte, Synchronisierungen, Satzbibliothek mit Prüfstatus, eigene Materialien, Lexikon und installiertes Vosk-Modell. Keine Chatprotokolle, Lernstände oder API-Schlüssel. Nur berechtigte Materialien teilen; eigene Sätze können persönliche Angaben enthalten.",15,WHITE);
        button(p,"📦 Lernbibliothek exportieren",v->new AlertDialog.Builder(this).setTitle("Lernbibliothek teilen?").setMessage("Prüfe eigene Sätze und die Nutzungsrechte der Audio- und Textmaterialien. Die ZIP-Datei ist nicht verschlüsselt.").setPositiveButton("Exportieren",(d,w)->pick(EXPORT_MATERIALS)).setNegativeButton("Abbrechen",null).show());
        button(p,"➕ Lernbibliothek importieren / zusammenführen",v->new AlertDialog.Builder(this).setTitle("Lernbibliothek zusammenführen?").setMessage("Nur Archive aus vertrauenswürdigen Quellen importieren. Der gespeicherte Prüfstatus wird übernommen, nicht erneut durch AI geprüft. Eigene Lernstände und Chats bleiben erhalten.").setPositiveButton("Datei wählen",(d,w)->pick(IMPORT_MATERIALS)).setNegativeButton("Abbrechen",null).show());
        label(p,"2 · Persönliche Datensicherung",20,GOLD);
        label(p,"Zusätzlich Chat, Korrekturarchiv, Lernfortschritt und Einstellungen. Der API-Schlüssel wird nie exportiert. Sichere die ZIP außerhalb der App; sie enthält private Daten und ist nicht verschlüsselt.",15,WHITE);
        button(p,"💾 Vollbackup exportieren",v->pick(EXPORT_FULL));
        button(p,"📂 Vollbackup wiederherstellen",v->new AlertDialog.Builder(this).setTitle("Persönliches Backup wiederherstellen?").setMessage("Ersetzt Audio, Satzbibliothek, Chat und gespeicherte Lernstände durch den Stand des Backups. Erstelle vorher eine externe Sicherung der aktuellen Daten. Genügend freien Speicher bereithalten; nach dem Import die App neu starten.").setPositiveButton("Datei wählen",(d,w)->pick(IMPORT_FULL)).setNegativeButton("Abbrechen",null).show());
        button(p,"Älteres JSON-Vollbackup importieren",v->new AlertDialog.Builder(this).setTitle("Altes Backup importieren?").setMessage("Ersetzt die im alten JSON enthaltenen persönlichen Daten. Audio und die neue AI-Satzbibliothek werden nicht wiederhergestellt.").setPositiveButton("Datei wählen",(d,w)->pick(IMPORT_LEGACY)).setNegativeButton("Abbrechen",null).show());
        status=label(p,"Bereit. Große Audioarchive können mehrere hundert MB belegen. Während des Transfers diese Seite geöffnet lassen.",14,GOLD);
        button(p,"← Zurück",v->finish());
    }
    private void pick(int request){boolean export=request==EXPORT_FULL||request==EXPORT_MATERIALS;Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(export?"application/zip":request==IMPORT_LEGACY?"application/json":"*/*");if(export)i.putExtra(Intent.EXTRA_TITLE,request==EXPORT_FULL?"DeutschMeister_Vollbackup.zip":"DeutschMeister_Lernbibliothek.zip");try{startActivityForResult(i,request);}catch(Exception e){error("Dateiauswahl fehlgeschlagen",e.getMessage());}}
    private void error(String title,String message){if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle(title).setMessage(message==null?"Unbekannter Fehler":message).setPositiveButton("OK",null).show();}
    private void working(boolean b,String message){busy=b;for(Button v:controls)v.setEnabled(!b);status.setText(message);}
    @Override public void onBackPressed(){if(busy){Toast.makeText(this,"Transfer läuft. Bitte nicht schließen.",Toast.LENGTH_SHORT).show();return;}super.onBackPressed();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(busy||result!=RESULT_OK||data==null||data.getData()==null||request<EXPORT_FULL||request>IMPORT_FULL)return;
        Uri uri=data.getData();boolean export=request==EXPORT_FULL||request==EXPORT_MATERIALS;working(true,export?"ZIP wird geschrieben …":"Archiv wird geprüft …");
        SatzCorpus.IO.execute(()->{String msg;boolean ok=false;try{
            synchronized(KnowledgeSyncEngine.class){
                if(export){FullTransfer.exportTo(getApplicationContext(),uri,request==EXPORT_FULL);msg="Export abgeschlossen. Datei außerhalb der App aufbewahren.";}
                else if(request==IMPORT_LEGACY){try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Datei nicht lesbar");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>90_000_000)throw new IOException("Backup zu groß");out.write(b,0,n);}JSONObject root=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));LocalBackup.validate(root);LocalBackup.restoreData(getApplicationContext(),root);}msg="Altes Backup wiederhergestellt. App neu starten.";}
                else msg=FullTransfer.importFrom(getApplicationContext(),uri,request==IMPORT_FULL);
            }
            if(request==IMPORT_FULL||request==IMPORT_LEGACY){try{NotificationScheduler.scheduleAll(this);}catch(Exception ignored){}}ok=true;
        }catch(Exception e){android.util.Log.w("FullTransfer","Transfer failed",e);msg=(e.getMessage()==null?"Transfer fehlgeschlagen":e.getMessage())+(export?". Unvollständige Exportdatei nicht verwenden.":request==IMPORT_MATERIALS?". Bereits zusammengeführte Einträge können erhalten bleiben; erneut importieren ist möglich.":"");}
            final String message=msg;final boolean success=ok;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;working(false,message);if(success)new AlertDialog.Builder(this).setTitle(export?"Export abgeschlossen":"Import abgeschlossen").setMessage(message).setPositiveButton("OK",null).show();else error("Transfer fehlgeschlagen",message);});
        });
    }
}
