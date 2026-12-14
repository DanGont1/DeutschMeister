package com.deutschmeister.app;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;
import java.util.concurrent.*;
/** Automatic corpus separate from the learner's handwritten personal library. */
final class SatzCorpus extends SQLiteOpenHelper {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static final int ASR=0, MODEL=1, ORIGINAL=2;
    static final class Source {final String text,source;final int trust;Source(String t,String s,int q){text=t;source=s;trust=q;}}
    SatzCorpus(Context c){super(c.getApplicationContext(),"dm_sentence_corpus_v1.db",null,1);}
    public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE sentences (k TEXT PRIMARY KEY NOT NULL, content TEXT NOT NULL, source TEXT NOT NULL, trust INTEGER NOT NULL)");d.execSQL("CREATE TABLE origins (k TEXT NOT NULL, source TEXT NOT NULL, PRIMARY KEY(k,source))");d.execSQL("CREATE TABLE reviews (id INTEGER PRIMARY KEY AUTOINCREMENT, input TEXT NOT NULL, result TEXT NOT NULL, created INTEGER NOT NULL)");}
    public void onUpgrade(SQLiteDatabase d,int old,int now){}
    static void queue(Context c,List<Source> items){Context app=c.getApplicationContext();List<Source> copy=new ArrayList<>(items);IO.execute(()->{try(SatzCorpus db=new SatzCorpus(app)){db.ingest(copy);}catch(Exception e){android.util.Log.e("SatzCorpus","Indexing failed",e);}});}
    void ingest(List<Source> items){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{for(Source src:items)for(String s:SatzIndex.split(src.text)){String k=SatzIndex.key(s);ContentValues v=new ContentValues();v.put("k",k);v.put("content",s);v.put("source",src.source);v.put("trust",src.trust);if(d.insertWithOnConflict("sentences",null,v,SQLiteDatabase.CONFLICT_IGNORE)==-1){v.remove("k");d.update("sentences",v,"k=? AND trust<?",new String[]{k,String.valueOf(src.trust)});}ContentValues o=new ContentValues();o.put("k",k);o.put("source",src.source);d.insertWithOnConflict("origins",null,o,SQLiteDatabase.CONFLICT_IGNORE);}d.setTransactionSuccessful();}finally{d.endTransaction();}}
    String stats(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*), COALESCE(SUM(CASE WHEN trust=0 THEN 1 ELSE 0 END),0) FROM sentences",null)){c.moveToFirst();return c.getLong(0)+" Einträge · "+c.getLong(1)+" nur ASR (ungeprüft)";}}
    String examples(String query){String k=SatzIndex.key(query);StringBuilder b=new StringBuilder();String where=k.isEmpty()?null:"instr(k, ?) > 0";String[] args=k.isEmpty()?null:new String[]{k};try(Cursor c=getReadableDatabase().query("sentences",new String[]{"content","source","trust"},where,args,null,null,"trust DESC, k ASC","15")){while(c.moveToNext())b.append(c.getString(0)).append("\n[ ").append(c.getInt(2)==ASR?"ASR ungeprüft":c.getInt(2)==MODEL?"Übungsmodell":"Originaltranskript").append(" · ").append(c.getString(1)).append(" ]\n\n");}return b.length()==0?"Keine passenden Beispiele im automatischen Register.":b.toString();}
    void review(String input,String output){ContentValues v=new ContentValues();v.put("input",input);v.put("result",output);v.put("created",System.currentTimeMillis());getWritableDatabase().insertOrThrow("reviews",null,v);}
    String history(){StringBuilder b=new StringBuilder();try(Cursor c=getReadableDatabase().query("reviews",new String[]{"input","result"},null,null,null,null,"id DESC","15")){while(c.moveToNext())b.append(c.getString(0)).append("\n").append(c.getString(1)).append("\n\n──────────\n\n");}return b.length()==0?"Noch keine AI-Korrekturen gespeichert.":b.toString();}
}
