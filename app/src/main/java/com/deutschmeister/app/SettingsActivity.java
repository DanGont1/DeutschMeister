package com.deutschmeister.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

/** User preferences. All controls and labels are German. */
public class SettingsActivity extends Activity {
    private final int BG=Color.rgb(12,23,43),GOLD=Color.rgb(255,198,69),CARD=Color.rgb(25,42,67);
    private SharedPreferences prefs;
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("deutschmeister_settings",MODE_PRIVATE);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        LinearLayout pane=new LinearLayout(this);pane.setOrientation(LinearLayout.VERTICAL);pane.setPadding(25,30,25,40);
        scroll.addView(pane);setContentView(scroll);
        text(pane,"⚙ Einstellungen",26,GOLD);
        toggle(pane,"🔊 Signaltöne (letzte 5 Sekunden)","sound",true);
        toggle(pane,"🗣 Lob und Hinweise vorlesen (deutsche Offline-Stimme)","voice",true);
        toggle(pane,"✨ Animationen und Sekundenbonus anzeigen","animations",true);
        text(pane,"Sprache für Erklärungen nach Fehlern",18,GOLD);
        text(pane,"Die Benutzeroberfläche bleibt immer Deutsch. Weitere Übersetzungspakete können offline ergänzt werden.",15,Color.LTGRAY);
        Spinner s=new Spinner(this);
        String[] names={"Deutsch (ohne Übersetzung)","Rumänisch (vollständig aus vorhandener Bibliothek)","English (Grundhinweise; Wörterbuch in Vorbereitung)"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);
        s.setAdapter(adapter);pane.addView(s);
        String language=prefs.getString("translation","de");s.setSelection("ro".equals(language)?1:"en".equals(language)?2:0);
        Button save=new Button(this);save.setText("✓ Speichern");save.setAllCaps(false);save.setTextColor(Color.WHITE);
        save.setBackgroundTintList(ColorStateList.valueOf(CARD));pane.addView(save);
        save.setOnClickListener(v->{prefs.edit().putString("translation",s.getSelectedItemPosition()==1?"ro":s.getSelectedItemPosition()==2?"en":"de").apply();finish();});
        Button back=new Button(this);back.setText("← Zurück");back.setAllCaps(false);pane.addView(back);back.setOnClickListener(v->finish());
    }
    private void text(LinearLayout p,String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(7,15,7,15);p.addView(t);}
    private void toggle(LinearLayout p,String title,String key,boolean def){
        CheckBox cb=new CheckBox(this);cb.setText(title);cb.setTextSize(17);cb.setTextColor(Color.WHITE);
        cb.setChecked(prefs.getBoolean(key,def));p.addView(cb);
        cb.setOnCheckedChangeListener((b,checked)->prefs.edit().putBoolean(key,checked).apply());
    }
}
