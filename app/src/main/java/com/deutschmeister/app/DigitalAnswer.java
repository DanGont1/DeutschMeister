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
    private Runnable replay;
    private final Button again,strict;
    void retry(Runnable action){replay=action;}
    static void paint(TextView target,String value,String reference,int mode){
        try { renderMarks(target,value,reference,mode); }
        catch(RuntimeException ex){
            android.util.Log.e("DMCheck","Cannot render comparison",ex);
            target.setTextColor(0xffffc76b);
            target.setText("Vergleich nicht verfügbar · Antwort bleibt erhalten.\n"+(reference==null?"":reference));
        }
    }
    private static void renderMarks(TextView target,String value,String reference,int mode){
        android.text.SpannableStringBuilder out=new android.text.SpannableStringBuilder();
        for(com.deutschmeister.core.Practice.Mark mark:com.deutschmeister.core.Practice.diff(value,reference,mode)){
            int a=out.length();out.append(mark.text);
            out.setSpan(new android.text.style.ForegroundColorSpan(mark.color==1?0xff69df91:mark.color<0?0xffff7979:0xffffc76b),a,out.length(),33);
        }
        target.setText(out);
    }
    private final TextView count,feedback;
    private final Button check,ai;
    private String task="",expected="";private int mode,revision;
    private SharedPreferences prefs;
    private String key="";
    private boolean loading;
    private java.util.function.Consumer<String> changeListener;
    DigitalAnswer(LinearLayout parent,Context context,String hint,int lines){
        input=new EditText(context);input.setTextColor(0xfff0f3f8);input.setHintTextColor(0xffaebdcc);input.setTextSize(17);input.setGravity(Gravity.TOP);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(hint);FocusOptions.editor(input,lines);
        int pad=Math.round(10*context.getResources().getDisplayMetrics().density);
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        surface.setColor(0xff182532);surface.setCornerRadius(pad);surface.setStroke(Math.max(1,pad/9),0xff52677a);
        input.setBackground(surface);input.setPadding(pad,pad,pad,pad);parent.addView(input,new LinearLayout.LayoutParams(-1,-2));
        count=new TextView(context);count.setTextSize(12);count.setTextColor(0xffaebdcc);parent.addView(count,new LinearLayout.LayoutParams(-1,-2));
        feedback=new TextView(context);feedback.setTextSize(15);feedback.setVisibility(android.view.View.GONE);
        LinearLayout actions=new LinearLayout(context);actions.setOrientation(LinearLayout.HORIZONTAL);parent.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        check=new Button(context);check.setAllCaps(false);OwnMaterials.tint(check,"prüfen");check.setText("Prüfen");actions.addView(check,new LinearLayout.LayoutParams(0,-2,1));check.setVisibility(android.view.View.GONE);
        ai=new Button(context);ai.setAllCaps(false);OwnMaterials.tint(ai,"Weiter");ai.setText("KI-Korrektur");actions.addView(ai,new LinearLayout.LayoutParams(0,-2,1));ai.setVisibility(android.view.View.GONE);

        strict=new Button(context);strict.setAllCaps(false);OwnMaterials.tint(strict,"Weiter");strict.setText("Wortgetreu prüfen");strict.setVisibility(8);parent.addView(strict,new LinearLayout.LayoutParams(-1,-2));
        strict.setOnClickListener(v->paint(feedback,value(),expected,1));
        again=new Button(context);again.setAllCaps(false);OwnMaterials.tint(again,"Weiter");again.setText("↻ Wiederholen");again.setVisibility(8);parent.addView(again,new LinearLayout.LayoutParams(-1,-2));
        parent.addView(feedback,new LinearLayout.LayoutParams(-1,-2));
        again.setOnClickListener(v->{if(prefs!=null)prefs.edit().putString("previous_"+key,value()).apply();input.setText("");input.requestFocus();if(replay!=null)replay.run();});
        check.setOnClickListener(v->showFeedback());ai.setOnClickListener(v->{feedback.setVisibility(android.view.View.VISIBLE);int savedRevision=revision;if(context instanceof Activity)ExerciseTools.review((Activity)context,task,expected,value(),feedback,()->savedRevision==revision?value():"");});
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(!loading&&prefs!=null&&!key.isEmpty()){prefs.edit().putString(key,s.toString()).apply();refresh();again.setVisibility(8);strict.setVisibility(8);feedback.setText("");feedback.setVisibility(android.view.View.GONE);if(changeListener!=null)changeListener.accept(s.toString());}}public void afterTextChanged(Editable s){}});
        refresh();
    }
    void bind(SharedPreferences store,String next,boolean reload){
        if(!reload&&prefs==store&&key.equals(next))return;prefs=store;key=next;revision++;loading=true;input.setText(store.getString(next,""));loading=false;refresh();again.setVisibility(8);strict.setVisibility(8);feedback.setText("");feedback.setVisibility(android.view.View.GONE);
    }
    void onChange(java.util.function.Consumer<String> listener){changeListener=listener;}
    String value(){return input.getText().toString();}
    /** mode 0 open answer, 1 exact dictation, 2 spelled name, 3 phone digits. */
    void configure(String prompt,String reference,int evaluationMode){if(!task.equals(prompt)||!expected.equals(reference)||mode!=evaluationMode){again.setVisibility(8);strict.setVisibility(8);feedback.setText("");feedback.setVisibility(android.view.View.GONE);revision++;}task=prompt;expected=reference;mode=evaluationMode;input.setMinLines(mode>=2?1:mode==1?2:Math.min(3,Math.max(2,input.getMinLines())));check.setVisibility(android.view.View.VISIBLE);ai.setVisibility(mode==0?android.view.View.VISIBLE:android.view.View.GONE);}
    void showFeedback(){
        String typed=value();
        feedback.setVisibility(android.view.View.VISIBLE);
        paint(feedback,typed,expected,mode);
        again.setVisibility(typed.trim().isEmpty()?8:0);
        strict.setVisibility(mode==0&&expected!=null&&!expected.isEmpty()&&!typed.trim().isEmpty()?0:8);
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)input.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if(keyboard!=null&&input.getWindowToken()!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
        feedback.post(()->{
            if(feedback.isShown())feedback.requestRectangleOnScreen(new android.graphics.Rect(0,0,feedback.getWidth(),Math.min(feedback.getHeight(),feedback.getLineHeight()*4)),true);
        });
    }
    private void refresh(){String text=input.getText().toString().trim();count.setText((text.isEmpty()?0:text.split("\\s+").length)+" Wörter · lokal gespeichert");}
    static String id(String source){return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();}
}
