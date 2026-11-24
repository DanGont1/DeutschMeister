package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.TextView;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.util.Locale;

/** German -> Romanian translation. Network model download ONLY via explicit settings action.
 * All runtime translations run on-device. Curated translations always take precedence.
 * Auto-translations are cached separately and labeled as such.
 */
public final class OfflineRomanianTranslator {
    private static final String PREF="deutschmeister_ro_translation_cache_v40";
    private OfflineRomanianTranslator() {}
    public interface Result { void done(String message); }
    private static Translator create(){
        return Translation.getClient(new TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.GERMAN)
            .setTargetLanguage(TranslateLanguage.ROMANIAN).build());
    }
    public static void install(Context ctx,Result cb){
        final Translator client=create();
        client.downloadModelIfNeeded(new DownloadConditions.Builder().requireWifi().build())
            .addOnSuccessListener(v->{client.close();cb.done("✓ Sprachpaket bereit. Deutsch → Rumänisch funktioniert offline.");})
            .addOnFailureListener(e->{client.close();cb.done("✗ Sprachpaket konnte nicht geladen werden: "+e.getMessage());});
    }
    public static void status(Context ctx,Result cb){
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
           .addOnSuccessListener(models->{
               boolean de=false,ro=false;
               for(TranslateRemoteModel m:models){
                   if(TranslateLanguage.GERMAN.equals(m.getLanguage()))de=true;
                   if(TranslateLanguage.ROMANIAN.equals(m.getLanguage()))ro=true;
               }
               cb.done(de&&ro?"✓ Deutsch und Rumänisch installiert (offline).":
                   "Sprachpaket fehlt. Bitte über WLAN installieren.");
           }).addOnFailureListener(e->cb.done("Status nicht verfügbar: "+e.getMessage()));
    }
    public static void afterAnswer(Context context,String german,String verified,TextView target){
        if(target==null||german==null||german.trim().isEmpty())return;
        SharedPreferences choices=context.getSharedPreferences("deutschmeister_settings",Context.MODE_PRIVATE);
        if(!"ro".equals(choices.getString("translation","de")))return;
        if(verified!=null&&!verified.trim().isEmpty()){
            target.append("\nRO (geprüft): "+verified.trim());return;
        }
        SharedPreferences cache=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String cached=cache.getString(german.trim(),"");
        if(!cached.isEmpty()){
            target.append("\nRO (automatisch · offline): "+cached);return;
        }
        target.append("\nRO: Übersetzung wird offline geprüft …");
        final Translator translator=create();
        // IMPORTANT: no downloadModelIfNeeded here. Training must never trigger mobile downloads.
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
          .addOnSuccessListener(models->{
              boolean de=false,ro=false;
              for(TranslateRemoteModel model:models){
                  if(TranslateLanguage.GERMAN.equals(model.getLanguage()))de=true;
                  if(TranslateLanguage.ROMANIAN.equals(model.getLanguage()))ro=true;
              }
              if(!(de&&ro)){
                  translator.close();target.append("\nSprachpaket fehlt: Einstellungen → Übersetzer installieren.");return;
              }
              translator.translate(german.trim()).addOnSuccessListener(result->{
                  translator.close();
                  if(result!=null&&!result.trim().isEmpty()){
                      cache.edit().putString(german.trim(),result).apply();
                      target.append("\nRO (automatisch · offline): "+result);
                  }else target.append("\nÜbersetzung nicht verfügbar.");
              }).addOnFailureListener(e->{translator.close();target.append("\nOffline-Übersetzung nicht verfügbar.");});
          }).addOnFailureListener(e->{translator.close();target.append("\nSprachpaketstatus konnte nicht geprüft werden.");});
    }
}
