package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** An editable local draft. Binding never writes another exercise's answer. */
final class DigitalAnswer {
    private final EditText input;
    private final TextView count;
    private SharedPreferences prefs;
    private String key="";
    private boolean loading;
    DigitalAnswer(LinearLayout parent,Context context,String hint,int lines){
        input=new EditText(context);input.setTextColor(0xfff0f3f8);input.setHintTextColor(0xffaebdcc);input.setTextSize(17);input.setGravity(Gravity.TOP);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(hint);input.setMinLines(lines);input.setMaxLines(8);parent.addView(input,new LinearLayout.LayoutParams(-1,-2));
        count=new TextView(context);count.setTextColor(0xffaebdcc);parent.addView(count,new LinearLayout.LayoutParams(-1,-2));
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){if(!loading&&prefs!=null&&!key.isEmpty()){prefs.edit().putString(key,s.toString()).apply();refresh();}}public void afterTextChanged(Editable s){}});
        refresh();
    }
    void bind(SharedPreferences store,String next,boolean reload){
        if(!reload&&prefs==store&&key.equals(next))return;prefs=store;key=next;loading=true;input.setText(store.getString(next,""));loading=false;refresh();
    }
    private void refresh(){String text=input.getText().toString().trim();count.setText((text.isEmpty()?0:text.split("\\s+").length)+" Wörter · lokal gespeichert");}
    static String id(String source){return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();}
}
