package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import com.deutschmeister.core.UpdateFeed;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Arrays;

/** User-approved, signed in-place Android updates; private library data is not touched. */
final class AppUpdate {
    private final Activity a;private boolean busy;
    AppUpdate(Activity a){this.a=a;}
    private String repo(){return a.getString(R.string.dm_update_repository);}
    private boolean alive(){return !a.isFinishing()&&!a.isDestroyed();}
    private void toast(String message){if(alive())Toast.makeText(a,message,Toast.LENGTH_LONG).show();}
    private long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    private long installed() throws Exception{return code(a.getPackageManager().getPackageInfo(a.getPackageName(),0));}
    void check(boolean manual){
        if(busy){if(manual)toast("Update wird bereits geprüft.");return;}
        busy=true;if(manual)toast("Suche nach App-Updates …");
        new Thread(()->{try{
            long current=installed();UpdateFeed.Release r=UpdateFeed.latest(repo());
            a.runOnUiThread(()->{busy=false;if(!alive())return;if(r.code<=current){if(manual)new AlertDialog.Builder(a).setTitle("App-Update").setMessage("Installierte Version: "+current+"\nOnline: "+r.version+" ("+r.code+")\nKein neueres Update gefunden.").setPositiveButton("OK",null).show();return;}
                new AlertDialog.Builder(a).setTitle("Neue Version: "+r.version).setMessage("Installiert: "+current+"\nOnline: "+r.version+" ("+r.code+")\nBibliothek, Lernfortschritt und Einstellungen bleiben erhalten. Jetzt herunterladen und installieren?")
                    .setPositiveButton("Jetzt aktualisieren",(d,w)->download(r)).setNegativeButton("Später",null).show();});
        }catch(Exception e){a.runOnUiThread(()->{busy=false;if(manual)toast("Update: "+e.getMessage());});}},"dm-update-check").start();
    }
    private void download(UpdateFeed.Release r){
        if(busy||!alive())return;
        if(!a.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(a).setTitle("Installation erlauben").setMessage("Android verlangt einmalig die Erlaubnis, Updates aus DeutschMeister zu installieren. Aktiviere sie in den Einstellungen und tippe danach erneut auf App-Update prüfen.")
                .setPositiveButton("Einstellungen",(d,w)->{try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));}catch(Exception e){toast("Bitte in Android die Installationsberechtigung prüfen.");}}).setNegativeButton("Abbrechen",null).show();return;}
        busy=true;ProgressDialog progress=new ProgressDialog(a);progress.setTitle("DeutschMeister aktualisieren");progress.setMessage("Download und Signaturprüfung …");progress.setIndeterminate(true);progress.setCancelable(false);progress.show();
        new Thread(()->{try{
            File file=UpdateApkProvider.apk(a);UpdateFeed.download(repo(),r,false,file,null);verify(file,r.code);
            a.runOnUiThread(()->{busy=false;if(!alive())return;progress.dismiss();try{
                Uri uri=Uri.parse("content://"+a.getPackageName()+".updates/apk");Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(android.content.ClipData.newRawUri("DeutschMeister update",uri));a.startActivity(i);
            }catch(Exception e){toast("Installation: "+e.getMessage());}});
        }catch(Exception e){UpdateApkProvider.apk(a).delete();a.runOnUiThread(()->{busy=false;if(alive()){progress.dismiss();toast("Update fehlgeschlagen: "+e.getMessage());}});}},"dm-update-download").start();
    }
    private void verify(File file,long expected) throws Exception {
        PackageManager pm=a.getPackageManager();int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo old=pm.getPackageInfo(a.getPackageName(),flags), newer=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags);
        if(newer==null||!a.getPackageName().equals(newer.packageName)||code(newer)!=expected||code(newer)<=code(old))throw new IOException("APK-Paket oder Version ungültig.");
        Signature[] before=Build.VERSION.SDK_INT>=28?old.signingInfo.getApkContentsSigners():old.signatures;
        Signature[] after=Build.VERSION.SDK_INT>=28?newer.signingInfo.getApkContentsSigners():newer.signatures;
        if(before==null||after==null||before.length==0||!new HashSet<>(Arrays.asList(before)).equals(new HashSet<>(Arrays.asList(after))))throw new IOException("APK-Signatur stimmt nicht mit installierter App überein.");
    }
}
