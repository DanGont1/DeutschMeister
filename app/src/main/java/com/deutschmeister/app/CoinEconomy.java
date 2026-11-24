package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Virtual, non-monetary learning points. Does not access or change the user's budget. */
public final class CoinEconomy {
    private static final String PREFS="deutschmeister_coins_v1";
    private static final String BALANCE="balance";
    private final SharedPreferences prefs;

    public CoinEconomy(Context context){
        prefs=context.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        if(!prefs.contains(BALANCE))prefs.edit().putInt(BALANCE,1000).apply();
    }
    public int balance(){return Math.max(0,prefs.getInt(BALANCE,1000));}
    private static int level(JSONObject card){
        String l=card==null?"":card.optString("level", "").toUpperCase(Locale.ROOT);
        if(l.startsWith("C1")||l.startsWith("C2"))return 4;
        if(l.startsWith("B2"))return 3;
        if(l.startsWith("B1"))return 2;
        if(l.startsWith("A2"))return 1;
        return 0;
    }
    private static String day(){return new SimpleDateFormat("yyyyMMdd",Locale.GERMANY).format(new Date());}

    /** Only called after the question has been closed: never grants a reward twice on a click. */
    public synchronized int apply(JSONObject card,boolean correct,boolean usedHelp,
            boolean shownModel,boolean timeout,int missedEarlier){
        if(card==null)return 0;
        String id=card.optString("id","");
        if(id.isEmpty())return 0;
        int[] full={5,10,15,25,35};
        int[] penalty={3,5,8,12,18};
        int difficulty=level(card);
        int change;
        SharedPreferences.Editor edit=prefs.edit();
        if(correct){
            // The same exercise earns coins once per day; still can be learned repeatedly.
            String rewardKey="paid."+day()+"."+id;
            if(prefs.getBoolean(rewardKey,false))return 0;
            if(shownModel)change=1;
            else if(usedHelp || missedEarlier>0)change=2;
            else change=full[difficulty];
            edit.putBoolean(rewardKey,true);
        }else{
            // One wrong or timed-out response costs coins; lower bound is always zero.
            change=-Math.min(balance(),penalty[difficulty]);
        }
        int next=Math.max(0,balance()+change);
        edit.putInt(BALANCE,next).apply();
        return change;
    }
}
