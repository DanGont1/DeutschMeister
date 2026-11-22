package com.deutschmeister.app;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Simple offline review queue; original sentences stay in PersonalLibraryDatabase. */
public final class ReviewJournal {
    private static final String NAME="deutschmeister_review_queue_v1",KEY="items";
    public static final class Entry {public final long id;public final String sentence,reason;
        Entry(long id,String sentence,String reason){this.id=id;this.sentence=sentence;this.reason=reason;}}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(NAME,Context.MODE_PRIVATE);}
    public static List<Entry> all(Context c){
        ArrayList<Entry> list=new ArrayList<>();
        try{JSONArray items=new JSONArray(prefs(c).getString(KEY,"[]"));
            for(int i=0;i<items.length();i++){JSONObject o=items.optJSONObject(i);if(o!=null)list.add(new Entry(o.optLong("id"),o.optString("sentence"),o.optString("reason")));}}
        catch(Exception ignored){}return list;
    }
    public static void add(Context c,long id,String sentence,String reason){
        if(id<=0)return;JSONArray items=new JSONArray();for(Entry e:all(c)){if(e.id!=id)items.put(toJson(e));}
        items.put(toJson(new Entry(id,sentence,reason)));prefs(c).edit().putString(KEY,items.toString()).apply();
    }
    public static void remove(Context c,long id){JSONArray items=new JSONArray();for(Entry e:all(c))if(e.id!=id)items.put(toJson(e));prefs(c).edit().putString(KEY,items.toString()).apply();}
    private static JSONObject toJson(Entry e){JSONObject o=new JSONObject();try{o.put("id",e.id);o.put("sentence",e.sentence);o.put("reason",e.reason);}catch(Exception ignored){}return o;}
}
