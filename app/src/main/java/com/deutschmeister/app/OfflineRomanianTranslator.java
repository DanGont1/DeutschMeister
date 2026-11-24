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

/**
 * German -> Romanian. Existing curated whole-sentence translations have priority;
 * short dictionary glosses are NOT treated as whole-sentence translations.
 * All actual translation runs on device. Downloads are only initiated from Settings.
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
    private static int words(String s){
        String trimmed=s==null?"":s.trim();
        if(trimmed.isEmpty())return 0;
        return trimmed.split("\\s+").length;
    }
    /**
     * For a complete German sentence (4+ words), an extremely short translation
     * is usually a lemma/gloss (e.g. "Ich habe eine Frage." -> "a avea").
     * It is safer to translate the entire German sentence than display a gloss
     * as if it were a verified translation of that sentence.
     * Short sentences preserve their supplied translations.
     */
    private static boolean validSentenceTranslation(String german,String translated){
        if(translated==null||translated.trim().isEmpty())return false;
        int deWords=words(german),roWords=words(translated);
        if(deWords>=4 && roWords<=2)return false;
        if(deWords>=3 && translated.trim().matches("(?iu)^a\\s+[^\\s.!?,;:]+[.!?]?$"))return false;
        return true;
    }
    public static void afterAnswer(Context context,String german,String verified,TextView target){
        if(target==null||german==null||german.trim().isEmpty())return;
        SharedPreferences choices=context.getSharedPreferences("deutschmeister_settings",Context.MODE_PRIVATE);
        if(!"ro".equals(choices.getString("translation","de")))return;
        String sentence=german.trim();
        if(validSentenceTranslation(sentence,verified)){
            target.append("\nRO (geprüft): "+verified.trim());return;
        }
        SharedPreferences cache=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String cached=cache.getString(sentence,"");
        if(!cached.trim().isEmpty()){
            target.append("\nRO (automatisch · offline): "+cached);return;
        }
        target.append("\nRO: Ganze Satzübersetzung wird offline erstellt …");
        final Translator translator=create();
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
              translator.translate(sentence).addOnSuccessListener(result->{
                  translator.close();
                  if(result!=null&&!result.trim().isEmpty()){
                      cache.edit().putString(sentence,result).apply();
                      target.append("\nRO (automatisch · offline): "+result);
                  }else target.append("\nÜbersetzung nicht verfügbar.");
              }).addOnFailureListener(e->{translator.close();target.append("\nOffline-Übersetzung nicht verfügbar.");});
          }).addOnFailureListener(e->{translator.close();target.append("\nSprachpaketstatus konnte nicht geprüft werden.");});
    }

    /** A single, replaceable output line for the full sentence or the spoken feedback.
     * Does not download anything during a test. Existing curated translations win.
     */
    public static void afterAnswerInto(Context context,String german,String verified,
                                       TextView target,String kind){
        if(target==null)return;
        SharedPreferences choices=context.getSharedPreferences("deutschmeister_settings",Context.MODE_PRIVATE);
        if(!"ro".equals(choices.getString("translation","de"))){target.setText("");return;}
        if(german==null||german.trim().isEmpty()){target.setText("");return;}
        final String sentence=german.trim();
        final String label="RO · "+kind+": ";
        if(validSentenceTranslation(sentence,verified)){
            target.setText(label+verified.trim());return;
        }
        SharedPreferences cache=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String existing=cache.getString(sentence,"");
        if(!existing.trim().isEmpty()){
            target.setText(label+existing);return;
        }
        target.setText(label+"Übersetzung wird vorbereitet …");
        final Translator translator=create();
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
          .addOnSuccessListener(models->{
              boolean de=false,ro=false;
              for(TranslateRemoteModel model:models){
                  if(TranslateLanguage.GERMAN.equals(model.getLanguage()))de=true;
                  if(TranslateLanguage.ROMANIAN.equals(model.getLanguage()))ro=true;
              }
              if(!(de&&ro)){
                  translator.close();target.setText(label+"Sprachpaket fehlt.");return;
              }
              translator.translate(sentence).addOnSuccessListener(result->{
                  translator.close();
                  if(result!=null&&!result.trim().isEmpty()){
                      cache.edit().putString(sentence,result).apply();
                      target.setText(label+result);
                  }else target.setText(label+"Keine Übersetzung verfügbar.");
              }).addOnFailureListener(e->{
                  translator.close();target.setText(label+"Offline-Übersetzung nicht verfügbar.");
              });
          }).addOnFailureListener(e->{
              translator.close();target.setText(label+"Sprachpaketstatus nicht verfügbar.");
          });
    }
}
