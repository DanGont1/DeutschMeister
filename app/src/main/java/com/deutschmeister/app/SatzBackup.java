package com.deutschmeister.app;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.util.JsonReader;
import android.util.JsonWriter;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Streaming, transactional corpus snapshot. No API key, audio, or system preferences. */
final class SatzBackup {
    private static final int EXPORT=7715, IMPORT=7716;
    private static final String FORMAT="DeutschMeisterSatzBackup-1";
    private static final String[] TABLES={"sentences","origins","reviews","chat_messages","ai_validation"};
    private static final String[][] COLS={{"k","content","source","trust"},{"k","source"},{"id","input","result","created"},{"id","thread","role","content","german"},{"k","state","checked","method"}};
    private static final boolean[][] NUM={{false,false,false,true},{false,false},{true,false,false,true},{true,false,false,false,false},{false,true,true,false}};
    static void pick(Activity a,boolean restore){
        Intent i=new Intent(restore?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");if(!restore)i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister_Satzbibliothek.json");
        try{a.startActivityForResult(i,restore?IMPORT:EXPORT);}catch(Exception e){Toast.makeText(a,"Dateiauswahl nicht verfügbar.",Toast.LENGTH_LONG).show();}
    }
    interface Completion {void done(boolean restored);}
    static boolean handles(int request){return request==EXPORT||request==IMPORT;}
    static boolean onResult(Activity a,int request,int result,Intent data,Completion refresh){
        if(request!=EXPORT&&request!=IMPORT)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null){if(refresh!=null)refresh.done(false);return true;}
        Context app=a.getApplicationContext();Uri uri=data.getData();boolean restore=request==IMPORT;
        Toast.makeText(a,restore?"Backup wird geprüft und wiederhergestellt …":"Backup wird geschrieben …",Toast.LENGTH_SHORT).show();
        SatzCorpus.IO.execute(()->{String msg;boolean ok=false;
            try(SatzCorpus db=new SatzCorpus(app)){
                if(restore){try(InputStream in=app.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException();read(db,in);}msg="Satzbibliothek und Chat wiederhergestellt.";}
                else{try(OutputStream out=app.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException();write(db,out);}msg="Satz-Backup gespeichert.";}ok=true;
            }catch(Exception e){android.util.Log.w("SatzBackup","Backup operation failed",e);msg=restore?"Backup ungültig oder nicht lesbar. Datenbank unverändert.":"Export fehlgeschlagen. Datei nicht verwenden.";}
            final String message=msg;final boolean success=ok;a.runOnUiThread(()->{Toast.makeText(app,message,Toast.LENGTH_LONG).show();if(refresh!=null)refresh.done(success&&restore);});
        });return true;
    }
    static void write(SatzCorpus db,OutputStream out)throws Exception{write(db,out,true);}
    static void write(SatzCorpus db,OutputStream out,boolean personal)throws Exception{
        SQLiteDatabase d=db.getReadableDatabase();d.beginTransaction();try{
            JsonWriter w=new JsonWriter(new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8)));w.beginObject();w.name("format").value(FORMAT);
            for(int t=0;t<TABLES.length;t++){w.name(TABLES[t]).beginArray();try(Cursor c=d.query(TABLES[t],COLS[t],null,null,null,null,t==2||t==3?"id ASC":null)){while(c.moveToNext()){if(!personal&&(t==2||t==3))continue;w.beginArray();for(int j=0;j<COLS[t].length;j++){if(NUM[t][j])w.value(c.getLong(j));else w.value(c.getString(j));}w.endArray();}}w.endArray();}w.endObject();w.flush();d.setTransactionSuccessful();
        }finally{d.endTransaction();}
    }
    static void read(SatzCorpus db,InputStream in)throws Exception{
        readInto(db.getWritableDatabase(),in);
    }
    static void readInto(SQLiteDatabase d,InputStream in)throws Exception{
        d.beginTransaction();try(JsonReader r=new JsonReader(new BufferedReader(new InputStreamReader(new LimitedInput(in),StandardCharsets.UTF_8)))){
            r.beginObject();if(!"format".equals(r.nextName())||!FORMAT.equals(r.nextString()))throw new IOException("format");
            // Explicit restore replaces this corpus only. All changes roll back if any row is invalid.
            for(int t=TABLES.length-1;t>=0;t--)d.delete(TABLES[t],null,null);
            long count=0;
            for(int t=0;t<TABLES.length;t++){
                if(!TABLES[t].equals(r.nextName()))throw new IOException("table");r.beginArray();
                while(r.hasNext()){if(++count>2_000_000)throw new IOException("row limit");r.beginArray();ContentValues v=new ContentValues();for(int j=0;j<COLS[t].length;j++){String name=COLS[t][j];if(NUM[t][j]){if(r.peek()!=android.util.JsonToken.NUMBER)throw new IOException("number");v.put(name,r.nextLong());}else{if(r.peek()!=android.util.JsonToken.STRING)throw new IOException("text");String s=r.nextString();if(s.length()>100_000)throw new IOException("text limit");v.put(name,s);}}r.endArray();validate(t,v);d.insertOrThrow(TABLES[t],null,v);}r.endArray();
            }
            r.endObject();if(r.peek()!=android.util.JsonToken.END_DOCUMENT)throw new IOException("trailing content");
            try(Cursor c=d.rawQuery("SELECT COUNT(*) FROM ai_validation v LEFT JOIN sentences s ON s.k=v.k WHERE s.k IS NULL",null)){if(c.moveToFirst()&&c.getLong(0)>0)throw new IOException("orphan status");}
            try(Cursor c=d.rawQuery("SELECT COUNT(*) FROM origins o LEFT JOIN sentences s ON s.k=o.k WHERE s.k IS NULL",null)){if(c.moveToFirst()&&c.getLong(0)>0)throw new IOException("orphan origin");}
            d.setTransactionSuccessful();
        }finally{d.endTransaction();}
    }
    private static void validate(int t,ContentValues v)throws Exception{
        if(t==0){String k=v.getAsString("k"),s=v.getAsString("content");long trust=v.getAsLong("trust");if(k.isEmpty()||!k.equals(SatzIndex.key(s))||trust< -1||trust>2)throw new IOException("invalid sentence");}
        if(t==2||t==3)if(v.getAsLong("id")<=0)throw new IOException("invalid id");
        if(t==3&&!Arrays.asList("user","assistant").contains(v.getAsString("role")))throw new IOException("role");
        if(t==4){long state=v.getAsLong("state");if(state< -1||state>1)throw new IOException("state");}
    }
    private static final class LimitedInput extends FilterInputStream {
        long n;LimitedInput(InputStream in){super(in);}void add(int size)throws IOException{if(size>0&&(n+=size)>256L*1024*1024)throw new IOException("backup too large");}
        @Override public int read()throws IOException{int b=in.read();if(b!=-1)add(1);return b;}
        @Override public int read(byte[] b,int off,int len)throws IOException{int r=in.read(b,off,len);add(r);return r;}
    }
}
