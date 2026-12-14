package com.deutschmeister.app;

import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;

/** Local document-picker workflow. Raw user files are copied only after explicit preview/confirmation. */
final class UniversalImport {
    static final int DOC=7241, AUDIO=7242;
    private static final long AUDIO_LIMIT=600L*1024*1024, DOC_LIMIT=25L*1024*1024;
    private final DiktatActivity host;
    private String collection="", draft="";
    private boolean reviewed=false;
    private List<UniversalText.Part> parts=new ArrayList<>();
    private static final class AudioFile { final Uri uri; final String name; AudioFile(Uri u,String n){uri=u;name=n;} }
    private static final class Item { final UniversalText.Part part; final AudioFile audio; Item(UniversalText.Part p,AudioFile a){part=p;audio=a;} }
    UniversalImport(DiktatActivity a){host=a;}
    void chooseDocument(){reset();pick(DOC);}
    void chooseAudio(){reset();pick(AUDIO);}
    void paste(){reset();collection="Eigene Texte";editor();}
    private void reset(){collection="";draft="";reviewed=false;parts=new ArrayList<>();}
    private boolean alive(){return !host.isFinishing()&&!host.isDestroyed();}
    private void pick(int request){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,request==DOC?new String[]{"application/pdf","text/plain","application/octet-stream"}:new String[]{"audio/mpeg","audio/mp3","application/octet-stream"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,request==AUDIO);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{host.startActivityForResult(i,request);}catch(Exception e){host.universalError("Dateiauswahl: "+e.getMessage());}
    }
    boolean result(int request,int result,Intent data){
        if(request!=DOC&&request!=AUDIO)return false;
        if(result!=android.app.Activity.RESULT_OK||data==null){if(request==AUDIO&&!parts.isEmpty())editor();return true;}
        if(request==DOC){Uri uri=data.getData();if(uri==null)return true;host.universalBusy(true,"Dokument wird lokal gelesen …");
            new Thread(()->{try{String name=name(uri),text=readDocument(uri,name);host.runOnUiThread(()->{if(!alive())return;host.universalBusy(false,"Textvorschau bereit.");collection=name.replaceFirst("(?i)\\.(pdf|txt)$","");draft=text;editor();});}catch(Exception|OutOfMemoryError e){failed(e);}},"DM-DocumentImport").start();
        }else{
            LinkedHashSet<Uri> uris=new LinkedHashSet<>();if(data.getClipData()!=null)for(int j=0;j<data.getClipData().getItemCount();j++){Uri u=data.getClipData().getItemAt(j).getUri();if(u!=null)uris.add(u);}if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty())return true;if(uris.size()>500){host.universalError("Maximal 500 MP3-Dateien.");return true;}
            host.universalBusy(true,"MP3-Dateien werden aufgelistet …");
            new Thread(()->{try{List<AudioFile> files=new ArrayList<>();for(Uri u:uris){String n=name(u);String mime=host.getContentResolver().getType(u);if(!n.toLowerCase(Locale.ROOT).endsWith(".mp3")&&!"audio/mpeg".equals(mime)&&!"audio/mp3".equals(mime))throw new IOException("Keine MP3-Datei: "+n);files.add(new AudioFile(u,n));}files.sort(Comparator.comparingInt((AudioFile a)->{int n=UniversalText.audioNumber(a.name);return n<0?Integer.MAX_VALUE:n;}).thenComparing(a->a.name,String.CASE_INSENSITIVE_ORDER));host.runOnUiThread(()->{if(!alive())return;host.universalBusy(false,"Dateien ausgewählt.");mapping(files);});}catch(Exception e){failed(e);}},"DM-AudioList").start();
        }return true;
    }
    private void failed(Throwable e){String msg=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();host.runOnUiThread(()->{if(alive()){host.universalBusy(false,"Import nicht abgeschlossen.");host.universalError(msg);}});}
    private String name(Uri uri){try(Cursor c=host.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()){String s=c.getString(0);if(s!=null&&!s.trim().isEmpty())return s;}}catch(Exception ignored){}return "Lernmaterial";}
    private String readDocument(Uri u,String name)throws Exception{
        File tmp=File.createTempFile("dm_document_",".tmp",host.getCacheDir());
        try{
            try(InputStream in=host.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(tmp)){copy(in,out,DOC_LIMIT,null);}
            byte[] magic=new byte[5];try(InputStream in=new FileInputStream(tmp)){if(in.read(magic)<1)throw new IOException("Datei leer.");}
            String mime=host.getContentResolver().getType(u);boolean pdf=new String(magic,StandardCharsets.US_ASCII).equals("%PDF-")||name.toLowerCase(Locale.ROOT).endsWith(".pdf")||"application/pdf".equals(mime);
            String text;
            if(pdf){
                PDFBoxResourceLoader.init(host.getApplicationContext());
                try(PDDocument doc=PDDocument.load(tmp,MemoryUsageSetting.setupTempFileOnly().setTempDir(host.getCacheDir()))){
                    if(doc.isEncrypted()&&!doc.getCurrentAccessPermission().canExtractContent())throw new IOException("PDF erlaubt keine Textextraktion.");
                    if(doc.getNumberOfPages()>200)throw new IOException("Maximal 200 PDF-Seiten pro Import.");
                    PDFTextStripper stripper=new PDFTextStripper();stripper.setSortByPosition(false);
                    StringBuilder all=new StringBuilder();
                    for(int i=1;i<=doc.getNumberOfPages();i++){stripper.setStartPage(i);stripper.setEndPage(i);String page=stripper.getText(doc);if(all.length()+page.length()>UniversalText.MAX_CHARS)throw new IOException("PDF-Text zu groß. In kleinere Dateien teilen.");all.append(page).append('\n');}
                    String raw=all.toString();boolean klett=raw.contains("Berufliches Deutsch B2")&&raw.contains("675075");text=UniversalText.pdfPage(raw,klett);
                }
            }else{
                if(tmp.length()>4L*1024*1024)throw new IOException("TXT-Datei zu groß.");byte[] bytes=java.nio.file.Files.readAllBytes(tmp.toPath());text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().replaceFirst("^\ufeff","");
            }
            text=text.trim();if(text.isEmpty()||!text.matches("(?s).*\\p{L}.*"))throw new IOException("Kein lesbarer Text. Bei gescannten PDFs bitte zuerst OCR nutzen oder Text einfügen.");if(text.length()>UniversalText.MAX_CHARS)throw new IOException("Text zu groß.");return text;
        }finally{tmp.delete();}
    }
    private LinearLayout panel(){LinearLayout p=new LinearLayout(host);p.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*host.getResources().getDisplayMetrics().density);p.setPadding(pad,pad,pad,pad);return p;}
    private void label(LinearLayout p,String text){TextView v=new TextView(host);v.setText(text);v.setPadding(0,8,0,8);p.addView(v);}
    private ScrollView scroll(LinearLayout p){ScrollView s=new ScrollView(host);s.addView(p);return s;}
    private void editor(){
        if(!alive())return;LinearLayout p=panel();label(p,"Sammlung / Quelle (z. B. B2 · Lehrbuch):");EditText title=new EditText(host);title.setSingleLine(true);title.setText(collection);p.addView(title);
        label(p,"Vorschau bearbeiten. Track-Überschriften (z. B. Track 1) trennen die Hörtexte. Prüfe Spaltenreihenfolge, Sprecherzeichen, Kopfzeilen und Worttrennungen. Text ohne Audio wird mit deutscher Offline-Stimme vorgelesen.");
        EditText text=new EditText(host);text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);text.setGravity(android.view.Gravity.TOP);text.setMinLines(8);text.setMaxLines(12);text.setText(draft);p.addView(text,new LinearLayout.LayoutParams(-1,-2));
        CheckBox verified=new CheckBox(host);verified.setText("Ich habe den extrahierten Text mit der Originalquelle verglichen (einschließlich Reihenfolge und Satzzeichen).");verified.setChecked(reviewed);p.addView(verified);
        label(p,"Ohne Bestätigung: ungeprüfter Import, nicht als zuverlässige AI-Referenz verwendet. Nur eigene oder erlaubte Materialien importieren.");
        AlertDialog d=new AlertDialog.Builder(host).setTitle("Text importieren").setView(scroll(p)).setPositiveButton("Nur Text",null).setNeutralButton("MP3 auswählen",null).setNegativeButton("Abbrechen",null).create();d.setOnShowListener(v->{
            View.OnClickListener next=b->{try{String name=title.getText().toString().trim();if(name.isEmpty()||name.length()>150)throw new IllegalArgumentException("Sammlungsname fehlt oder zu lang (max. 150 Zeichen).");List<UniversalText.Part> parsed=UniversalText.split(text.getText().toString());collection=name;draft=text.getText().toString();parts=parsed;reviewed=verified.isChecked();boolean audio=b==d.getButton(AlertDialog.BUTTON_NEUTRAL);d.dismiss();if(audio)pick(AUDIO);else mapping(Collections.emptyList());}catch(Exception e){Toast.makeText(host,e.getMessage(),Toast.LENGTH_LONG).show();}};
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(next);d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(next);
        });d.show();
    }
    private void mapping(List<AudioFile> files){
        if(!alive())return;LinearLayout p=panel();boolean withText=!parts.isEmpty();EditText name=new EditText(host);name.setSingleLine(true);name.setText(collection.isEmpty()?"Neue Audio-Sammlung":collection);label(p,"Sammlung / Quelle:");p.addView(name);
        label(p,withText?"Zuordnung kontrollieren. Automatische Vorschläge nur bei eindeutigen Tracknummern oder genau einem Text und einer MP3. Nicht zugeordnete Texte bleiben TTS-Tracks; nicht zugeordnete MP3 bleiben Audio-Tracks ohne Hörtext.":"MP3 werden in die App kopiert. Fehlende Hörtexte können später lokal mit Vosk erstellt werden.");
        List<String> fileNames=new ArrayList<>();for(AudioFile f:files)fileNames.add(f.name);String[] choices=new String[files.size()+1];choices[0]="Kein Original-Audio (TTS)";for(int i=0;i<files.size();i++)choices[i+1]=fileNames.get(i);
        int[] suggestions=UniversalText.suggest(parts,fileNames);List<Spinner> picks=new ArrayList<>();
        for(int i=0;i<parts.size();i++){UniversalText.Part t=parts.get(i);String sample=t.text.replaceAll("\\s+"," ");label(p,"Track "+t.number+" · "+t.title+" · "+t.text.length()+" Zeichen\n"+sample.substring(0,Math.min(140,sample.length()))+(sample.length()>140?" …":""));if(!files.isEmpty()){Spinner s=new Spinner(host);ArrayAdapter<String> a=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,choices);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setSelection(suggestions[i]+1);p.addView(s);picks.add(s);}}
        if(!withText)for(AudioFile f:files)label(p,f.name);
        AlertDialog d=new AlertDialog.Builder(host).setTitle("Import bestätigen").setView(scroll(p)).setPositiveButton("Importieren",null).setNegativeButton("Abbrechen",null).setNeutralButton(withText?"Text bearbeiten":"Zurück",(dialog,w)->{if(withText)editor();else pick(AUDIO);}).create();
        d.setOnShowListener(v->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{try{
            String n=name.getText().toString().trim();if(n.isEmpty()||n.length()>150)throw new IllegalArgumentException("Sammlungsname fehlt oder zu lang.");List<Item> items=new ArrayList<>();Set<Integer> used=new HashSet<>();
            for(int i=0;i<parts.size();i++){int selected=files.isEmpty()?-1:picks.get(i).getSelectedItemPosition()-1;if(selected>=0&&!used.add(selected))throw new IllegalArgumentException("Eine MP3 wurde mehreren Texten zugeordnet. Bitte korrigieren.");items.add(new Item(parts.get(i),selected<0?null:files.get(selected)));}
            for(int i=0;i<files.size();i++)if(!used.contains(i))items.add(new Item(null,files.get(i)));
            if(items.isEmpty()||items.size()>500)throw new IllegalArgumentException("Keine oder zu viele Tracks (max. 500).");d.dismiss();save(n,items,reviewed);
        }catch(Exception e){Toast.makeText(host,e.getMessage(),Toast.LENGTH_LONG).show();}}));d.show();
    }
    private void save(String name,List<Item> items,boolean checked){
        host.universalBusy(true,"Lernmaterial wird lokal gespeichert …");
        new Thread(()->{try{String msg=savePack(host.getApplicationContext(),name,items,checked);host.runOnUiThread(()->{if(alive())host.universalDone(msg);});}catch(Exception|OutOfMemoryError e){failed(e);}},"DM-UniversalImport").start();
    }
    private static String savePack(Context c,String name,List<Item> items,boolean reviewed)throws Exception{
        File library=new File(c.getFilesDir(),"diktat_library");if(!library.isDirectory()&&!library.mkdirs())throw new IOException("Speicher nicht verfügbar.");File stage=new File(library,"tmp_universal_"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("Speicher nicht verfügbar.");
        try{JSONArray rows=new JSONArray();long bytes=0;MessageDigest identity=MessageDigest.getInstance("SHA-256");hashText(identity,name);hashText(identity,Boolean.toString(reviewed));int i=0;
            for(Item item:items){i++;String audio="";int duration=0;String text=item.part==null?"":item.part.text;String title=item.part==null?item.audio.name:item.part.title;boolean textOnly=item.audio==null;
                hashText(identity,title);hashText(identity,text);hashText(identity,textOnly?"text":"audio");
                if(!textOnly){audio=String.format(Locale.ROOT,"track_%03d.mp3",i);File f=new File(stage,audio);MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=c.getContentResolver().openInputStream(item.audio.uri);OutputStream out=new FileOutputStream(f)){bytes+=copy(in,out,AUDIO_LIMIT-bytes,digest);}identity.update(digest.digest());
                    MediaMetadataRetriever r=new MediaMetadataRetriever();try{r.setDataSource(f.getAbsolutePath());String ms=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);long len=Long.parseLong(ms==null?"0":ms);if(len<=0||len>Integer.MAX_VALUE)throw new IOException("MP3 ohne lesbares Audio: "+item.audio.name);duration=(int)len;}finally{try{r.release();}catch(Exception ignored){}}
                }
                JSONArray words=new JSONArray();if(!text.trim().isEmpty())for(String word:text.trim().split("\\s+"))words.put(word);
                rows.put(new JSONObject().put("id",String.format(Locale.ROOT,"universal_%03d",i)).put("track",i).put("title",title).put("audio",audio).put("textOnly",textOnly).put("textReviewed",reviewed&&!text.isEmpty()).put("durationMs",duration).put("text",text).put("alignment","none").put("words",words).put("timings",new JSONArray()));
            }
            String tag=hex(identity.digest()).substring(0,16);String collection=name+" · "+tag;JSONObject manifest=new JSONObject().put("format",1).put("collection",collection).put("tracks",rows);byte[] encoded=manifest.toString().getBytes(StandardCharsets.UTF_8);if(encoded.length>40L*1024*1024)throw new IOException("Manifest zu groß.");try(FileOutputStream out=new FileOutputStream(new File(stage,"manifest.json"))){out.write(encoded);out.getFD().sync();}
            File dest=new File(library,"pack_"+UUID.nameUUIDFromBytes(collection.getBytes(StandardCharsets.UTF_8)));if(dest.exists())return "Dieses identische Materialpaket ist bereits vorhanden. Nichts überschrieben.";if(!stage.renameTo(dest))throw new IOException("Lernpaket konnte nicht gespeichert werden.");return items.size()+" Tracks importiert. Texte werden lokal indexiert. Ohne Original-Audio: Lehrer-Stimme (TTS).";
        }finally{remove(stage);}
    }
    private static long copy(InputStream in,OutputStream out,long limit,MessageDigest digest)throws IOException{if(in==null)throw new IOException("Datei nicht lesbar.");byte[] b=new byte[65536];long n=0;int len;while((len=in.read(b))!=-1){n+=len;if(n>limit)throw new IOException("Datei oder Sammlung zu groß.");out.write(b,0,len);if(digest!=null)digest.update(b,0,len);}if(n==0)throw new IOException("Datei ist leer.");return n;}
    private static void hashText(MessageDigest d,String text){byte[] b=text.getBytes(StandardCharsets.UTF_8);d.update(ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);}
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
    private static void remove(File f){if(f.isDirectory()){File[] list=f.listFiles();if(list!=null)for(File x:list)remove(x);}f.delete();}
}
