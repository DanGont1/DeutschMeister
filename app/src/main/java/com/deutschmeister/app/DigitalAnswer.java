package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.Button;
import android.app.Activity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** An editable local draft. Binding never writes another exercise's answer. */
final class DigitalAnswer {
    private final EditText input;
    private final TextView count,feedback;
    private final Button check,ai;
    private String task="",expected="";private int mode,revision;
    private SharedPreferences prefs;
    private String key="";
    private boolean loading;
    DigitalAnswer(LinearLayout parent,Context context,String hint,int lines){
        input=new EditText(context);input.setTextColor(0xfff0f3f8);input.setHintTextColor(0xffaebdcc);input.setTextSize(17);input.setGravity(Gravity.TOP);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(hint);input.setMinLines(lines);input.setMaxLines(8);parent.addView(input,new LinearLayout.LayoutParams(-1,-2));
        count=new TextView(context);count.setTextColor(0xffaebdcc);parent.addView(count,new LinearLayout.LayoutParams(-1,-2));
        feedback=new TextView(context);feedback.setTextSize(16);parent.addView(feedback);
        check=new Button(context);check.setAllCaps(false);check.setText("Antwort prüfen");parent.addView(check);check.setVisibility(android.view.View.GONE);
        ai=new Button(context);ai.setAllCaps(false);ai.setText("Freie Antwort mit KI prüfen");parent.addView(ai);ai.setVisibility(android.view.View.GONE);
        check.setOnClickListener(v->showFeedback());ai.setOnClickListener(v->{int savedRevision=revision;if(context instanceof Activity)ExerciseTools.review((Activity)context,task,expected,value(),feedback,()->savedRevision==revision?value():"");});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(!loading&&prefs!=null&&!key.isEmpty()){prefs.edit().putString(key,s.toString()).apply();refresh();feedback.setText("");}}public void afterTextChanged(Editable s){}});
        refresh();
    }
    void bind(SharedPreferences store,String next,boolean reload){
        if(!reload&&prefs==store&&key.equals(next))return;prefs=store;key=next;revision++;loading=true;input.setText(store.getString(next,""));loading=false;refresh();feedback.setText("");
    }
    String value(){return input.getText().toString();}
    /** mode 0 open answer, 1 exact dictation, 2 spelled name, 3 phone digits. */
    void configure(String prompt,String reference,int evaluationMode){if(!task.equals(prompt)||!expected.equals(reference)||mode!=evaluationMode){feedback.setText("");revision++;}task=prompt;expected=reference;mode=evaluationMode;check.setVisibility(android.view.View.VISIBLE);ai.setVisibility(mode==0?android.view.View.VISIBLE:android.view.View.GONE);}
    void showFeedback(){int result=mode>=2?com.deutschmeister.core.ExerciseFeedback.phone(value(),expected,mode==3):com.deutschmeister.core.ExerciseFeedback.compare(value(),expected,mode==1);ExerciseTools.feedback(feedback,result);if(result!=0&&result!=com.deutschmeister.core.ExerciseFeedback.CORRECT&&!expected.isEmpty())feedback.append("\nMusterlösung:\n"+expected);}
    private void refresh(){String text=input.getText().toString().trim();count.setText((text.isEmpty()?0:text.split("\\s+").length)+" Wörter · lokal gespeichert");}
    static String id(String source){return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();}
}
