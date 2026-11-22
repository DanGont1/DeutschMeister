package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Deterministic, offline spaced-repetition scheduler for the timed training.
 * Stores per-card learning state, not only per-test scores. No migrations or
 * destructive database changes are necessary.
 */
public final class AdaptiveStudyEngine {
    private static final String PREFIX = "card.";
    private static final long MINUTE = 60_000L;
    private static final long DAY = 86_400_000L;
    private final SharedPreferences memory;
    private final SharedPreferences legacy;

    public static final class CardState {
        public final int seen, modelCopies, independent, assisted, errors, streak;
        public final long dueTime;
        public final int dueStep;
        CardState(int seen, int modelCopies, int independent, int assisted,
                  int errors, int streak, long dueTime, int dueStep) {
            this.seen=seen; this.modelCopies=modelCopies; this.independent=independent;
            this.assisted=assisted; this.errors=errors; this.streak=streak;
            this.dueTime=dueTime; this.dueStep=dueStep;
        }
    }
    public AdaptiveStudyEngine(Context context) {
        memory=context.getSharedPreferences("deutschmeister_adaptive_v31",Context.MODE_PRIVATE);
        legacy=context.getSharedPreferences("deutschmeister_quick_v25",Context.MODE_PRIVATE);
    }
    private String k(String id,String key){return PREFIX+id+"."+key;}
    public int step(){return memory.getInt("global_step",0);}
    public CardState state(String id){
        int seen=memory.getInt(k(id,"seen"),-1);
        // Previously used cards from version 2.x should not lose their progress.
        if(seen<0)seen=legacy.getInt("ok_"+id,0)+legacy.getInt("miss_"+id,0);
        return new CardState(seen,
            memory.getInt(k(id,"copy"),0),
            memory.getInt(k(id,"independent"),legacy.getInt("clean_"+id,0)),
            memory.getInt(k(id,"assisted"),0),
            memory.getInt(k(id,"errors"),legacy.getInt("miss_"+id,0)),
            memory.getInt(k(id,"streak"),0),
            memory.getLong(k(id,"dueTime"),0),
            memory.getInt(k(id,"dueStep"),0));
    }
    public boolean needsModel(String id){return state(id).seen==0;}
    private long nextDay(int days){
        Calendar cal=Calendar.getInstance();cal.add(Calendar.DAY_OF_YEAR,days);
        cal.set(Calendar.HOUR_OF_DAY,6);cal.set(Calendar.MINUTE,0);
        cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
        return Math.max(System.currentTimeMillis()+MINUTE,cal.getTimeInMillis());
    }
    public void record(String id,boolean correct,boolean usedHelp,boolean shownModel,
                       boolean timeout,int elapsedSeconds,String typed,String expected,String topic,String level){
        CardState s=state(id);
        int currentStep=step();
        boolean copied=correct && shownModel;
        boolean independent=correct && !shownModel && !usedHelp;
        int streak=independent?s.streak+1:0;
        int delaySteps= independent?0: copied?4:correct?4:3;
        int[] intervals={1,1,3,7,14,30,45};
        long due=independent?nextDay(intervals[Math.min(streak,intervals.length-1)]):0;
        SharedPreferences.Editor edit=memory.edit();
        // Non-destructive daily counters for charts, shared by all timed tests.
        String date=new java.text.SimpleDateFormat("yyyyMMdd",Locale.GERMAN).format(new java.util.Date());
        String lvl=(level==null||level.isEmpty())?"B1":level;
        if(!(lvl.equals("A1")||lvl.equals("A2")||lvl.equals("B1")||lvl.equals("B2")||lvl.equals("C1")))lvl="B1";
        String base="daily."+date+"."+lvl+".";
        String metric=independent?"independent":copied?"copied":correct?"assisted":"errors";
        edit.putInt(base+metric,memory.getInt(base+metric,0)+1);
        edit.putInt("daily."+date+".total",memory.getInt("daily."+date+".total",0)+1);
        if(!correct){
            String category=topic==null?"":topic.toLowerCase(Locale.GERMAN).trim();
            if(!category.isEmpty()){
                String key="weak_topic_"+category;
                edit.putInt(key,Math.min(1000,memory.getInt(key,0)+1));
            }
            String[] reference=(expected==null?"":expected).split("\\s+");
            String[] answer=(typed==null?"":typed).split("\\s+");
            for(int i=0;i<reference.length && i<12;i++){
                String word=reference[i].toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}]","");
                String got=i<answer.length?answer[i].toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}]",""):"";
                if(!word.isEmpty() && !word.equals(got)){
                    String key="weak_word_"+word;
                    edit.putInt(key,Math.min(1000,memory.getInt(key,0)+1));
                }
            }
        }
        edit.putInt(k(id,"seen"),s.seen+1)
            .putInt(k(id,"copy"),s.modelCopies+(copied?1:0))
            .putInt(k(id,"independent"),s.independent+(independent?1:0))
            .putInt(k(id,"assisted"),s.assisted+(usedHelp?1:0))
            .putInt(k(id,"errors"),s.errors+(correct?0:1))
            .putInt(k(id,"streak"),streak)
            .putInt(k(id,"dueStep"),currentStep+delaySteps)
            .putLong(k(id,"dueTime"),due)
            .putLong(k(id,"lastAt"),System.currentTimeMillis())
            .putInt(k(id,"lastSeconds"),Math.max(0,elapsedSeconds))
            .putBoolean(k(id,"lastTimeout"),timeout)
            .apply();
    }
    /** Returns next candidate. Includes cross-session reviews, not just new cards. */
    public JSONObject choose(List<JSONObject> eligible, List<String> recent, int testNumber){
        if(eligible==null||eligible.isEmpty())return null;
        final long now=System.currentTimeMillis();
        int step=step();
        JSONObject best=null;
        double bestScore=-1e12;
        for(JSONObject c:eligible){
            String id=c.optString("id");if(id.isEmpty())continue;
            CardState s=state(id);
            if(s.dueTime>now)continue; // successfully recalled: wait until scheduled day
            if(s.dueStep>step)continue; // short in-session spacing
            boolean recentCard=recent!=null&&recent.contains(id);
            // Avoid instant repetition; if there are insufficient cards the fallback below handles it.
            if(recentCard)continue;
            int rank=rank(c.optString("level"));
            double score;
            if(s.seen==0)score=75-rank*5; // learn easier material first
            else if(s.dueTime>0)score=115+Math.min(25,s.errors*2);
            else score=105+Math.min(20,s.errors*3)+Math.min(15,s.assisted*2)
                    -Math.min(15,s.modelCopies); // urgent memory checks
            if(testNumber>4 && s.errors>0)score+=15;
            if(testNumber>4){
                String topic=c.optString("title").toLowerCase(Locale.GERMAN).trim();
                score+=Math.min(12,memory.getInt("weak_topic_"+topic,0));
            }
            // Rotate equal-priority units, rather than selecting the first JSON entry forever.
            score+=Math.floorMod((id.hashCode()^ (step/8)*71),19)/20.0;
            if(score>bestScore){bestScore=score;best=c;}
        }
        if(best==null){
            // If only recent cards exist, allow them after their cooldown, not before.
            for(JSONObject c:eligible){
                CardState s=state(c.optString("id"));
                if(s.dueTime<=now && s.dueStep<=step){best=c;break;}
            }
        }
        if(best!=null)memory.edit().putInt("global_step",step+1).apply();
        return best;
    }
    private int rank(String level){
        if(level.startsWith("A1"))return 0;if(level.startsWith("A2"))return 1;
        if(level.startsWith("B1"))return 2;if(level.startsWith("B2"))return 3;return 4;
    }
    public int dueCount(List<JSONObject> eligible){
        int n=0;long now=System.currentTimeMillis();int step=step();
        for(JSONObject c:eligible){CardState s=state(c.optString("id"));
            if(s.seen>0 && s.dueTime<=now && s.dueStep<=step)n++;}
        return n;
    }
}
