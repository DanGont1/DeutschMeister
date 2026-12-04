package com.deutschmeister.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** New learning front end. Existing assets, database and backup remain intact. */
public class MainActivity extends Activity {
    private static final int BG=0xff101b2b, PANEL=0xff22344b, TEXT=0xfff0f4fa, MUTED=0xffb6c4d5, GOLD=0xffe6bd77, GREEN=0xff82d7ac, RED=0xffffa7a7;
    private static final long DAY=86400000L;
    private static final int[] INTERVAL={0,1,3,7,14,30};
    private static final String[] MODES={"Forum","Beschwerde","Wortschatz"};
    private LinearLayout root;
    private SharedPreferences memory;
    private PersonalLibraryDatabase database;
    private TextToSpeech tts;
    private boolean voiceReady, inSession, atHome;
    private int mode, round, position, remembered;
    private boolean[] missed;
    private List<Card> session=new ArrayList<>();
    private final Random rng=new Random();
    private static class Card {
        final String de, ro, cue, example, key;
        Card(String de,String ro,String cue,String example,String key){this.de=de;this.ro=ro;this.cue=cue;this.example=example;this.key=key;}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);
        memory=getSharedPreferences("deutschmeister_lernsystem_2",MODE_PRIVATE);
        database=new PersonalLibraryDatabase(this);
        if(!memory.getBoolean("started",false)){
            getSharedPreferences("deutschmeister_settings",MODE_PRIVATE).edit().putBoolean("notifications",false).apply();
            NotificationScheduler.scheduleAll(this);
            memory.edit().putBoolean("started",true).apply();
        }
        tts=new TextToSpeech(this,status->{
            if(status!=TextToSpeech.SUCCESS||tts==null)return;
            try {
                Set<Voice> voices=tts.getVoices();
                if(voices!=null){for(Voice v:voices){if("de".equals(v.getLocale().getLanguage())&&!v.isNetworkConnectionRequired()&&tts.setVoice(v)==TextToSpeech.SUCCESS){voiceReady=true;break;}}}
                if(voiceReady)tts.setSpeechRate(0.92f);
            }catch(Exception ignored){}
        });
        showHome();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;}
    private void screen(){
        atHome=false;
        ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(20),dp(20),dp(24));s.addView(root);setContentView(s);
        final LinearLayout content=root;
        s.setOnApplyWindowInsetsListener((v,i)->{content.setPadding(dp(20)+i.getSystemWindowInsetLeft(),dp(20)+i.getSystemWindowInsetTop(),dp(20)+i.getSystemWindowInsetRight(),dp(24)+i.getSystemWindowInsetBottom());return i;});
        s.requestApplyInsets();
    }
    private TextView label(String t,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(8),0,dp(8));if(bold)v.setTypeface(null,Typeface.BOLD);root.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;}
    private Button makeButton(String title,int color){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(17);b.setTextColor(TEXT);b.setMinHeight(dp(52));b.setPadding(dp(12),dp(10),dp(12),dp(10));b.setBackgroundTintList(null);b.setBackground(shape(color));return b;}
    private Button button(String t,View.OnClickListener action){Button b=makeButton(t,PANEL);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(6),0,dp(6));root.addView(b,p);b.setOnClickListener(action);return b;}
    private void speak(String t){if(voiceReady){tts.speak(t,TextToSpeech.QUEUE_FLUSH,null,"dm2");}else{Toast.makeText(this,"Deutsche Offline-Stimme fehlt. Bitte in Android die Sprachausgabe installieren.",Toast.LENGTH_LONG).show();}}
    private void stopVoice(){if(tts!=null)tts.stop();}
    private void showHome(){inSession=false;stopVoice();screen();atHome=true;label("DeutschMeister",30,GOLD,true);label("5 Karten. Ein Schritt nach dem anderen.",16,MUTED,false);
        button("Forum  ·  Redemittel",v->start(0));button("Beschwerde  ·  Redemittel",v->start(1));button("Wortschatz  ·  Hören & Verstehen",v->start(2));
        label("Heute gelernt: "+memory.getInt("count_"+dayKey(),0),15,MUTED,false);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);root.addView(row,new LinearLayout.LayoutParams(-1,-2));
        Button lib=makeButton("Bibliothek",PANEL),add=makeButton("+ Neues Wort",PANEL);for(Button b:new Button[]{lib,add}){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(10),dp(3),0);row.addView(b,p);}lib.setOnClickListener(v->showLibrary());add.setOnClickListener(v->addWord(null));
    }
    private String dayKey(){return new java.text.SimpleDateFormat("yyyyMMdd",Locale.GERMANY).format(new Date());}
    private String normal(String x){return Normalizer.normalize(x.trim(),Normalizer.Form.NFC).replaceAll("\\s+"," ");}
    private String key(String x){return normal(x).toLowerCase(Locale.GERMAN);}
    private JSONObject asset(String filename)throws Exception{try(InputStream in=getAssets().open(filename);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)o.write(b,0,n);return new JSONObject(o.toString(StandardCharsets.UTF_8.name()));}}
    private void put(Map<String,Card> out,String prefix,String de,String ro,String cue,String ex){de=de.trim();if(de.isEmpty())return;String k=prefix+key(de);if(!out.containsKey(k))out.put(k,new Card(de,ro.trim(),cue.trim(),ex.trim(),k));}
    private List<Card> cards(int m){Map<String,Card> out=new LinkedHashMap<>();
        if(m==2){
            // User-entered words retain the original SQLite records. Meanings/examples are optional metadata.
            try(Cursor c=database.getAllMaterials()){int col=c.getColumnIndexOrThrow("content");while(c.moveToNext()){String d=c.getString(col);String k="v_"+key(d);put(out,"v_",d,memory.getString("ro_"+k,""),"Eigenes Wort / eigener Satz",memory.getString("ex_"+k,""));}}
            catch(Exception e){Toast.makeText(this,"Persönliche Bibliothek konnte nicht gelesen werden.",Toast.LENGTH_LONG).show();}
            String[][] seeds={
                {"erreichbar sein","a putea fi contactat; a fi disponibil","Ich bin telefonisch erreichbar."},
                {"die Fachkraft","lucrător calificat; specialist","Wir suchen dringend qualifizierte Fachkräfte."},
                {"genehmigt werden","a fi aprobat","Der Antrag muss genehmigt werden."},
                {"besonders","în special; deosebit de","Das ist besonders wichtig."},
                {"zusätzlich","suplimentar; în plus","Wir benötigen zusätzliches Personal."},
                {"das Quartal","trimestru (3 luni)","Im nächsten Quartal findet eine Schulung statt."},
                {"die Schnelligkeit","rapiditate; viteză","Bei dieser Aufgabe kommt es auf Schnelligkeit an."},
                {"sicherstellen","a se asigura că","Wir müssen sicherstellen, dass alle informiert sind."},
                {"berücksichtigen","a lua în considerare","Das sollten wir berücksichtigen."},
                {"unverändert","neschimbat","Die Arbeitszeiten bleiben unverändert."},
                {"abgeschafft werden","a fi desființat","Die Regelung soll abgeschafft werden."},
                {"der Zuschuss","subvenție; contribuție financiară","Die Firma zahlt einen Zuschuss."},
                {"darüber hinaus","în plus; pe lângă aceasta","Darüber hinaus bieten wir Schulungen an."},
                {"abgestimmt","coordonat; convenit (în acest context)","Der Termin wurde mit dem Team abgestimmt."}
            };
            Map<String,Card> personal=new LinkedHashMap<>(out);out.clear();
            for(String[] a:seeds){String k="v_"+key(a[0]);Card previous=personal.get(k);if(previous!=null&&!previous.ro.isEmpty())out.put(k,previous);else out.put(k,new Card(a[0],memory.getString("ro_"+k,a[1]),"Lernwort",memory.getString("ex_"+k,a[2]),k));}
            for(Map.Entry<String,Card> e:personal.entrySet())out.putIfAbsent(e.getKey(),e.getValue());
            // The old seed's translation translates the entire example, not the term.
            for(String file:new String[]{"daily_knowledge_seed_v37.json","daily_knowledge_seed_v36.json"})try{addLexicon(out,asset(file).optJSONArray("entries"));}catch(Exception ignored){}
            try{addLexicon(out,KnowledgeSyncEngine.snapshot(this).optJSONArray("entries"));}catch(Exception ignored){}
        }else{
            String[][] forum={
                {"Zu diesem Thema möchte ich meine Meinung äußern.","Despre acest subiect aș dori să-mi exprim părerea.","Einleitung",""},
                {"Ich bin der Ansicht, dass","Sunt de părere că","Meinung","Ich bin der Ansicht, dass flexible Arbeitszeiten sinnvoll sind."},
                {"Ein großer Vorteil besteht darin, dass","Un avantaj important constă în faptul că","Vorteil","Ein großer Vorteil besteht darin, dass wir Zeit sparen können."},
                {"Ein weiterer Vorteil besteht darin, dass","Un alt avantaj constă în faptul că","Weiterer Vorteil","Ein weiterer Vorteil besteht darin, dass die Mitarbeiter flexibler arbeiten können."},
                {"Ein möglicher Nachteil wäre, dass","Un posibil dezavantaj ar fi că","Nachteil","Ein möglicher Nachteil wäre, dass zusätzliche Kosten entstehen."},
                {"Allerdings sollte man auch berücksichtigen, dass","Totuși, ar trebui să luăm în considerare și faptul că","Einwand","Allerdings sollte man auch berücksichtigen, dass nicht alle Mitarbeiter damit einverstanden sind."},
                {"Ich würde deshalb vorschlagen, dass","De aceea aș propune ca","Vorschlag","Ich würde deshalb vorschlagen, dass die Geschäftsleitung zunächst eine Umfrage durchführt."},
                {"Zusammenfassend lässt sich sagen, dass","În concluzie, se poate spune că","Fazit","Zusammenfassend lässt sich sagen, dass die Vorteile überwiegen."},
                {"Was haltet ihr davon?","Ce părere aveți despre asta?","Diskussion abschließen",""}
            };
            String[][] complaint={
                {"Vielen Dank für Ihre Nachricht.","Vă mulțumim pentru mesajul dumneavoastră.","Einleitung",""},
                {"Wir möchten uns für die entstandenen Unannehmlichkeiten entschuldigen.","Dorim să ne cerem scuze pentru inconvenientele create.","Entschuldigung","Wir möchten uns für die verspätete Lieferung entschuldigen."},
                {"Wir bedauern sehr, dass","Regretăm foarte mult că","Bedauern","Wir bedauern sehr, dass Sie mit unserem Service nicht zufrieden waren."},
                {"Der Grund dafür ist, dass","Motivul este că","Ursache","Der Grund dafür ist, dass es zu einem Missverständnis gekommen ist."},
                {"Wir werden uns umgehend darum kümmern.","Ne vom ocupa imediat de acest lucru.","Lösung",""},
                {"Selbstverständlich werden wir Ihnen","Desigur, vă vom","Lösung anbieten","Selbstverständlich werden wir Ihnen den Betrag erstatten."},
                {"Damit sich ein solcher Fehler nicht wiederholt,","Pentru ca o asemenea greșeală să nu se repete,","Vorbeugung","Damit sich ein solcher Fehler nicht wiederholt, werden wir unsere Abläufe überprüfen."},
                {"Wir bitten Sie um Ihr Verständnis.","Vă rugăm să ne acordați înțelegerea dumneavoastră.","Verständnis",""},
                {"Für weitere Fragen stehen wir Ihnen gerne zur Verfügung.","Pentru alte întrebări vă stăm cu plăcere la dispoziție.","Abschluss",""}
            };
            String prefix=m==0?"f_":"b_";for(String[] a:m==0?forum:complaint)put(out,prefix,a[0],a[1],a[2],a[3]);
            try{JSONArray a=asset("library_b2.json").getJSONArray("units");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);if(!(m==0?"forumsbeitrag":"email_beschwerde").equals(j.optString("category")))continue;String d=j.optString("structure").trim();if(d.endsWith("...?"))continue;if(d.endsWith("..."))d=d.substring(0,d.length()-3).trim();if(d.contains("...")||d.isEmpty())continue;put(out,prefix,d,"",j.optString("title"),j.optString("example"));}}catch(Exception ignored){}
        }
        return new ArrayList<>(out.values());
    }
    private void addLexicon(Map<String,Card> out,JSONArray a){if(a==null)return;for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j==null)continue;String de=j.optString("term").trim(),ex=j.optString("example").trim();if(de.isEmpty()||ex.isEmpty())continue;String k="v_"+key(de);String ro=memory.getString("ro_"+k,"");String meaning=j.optString("kurzbedeutung");String cue=meaning.isEmpty()?"":("Bedeutung (DE): "+meaning);String translation=j.optString("translation");if(!translation.isEmpty())cue+=(cue.isEmpty()?"":"\n")+"Beispielsatz (RO): "+translation;
        Card old=out.get(k);if(old==null)put(out,"v_",de,ro,cue,memory.getString("ex_"+k,ex));else if(old.ro.isEmpty()&&old.example.isEmpty())out.put(k,new Card(old.de,ro,cue,ex,k));}}
    private void start(int m){mode=m;List<Card> all=cards(m);long now=System.currentTimeMillis();List<Card> due=new ArrayList<>();for(Card c:all)if(memory.getLong("due_"+c.key,0)<=now)due.add(c);
        // Failed cards first, then due learned cards, then unseen in curated order.
        due.sort(Comparator.comparingInt(c->memory.getBoolean("retry_"+c.key,false)?0:memory.contains("due_"+c.key)?1:2));
        if(due.isEmpty()){screen();label(MODES[m],26,GOLD,true);label("Für heute ist alles wiederholt.",19,GREEN,true);button("Frei wiederholen",v->{all.sort(Comparator.comparingLong(c->memory.getLong("due_"+c.key,0)));begin(all);});button("Zurück",v->showHome());return;}begin(due);
    }
    private void begin(List<Card> all){if(all.isEmpty()){Toast.makeText(this,"Keine Karten verfügbar",Toast.LENGTH_SHORT).show();showHome();return;}session=new ArrayList<>(all.subList(0,Math.min(5,all.size())));missed=new boolean[session.size()];round=0;position=0;remembered=0;inSession=true;showCard();}
    private void header(){screen();button("← Start",v->exitSession());label(MODES[mode]+"  ·  "+(round+1)+" / 3",18,GOLD,true);ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(session.size()*3);p.setProgress(round*session.size()+position);p.setProgressTintList(ColorStateList.valueOf(GREEN));root.addView(p,new LinearLayout.LayoutParams(-1,dp(8)));label("Karte "+(position+1)+" von "+session.size(),14,MUTED,false);}
    private void showCard(){stopVoice();header();Card c=session.get(position);
        if(round==0){label("Lesen & verstehen",20,MUTED,true);label(c.de,28,TEXT,true);if(!c.ro.isEmpty())label(c.ro,19,GREEN,false);if(!c.cue.isEmpty())label(c.cue,15,MUTED,false);if(!c.example.isEmpty())label(c.example,19,TEXT,false);button("🔊 Anhören",v->speak(c.de));if(mode==2&&c.ro.isEmpty())button("Bedeutung ergänzen",v->addWord(c));button("Weiter",v->advance(true));}
        else if(round==1){if(mode==2)listenCard(c);else assemble(c);}
        else recall(c);
    }
    private void listenCard(Card c){label("Hören & erinnern",22,TEXT,true);label("Was bedeutet das Wort?",18,MUTED,false);if(voiceReady){button("🔊 Noch einmal hören",v->speak(c.de));speak(c.de);}else{label(c.de,27,TEXT,true);label("Offline-Stimme nicht verfügbar – Lesetraining.",15,MUTED,false);}button("Aufdecken",v->{stopVoice();header();label(c.de,27,TEXT,true);if(!c.ro.isEmpty())label(c.ro,20,GREEN,false);if(!c.example.isEmpty())label(c.example,18,TEXT,false);if(!c.cue.isEmpty())label(c.cue,16,MUTED,false);if(c.ro.isEmpty()&&c.cue.isEmpty())label("Keine Bedeutung gespeichert. Bitte ergänzen.",16,RED,false);if(c.ro.isEmpty())button("Bedeutung ergänzen",w->addWord(c));button("Wusste ich",w->advance(!c.ro.isEmpty()||c.cue.startsWith("Bedeutung (DE):")||c.cue.contains("Beispielsatz (RO):")));button("Noch nicht",w->advance(false));});}
    private void assemble(Card c){label("Baue die Formel",22,TEXT,true);label(c.cue,16,MUTED,false);if(!c.ro.isEmpty())label(c.ro,18,GREEN,false);List<String> original=Arrays.asList(c.de.split("\\s+"));List<String> tokens=new ArrayList<>(original);Collections.shuffle(tokens,rng);if(tokens.equals(original)&&tokens.size()>1)Collections.rotate(tokens,1);List<Integer> selected=new ArrayList<>();List<Button> choices=new ArrayList<>();TextView answer=label("…",24,TEXT,true);LinearLayout row=null;
        for(int i=0;i<tokens.size();i++){if(i%2==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);root.addView(row,new LinearLayout.LayoutParams(-1,-2));}final int index=i;Button b=makeButton(tokens.get(i),PANEL);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(3),dp(4),dp(3),dp(4));row.addView(b,p);choices.add(b);b.setOnClickListener(v->{selected.add(index);b.setEnabled(false);b.setAlpha(.35f);answer.setText(join(tokens,selected));});}
        button("Letztes Wort zurück",v->{if(!selected.isEmpty()){int i=selected.remove(selected.size()-1);choices.get(i).setEnabled(true);choices.get(i).setAlpha(1);answer.setText(join(tokens,selected));}});button("Prüfen",v->{if(selected.size()!=tokens.size()){Toast.makeText(this,"Bitte alle Wörter verwenden.",Toast.LENGTH_SHORT).show();return;}feedback(c,join(tokens,selected));});button("Ich weiß es nicht",v->feedback(c,join(tokens,selected)));
    }
    private String join(List<String> tokens,List<Integer> selected){StringBuilder s=new StringBuilder();for(int i:selected){if(s.length()>0)s.append(' ');s.append(tokens.get(i));}return s.toString();}
    private void recall(Card c){label(mode==2?"Aus dem Gedächtnis":"Schreibe die Formel",22,TEXT,true);
        if(!c.ro.isEmpty())label(c.ro,20,GREEN,false);else if(!c.cue.isEmpty())label(c.cue,18,MUTED,false);
        if(mode!=2&&!c.cue.isEmpty()&&!c.ro.isEmpty())label(c.cue,15,MUTED,false);
        if(mode==2&&c.ro.isEmpty()){
            if(voiceReady){button("🔊 Anhören",v->speak(c.de));speak(c.de);}else{label("Ohne Übersetzung und Offline-Stimme nicht prüfbar.",17,RED,false);button("Bedeutung ergänzen",v->addWord(c));button("Später wiederholen",v->advance(false));return;}}
        EditText field=new EditText(this);field.setTextColor(TEXT);field.setHintTextColor(MUTED);field.setHint("Auf Deutsch …");field.setTextSize(21);field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);field.setMinLines(2);root.addView(field,new LinearLayout.LayoutParams(-1,-2));
        button("Prüfen",v->{String value=field.getText().toString();if(value.trim().isEmpty()){Toast.makeText(this,"Bitte zuerst schreiben.",Toast.LENGTH_SHORT).show();return;}((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);feedback(c,value);});button("Lösung anzeigen",v->{((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(),0);feedback(c,field.getText().toString());});
    }
    /** Word alignment prevents one omitted word from marking the whole sentence wrong. */
    private static final class Difference {
        final String actual, expected;
        Difference(String a,String e){actual=a;expected=e;}
        boolean same(){return actual.equals(expected);}
    }
    private static List<Difference> alignWords(String actual,String expected){
        String[] a=actual.isEmpty()?new String[0]:actual.split("\\s+");
        String[] b=expected.isEmpty()?new String[0]:expected.split("\\s+");
        List<Difference> out=new ArrayList<>();
        // Bound the matrix if a very large text was pasted into the field.
        if(a.length>500||b.length>500){out.add(new Difference(actual,expected));return out;}
        int[][] cost=new int[a.length+1][b.length+1];
        for(int i=0;i<=a.length;i++)cost[i][0]=i;
        for(int j=0;j<=b.length;j++)cost[0][j]=j;
        for(int i=1;i<=a.length;i++)for(int j=1;j<=b.length;j++){
            cost[i][j]=Math.min(cost[i-1][j]+1,Math.min(cost[i][j-1]+1,cost[i-1][j-1]+(a[i-1].equals(b[j-1])?0:1)));
        }
        int i=a.length,j=b.length;
        while(i>0||j>0){
            if(i>0&&j>0&&a[i-1].equals(b[j-1])&&cost[i][j]==cost[i-1][j-1]){out.add(new Difference(a[--i],b[--j]));}
            else if(i>0&&j>0&&cost[i][j]==cost[i-1][j-1]+1){out.add(new Difference(a[--i],b[--j]));}
            else if(j>0&&cost[i][j]==cost[i][j-1]+1){out.add(new Difference("",b[--j]));}
            else{out.add(new Difference(a[--i],""));}
        }
        Collections.reverse(out);return out;
    }
    private void colored(SpannableStringBuilder line,String text,int color,boolean underline){
        int start=line.length();line.append(text);
        if(line.length()>start){line.setSpan(new ForegroundColorSpan(color),start,line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(underline)line.setSpan(new UnderlineSpan(),start,line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}
    }
    private void appendWord(SpannableStringBuilder line,String word,String other,int color){
        if(word.isEmpty())return;
        if(line.length()>0)line.append(' ');
        if(word.equals(other)){line.append(word);return;}
        // Keep the common prefix/suffix neutral, highlight the changed letters.
        int prefix=0,suffix=0;
        while(prefix<word.length()&&prefix<other.length()&&word.charAt(prefix)==other.charAt(prefix))prefix++;
        while(suffix<word.length()-prefix&&suffix<other.length()-prefix&&word.charAt(word.length()-1-suffix)==other.charAt(other.length()-1-suffix))suffix++;
        // A missing character may leave no changed letters in this row: mark the word instead.
        if(prefix+suffix==word.length()){colored(line,word,color,true);return;}
        line.append(word.substring(0,prefix));colored(line,word.substring(prefix,word.length()-suffix),color,true);line.append(word.substring(word.length()-suffix));
    }
    private void showDifferences(String actual,String expected){
        label("Deine Antwort",15,MUTED,true);
        SpannableStringBuilder user=new SpannableStringBuilder(),correct=new SpannableStringBuilder();
        List<Difference> differences=alignWords(actual,expected);
        for(Difference d:differences){appendWord(user,d.actual,d.expected,RED);appendWord(correct,d.expected,d.actual,GREEN);}
        TextView given=label("",24,TEXT,true);given.setText(user.length()==0?"—":user);
        label("Richtige Lösung",15,MUTED,true);label("",26,TEXT,true).setText(correct);
        if(actual.isEmpty()){label("Keine Antwort eingegeben.",16,MUTED,false);return;}
        label("Das war anders:",16,MUTED,true);
        for(Difference d:differences){if(d.same())continue;
            SpannableStringBuilder note=new SpannableStringBuilder();
            if(d.actual.isEmpty()){note.append("Fehlt: ");colored(note,d.expected,GREEN,false);}
            else if(d.expected.isEmpty()){note.append("Zu viel: ");colored(note,d.actual,RED,false);}
            else{colored(note,d.actual,RED,false);note.append("  →  ");colored(note,d.expected,GREEN,false);}
            label("",17,TEXT,false).setText(note);
        }
    }
    private void feedback(Card c,String entered){String actual=normal(entered),expected=normal(c.de);boolean ok=actual.equals(expected);header();label(ok?"Richtig!":"Noch einmal merken",24,ok?GREEN:RED,true);if(ok)label(c.de,26,TEXT,true);else showDifferences(actual,expected);if(!c.ro.isEmpty())label(c.ro,18,MUTED,false);if(!c.example.isEmpty())label(c.example,18,TEXT,false);button("🔊 Anhören",v->speak(c.de));button("Weiter",v->advance(ok));}
    private void advance(boolean ok){if(!ok)missed[position]=true;Card c=session.get(position);if(round==2){int old=memory.getInt("level_"+c.key,0);boolean good=!missed[position];int next=good?Math.min(INTERVAL.length-1,old+1):0;long due=good?System.currentTimeMillis()+DAY*INTERVAL[next]:0;SharedPreferences.Editor ed=memory.edit().putInt("level_"+c.key,next).putLong("due_"+c.key,due).putBoolean("retry_"+c.key,!good);if(good){remembered++;ed.putInt("count_"+dayKey(),memory.getInt("count_"+dayKey(),0)+1);}ed.apply();}position++;if(position>=session.size()){position=0;round++;}if(round>=3){finishSession();return;}showCard();}
    private void finishSession(){inSession=false;stopVoice();screen();label("Einheit geschafft",28,GOLD,true);label(remembered+" von "+session.size()+" sicher in dieser Einheit",23,GREEN,true);label((session.size()-remembered)+" zur erneuten Wiederholung. Richtige Karten kommen an späteren Tagen zurück.",16,MUTED,false);button("Weiterlernen",v->start(mode));button("Fertig für jetzt",v->showHome());}
    private void exitSession(){new AlertDialog.Builder(this).setTitle("Einheit verlassen?").setMessage("Bereits abgeschlossene Karten bleiben gespeichert.").setPositiveButton("Verlassen",(d,w)->showHome()).setNegativeButton("Weiterlernen",null).show();}
    private void addWord(Card c){LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(8),dp(20),dp(8));EditText de=new EditText(this),ro=new EditText(this),ex=new EditText(this);de.setHint("Wort / Ausdruck (DE)");ro.setHint("Bedeutung (RO), optional");ex.setHint("Beispielsatz (DE), optional");for(EditText f:new EditText[]{de,ro,ex})fields.addView(f,new LinearLayout.LayoutParams(-1,-2));if(c!=null){de.setText(c.de);de.setEnabled(false);ro.setText(c.ro);ex.setText(c.example);}
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Mein Lernwort").setView(fields).setNegativeButton("Abbrechen",null).setPositiveButton("Speichern",null).create();dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String word=de.getText().toString().trim();if(word.isEmpty()){de.setError("Bitte ein Wort eingeben");return;}try{if(database.findDuplicate(word)==null&&database.addMaterial(word)<0){de.setError("Speichern fehlgeschlagen");return;}String k="v_"+key(word);String meaning=ro.getText().toString().trim(),example=ex.getText().toString().trim();memory.edit().putString("ro_"+k,meaning).putString("ex_"+k,example).putLong("due_"+k,0).putBoolean("retry_"+k,true).apply();if(c!=null&&inSession){session.set(position,new Card(word,meaning,c.cue,example,k));dialog.dismiss();showCard();}else{dialog.dismiss();showHome();}Toast.makeText(this,"Gespeichert",Toast.LENGTH_SHORT).show();}catch(Exception e){de.setError("Speichern fehlgeschlagen");}}));dialog.show();
    }
    private void showLibrary(){inSession=false;screen();label("Bibliothek",28,GOLD,true);button("B2-Beruf · Redemittel",v->showRedemittel());button("Grammatik & Wissen",v->startActivity(new Intent(this,KnowledgeLibraryActivity.class)));button("Eigene Wörter & Sätze",v->startActivity(new Intent(this,PersonalLibraryActivity.class)));button("Offline-Lexikon · Bestand",v->startActivity(new Intent(this,LibraryInventoryActivity.class)));button("Datensicherung",v->startActivity(new Intent(this,FullBackupActivity.class)));button("← Start",v->showHome());}
    private void showRedemittel(){screen();button("← Bibliothek",v->showLibrary());label("B2-Beruf · Redemittel",25,GOLD,true);try{JSONArray a=asset("library_b2.json").getJSONArray("units");for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);label(j.optString("title"),20,GOLD,true);label(j.optString("structure"),19,TEXT,true);label(j.optString("example"),17,MUTED,false);}}catch(Exception e){label("Bibliothek konnte nicht gelesen werden.",17,RED,false);}}
    @Override public void onBackPressed(){if(inSession)exitSession();else if(atHome)super.onBackPressed();else showHome();}
    @Override protected void onPause(){stopVoice();super.onPause();}
    @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}if(database!=null)database.close();super.onDestroy();}
}
