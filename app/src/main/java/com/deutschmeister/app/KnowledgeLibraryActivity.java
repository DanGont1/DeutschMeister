package com.deutschmeister.app;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.content.res.ColorStateList;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** Offline searchable German knowledge library. Indexed sections, not one long grammar page. */
public final class KnowledgeLibraryActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31), PANEL=Color.rgb(29,43,63), BORDER=Color.rgb(63,82,108), GOLD=Color.rgb(215,177,105), WHITE=Color.rgb(239,243,249), MUTED=Color.rgb(174,189,206), GREEN=Color.rgb(113,204,167);
    private JSONArray entries=new JSONArray();
    private JSONArray cases=new JSONArray();
    private LinearLayout root, results;
    private String section="", level="";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);try(InputStream in=getAssets().open("knowledge_library_v32.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
        entries=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("entries");
    }catch(Exception e){}
        try(InputStream in=getAssets().open("grammar_cases_v34.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            cases=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)).getJSONArray("entries");
        }catch(Exception ignored){}
        if(getIntent().getBooleanExtra("open_cases",false))showCases();else showIndex();}
    private GradientDrawable shape(){GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(11));d.setStroke(dp(1),BORDER);return d;}
    private void screen(String title){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(26),dp(18),dp(35));scroll.addView(root);setContentView(scroll);
        text(root,"DEUTSCHMEISTER",17,GOLD,true).setGravity(Gravity.CENTER);
        text(root,title,23,WHITE,true);
    }
    private TextView text(LinearLayout parent,String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(8),dp(9),dp(8),dp(9));if(bold)t.setTypeface(null,Typeface.BOLD);parent.addView(t);return t;}
    private Button btn(LinearLayout parent,String value,View.OnClickListener click){Button b=new Button(this);b.setAllCaps(false);b.setText(value);b.setTextSize(15);b.setTextColor(WHITE);b.setBackgroundTintList(null);b.setBackground(shape());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(51));p.setMargins(0,dp(5),0,dp(5));parent.addView(b,p);b.setOnClickListener(click);return b;}
    private int count(String category,String lev){int n=0;for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e!=null&&(category.isEmpty()||category.equals(e.optString("kind")))&&(lev.isEmpty()||lev.equals(e.optString("level"))))n++;}return n;}
    private void showIndex(){section="";level="";screen("📖 Wissensbibliothek A1–C1");text(root,"Wähle einen Bereich. In jedem Bereich kannst du suchen und Beispielsätze öffnen.",15,MUTED,false);
        text(root,"GRAMMATIK NACH NIVEAU",15,GOLD,true);
        for(String lvl:new String[]{"A1","A2","B1","B2","C1"})btn(root,lvl+"  •  "+count("Grammatik",lvl)+" Regeln",v->showSection("Grammatik",lvl));
        btn(root,"⚖ Kasus, Artikel & Satzbau • Regeln und Beispiele",v->showCases());
        text(root,"WORTSCHATZ UND PRÜFUNG",15,GOLD,true);
        for(String k:new String[]{"Verben","Wortschatz","Forum-Redemittel","Beschwerde/E-Mail"})btn(root,k+"  •  "+count(k,"")+" Einträge",v->showSection(k,""));
        btn(root,"➕ Eigene Wörter und Sätze",v->startActivity(new Intent(this,PersonalLibraryActivity.class)));
        btn(root,"Meine Sammlung • eigene Wörter und Sätze",v->showPersonal());
        btn(root,"← Zurück",v->finish());}
    private void showCases(){section="Kasus";level="";screen("⚖ Kasus, Artikel & Satzbau");
        text(root,"Regeln auf Deutsch. Die Erkennung deiner Sätze verwendet eindeutige Muster; bei Zweifeln bleibt der Kasus offen.",14,MUTED,false);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(MUTED);
        search.setHint("🔎 Akkusativ, Dativ, Genitiv, Präposition ...");root.addView(search);
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);root.addView(results);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){renderCases(s.toString());}public void afterTextChanged(Editable e){}});
        renderCases("");btn(root,"← Zurück zur Übersicht",v->showIndex());
    }
    private void renderCases(String q){results.removeAllViews();int matches=0;
        for(int i=0;i<cases.length();i++){JSONObject e=cases.optJSONObject(i);if(e==null)continue;
            String hay=(e.optString("title")+" "+e.optString("explain")+" "+e.optString("example")+" "+e.optString("tags")).toLowerCase(Locale.GERMAN);
            if(!hay.contains(q.toLowerCase(Locale.GERMAN)))continue;matches++;
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));card.setBackground(shape());
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(7),0,dp(7));results.addView(card,cp);
            text(card,e.optString("level")+" • "+e.optString("title"),17,GOLD,true);
            text(card,e.optString("explain"),15,MUTED,false);
            text(card,"Beispiel: "+e.optString("example"),16,WHITE,false);
            btn(card,"✍ Satz üben",v->{Intent in=new Intent(this,LearningActivity.class);in.putExtra("practice_card_id","RULE34_"+e.optString("id"));startActivity(in);});
        }
        if(matches==0)text(results,"Keine Einträge gefunden.",15,MUTED,false);
    }
    private void showPersonal(){section="Meine Sammlung";level="";screen("📘 Meine Sammlung");
        text(root,"Eigene Einträge aus deinem Gerät. Neue Sätze kannst du im Bereich Eigene Wörter & Sätze hinzufügen.",14,MUTED,false);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(MUTED);search.setHint("Suchen ...");root.addView(search);
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);root.addView(results);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int c,int a){}public void onTextChanged(CharSequence s,int start,int before,int count){renderPersonal(s.toString());}public void afterTextChanged(Editable e){}});
        renderPersonal("");btn(root,"← Zurück zur Übersicht",v->showIndex());
    }
    private void renderPersonal(String q){results.removeAllViews();int count=0;
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(this);android.database.Cursor cur=db.getAllMaterials()){
            int idCol=cur.getColumnIndexOrThrow("id"),contentCol=cur.getColumnIndexOrThrow("content");
            while(cur.moveToNext()){
                String value=cur.getString(contentCol);if(!value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))continue;count++;
                String id="PERSONAL_"+cur.getLong(idCol);
                PersonalKnowledgeEngine knowledge=new PersonalKnowledgeEngine(this);
                PersonalKnowledgeEngine.Analysis info=knowledge.analyze(value);
                text(results,knowledge.level(cur.getLong(idCol),value)+" • "+info.grammar+" • "+info.register,14,GOLD,true);
                text(results,value,17,WHITE,false);
                btn(results,"✍ Üben",v->{Intent in=new Intent(this,LearningActivity.class);in.putExtra("practice_card_id",id);startActivity(in);});
            }
        }catch(Exception ex){text(results,"Persönliche Einträge konnten nicht geladen werden.",14,MUTED,false);}
        if(count==0)text(results,"Noch keine passenden Einträge.",14,MUTED,false);
    }
    private void showSection(String kind,String lvl){section=kind;level=lvl;screen("📚 "+kind+(lvl.isEmpty()?"":" • "+lvl));
        text(root,"🔎 Suche nach Wort, Regel, Präposition oder Niveau",14,MUTED,false);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(MUTED);search.setTextSize(16);search.setHint("Suchen ...");search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);root.addView(search);
        if(lvl.isEmpty()){LinearLayout tabs=new LinearLayout(this);tabs.setOrientation(LinearLayout.HORIZONTAL);root.addView(tabs);
            // Compact level selector; blank means all levels.
            for(String l:new String[]{"Alle","A1","A2","B1","B2","C1"}){
                Button b=new Button(this);b.setText(l);b.setTextSize(11);b.setAllCaps(false);b.setTextColor(WHITE);b.setBackgroundTintList(ColorStateList.valueOf(PANEL));tabs.addView(b,new LinearLayout.LayoutParams(0,dp(44),1));b.setOnClickListener(v->{level=l.equals("Alle")?"":l;render(search.getText().toString());});
            }
        }
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);root.addView(results);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){render(s.toString());}public void afterTextChanged(Editable e){} });
        render("");btn(root,"← Zurück zur Übersicht",v->showIndex());
    }
    private boolean contains(JSONObject e,String query){String text=(e.optString("title")+" "+e.optString("example")+" "+e.optString("explain")+" "+e.optString("translation")+" "+e.optString("tags")).toLowerCase(Locale.ROOT);return text.contains(query.toLowerCase(Locale.ROOT));}
    private void render(String query){if(results==null)return;results.removeAllViews();int matches=0;
        for(int i=0;i<entries.length();i++){JSONObject e=entries.optJSONObject(i);if(e==null||!section.equals(e.optString("kind"))||(!level.isEmpty()&&!level.equals(e.optString("level")))||!contains(e,query.trim()))continue;
            matches++;LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(8),dp(7),dp(8),dp(7));card.setBackground(shape());LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(7),0,dp(7));results.addView(card,p);
            text(card,e.optString("level")+"  •  "+e.optString("title"),17,GOLD,true);
            text(card,e.optString("explain"),14,MUTED,false);
            if(!e.optString("translation").isEmpty())text(card,"RO: "+e.optString("translation"),14,GREEN,false);
            text(card,"Beispiel: "+e.optString("example"),16,WHITE,false);
            btn(card,"✍ Beispielsatz üben",v->{Intent in=new Intent(this,LearningActivity.class);in.putExtra("practice_card_id","NEW"+e.optString("id"));startActivity(in);});
        }
        matches+=renderClassifiedPersonal(query.trim());
        if(matches==0)text(results,"Keine Treffer. Versuche ein anderes Suchwort.",16,MUTED,false);
    }
    /** Personal entries appear in the matching level and thematic list as well. */
    private int renderClassifiedPersonal(String query){
        int found=0;PersonalKnowledgeEngine engine=new PersonalKnowledgeEngine(this);
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(this);android.database.Cursor cursor=db.getAllMaterials()){
            int idCol=cursor.getColumnIndexOrThrow("id"),contentCol=cursor.getColumnIndexOrThrow("content");
            while(cursor.moveToNext()){
                long id=cursor.getLong(idCol);String original=cursor.getString(contentCol);
                PersonalKnowledgeEngine.Analysis a=engine.analyze(original);String lv=engine.level(id,original);
                if(!level.isEmpty()&&!level.equals(lv))continue;
                boolean relevant=("Grammatik".equals(section)&&a.confident)
                    ||("Verben".equals(section)&&!a.verb.isEmpty())
                    ||("Wortschatz".equals(section)&&original.trim().indexOf(' ')<0)
                    ||("Forum-Redemittel".equals(section)&&"Forum".equals(a.category))
                    ||("Beschwerde/E-Mail".equals(section)&&"formell".equals(a.register));
                if(!relevant)continue;
                String hay=(original+" "+lv+" "+a.verb+" "+a.grammar+" "+a.caseName+" "+a.register).toLowerCase(Locale.GERMAN);
                if(!hay.contains(query.toLowerCase(Locale.GERMAN)))continue;
                found++;
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(8),dp(7),dp(8),dp(7));card.setBackground(shape());
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(7),0,dp(7));results.addView(card,cp);
                text(card,lv+" • Meine Sammlung • "+a.grammar,16,GOLD,true);
                text(card,original,17,WHITE,false);
                text(card,"Verb: "+(a.verb.isEmpty()?"–":a.verb)+" • Register: "+a.register,13,MUTED,false);
                btn(card,"✍ Originalsatz üben",v->{Intent in=new Intent(this,LearningActivity.class);in.putExtra("practice_card_id","PERSONAL_"+id);startActivity(in);});
            }
        }catch(Exception ignored){}
        return found;
    }
    @Override public void onBackPressed(){if(!section.isEmpty())showIndex();else finish();}
}
