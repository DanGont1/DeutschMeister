package com.deutschmeister.app;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import java.time.LocalDate;
import java.util.List;
import com.deutschmeister.core.StudyLevel;
import com.deutschmeister.core.StudyProgress;
final class PlanProgressView {
    private static int dp(Context c,int v){return Math.round(v*c.getResources().getDisplayMetrics().density);}
    static void add(Context c,LinearLayout parent,StudyLevel level,LocalDate day,boolean details){
        SharedPreferences p=c.getSharedPreferences(level.planStore(),Context.MODE_PRIVATE);
        LocalDate anchor;try{anchor=LocalDate.parse(p.getString("anchor",LocalDate.now().toString()));}catch(Exception e){anchor=LocalDate.now();}
        int raw=p.getInt("hours_"+day,p.getInt("default_hours",4));
        if(!day.isBefore(LocalDate.now())&&!p.getBoolean("logged_"+day,false)&&!day.toString().equals(p.getString("guided2_date","")))raw=LernplanEngine.adaptiveBudget(raw,level);
        List<LernplanEngine.Block> rows=LernplanEngine.plan(day,anchor,raw,level);
        long target=0,actual=0;long[] times=new long[rows.size()];
        for(int i=0;i<rows.size();i++){LernplanEngine.Block b=rows.get(i);target+=b.minutes*60L;times[i]=Math.max(p.getLong("guided2_"+day+"_"+b.kind.name()+"_ms",0)/1000L,p.getInt("log_"+day+"_"+b.kind.name()+"_min",0)*60L);actual+=times[i];}
        TextView label=new TextView(c);label.setText((day.equals(LocalDate.now())?"Heute":day.toString())+" · "+actual/60+" / "+target/60+" min");label.setTextColor(0xfff0f3f8);label.setTextSize(15);parent.addView(label,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout bar=new LinearLayout(c);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setBackgroundColor(0xff29394b);LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(c,12));bp.setMargins(0,dp(c,4),0,dp(c,9));parent.addView(bar,bp);
        long[] parts=StudyProgress.segments(target,times);
        for(int i=0;i<parts.length;i++)if(parts[i]>0){View v=new View(c);v.setBackgroundColor(i<rows.size()?StudyLevel.moduleAccent(rows.get(i).kind.name()):0xff29394b);bar.addView(v,new LinearLayout.LayoutParams(0,-1,(float)parts[i]));}
        if(details)for(int i=0;i<rows.size();i++)if(times[i]>0){TextView t=new TextView(c);t.setText(rows.get(i).kind.title+" · "+times[i]/60+" min "+times[i]%60+" s");t.setTextColor(0xffaebdcc);t.setTextSize(13);parent.addView(t);}
    }
}
