package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import java.io.InputStream;
import java.io.OutputStream;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.view.Gravity;
import android.app.TimePickerDialog;
import android.Manifest;
import android.os.Build;
import android.content.pm.PackageManager;
import android.widget.NumberPicker;
import android.widget.Toast;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

/** User preferences. All controls and labels are German. */
public class SettingsActivity extends Activity {
    private static final int EXPORT_CODE=791, IMPORT_CODE=792;
    private final int BG=Color.rgb(10,17,31),GOLD=Color.rgb(215,177,105),CARD=Color.rgb(29,43,63),BORDER=Color.rgb(74,95,120),WHITE=Color.rgb(239,243,249);
    private SharedPreferences prefs;
    private TextToSpeech previewTts;
    private Spinner voiceSpinner;
    private final ArrayList<String> voiceIds=new ArrayList<>();
    private final ArrayList<String> voiceLabels=new ArrayList<>();
    private android.widget.SeekBar speedBar,pitchBar;
    private LinearLayout notificationTimes;
    private int dailyTests;
    private final ArrayList<String> times=new ArrayList<>();
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int fill,int radius){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));d.setStroke(dp(1),BORDER);return d;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=getSharedPreferences("deutschmeister_settings",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
        LinearLayout pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(dp(20),dp(28),dp(20),dp(30));
        scroll.addView(pane);setContentView(scroll);
        text(pane,"⚙ Einstellungen",27,GOLD,true);
        Design.settings(this,pane);
        text(pane,"TRAININGSOPTIONEN",14,GOLD,true);
        toggle(pane,"🔔 Signaltöne in den letzten 5 Sekunden","sound",true);
        toggle(pane,"🗣 Deutsches Lob vorlesen (Offline-Stimme)","voice",true);
        toggle(pane,"✨ Animationen und Zeitbonus anzeigen","animations",true);
        text(pane,"ANTWORT-FEEDBACK",17,GOLD,true);
        toggle(pane,"🔊 Ton bei richtiger oder falscher Antwort","feedback_sound",true);
        toggle(pane,"📳 Bei Fehler kurz vibrieren","error_vibrate",true);
        toggle(pane,"↔ Bei Fehler leicht wackeln","error_animation",true);
        toneChoice(pane,"Erfolgston","success_tone");
        toneChoice(pane,"Fehlerton","error_tone");
        text(pane,"DEUTSCHE STIMME",17,GOLD,true);
        text(pane,"Wähle eine installierte Offline-Stimme. Nicht jedes Gerät bietet männliche Stimmen an.",15,WHITE,false);
        LinearLayout voiceCard=new LinearLayout(this);voiceCard.setOrientation(LinearLayout.VERTICAL);
        voiceCard.setPadding(dp(12),dp(10),dp(12),dp(10));voiceCard.setBackground(bg(CARD,12));
        LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(-1,-2);vp.setMargins(0,dp(8),0,dp(12));pane.addView(voiceCard,vp);
        voiceSpinner=new Spinner(this);voiceCard.addView(voiceSpinner,new LinearLayout.LayoutParams(-1,dp(58)));
        voiceLabels.add("Stimmen werden geladen …");voiceIds.add("");updateVoiceSpinner();
        text(pane,"Sprechtempo",15,WHITE,false);
        speedBar=new android.widget.SeekBar(this);speedBar.setMax(80);speedBar.setProgress(prefs.getInt("voice_speed",112)-70);
        speedBar.setProgressTintList(ColorStateList.valueOf(GOLD));pane.addView(speedBar);
        text(pane,"Tonhöhe",15,WHITE,false);
        pitchBar=new android.widget.SeekBar(this);pitchBar.setMax(80);pitchBar.setProgress(prefs.getInt("voice_pitch",105)-70);
        pitchBar.setProgressTintList(ColorStateList.valueOf(GOLD));pane.addView(pitchBar);
        Button manage=action("Stimmen verwalten · alle Übungen");pane.addView(manage);
        manage.setOnClickListener(v->Listening.manage(this,previewTts,()->{
            previewTts.shutdown();loadOfflineVoices();
        }));
        Button tempo=action("Sprechtempo · Lernmaterial und DW");pane.addView(tempo);
        tempo.setOnClickListener(v->Listening.tempo(this));
        Button testVoice=action("▶ Stimme testen");pane.addView(testVoice);
        testVoice.setOnClickListener(v->{saveVoicePreferences();playVoiceSample();});
        loadOfflineVoices();
        text(pane,"ÜBERSETZUNGSSPRACHE",17,GOLD,true);
        text(pane,"Nur Erklärungen und Korrekturen werden übersetzt. Das Training bleibt auf Deutsch.",15,WHITE,false);
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(12),dp(10),dp(12),dp(10));
        card.setBackground(bg(CARD,12));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);
        cp.setMargins(0,dp(12),0,dp(18));pane.addView(card,cp);
        Spinner spinner=new Spinner(this);spinner.setBackgroundTintList(null);
        String[] names={"Deutsch – ohne Übersetzung","Română – vorhandene Erklärungen","English – grundlegende Hinweise"};
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,names){
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=(TextView)super.getView(position,convertView,parent);t.setTextColor(WHITE);t.setTextSize(17);
                t.setPadding(dp(12),dp(15),dp(12),dp(15));return t;
            }
            @Override public View getDropDownView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=(TextView)super.getDropDownView(position,convertView,parent);
                t.setTextColor(WHITE);t.setTextSize(16);t.setBackgroundColor(CARD);
                t.setPadding(dp(16),dp(16),dp(16),dp(16));return t;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);card.addView(spinner,new LinearLayout.LayoutParams(-1,dp(62)));
        String lang=prefs.getString("translation","de");spinner.setSelection("ro".equals(lang)?1:"en".equals(lang)?2:0);
        text(pane,"DEUTSCH → RUMÄNISCH (OFFLINE)",17,GOLD,true);
        text(pane,"Einmal über WLAN Sprachpakete installieren; danach werden fehlende Übersetzungen nach der Antwort auf dem Gerät erstellt. Bereits geprüfte Übersetzungen haben Vorrang.",14,WHITE,false);
        final TextView modelStatus=text(pane,"Sprachpaketstatus wird geprüft …",14,WHITE,false);
        OfflineRomanianTranslator.status(this,message->modelStatus.setText(message));
        Button installModels=action("⬇ Übersetzer (DE → RO) über WLAN installieren");pane.addView(installModels);
        installModels.setOnClickListener(v->{
            modelStatus.setText("Sprachpaket wird über WLAN vorbereitet …");
            installModels.setEnabled(false);
            OfflineRomanianTranslator.install(this,message->{modelStatus.setText(message);installModels.setEnabled(true);});
        });
        Button testTranslate=action("▶ Offline-Übersetzung testen");pane.addView(testTranslate);
        testTranslate.setOnClickListener(v->{
            modelStatus.setText("Test: Ich lerne jeden Tag Deutsch.");
            OfflineRomanianTranslator.afterAnswer(this,"Ich lerne jeden Tag Deutsch.","",modelStatus);
        });
        text(pane,"Weitere Sprachen können später als Offline-Pakete ergänzt werden.",13,Color.rgb(174,189,206),false);
        buildTestSettings(pane);
        text(pane,"DATENSICHERUNG UND ANALYSE",18,GOLD,true);
        text(pane,"Sichere deine persönlichen Sätze, Lernstände, Wiederholungen und Einstellungen als lokale JSON-Datei. Kein Internet nötig.",14,WHITE,false);
        Button export=action("💾 Backup erstellen");pane.addView(export);export.setOnClickListener(v->createBackup());
        Button restore=action("📂 Backup wiederherstellen");pane.addView(restore);restore.setOnClickListener(v->chooseBackup());
        Button journal=action("🔎 Nicht erkannte Sätze • Prüfliste");pane.addView(journal);
        journal.setOnClickListener(v->{Intent i=new Intent(this,PersonalLibraryActivity.class);i.putExtra("show_review",true);startActivity(i);});
        Button save=action("✓ Einstellungen speichern");pane.addView(save);
        save.setOnClickListener(v->{prefs.edit().putString("translation",spinner.getSelectedItemPosition()==1?"ro":spinner.getSelectedItemPosition()==2?"en":"de").apply();saveVoicePreferences();NotificationScheduler.scheduleAll(this);finish();});
        Button back=action("← Zurück");pane.addView(back);back.setOnClickListener(v->finish());
    }
    private void toneChoice(LinearLayout pane,String title,String key){
        text(pane,title,15,WHITE,false);
        String[] options={"Dezent","Kurz und deutlich","Spielerisch"};
        Spinner selector=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,options){
            @Override public View getView(int position,View convert,android.view.ViewGroup parent){
                TextView t=(TextView)super.getView(position,convert,parent);t.setTextColor(WHITE);t.setPadding(dp(12),dp(8),dp(12),dp(8));return t;
            }
            @Override public View getDropDownView(int position,View convert,android.view.ViewGroup parent){
                TextView t=(TextView)super.getDropDownView(position,convert,parent);t.setTextColor(WHITE);t.setBackgroundColor(CARD);return t;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        selector.setAdapter(adapter);
        selector.setSelection(Math.max(0,Math.min(2,prefs.getInt(key,0))));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
            public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                prefs.edit().putInt(key,position).apply();
            }
        });
        pane.addView(selector,new LinearLayout.LayoutParams(-1,dp(48)));
        Button preview=action("▶ "+title+" anhören");
        pane.addView(preview);
        preview.setOnClickListener(v->{
            android.media.ToneGenerator tg=null;
            try{
                tg=new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC,50);
                int style=selector.getSelectedItemPosition();
                boolean good="success_tone".equals(key);
                int sound=good?
                    (style==1?android.media.ToneGenerator.TONE_PROP_ACK:style==2?android.media.ToneGenerator.TONE_DTMF_3:android.media.ToneGenerator.TONE_PROP_BEEP2):
                    (style==1?android.media.ToneGenerator.TONE_PROP_NACK:style==2?android.media.ToneGenerator.TONE_DTMF_0:android.media.ToneGenerator.TONE_PROP_BEEP);
                tg.startTone(sound,good?160:230);
                final android.media.ToneGenerator playing=tg;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(playing::release,350);
            }catch(Exception ignored){if(tg!=null)tg.release();}
        });
    }
    private void createBackup(){
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE,"DeutschMeister_Backup.json");
        startActivityForResult(intent,EXPORT_CODE);
    }
    private void chooseBackup(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");startActivityForResult(intent,IMPORT_CODE);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(request==EXPORT_CODE){
            try(OutputStream out=getContentResolver().openOutputStream(uri)){
                if(out==null)throw new Exception("Datei konnte nicht geöffnet werden");
                byte[] bytes=LocalBackup.exportData(this).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.write(bytes);out.flush();
                Toast.makeText(this,"Backup gespeichert ("+bytes.length+" Bytes).",Toast.LENGTH_LONG).show();
            }catch(Exception e){new AlertDialog.Builder(this).setTitle("Backup fehlgeschlagen").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
        }else if(request==IMPORT_CODE){
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new Exception("Datei konnte nicht gelesen werden");
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>12_000_000)throw new Exception("Backup ist zu groß");out.write(b,0,n);}
                final org.json.JSONObject json=new org.json.JSONObject(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
                LocalBackup.validate(json);
                new AlertDialog.Builder(this).setTitle("Backup wiederherstellen?")
                  .setMessage("Achtung: Bestehende persönliche Einträge und Lernstände werden durch die Daten aus dieser Datei ersetzt. Die App danach neu öffnen.")
                  .setNegativeButton("Abbrechen",null)
                  .setPositiveButton("Wiederherstellen",(d,w)->{
                      try{LocalBackup.restoreData(this,json);NotificationScheduler.scheduleAll(this);
                          Toast.makeText(this,"Wiederhergestellt. Bitte App neu starten.",Toast.LENGTH_LONG).show();finish();
                      }catch(Exception e){new AlertDialog.Builder(this).setTitle("Wiederherstellung fehlgeschlagen").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
                  }).show();
            }catch(Exception e){new AlertDialog.Builder(this).setTitle("Ungültiges Backup").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
        }
    }
    private void buildTestSettings(LinearLayout pane){
        text(pane,"TÄGLICHE TESTS",18,GOLD,true);
        text(pane,"4 Tests: Aufwärmen (5 Min.), A2–B1, B1–B2 und B2–C1 (je 20 Min.). Weitere Tests wiederholen gemischte Inhalte.",15,WHITE,false);
        dailyTests=Math.max(4,Math.min(8,prefs.getInt("daily_tests",4)));
        TextView amount=new TextView(this);amount.setTextColor(WHITE);amount.setTextSize(17);amount.setText("Tests pro Tag: "+dailyTests);pane.addView(amount);
        android.widget.SeekBar count=new android.widget.SeekBar(this);
        count.setMax(4);count.setProgress(dailyTests-4);count.setProgressTintList(ColorStateList.valueOf(GOLD));pane.addView(count);
        notificationTimes=new LinearLayout(this);notificationTimes.setOrientation(LinearLayout.VERTICAL);pane.addView(notificationTimes);
        count.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(android.widget.SeekBar b){}
            public void onStopTrackingTouch(android.widget.SeekBar b){}
            public void onProgressChanged(android.widget.SeekBar b,int v,boolean user){
                dailyTests=4+v;amount.setText("Tests pro Tag: "+dailyTests);
                prefs.edit().putInt("daily_tests",dailyTests).apply();renderNotificationTimes();
            }
        });
        toggle(pane,"🔔 Erinnerungen aktivieren","notifications",false);
        text(pane,"Die Erinnerungen funktionieren offline. Android kann die Zustellung wegen Energiesparfunktionen verzögern.",14,WHITE,false);
        Button permissions=action("🔔 Benachrichtigungen erlauben");pane.addView(permissions);
        permissions.setOnClickListener(v->{
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},55);
            else Toast.makeText(this,"Benachrichtigungen sind bereits erlaubt oder nicht erforderlich.",Toast.LENGTH_LONG).show();
        });
        renderNotificationTimes();
    }
    private String defaultTime(int i){
        String[] defaults={"09:00","12:00","16:00","20:00","21:00","21:30","22:00","22:30"};
        return defaults[Math.min(i,defaults.length-1)];
    }
    private void renderNotificationTimes(){
        if(notificationTimes==null)return;
        notificationTimes.removeAllViews();
        text(notificationTimes,"ERINNERUNGSZEITEN",16,GOLD,true);
        for(int i=0;i<dailyTests;i++){
            final int idx=i;
            String current=prefs.getString("notification_time_"+i,defaultTime(i));
            Button b=action("Test "+(i+1)+"    🕒 "+current);
            notificationTimes.addView(b);
            b.setOnClickListener(v->{
                String[] split=prefs.getString("notification_time_"+idx,defaultTime(idx)).split(":");
                int h=Integer.parseInt(split[0]),m=Integer.parseInt(split[1]);
                new TimePickerDialog(this,(view,hour,minute)->{
                    String time=String.format(Locale.GERMAN,"%02d:%02d",hour,minute);
                    prefs.edit().putString("notification_time_"+idx,time).apply();
                    b.setText("Test "+(idx+1)+"    🕒 "+time);
                    NotificationScheduler.scheduleAll(this);
                },h,m,true).show();
            });
        }
    }
    private void updateVoiceSpinner(){
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,voiceLabels){
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=(TextView)super.getView(position,convertView,parent);
                t.setTextColor(WHITE);t.setTextSize(15);t.setPadding(dp(10),dp(10),dp(10),dp(10));return t;
            }
            @Override public View getDropDownView(int position,View convertView,android.view.ViewGroup parent){
                TextView t=(TextView)super.getDropDownView(position,convertView,parent);
                t.setTextColor(WHITE);t.setBackgroundColor(CARD);t.setPadding(dp(12),dp(15),dp(12),dp(15));return t;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        voiceSpinner.setAdapter(adapter);
        String saved=prefs.getString("voice_name","");
        for(int i=0;i<voiceIds.size();i++)if(saved.equals(voiceIds.get(i))){voiceSpinner.setSelection(i);break;}
    }
    private void loadOfflineVoices(){
        previewTts=new TextToSpeech(this,status->{
            if(status!=TextToSpeech.SUCCESS || previewTts==null){
                voiceLabels.clear();voiceIds.clear();voiceLabels.add("Keine Sprach-Engine verfügbar");voiceIds.add("");updateVoiceSpinner();return;
            }
            previewTts.setLanguage(Locale.GERMAN);
            voiceIds.clear();voiceLabels.clear();
            voiceIds.add("");voiceLabels.add("Standardstimme (Deutsch)");
            ArrayList<Voice> available=new ArrayList<>();
            if(previewTts.getVoices()!=null)for(Voice v:previewTts.getVoices()){
                if(Listening.visible(this,v)&&v.getLocale()!=null && "de".equals(v.getLocale().getLanguage()) && !v.isNetworkConnectionRequired())available.add(v);
            }
            Collections.sort(available,(a,b)->a.getName().compareToIgnoreCase(b.getName()));
            for(Voice v:available){voiceIds.add(v.getName());voiceLabels.add(v.getName()+" · "+v.getLocale().toLanguageTag());}
            updateVoiceSpinner();
        });
    }
    private void saveVoicePreferences(){
        if(voiceSpinner==null)return;
        int idx=voiceSpinner.getSelectedItemPosition();
        String selected=idx>=0 && idx<voiceIds.size()?voiceIds.get(idx):"";
        prefs.edit().putString("voice_name",selected)
            .putInt("voice_speed",70+speedBar.getProgress())
            .putInt("voice_pitch",70+pitchBar.getProgress()).apply();
    }
    private void playVoiceSample(){
        if(previewTts==null){android.widget.Toast.makeText(this,"Keine Offline-Stimme verfügbar.",android.widget.Toast.LENGTH_SHORT).show();return;}
        previewTts.setLanguage(Locale.GERMAN);
        String selected=prefs.getString("voice_name","");
        if(!selected.isEmpty() && previewTts.getVoices()!=null){
            for(Voice v:previewTts.getVoices())if(selected.equals(v.getName()) && !v.isNetworkConnectionRequired()){
                previewTts.setVoice(v);break;
            }
        }
        previewTts.setSpeechRate(prefs.getInt("voice_speed",112)/100f);
        previewTts.setPitch(prefs.getInt("voice_pitch",105)/100f);
        previewTts.speak("Super! Das hast du großartig gemacht! Weiter so!",TextToSpeech.QUEUE_FLUSH,null,"voice_preview");
    }
    @Override protected void onDestroy(){
        if(previewTts!=null){previewTts.stop();previewTts.shutdown();previewTts=null;}
        super.onDestroy();
    }
    private Button action(String title){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(WHITE);b.setTextSize(16);
        b.setBackgroundTintList(null);b.setBackground(bg(CARD,12));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(51));p.setMargins(0,dp(7),0,dp(7));
        b.setLayoutParams(p);return b;
    }
    private TextView text(LinearLayout p,String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(4),dp(11),dp(4),dp(11));if(bold)t.setTypeface(null,Typeface.BOLD);p.addView(t);return t;
    }
    private void toggle(LinearLayout p,String title,String key,boolean def){
        CheckBox cb=new CheckBox(this);cb.setText(title);cb.setTextSize(16);cb.setTextColor(WHITE);
        cb.setButtonTintList(ColorStateList.valueOf(GOLD));cb.setPadding(dp(4),dp(10),dp(4),dp(10));
        cb.setChecked(prefs.getBoolean(key,def));p.addView(cb);
        cb.setOnCheckedChangeListener((button,checked)->{
            prefs.edit().putBoolean(key,checked).apply();
            if("notifications".equals(key))NotificationScheduler.scheduleAll(this);
        });
    }
}
