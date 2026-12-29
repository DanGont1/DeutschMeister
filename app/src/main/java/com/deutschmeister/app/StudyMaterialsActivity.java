package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;

/** Offline study workspace; isolated from existing learning preferences and SQLite library. */
public final class StudyMaterialsActivity extends Activity {
    private static final String ORIGIN="https://appassets.androidplatform.net";
    private static final int PICK=7201, SAVE=7202;
    private static final long MAX_EXPORT=500L*1024*1024;
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private TextToSpeech tts;
    private boolean voiceReady;
    private File pending;
    private FileOutputStream exportStream;
    private long written;
    private String exportToken,exportName;
    private boolean saveOpen;
    @Override public void onCreate(Bundle b){super.onCreate(b);
        if(b!=null){String path=b.getString("pending");if(path!=null){File f=new File(getCacheDir(),path);if(f.isFile())pending=f;}saveOpen=b.getBoolean("saveOpen");}
        web=new WebView(this);web.setBackgroundColor(0xff101b2b);setContentView(web);
        web.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});web.requestApplyInsets();
        WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(true);settings.setMediaPlaybackRequiresUserGesture(true);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Bridge(),"DMAndroid");
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView v,String url){
                if(!Design.isNight())v.evaluateJavascript("(()=>{const s=document.createElement('style');s.textContent=':root{color-scheme:light;--bg:#f5ecd9;--panel:#fff8ec;--text:#143b40;--muted:#4c6567;--gold:#894c15;--green:#116b62;--red:#ad3229}.card{background:var(--panel);border-color:#b9c9be}.rewrite textarea{caret-color:var(--text)}.ink span[style*=\"255, 255, 255\"]{color:var(--text)!important}.ink span[style*=\"255, 119, 119\"]{color:var(--red)!important;background:#f8ddd8!important}.ink span[style*=\"114, 230, 154\"]{color:var(--green)!important}';document.head.appendChild(s)})()",null);
                String cat=getIntent().getStringExtra("dm_category");if(cat!=null&&Arrays.asList("all","hoeren","lesen","sprachbausteine","forum","beschwerde").contains(cat))v.evaluateJavascript("if(window.dmSelectCategory)window.dmSelectCategory("+org.json.JSONObject.quote(cat)+");",null);}

            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().equals(ORIGIN+"/study.html");}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                String url=r.getUrl().toString();
                if(url.equals(ORIGIN+"/study.html"))try{return new WebResourceResponse("text/html","UTF-8",getAssets().open("dm24_study.html"));}catch(IOException ignored){}
                if(url.startsWith("blob:")||url.startsWith("data:"))return null;
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onJsConfirm(WebView v,String url,String message,JsResult result){new AlertDialog.Builder(StudyMaterialsActivity.this).setMessage(message).setPositiveButton("OK",(d,w)->result.confirm()).setNegativeButton("Abbrechen",(d,w)->result.cancel()).setOnCancelListener(d->result.cancel()).show();return true;}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> cb,FileChooserParams params){
                if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
                try{startActivityForResult(i,PICK);return true;}catch(Exception e){chooser.onReceiveValue(null);chooser=null;return false;}
            }
        });
        tts=new TextToSpeech(this,status->{if(status!=TextToSpeech.SUCCESS||tts==null)return;try{Set<Voice> voices=tts.getVoices();if(voices!=null)for(Voice v:voices){if("de".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()&&tts.setVoice(v)==TextToSpeech.SUCCESS){voiceReady=true;tts.setSpeechRate(.92f);break;}}}catch(Exception ignored){}});
        web.loadUrl(ORIGIN+"/study.html");
    }
    private void toast(String msg){runOnUiThread(()->Toast.makeText(this,msg,Toast.LENGTH_LONG).show());}
    private void closeStream(){if(exportStream!=null)try{exportStream.close();}catch(IOException ignored){}exportStream=null;}
    private final class Bridge {
        private com.deutschmeister.core.InlineReview review;
        @JavascriptInterface public synchronized String checkDraft(String text,String expected){
            if(text==null||expected==null||text.length()>200000||expected.length()>200000)return "";
            review=com.deutschmeister.core.InlineReview.guided(text,expected,1);
            return marks();
        }
        @JavascriptInterface public synchronized String editDraft(int offset,int removed,String added,boolean overwrite){
            if(review==null||offset<0||removed<0||offset>review.text().length()
                ||removed>review.text().length()-offset||added==null
                ||review.text().length()-removed+added.length()>200000)return "";
            review.change(offset,removed,added,overwrite);
            return marks();
        }
        private String marks(){
            StringBuilder ink=new StringBuilder();
            int len=review.text().length();
            for(int i=0;i<len;i++){
                boolean gap=review.mark(i);
                ink.append((char)('1'+review.color(i)+(gap?3:0)));
            }
            return new org.json.JSONArray().put(review.text()).put(ink.toString()).put(review.status()).put(review.complete()).toString();
        }
        @JavascriptInterface public void voices(){runOnUiThread(()->Listening.manage(StudyMaterialsActivity.this,tts,()->{}));}
        @JavascriptInterface public void tempo(){runOnUiThread(()->Listening.tempo(StudyMaterialsActivity.this));}
        @JavascriptInterface public void speak(String text){runOnUiThread(()->{if(voiceReady&&tts!=null&&Listening.apply(StudyMaterialsActivity.this,tts)){tts.stop();String[] parts=text.split("(?<=[.!?])\\s+");StringBuilder s=new StringBuilder();int n=0;for(String p:parts){if(s.length()+p.length()>3000&&s.length()>0){Listening.dictate(StudyMaterialsActivity.this,tts,s.toString(),n++==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,"dm24_"+n);s.setLength(0);}while(p.length()>3000){if(s.length()>0){Listening.dictate(StudyMaterialsActivity.this,tts,s.toString(),n++==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,"dm24_"+n);s.setLength(0);}Listening.dictate(StudyMaterialsActivity.this,tts,p.substring(0,3000),n++==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,"dm24_"+n);p=p.substring(3000);}s.append(p).append(' ');}if(s.length()>0)Listening.dictate(StudyMaterialsActivity.this,tts,s.toString(),n==0?TextToSpeech.QUEUE_FLUSH:TextToSpeech.QUEUE_ADD,"dm24_end");}else toast("Deutsche Offline-Stimme fehlt. Bitte Android-Sprachausgabe installieren.");});}
        @JavascriptInterface public void stop(){runOnUiThread(()->{if(tts!=null)tts.stop();});}
        @JavascriptInterface public void home(){runOnUiThread(()->finish());}
        @JavascriptInterface public synchronized String beginExport(String name){if(saveOpen||exportStream!=null)return "";try{pending=File.createTempFile("dm24_export_",".tmp",getCacheDir());exportStream=new FileOutputStream(pending);written=0;exportToken=UUID.randomUUID().toString();exportName=name.replaceAll("[^A-Za-z0-9._-]","_");return exportToken;}catch(Exception e){closeStream();return "";}}
        @JavascriptInterface public synchronized boolean appendExport(String token,String chunk){if(!token.equals(exportToken)||exportStream==null)return false;try{byte[] data=Base64.decode(chunk,Base64.DEFAULT);if(written+data.length>MAX_EXPORT)throw new IOException();exportStream.write(data);written+=data.length;return true;}catch(Exception e){closeStream();if(pending!=null)pending.delete();pending=null;exportToken=null;return false;}}
        @JavascriptInterface public synchronized void cancelExport(String token){if(token.equals(exportToken)&&!saveOpen){closeStream();if(pending!=null)pending.delete();pending=null;exportToken=null;}}
        @JavascriptInterface public synchronized boolean finishExport(String token){if(!token.equals(exportToken)||exportStream==null)return false;closeStream();exportToken=null;saveOpen=true;runOnUiThread(()->{try{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(exportName.endsWith(".json")?"application/json":"application/zip");i.putExtra(Intent.EXTRA_TITLE,exportName);startActivityForResult(i,SAVE);}catch(Exception e){saveOpen=false;if(pending!=null)pending.delete();pending=null;toast("Export konnte nicht gespeichert werden.");}});return true;}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==PICK){ValueCallback<Uri[]> cb=chooser;chooser=null;if(cb!=null)cb.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);}
        if(request==SAVE){final File src=pending;pending=null;saveOpen=false;if(src==null)return;if(result!=RESULT_OK||data==null||data.getData()==null){src.delete();return;}Uri target=data.getData();new Thread(()->{try(InputStream in=new FileInputStream(src);OutputStream out=getContentResolver().openOutputStream(target)){if(out==null)throw new IOException();byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);toast("Lernpaket gespeichert.");}catch(Exception e){toast("Export fehlgeschlagen. Bitte erneut versuchen.");}finally{src.delete();}}).start();}
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(pending!=null&&saveOpen)b.putString("pending",pending.getName());b.putBoolean("saveOpen",saveOpen);}
    @Override protected void onPause(){super.onPause();if(tts!=null)tts.stop();if(web!=null)web.onPause();}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override public void onBackPressed(){if(web!=null)web.evaluateJavascript("if(window.dmBack)dmBack();",null);else finish();}
    @Override protected void onDestroy(){if(chooser!=null){chooser.onReceiveValue(null);chooser=null;}if(tts!=null){tts.stop();tts.shutdown();}closeStream();if(pending!=null&&!saveOpen)pending.delete();if(web!=null){web.removeJavascriptInterface("DMAndroid");web.destroy();}super.onDestroy();}
}
