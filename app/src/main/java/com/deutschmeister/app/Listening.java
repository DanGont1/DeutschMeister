package com.deutschmeister.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.*;
import android.widget.*;
import java.util.*;

final class Listening {
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("dm_listening",0);
    }
    static boolean visible(Context c,Voice v){
        return !prefs(c).getBoolean("hidden_"+v.getName(),false);
    }
    private static List<Voice> installed(TextToSpeech t){
        List<Voice> list=new ArrayList<>();
        Set<Voice> all=t==null?null:t.getVoices();
        if(all!=null)for(Voice v:all){
            if("de".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()
                &&(v.getFeatures()==null||!v.getFeatures().contains("notInstalled")))list.add(v);
        }
        list.sort(Comparator.comparingInt(Voice::getQuality).reversed().thenComparing(Voice::getName));
        return list;
    }
    static Voice next(Context c,List<Voice> voices){
        SharedPreferences p=prefs(c);
        Set<String> marked=p.getStringSet("marked",Collections.emptySet());
        List<Voice> allowed=new ArrayList<>();
        for(Voice v:voices)if(v!=null&&!v.isNetworkConnectionRequired()&&visible(c,v))allowed.add(v);
        if(allowed.isEmpty())return null;
        List<Voice> picks=new ArrayList<>();
        for(Voice v:allowed)if(marked.contains(v.getName()))picks.add(v);
        if(picks.isEmpty())picks=allowed;
        int idx=p.getInt("index",0)%picks.size();
        p.edit().putInt("index",(idx+1)%picks.size()).apply();
        return picks.get(idx);
    }
    static boolean apply(Context c,TextToSpeech t){
        if(t==null)return false;
        Voice v=next(c,installed(t));
        return v!=null&&t.setVoice(v)==TextToSpeech.SUCCESS&&t.setSpeechRate(speed(c))==TextToSpeech.SUCCESS;
    }
    static float speed(Context c){return prefs(c).getFloat("speed",.9f);}
    static void tempo(Context c){
        String[] labels=new String[31];
        for(int i=0;i<labels.length;i++)labels[i]=String.format(Locale.GERMANY,"%.2f×",.5+i*.05);
        new AlertDialog.Builder(c).setTitle("Sprechtempo").setSingleChoiceItems(labels,
            Math.round(speed(c)*20)-10,(d,i)->{prefs(c).edit().putFloat("speed",(i+10)/20f).apply();d.dismiss();})
            .setNegativeButton("Zurück",null).show();
    }
    static void manage(Context c,TextToSpeech t,Runnable refresh){
        List<Voice> voices=installed(t);
        if(voices.isEmpty()){Toast.makeText(c,"Keine deutsche Offline-Stimme bereit.",Toast.LENGTH_SHORT).show();return;}
        SharedPreferences p=prefs(c);
        Set<String> marked=new HashSet<>(p.getStringSet("marked",Collections.emptySet()));
        LinearLayout body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(c);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(c).setTitle("Meine Stimmen · Offline")
            .setView(scroll).setPositiveButton("Fertig",null).create();
        TextView hint=new TextView(c);
        hint.setText("Automatisch wechselt zwischen markierten Stimmen. Ohne Häkchen sind alle sichtbaren Stimmen aktiv.");
        body.addView(hint);
        Switch removed=new Switch(c);removed.setText("Entfernte Stimmen anzeigen");body.addView(removed);
        List<LinearLayout> rows=new ArrayList<>();
        for(Voice v:voices){
            String name=v.getName();
            LinearLayout row=new LinearLayout(c);rows.add(row);body.addView(row);
            CheckBox check=new CheckBox(c);check.setText(name);check.setChecked(marked.contains(name));
            check.setOnCheckedChangeListener((b,on)->{
                if(on)marked.add(name);else marked.remove(name);
                p.edit().putStringSet("marked",new HashSet<>(marked)).putInt("index",0).apply();
            });
            row.addView(check,new LinearLayout.LayoutParams(0,-2,1));
            Button sample=new Button(c);sample.setText("▶");sample.setMinWidth(0);sample.setMinimumWidth(0);row.addView(sample);
            sample.setOnClickListener(b->{
                if(t.setVoice(v)==TextToSpeech.SUCCESS){
                    t.setSpeechRate(speed(c));
                    t.speak("Guten Tag, wie kann ich Ihnen helfen?",TextToSpeech.QUEUE_FLUSH,null,"dm_sample");
                }
            });
            Button hide=new Button(c);hide.setMinWidth(0);hide.setMinimumWidth(0);row.addView(hide);
            Runnable update=()->{
                boolean shown=visible(c,v);
                row.setVisibility(shown!=removed.isChecked()?0:8);
                check.setEnabled(shown);sample.setEnabled(shown);
                hide.setText(shown?"×":"Zurück");
                hide.setContentDescription(shown?"Stimme entfernen":"Wiederherstellen");
            };
            hide.setOnClickListener(b->{
                boolean hiding=visible(c,v);
                if(hiding&&voices.stream().filter(x->visible(c,x)).count()==1){
                    Toast.makeText(c,"Eine Stimme muss bleiben.",Toast.LENGTH_SHORT).show();return;
                }
                check.setChecked(false);
                p.edit().putBoolean("hidden_"+name,hiding).apply();update.run();
            });
            row.setTag(update);update.run();
        }
        removed.setOnCheckedChangeListener((b,on)->{for(LinearLayout row:rows)((Runnable)row.getTag()).run();});
        dialog.setOnDismissListener(d->{t.stop();refresh.run();});
        dialog.show();
    }
    static void examples(LinearLayout parent,String word){
        Context c=parent.getContext();
        String key="examples_"+word.trim();
        EditText field=new EditText(c);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        FocusOptions.editor(field,1);
        field.setTextColor(0xfff1f5ff);field.setHintTextColor(0xffb3c5da);
        field.setHint("Meine Beispielsätze · ein Satz pro Zeile");
        field.setText(prefs(c).getString(key,""));
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){prefs(c).edit().putString(key,s.toString()).apply();}
        });
        parent.addView(field,new LinearLayout.LayoutParams(-1,-2));
    }
}
