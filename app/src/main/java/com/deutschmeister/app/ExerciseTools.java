package com.deutschmeister.app;
import android.app.*;
import android.content.Context;
import android.widget.*;
import android.view.View;
import java.io.File;
import java.util.concurrent.*;
import com.deutschmeister.core.*;
/** Same private journal storage and online feedback contract as desktop. */
final class ExerciseTools {
    private static final ExecutorService IO=Executors.newFixedThreadPool(2);
    static JournalStore store(Context context){return JournalStore.open(new File(context.getNoBackupFilesDir(),"dm_journal_v1.properties").toPath());}
    static String[][] append(Context context,String[][] base,String route,String module){try{return SharedStudy.withPersonal(base,store(context).exercises(route,module),module);}catch(Exception e){android.util.Log.w("DMExercise","Eigene Aufgaben konnten nicht geladen werden",e);return base;}}
    static String[][] cards(DiktatActivity host,LernplanEngine.Kind kind){return append(host,LernplanMaterial.forKind(kind,host.learningRoute()),host.learningRoute().name(),kind.name());}
    static int color(int state){return state==ExerciseFeedback.CORRECT?0xff69df91:state==ExerciseFeedback.DIFFERENT?0xffff7979:0xffffc76b;}
    static void feedback(TextView label,int state){label.setText(ExerciseFeedback.label(state));label.setTextColor(color(state));}
    static void add(Activity host,String route,String module,Runnable saved){
        LinearLayout form=new LinearLayout(host);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(20,8,20,8);
        EditText task=new EditText(host),solution=new EditText(host),note=new EditText(host);
        task.setHint("Aufgabe / Ausgangssatz");solution.setHint("Musterlösung auf Deutsch");note.setHint("Erklärung / Notiz (optional)");for(EditText field:new EditText[]{task,solution,note}){field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setMinLines(2);form.addView(field);}
        ScrollView scroll=new ScrollView(host);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle("Eigene Aufgabe hinzufügen").setView(scroll).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String a=task.getText().toString(),b=solution.getText().toString(),c=note.getText().toString();if(a.trim().isEmpty()||b.trim().isEmpty()){task.setError("Aufgabe und Lösung eingeben");return;}dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);IO.execute(()->{try{store(host).addExercise(route,module,a,b,c);host.runOnUiThread(()->{if(!host.isFinishing()&&!host.isDestroyed()){dialog.dismiss();Toast.makeText(host,"Aufgabe lokal gespeichert",Toast.LENGTH_SHORT).show();saved.run();}});}catch(Exception e){host.runOnUiThread(()->{if(dialog.isShowing()){task.setError(e.getMessage());dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);}});}});}));
        dialog.show();
    }
    static void review(Activity host,String task,String expected,String answer,TextView target,java.util.function.Supplier<String> current){
        if(answer.trim().isEmpty()){feedback(target,ExerciseFeedback.EMPTY);return;}
        new AlertDialog.Builder(host).setTitle("Antwort online prüfen?").setMessage("Aufgabe, Musterlösung und deine Antwort werden zur KI-Korrektur an Groq übertragen. Nur mit deiner Zustimmung; API-Limits/Kosten sind möglich.").setNegativeButton("Abbrechen",null).setPositiveButton("Prüfen",(d,w)->{
            target.setTextColor(0xffffc76b);target.setText("KI prüft …");IO.execute(()->{
                try{String key=SatzKeyStore.load(host);String[] r=JournalAI.checkExercise(key,task,expected,answer);
                    host.runOnUiThread(()->{if(host.isFinishing()||host.isDestroyed()||!target.isAttachedToWindow()||!answer.equals(current.get()))return;int c=r[0].equals("correct")?0xff69df91:r[0].equals("needs_correction")?0xffff7979:0xffffc76b;target.setTextColor(c);target.setText((r[0].equals("correct")?"✓ KI: Richtig":r[0].equals("needs_correction")?"KI: Korrektur":"KI: Unsicher")+"\n"+r[2]+(r[1].isEmpty()?"":"\n\n"+r[1]));});
                }catch(Exception e){host.runOnUiThread(()->{if(!host.isFinishing()&&!host.isDestroyed()&&target.isAttachedToWindow()&&answer.equals(current.get())){target.setTextColor(0xffffc76b);target.setText("KI nicht verfügbar: "+e.getMessage()+" · Antwort bleibt gespeichert.");}});}
            });
        }).show();
    }
}
