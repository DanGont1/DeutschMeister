package com.deutschmeister.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

/** Append-only local packs. Indices of the original 50 rows stay stable for legacy checkpoints. */
final class ParaphraseLibrary {
    static final int IMPORT=7311, EXPORT=7312;
    static final String SCHEMA="deutschmeister-paraphrase-v1";
    private final Context context;
    private final SharedPreferences p;
    ParaphraseLibrary(Context c){context=c;p=c.getSharedPreferences(LernplanTraining.STORE,Context.MODE_PRIVATE);}
    private static String type(boolean pro){return pro?"B2_BERUF":"B1_B2";}
    private static String prefix(boolean pro){return "para_srs_"+type(pro)+"_";}
    private String storage(boolean pro){return "para_import_"+type(pro);}
    List<String[]> rows(boolean pro){ArrayList<String[]> list=new ArrayList<>(Arrays.asList(pro?ProfessionalParaphraseMaterial.DATA:ParaphraseMaterial.DATA));try{JSONArray a=new JSONArray(p.getString(storage(pro),"[]"));for(int i=0;i<a.length();i++)list.add(row(a.getJSONArray(i)));}catch(Exception e){android.util.Log.e("DMParaphrase","Imported material cannot be read",e);}return new ArrayList<>(Arrays.asList(ExerciseTools.append(context,list.toArray(new String[0][]),pro?"BERUF":"B1_B2",pro?"PROFESSIONAL":"PARAPHRASE")));}
    private static String[] row(JSONArray a)throws Exception{if(a.length()!=5)throw new IOException("Jede Zeile braucht genau 5 Textfelder.");String[] r=new String[5];for(int i=0;i<5;i++){if(!(a.get(i) instanceof String))throw new IOException("Text erwartet");r[i]=a.getString(i).trim();if(r[i].isEmpty()||r[i].length()>2000)throw new IOException("Leeres oder zu langes Textfeld");}if(normal(r[0]).equals(normal(r[1])))throw new IOException("Beide deutschen Sätze sind identisch.");return r;}
    private static String normal(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.GERMAN).replaceAll("[\\p{P}\\s]+"," ").trim();}
    private static JSONArray array(String[] row){JSONArray a=new JSONArray();for(String x:row)a.put(x);return a;}
    private int legacy(boolean pro,int i){return pro?0:p.getInt("paraphrase_attempts_"+i,0);}
    int attempts(boolean pro,int i){return p.getInt(prefix(pro)+i+"_attempts",legacy(pro,i));}
    int grade(boolean pro,int i){return p.getInt(prefix(pro)+i+"_grade",-1);}
    long due(boolean pro,int i){return p.getLong(prefix(pro)+i+"_due",Long.MIN_VALUE);}
    boolean early(boolean pro,int i){return due(pro,i)>LocalDate.now().toEpochDay();}
    int choose(boolean pro,int avoid){List<String[]> rows=rows(pro);long today=LocalDate.now().toEpochDay();int best=-1;long score=Long.MAX_VALUE;int group=99;
        for(int i=0;i<rows.size();i++){if(i==avoid&&rows.size()>1)continue;long due=due(pro,i);int g=grade(pro,i);int category=due!=Long.MIN_VALUE&&due<=today?(g==0?0:1):attempts(pro,i)==0?2:due==Long.MIN_VALUE?3:4;long s=category<=1?due:p.getLong(prefix(pro)+i+"_last",0);if(category<group||(category==group&&s<score)){best=i;group=category;score=s;}}return best<0?0:best;}
    void rate(boolean pro,int i,int g,int spelling){String base=prefix(pro)+i;long today=LocalDate.now().toEpochDay();long next=today+new int[]{1,3,7}[g];p.edit().putInt(base+"_attempts",attempts(pro,i)+1).putInt(base+"_grade",g).putInt(base+"_spelling",spelling).putLong(base+"_due",next).putLong(base+"_last",System.currentTimeMillis()).commit();}
    String progress(boolean pro){List<String[]> rows=rows(pro);int n=0,due=0,understood=0;long today=LocalDate.now().toEpochDay();for(int i=0;i<rows.size();i++){if(attempts(pro,i)>0)n++;if(due(pro,i)!=Long.MIN_VALUE&&due(pro,i)<=today)due++;if(grade(pro,i)==2)understood++;}return rows.size()+" Paare · "+n+" bearbeitet · "+understood+" verstanden · "+due+" fällige Wiederholungen";}
    private static String read(InputStream stream)throws IOException{if(stream==null)throw new IOException("Datei nicht verfügbar");try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("Paket zu groß (max. 8 MB)");out.write(b,0,n);}return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    String importPack(Uri uri)throws Exception{String raw=read(context.getContentResolver().openInputStream(uri));if(raw.startsWith("\ufeff"))raw=raw.substring(1);JSONObject obj=new JSONObject(raw);if(!SCHEMA.equals(obj.optString("schema")))throw new IOException("Unbekanntes Paketformat");String t=obj.getString("type");if(!t.equals("B1_B2")&&!t.equals("B2_BERUF"))throw new IOException("Nur B1_B2 und B2_BERUF werden unterstützt");boolean pro=t.equals("B2_BERUF");JSONArray incoming=obj.getJSONArray("rows");if(incoming.length()>2000)throw new IOException("Maximal 2000 Paare je Import");Set<String> seen=new HashSet<>();for(boolean category:new boolean[]{false,true})for(String[] r:rows(category)){seen.add(normal(r[0]));seen.add(normal(r[1]));}JSONArray stored=new JSONArray(p.getString(storage(pro),"[]"));int added=0,duplicate=0;
        for(int i=0;i<incoming.length();i++){String[] r=row(incoming.getJSONArray(i));String a=normal(r[0]),b=normal(r[1]);if(seen.contains(a)||seen.contains(b)){duplicate++;continue;}stored.put(array(r));seen.add(a);seen.add(b);added++;}
        if(!p.edit().putString(storage(pro),stored.toString()).commit())throw new IOException("Speichern fehlgeschlagen");return added+" neue Paare · "+duplicate+" Duplikate übersprungen\n"+progress(pro);}
    void exportProgress(Uri uri)throws Exception{JSONObject result=new JSONObject();result.put("schema","deutschmeister-progress-v1");result.put("date",LocalDate.now().toString());JSONArray entries=new JSONArray();for(boolean pro:new boolean[]{false,true}){List<String[]> rows=rows(pro);for(int i=0;i<rows.size();i++){JSONObject e=new JSONObject();e.put("type",type(pro));e.put("row",array(rows.get(i)));e.put("attempts",attempts(pro,i));e.put("grade",grade(pro,i));e.put("spelling",p.getInt(prefix(pro)+i+"_spelling",-1));long d=due(pro,i);if(d!=Long.MIN_VALUE)e.put("due",LocalDate.ofEpochDay(d).toString());entries.put(e);}}result.put("entries",entries);JSONObject days=new JSONObject();for(int i=0;i<90;i++){LocalDate d=LocalDate.now().minusDays(i);JSONObject day=StudyDayStats.export(context,d);if(day.length()>0)days.put(d.toString(),day);}result.put("daily_summary",days);try(OutputStream out=context.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Datei nicht verfügbar");out.write(result.toString(2).getBytes(StandardCharsets.UTF_8));}}
    static void chooseImport(DiktatActivity a){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");a.startActivityForResult(i,IMPORT);}
    static void chooseExport(DiktatActivity a){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"DeutschMeister-Fortschritt-"+LocalDate.now()+".json");a.startActivityForResult(i,EXPORT);}
    static boolean result(DiktatActivity a,int request,int result,Intent data){if(request!=IMPORT&&request!=EXPORT)return false;if(result!=android.app.Activity.RESULT_OK||data==null||data.getData()==null)return true;ParaphraseLibrary lib=new ParaphraseLibrary(a);try{String message;if(request==IMPORT){message=lib.importPack(data.getData());a.guided().refreshParaphraseLibrary();}else{lib.exportProgress(data.getData());message="Fortschritt exportiert. Du kannst die JSON-Datei für neue Lernpakete teilen.";}new AlertDialog.Builder(a).setTitle(request==IMPORT?"Import abgeschlossen":"Export abgeschlossen").setMessage(message).setPositiveButton("OK",null).show();}catch(Exception e){new AlertDialog.Builder(a).setTitle("Datei konnte nicht verarbeitet werden").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}return true;}
}
