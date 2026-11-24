package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.content.Intent;
import java.util.Locale;

/** Personal library. Existing SQLite content is read and written without mutation. */
public class PersonalLibraryActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105);
    private static final int TEXT=Color.rgb(239,243,249),MUTED=Color.rgb(174,189,206),BORDER=Color.rgb(63,82,108);
    private PersonalLibraryDatabase database;
    private PersonalKnowledgeEngine engine;
    private LinearLayout root,results;
    private EditText materialInput,search;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);database=new PersonalLibraryDatabase(this);engine=new PersonalKnowledgeEngine(this);if(getIntent().getBooleanExtra("show_review",false))showReview();else showLibrary();}
    private GradientDrawable panel(){GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(12));d.setStroke(dp(1),BORDER);return d;}
    private TextView text(LinearLayout p,String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);t.setPadding(dp(7),dp(8),dp(7),dp(8));
        if(bold)t.setTypeface(null,Typeface.BOLD);p.addView(t);return t;
    }
    private Button button(LinearLayout p,String label,View.OnClickListener action){
        Button b=new Button(this);b.setText(label);b.setTextSize(15);b.setAllCaps(false);b.setTextColor(TEXT);
        b.setBackgroundTintList(null);b.setBackground(panel());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(51));lp.setMargins(0,dp(6),0,dp(6));p.addView(b,lp);b.setOnClickListener(action);return b;
    }
    private EditText field(LinearLayout p,String hint,boolean multi){
        EditText e=new EditText(this);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(TEXT);e.setTextSize(17);
        e.setSingleLine(!multi);if(multi)e.setMinLines(2);e.setBackgroundTintList(ColorStateList.valueOf(GOLD));p.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
    }
    private void showLibrary(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(24),dp(20),dp(38));scroll.addView(root);setContentView(scroll);
        text(root,"DEUTSCHMEISTER",18,GOLD,true).setGravity(Gravity.CENTER);
        text(root,"➕ Eigene Wörter und Sätze",23,TEXT,true);
        text(root,"Dein Text bleibt unverändert. Das Niveau und bekannte Regeln werden offline geschätzt.",14,MUTED,false);
        materialInput=field(root,"Neues Wort oder vollständigen Satz eingeben ...",true);
        button(root,"💾 Speichern und analysieren",v->saveMaterial());
        text(root,"MEINE SAMMLUNG",18,GOLD,true);
        search=field(root,"🔎 In eigenen Einträgen suchen ...",false);
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);root.addView(results);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int n,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){render(s.toString());}public void afterTextChanged(Editable e){}});
        render("");
        button(root,"🔎 Nicht erkannte Sätze",v->showReview());
        button(root,"← Zurück",v->finish());
    }
    private void saveMaterial(){
        final String original=materialInput.getText().toString().trim();
        if(original.isEmpty()){materialInput.setError("Bitte einen Text eingeben.");return;}
        String existing=database.findDuplicate(original);
        if(existing!=null){
            new AlertDialog.Builder(this)
                .setTitle("Eintrag bereits vorhanden")
                .setMessage("Dieser Eintrag ist bereits gespeichert (Satzzeichen, Groß-/Kleinschreibung und Leerzeichen werden beim Vergleich ignoriert):\n\n"+existing)
                .setPositiveButton("OK",null).show();
            return;
        }
        PersonalKnowledgeEngine.Analysis a=engine.analyze(original);
        LinearLayout frame=new LinearLayout(this);frame.setOrientation(LinearLayout.VERTICAL);frame.setPadding(dp(16),dp(6),dp(16),dp(6));
        text(frame,"ORIGINAL (unverändert):\n"+original,17,TEXT,true);
        text(frame,"Automatisch erkannt: "+a.level+(a.confident?" (geschätzt)":" (unsicher)")+"\nVerb: "+(a.verb.isEmpty()?"nicht erkannt":a.verb)+"\nGrammatik: "+a.grammar+"\nKasus: "+a.caseName+"\n"+a.caseReason+"\nRegister: "+a.register+"\nBereich: "+a.category,14,MUTED,false);
        if(!a.confident || "Grundstruktur".equals(a.grammar) || (a.caseName.startsWith("nicht eindeutig") && a.caseReason.contains("Wechsel"))){
            text(frame,"⚠ Nicht sicher erkannt: "+(a.verb.isEmpty()?"Verb nicht erkannt; ":"")
                +(a.caseName.startsWith("nicht eindeutig")?"Kasus nicht eindeutig; ":"")
                +"Grammatik/Niveau bitte prüfen. Der Satz kommt in die Prüfliste.",14,GOLD,true);
        }
        text(frame,"Geprüfte neue Varianten: "+engine.variants(original).size()+". Der Originalsatz bleibt unverändert.",13,GOLD,false);
        new AlertDialog.Builder(this).setTitle("Automatisch einordnen und speichern").setView(frame)
            .setPositiveButton("Speichern",(dialog,which)->{
                String duplicate=database.findDuplicate(original);
                if(duplicate!=null){
                    new AlertDialog.Builder(this)
                        .setTitle("Eintrag bereits vorhanden")
                        .setMessage("Bereits gespeichert:\n\n"+duplicate)
                        .setPositiveButton("OK",null).show();
                    return;
                }
                long id=database.addMaterial(original);
                if(id>0){
                    if(!a.confident || "Grundstruktur".equals(a.grammar)
                        || (a.caseName.startsWith("nicht eindeutig") && a.caseReason.contains("Wechsel"))){
                        String reason=(a.verb.isEmpty()?"Verb nicht sicher erkannt. ":"")
                            +(a.caseName.startsWith("nicht eindeutig")?"Kasus nicht eindeutig. ":"")
                            +"Erkannte Grammatik: "+a.grammar+". Niveau geschätzt: "+a.level;
                        ReviewJournal.add(this,id,original,reason);
                    }
                    showLibrary();
                }
                else new AlertDialog.Builder(this).setMessage("Speichern fehlgeschlagen.").setPositiveButton("OK",null).show();
            }).setNegativeButton("Abbrechen",null).show();
    }

    private void render(String filter){if(results==null)return;results.removeAllViews();int count=0;
        try(Cursor cur=database.getAllMaterials()){
            int idCol=cur.getColumnIndexOrThrow("id"),contentCol=cur.getColumnIndexOrThrow("content");
            while(cur.moveToNext()){
                long id=cur.getLong(idCol);String original=cur.getString(contentCol);
                PersonalKnowledgeEngine.Analysis a=engine.analyze(original);String lvl=engine.level(id,original);
                String searchable=(original+" "+lvl+" "+a.verb+" "+a.grammar+" "+a.register).toLowerCase(Locale.GERMAN);
                if(!searchable.contains(filter.toLowerCase(Locale.GERMAN)))continue;count++;
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(11),dp(9),dp(11),dp(9));card.setBackground(panel());
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(8),0,dp(8));results.addView(card,cp);
                text(card,lvl+" • "+a.category+" • "+a.register,14,GOLD,true);
                text(card,original,18,TEXT,true);
                text(card,"Verb: "+(a.verb.isEmpty()?"–":a.verb)+"  |  "+a.grammar+"\nKasus: "+a.caseName+"\n"+(engine.isOverridden(id)?"Niveau manuell bestätigt":"Niveau automatisch geschätzt")+" • "+engine.variants(original).size()+" geprüfte Varianten",13,MUTED,false);
                button(card,"⚙ Niveau korrigieren (optional)",v->{
                    String[] levels={"A1","A2","B1","B2","C1"};
                    new AlertDialog.Builder(this).setTitle("Niveau für diesen Satz festlegen")
                    .setItems(levels,(dialog,selected)->{engine.setLevel(id,levels[selected]);render(search.getText().toString());})
                    .setNegativeButton("Abbrechen",null).show();
                });
                button(card,"✍ Original üben",v->{Intent i=new Intent(this,LearningActivity.class);i.putExtra("practice_card_id","PERSONAL_"+id);startActivity(i);});
                if(!engine.variants(original).isEmpty())button(card,"🔁 Varianten anzeigen",v->new AlertDialog.Builder(this).setTitle("Geprüfte Varianten").setItems(engine.variants(original).toArray(new String[0]),(dialog,n)->{
                    Intent i=new Intent(this,LearningActivity.class);i.putExtra("practice_card_id","PVAR_"+id+"_"+(n+1));startActivity(i);
                }).setNegativeButton("Schließen",null).show());
                button(card,"🗑 Löschen",v->new AlertDialog.Builder(this).setTitle("Original löschen?").setMessage("Auch die abgeleiteten Übungen verschwinden.").setPositiveButton("Löschen",(d,w)->{database.deleteMaterial(id);render(search.getText().toString());}).setNegativeButton("Abbrechen",null).show());
            }
        }catch(Exception ex){text(results,"Fehler beim Laden der Sammlung.",15,MUTED,false);}
        if(count==0)text(results,"Keine passenden Einträge.",15,MUTED,false);
    }
    private void showReview(){
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(25),dp(20),dp(30));scroll.addView(root);setContentView(scroll);
        text(root,"DEUTSCHMEISTER",18,GOLD,true).setGravity(Gravity.CENTER);
        text(root,"🔎 Nicht erkannte Sätze",23,TEXT,true);
        text(root,"Hier stehen Sätze, bei denen die Offline-Regeln keine sichere Zuordnung gefunden haben. Die Originale bleiben unverändert.",14,MUTED,false);
        java.util.List<ReviewJournal.Entry> items=ReviewJournal.all(this);
        text(root,items.size()+" offene Einträge",15,GOLD,true);
        for(ReviewJournal.Entry e:items){
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12),dp(10),dp(12),dp(10));card.setBackground(panel());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(8),0,dp(8));root.addView(card,lp);
            text(card,e.sentence,17,TEXT,true);text(card,e.reason,14,MUTED,false);
            button(card,"✓ Als geprüft markieren",v->{ReviewJournal.remove(this,e.id);showReview();});
        }
        button(root,"← Zurück",v->{getIntent().removeExtra("show_review");showLibrary();});
    }
    @Override protected void onDestroy(){if(database!=null)database.close();super.onDestroy();}
}
