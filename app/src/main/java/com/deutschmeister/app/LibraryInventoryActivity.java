package com.deutschmeister.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Offline, non-destructive library inventory. No internet needed. */
public final class LibraryInventoryActivity extends Activity {
    private static final int BG=Color.rgb(10,17,31),CARD=Color.rgb(29,43,63),GOLD=Color.rgb(215,177,105),
            WHITE=Color.rgb(239,243,249),MUTED=Color.rgb(174,189,206),GREEN=Color.rgb(113,204,167);
    private LinearLayout area;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private JSONObject asset(String name){
        try(InputStream in=getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }catch(Exception e){return new JSONObject();}
    }
    private TextView line(String str,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(str);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        t.setPadding(dp(9),dp(9),dp(9),dp(9));area.addView(t);return t;
    }
    private void section(String title,String content){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));
        GradientDrawable bg=new GradientDrawable();bg.setColor(CARD);bg.setCornerRadius(dp(12));card.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(7),0,dp(7));area.addView(card,lp);
        TextView a=new TextView(this);a.setText(title);a.setTextColor(GOLD);a.setTextSize(18);a.setTypeface(null,Typeface.BOLD);a.setPadding(dp(7),dp(5),dp(7),dp(6));card.addView(a);
        TextView b=new TextView(this);b.setText(content);b.setTextColor(WHITE);b.setTextSize(15);b.setPadding(dp(7),dp(3),dp(7),dp(7));card.addView(b);
    }
    private Button button(String title,View.OnClickListener fn){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(WHITE);
        b.setTextSize(16);b.setBackgroundTintList(null);GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(12));b.setBackground(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.setMargins(0,dp(8),0,dp(8));area.addView(b,lp);b.setOnClickListener(fn);return b;
    }
    private String today(int dayOffset){Calendar c=Calendar.getInstance();c.add(Calendar.DATE,dayOffset);return new SimpleDateFormat("yyyy-MM-dd",Locale.GERMANY).format(c.getTime());}
    private String norm(String s){return s==null?"":s.trim().toLowerCase(Locale.GERMAN).replaceAll("[\\p{P}\\p{Z}\\s]+"," ").trim();}
    @Override public void onCreate(Bundle b){super.onCreate(b);render();}
    @Override protected void onResume(){super.onResume();if(area!=null)render();}
    private void render(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackgroundColor(BG);
        area=new LinearLayout(this);area.setOrientation(LinearLayout.VERTICAL);area.setPadding(dp(18),dp(48),dp(18),dp(32));scroll.addView(area);setContentView(scroll);
        line("DEUTSCHMEISTER",20,GOLD,true);
        line("📊 Offline-Bibliothek",25,WHITE,true);
        line("Bestand auf diesem Telefon · Kein Internet erforderlich",15,MUTED,false);
        JSONObject lex=KnowledgeSyncEngine.snapshot(this);JSONArray cache=lex.optJSONArray("entries");
        int lexCount=cache==null?0:cache.length(), b2=0,c1=0,other=0;
        int verbs=0,adjs=0,nouns=0,adv=0,conj=0;
        Set<String> cachedKeys=new HashSet<>();
        if(cache!=null)for(int i=0;i<cache.length();i++){
            JSONObject x=cache.optJSONObject(i);if(x==null)continue;
            cachedKeys.add(norm(x.optString("term")));
            String lvl=x.optString("level"),part=x.optString("wortart","").toLowerCase(Locale.GERMAN);
            if("B2".equals(lvl))b2++;else if("C1".equals(lvl))c1++;else other++;
            if(part.contains("verb"))verbs++;
            else if(part.contains("adjektiv"))adjs++;
            else if(part.contains("substantiv"))nouns++;
            else if(part.contains("adverb"))adv++;
            else if(part.contains("konjunktion"))conj++;
        }
        section("🌐 Lexikon aus dem Internet",lexCount+" offline gespeicherte Lexik-Einträge\n"+
                "B2-Beispielniveau: "+b2+"  ·  C1-Beispielniveau: "+c1+"  ·  Andere: "+other+"\n"+
                "Wortarten (soweit online erkannt): Verben "+verbs+", Adjektive "+adjs+", Substantive "+nouns+", Adverbien "+adv+", Konjunktionen "+conj);
        // Only unique cached sentences containing the exact cached term are currently usable
        // for the new fill-in-the-word exercise. Not every dictionary entry is a new sentence.
        Set<String> usablePairs=new HashSet<>();int practicedPairs=0;
        android.content.SharedPreferences drill=getSharedPreferences("deutschmeister_lexicon_practice_v38",MODE_PRIVATE);
        if(cache!=null)for(int i=0;i<cache.length();i++){
            JSONObject item=cache.optJSONObject(i);if(item==null)continue;
            String term=item.optString("term","").trim(),example=item.optString("example","").trim();
            if(term.isEmpty()||example.isEmpty())continue;
            java.util.regex.Matcher match=java.util.regex.Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])"+
                java.util.regex.Pattern.quote(term)+"(?![\\p{L}\\p{M}])").matcher(example);
            if(!match.find())continue;
            String pair=term.toLowerCase(Locale.GERMAN)+"|"+example.toLowerCase(Locale.GERMAN);
            if(!usablePairs.add(pair))continue;
            String key=Integer.toHexString(pair.hashCode());
            if(drill.getInt("ok_"+key,0)+drill.getInt("wrong_"+key,0)>0)practicedPairs++;
        }
        section("🧩 Offline-Wortschatztraining",usablePairs.size()+" verschiedene Wort/Satz-Paare direkt übbar"+
                "\nDavon bereits getestet: "+practicedPairs+
                "\nHinweis: Ein Lexikon-Eintrag ist nicht automatisch ein neuer Übungssatz.");
        JSONObject stored=lex.optJSONObject("history");if(stored==null)stored=new JSONObject();
        StringBuilder days=new StringBuilder();
        for(int i=0;i<7;i++){
            String key=today(-i);JSONObject h=stored.optJSONObject(key);
            if(h==null){if(i<2)days.append(key).append(": keine bestätigte Aktualisierung\n");continue;}
            JSONObject l=h.optJSONObject("by_level");
            days.append(key).append(": +").append(h.optInt("added"))
                .append("  (B2 +").append(l==null?0:l.optInt("B2"))
                .append(" · C1 +").append(l==null?0:l.optInt("C1"))
                .append(") · Gesamt ").append(h.optInt("total_after")).append("\n");
            if(i==0){JSONArray recent=h.optJSONArray("terms");if(recent!=null){
                for(int j=0;j<Math.min(8,recent.length());j++)days.append("• ").append(recent.optString(j)).append("\n");
                if(recent.length()>8)days.append("… und ").append(recent.length()-8).append(" weitere\n");
            }}
        }
        section("📅 Letzte Aktualisierungen",days.length()>0?days.toString().trim():"Noch keine Tagesberichte gespeichert.");
        JSONArray lessons=asset("learning_path_v21.json").optJSONArray("lessons");
        int a1=0,a2=0,b1=0,b2sent=0,c1sent=0,formal=0,informal=0,beruf=0,connectors=0;
        Set<String> sentenceKeys=new HashSet<>();
        if(lessons!=null)for(int i=0;i<lessons.length();i++){
            JSONObject item=lessons.optJSONObject(i);if(item==null)continue;
            String model=item.optString("model"),key=norm(model);if(key.isEmpty()||!sentenceKeys.add(key))continue;
            String lvl=item.optString("level"),t=(item.optString("title")+" "+model).toLowerCase(Locale.GERMAN);
            switch(lvl){case "A1":a1++;break;case "A2":a2++;break;case "B1":b1++;break;case "B2":b2sent++;break;case "C1":c1sent++;break;}
            if(item.optString("mode").equals("C")||t.contains("firma")||t.contains("mitarbeiter")||t.contains("beschwerde"))beruf++;
            if(t.contains("sehr geehrte")||t.contains("mit freundlichen")||t.contains("wir bedauern")||t.contains("hiermit"))formal++;
            if(t.contains("hallo")||t.contains("liebe grüße")||t.contains("bis bald"))informal++;
            if(t.matches("(?s).*\\b(weil|dass|obwohl|bevor|nachdem|damit|während|wenn)\\b.*"))connectors++;
        }
        section("📘 Feste Übungssätze (APK)",sentenceKeys.size()+" verschiedene Sätze\nA1: "+a1+" · A2: "+a2+" · B1: "+b1+" · B2: "+b2sent+" · C1: "+c1sent+
                "\nBeruf / Forum / E-Mail (Heuristik): "+beruf+"\nFormell (erkannt): "+formal+" · Informell (erkannt): "+informal+"\nSätze mit Konnektoren: "+connectors);
        JSONArray rules=asset("grammar_cases_v34.json").optJSONArray("entries");
        JSONArray kb=asset("knowledge_library_v32.json").optJSONArray("entries");
        int grammar=0,redemittel=0,wortschatz=0;
        if(kb!=null)for(int i=0;i<kb.length();i++){
            JSONObject o=kb.optJSONObject(i);if(o==null)continue;
            String kind=o.optString("kind").toLowerCase(Locale.GERMAN);
            if(kind.contains("grammatik")||kind.contains("regel"))grammar++;
            if(kind.contains("redemittel")||kind.contains("forum")||kind.contains("beschwerde")||kind.contains("e-mail"))redemittel++;
            if(kind.contains("wort")||kind.contains("verb"))wortschatz++;
        }
        section("📖 Grammatik & Redemittel","Kasus-Regeln: "+(rules==null?0:rules.length())+
                "\nBibliothekseinträge: "+(kb==null?0:kb.length())+"\nGrammatik-Kategorien: "+grammar+
                " · Redemittel/Schreiben: "+redemittel+" · Wortschatz/Verben: "+wortschatz);
        int personalWords=0,personalSents=0,personalToday=0;
        try(PersonalLibraryDatabase db=new PersonalLibraryDatabase(this);Cursor c=db.getAllMaterials()){
            long midnight=Calendar.getInstance().getTimeInMillis();Calendar cal=Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY,0);cal.set(Calendar.MINUTE,0);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);midnight=cal.getTimeInMillis();
            int type=c.getColumnIndex("material_type"),created=c.getColumnIndex("created_at");
            while(c.moveToNext()){
                if("word".equals(c.getString(type)))personalWords++;else personalSents++;
                if(c.getLong(created)>=midnight)personalToday++;
            }
        }catch(Exception ignored){}
        section("➕ Meine Sammlung",personalSents+" persönliche Sätze · "+personalWords+" Wörter\nHeute persönlich hinzugefügt: "+personalToday);
        line("HINWEIS: Online-Lexikon, feste Übungssätze und persönliche Einträge sind getrennte Bestände. Diese Zahlen werden nicht zu einer falschen Gesamtzahl von Sätzen addiert. CEFR- und Registerangaben können geschätzt sein.",13,MUTED,false);
        section("🛡 Speicher & Schutz","Online-Lexikon: privater App-Speicher /files/daily_knowledge_v36.json\nPersönliche Einträge: /databases/deutschmeister_personal.db\n"+
                "Bei APK-Update mit gleicher Paket-ID und Signatur bleiben diese Daten normalerweise erhalten. NICHT deinstallieren und NICHT App-Daten löschen. Export regelmäßig außerhalb der App speichern.");
        button("💾 Lexikon sichern / exportieren",v->startActivity(new Intent(this,KnowledgeSyncActivity.class)));
        button("← Zurück zum Menü",v->finish());
    }
}
