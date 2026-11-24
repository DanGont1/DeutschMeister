package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** One full backup for user progress, online lexicon, settings and shipped grammar snapshots. */
public final class FullBackupActivity extends Activity {
    private static final int EXPORT=9401, IMPORT=9402;
    private final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105),WHITE=Color.rgb(239,243,249);
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button button(LinearLayout root,String title,android.view.View.OnClickListener l){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextSize(17);b.setTextColor(WHITE);
        GradientDrawable bg=new GradientDrawable();bg.setColor(CARD);bg.setCornerRadius(dp(13));bg.setStroke(dp(1),Color.rgb(74,95,120));b.setBackground(bg);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(56));p.setMargins(0,dp(9),0,dp(9));root.addView(b,p);b.setOnClickListener(l);return b;
    }
    private void label(LinearLayout root,String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(10),0,dp(13));root.addView(t);}
    @Override public void onCreate(Bundle state){super.onCreate(state);
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);
        LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(20),dp(24),dp(20),dp(35));sc.addView(p);setContentView(sc);
        label(p,"DEUTSCHMEISTER",23,GOLD);
        label(p,"💾 Vollständige Datensicherung",24,WHITE);
        label(p,"Eine Datei für persönliche Sätze, Lernfortschritt, Einstellungen, heruntergeladenes Lexikon und Grammatik-Snapshots. Funktioniert offline.",16,WHITE);
        button(p,"💾 Alles exportieren",v->exportFile());
        button(p,"📂 Alles importieren",v->importFile());
        label(p,"Die mitgelieferten Grammatik-Dateien werden archiviert, aber bei einer Wiederherstellung nicht über die APK-Version geschrieben. Neue App-Versionen bringen ihre eigenen Grammatik-Dateien mit.",14,GOLD);
        label(p,"Wichtig: Speichere die Exportdatei außerhalb der App (Downloads, Laptop oder externe Festplatte). Vor dem Import wird eine lokale Sicherheitskopie angelegt. Eine Deinstallation kann alle internen Daten löschen.",14,WHITE);
        button(p,"← Zurück",v->finish());
    }
    private void exportFile(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister_Vollbackup.json");startActivityForResult(i,EXPORT);
    }
    private void importFile(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");startActivityForResult(i,IMPORT);}
    private void error(String title,Exception e){new AlertDialog.Builder(this).setTitle(title).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(request==EXPORT){
            try(OutputStream stream=getContentResolver().openOutputStream(uri)){
                if(stream==null)throw new Exception("Datei kann nicht geöffnet werden");
                byte[] bytes=LocalBackup.exportData(this).toString().getBytes(StandardCharsets.UTF_8);
                stream.write(bytes);stream.flush();Toast.makeText(this,"Vollbackup exportiert: "+bytes.length+" Bytes",Toast.LENGTH_LONG).show();
            }catch(Exception e){error("Export fehlgeschlagen",e);}
        }else if(request==IMPORT){
            try(InputStream stream=getContentResolver().openInputStream(uri)){
                if(stream==null)throw new Exception("Datei nicht lesbar");
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
                while((n=stream.read(buf))!=-1){if(out.size()+n>90_000_000)throw new Exception("Backup ist zu groß");out.write(buf,0,n);}
                final JSONObject backup=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
                LocalBackup.validate(backup);
                new AlertDialog.Builder(this).setTitle("Vollbackup wiederherstellen?")
                    .setMessage("Bestehende persönliche Daten und Lernstände werden durch die Sicherung ersetzt. Dein Lexikon wird aus der Sicherung wiederhergestellt. Danach App neu starten.")
                    .setNegativeButton("Abbrechen",null)
                    .setPositiveButton("Wiederherstellen",(dialog,which)->{
                        try{LocalBackup.restoreData(this,backup);NotificationScheduler.scheduleAll(this);
                            Toast.makeText(this,"Wiederhergestellt. App bitte neu starten.",Toast.LENGTH_LONG).show();finish();
                        }catch(Exception e){error("Import fehlgeschlagen",e);}
                    }).show();
            }catch(Exception e){error("Ungültiges Backup",e);}
        }
    }
}
