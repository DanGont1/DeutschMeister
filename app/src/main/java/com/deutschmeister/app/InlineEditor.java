package com.deutschmeister.app;

import android.graphics.Color;
import android.text.*;
import android.text.style.*;
import android.view.View;
import android.widget.*;
import com.deutschmeister.core.InlineReview;

/** Own only our spans. Selection, IME composition and the stored draft remain native. */
final class InlineEditor implements TextWatcher {
    private final EditText field;
    private final TextView status;
    private InlineReview review;
    private java.util.function.Consumer<String> save;
    static boolean active(EditText field){
        return field.getTag() instanceof InlineEditor&&((InlineEditor)field.getTag()).review!=null;
    }
    static String answer(EditText field){
        return active(field)?((InlineEditor)field.getTag()).review.answer():field.getText().toString();
    }
    static void onAnswer(EditText field,java.util.function.Consumer<String> save){
        if(active(field))((InlineEditor)field.getTag()).save=save;
    }
    private String expected;
    private int mode,start,before,count;
    private boolean adjusting,overwrite,selection;
    private static final class Ink extends CharacterStyle implements UpdateAppearance,NoCopySpan {
        private final int color;
        private final boolean mark;
        Ink(int color,boolean mark){this.color=color;this.mark=mark;}
        @Override public void updateDrawState(TextPaint paint){
            paint.setColor(color<0?Design.red():color>0?Design.green():Design.ink());
            if(mark){paint.bgColor=0x77c33535;paint.setUnderlineText(true);}
        }
    }
    private InlineEditor(EditText input){
        field=input;
        status=new TextView(input.getContext());
        status.setVisibility(View.GONE);
        status.setTextSize(13);status.setTextColor(0xffc7d9ed);
        status.setPadding(6,10,6,10);
        status.setOnClickListener(v->{overwrite=!overwrite;summary();field.requestFocus();});
        if(field.getParent() instanceof LinearLayout){
            LinearLayout parent=(LinearLayout)field.getParent();
            parent.addView(status,parent.indexOfChild(input)+1,new LinearLayout.LayoutParams(-1,-2));
        }
        field.setTag(this);
        field.addTextChangedListener(this);
    }
    static void reset(EditText field){
        if(field!=null&&field.getTag() instanceof InlineEditor){
            InlineEditor e=(InlineEditor)field.getTag();
            if(e.review!=null){
                String draft=e.review.answer();
                e.adjusting=true;
                try{if(!draft.equals(field.getText().toString()))field.setText(draft);}
                finally{e.adjusting=false;}
            }
            e.review=null;e.save=null;e.clear(field.getText());e.status.setVisibility(View.GONE);
        }
    }
    static void check(EditText field,String expected,int mode){check(field,expected,mode,true);}
    static void check(EditText field,String expected,int mode,boolean focus){
        String value=answer(field);
        if(value.trim().isEmpty()){field.setError("Bitte zuerst schreiben.");return;}
        if(expected==null||expected.trim().isEmpty()){field.setError("Keine Referenz verfügbar.");return;}
        InlineEditor e=field.getTag() instanceof InlineEditor?(InlineEditor)field.getTag():new InlineEditor(field);
        if(e.review==null||!expected.equals(e.expected)||mode!=e.mode){
            e.review=InlineReview.guided(value,expected,mode);
            e.adjusting=true;
            try{field.setText(e.review.text());}
            finally{e.adjusting=false;}
            e.expected=expected;e.mode=mode;
        }
        e.overwrite=true;e.draw(field.getText());
        if(focus){field.requestFocus();field.setSelection(0);}
    }
    private void clear(Editable value){
        for(Ink span:value.getSpans(0,value.length(),Ink.class))value.removeSpan(span);
    }
    private void summary(){
        status.setText((mode==0?"Vergleich mit Beispiel · ":"")+review.status()+
            (review.complete()?"":overwrite?" · Überschreiben ✓":" · Einfügen ✓"));
        status.setVisibility(View.VISIBLE);
    }
    private void draw(Editable s){
        clear(s);
        int flags=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
        for(int i=0;i<s.length();){
            int color=review.color(i),end=i+1;
            boolean mark=review.mark(i);
            while(end<s.length()&&review.color(end)==color&&review.mark(end)==mark)end++;
            s.setSpan(new Ink(color,mark),i,end,flags);
            i=end;
        }
        summary();
    }
    public void beforeTextChanged(CharSequence s,int at,int removed,int added){
        if(!adjusting)selection=field.hasSelection();
    }
    public void onTextChanged(CharSequence s,int at,int removed,int added){
        if(review==null||adjusting)return;
        start=at;before=removed;count=added;
    }
    public void afterTextChanged(Editable s){
        if(adjusting||review==null)return;
        if(start+count>s.length()||review.text().length()+count-before!=s.length()){
            reset(field);return;
        }
        adjusting=true;
        try{
            int pos=start+count;
            boolean wasComplete=review.complete();
            int extra=review.change(start,before,s.subSequence(start,pos).toString(),overwrite&&!selection);
            if(extra>0)s.delete(pos,pos+extra);
            draw(s);
            if(save!=null&&wasComplete!=review.complete())save.accept(review.answer());
        }finally{adjusting=false;}
    }
}
