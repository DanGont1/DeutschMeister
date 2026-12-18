package com.deutschmeister.app;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.EditText;
import android.text.TextUtils;
import android.view.Gravity;

/** Keep configuration widgets out of the training workspace. Reuse the same views and state. */
final class FocusOptions {
    private FocusOptions(){}
    static void show(Context context,String title,LinearLayout content){
        if(content.getParent()!=null)return;
        ScrollView scroll=new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setBackgroundColor(0xff121923);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(context).setTitle(title).setView(scroll).setPositiveButton("Schließen",null).create();
        content.setTag(dialog);
        dialog.setOnDismissListener(d->{scroll.removeView(content);content.setTag(null);});
        dialog.show();
    }
    /** Long exercise instructions stay readable without pushing the editor off-screen. */
    static void prompt(Context context,TextView view,String title,int lines){
        view.setMaxLines(lines);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setOnClickListener(v->{
            CharSequence full=view.getText();
            if(full!=null&&full.length()>0)new AlertDialog.Builder(context).setTitle(title).setMessage(full).setPositiveButton("Schließen",null).show();
        });
        view.setContentDescription(title+" · antippen für vollständigen Text");
    }
    /** A finite editor height prevents long answers from expanding the entire screen. */
    static void editor(EditText view,int lines){
        view.setGravity(Gravity.TOP|Gravity.START);
        view.setMinLines(Math.max(3,Math.min(lines,5)));
        view.setMaxLines(Math.max(5,Math.min(lines+1,7)));
        view.setVerticalScrollBarEnabled(true);
        view.setHorizontallyScrolling(false);
    }
    static void close(LinearLayout content){Object active=content.getTag();if(active instanceof AlertDialog)((AlertDialog)active).dismiss();}
}
