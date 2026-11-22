package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic offline parser: detects curated patterns, never silently edits input. */
public final class PersonalKnowledgeEngine {
    private final SharedPreferences prefs;
    public PersonalKnowledgeEngine(Context c){prefs=c.getSharedPreferences("personal_knowledge_v33",Context.MODE_PRIVATE);}
    public static final class Analysis {
        public String level="A1", register="neutral", verb="", grammar="Grundstruktur", category="Alltag";
        public String caseName="nicht eindeutig", caseReason="", tags="";
        public boolean confident=false;
        public String detail="Keine sichere grammatische Zuordnung. Niveau bitte überprüfen.";
    }
    private static boolean has(String text,String pattern){return Pattern.compile(pattern,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(text).find();}
    private static int rank(String level){switch(level){case "A2":return 1;case "B1":return 2;case "B2":return 3;case "C1":return 4;default:return 0;}}
    private static String level(int rank){return new String[]{"A1","A2","B1","B2","C1"}[Math.min(4,Math.max(0,rank))];}
    private static void raise(Analysis a,int difficulty,String grammar){if(rank(a.level)<=difficulty){a.level=level(difficulty);a.grammar=grammar;}a.confident=true;}
    public Analysis analyze(String input){
        Analysis a=new Analysis();String s=input==null?"":input.trim();
        if(s.isEmpty())return a;
        // This is a coverage classifier, not a complete grammatical correctness checker.
        if(has(s,"\\b(ich|du|er|sie|es|wir|ihr|Sie)\\b")) {a.detail="Person erkannt; grammatische Richtigkeit nicht vollständig geprüft.";}
        String[][] verbs={{"wohne|wohnst|wohnt|wohnen","wohnen"},{"lerne|lernst|lernt|lernen","lernen"},{"arbeite|arbeitest|arbeitet|arbeiten","arbeiten"},{"habe|hast|hat|haben|habt","haben"},{"bin|bist|ist|sind|seid","sein"},{"bewerbe|bewirbst|bewirbt|bewerben|beworben","sich bewerben"},{"möchte|möchtest|möchten","möchten"},{"kann|kannst|können|könnt","können"},{"muss|musst|müssen|müsst","müssen"},{"würde|würdest|würden|würdet","werden (Konjunktiv II)"}};
        for(String[] v:verbs){if(has(s,"\\b("+v[0]+")\\b")){a.verb=v[1];a.confident=true;break;}}
        if(has(s,"\\b(gestern|morgen|heute|jetzt|immer|oft)\\b"))a.category="Alltag";
        if(has(s,"\\b(Arbeit|Firma|Mitarbeiter|Bewerbung|Ausbildung|Kunde|Lieferung|Rechnung|Homeoffice|Stelle)\\b"))a.category="Beruf";
        if(has(s,"\\b(sehr geehrte|mit freundlichen gr[üu]ßen|wir bedauern|wir entschuldigen uns|ihre anfrage|hiermit|bezugnehmend)\\b")){a.register="formell";raise(a,3,"Formelle Geschäftskommunikation");}
        else if(has(s,"\\b(hey|hi|tschüss|bis bald|liebe grüße|na ja)\\b")){a.register="informell";}
        if(has(s,"\\b(weil|dass|wenn|ob|damit)\\b"))raise(a,2,"Nebensatz mit Konjunktion");
        if(has(s,"\\b(obwohl|während|nachdem|bevor|falls|sobald)\\b"))raise(a,3,"Komplexer Nebensatz");
        if(has(s,"\\b(würde|würdest|hätte|hättest|wäre|wärest)\\b"))raise(a,3,"Konjunktiv II");
        if(has(s,"\\b(wird|werden|wurde|wurden)\\b.*\\b(ge\\p{L}+t|ge\\p{L}+en)\\b"))raise(a,3,"Passiv (möglich)");
        if(has(s,"\\b(sei|habe|hätten)\\b") && has(s,"\\b(er|sie)\\b"))raise(a,4,"Indirekte Rede (möglich)");
        if(has(s,"\\b(indem|insofern|angesichts|hinsichtlich|nichtsdestotrotz|demzufolge)\\b"))raise(a,4,"Fortgeschrittene Satzverknüpfung");
        if(has(s,"\\b(sich bewerben|beworben|bewerbe|bewirbt)\\b"))raise(a,2,"Reflexives Verb / Präposition");
        if(has(s,"\\b(meiner meinung nach|ich bin der ansicht|zusammenfassend|ein wesentlicher vorteil)\\b")){raise(a,3,"Redemittel: Meinung und Argumentation");a.category="Forum";}
        if(has(s,"\\b(ich wohne|ich heiße|ich bin|ich habe|ich lerne)\\b") && rank(a.level)==0){a.grammar="Präsens / einfacher Hauptsatz";a.confident=true;}
        // Kasus: only assign when a distinct, curated indicator is present.
        // A preposition such as "in" alone is not sufficient: Wechselpräposition!
        if(has(s,"\\b(mit|bei|seit|von|zu|aus|nach|gegenüber)\\s+(dem|der|einem|einer|meinem|meiner|dir|mir|ihm|ihr)\\b")) {
            a.caseName="Dativ"; a.caseReason="Dativpräposition mit erkennbarem Artikel oder Pronomen";
        } else if(has(s,"\\b(für|durch|ohne|gegen|um)\\s+(den|einen|meinen|ihn|mich|dich)\\b")) {
            a.caseName="Akkusativ"; a.caseReason="Akkusativpräposition mit erkennbarem Artikel oder Pronomen";
        } else if(has(s,"\\b(wegen|während|trotz|aufgrund|innerhalb|außerhalb)\\s+(des|eines|meines|dieses)\\b")) {
            a.caseName="Genitiv"; a.caseReason="Genitivpräposition mit eindeutigem Genitivartikel";
            raise(a,2,"Genitivkonstruktion");
        } else if(has(s,"\\b(in|auf|an|unter|über|vor|hinter|neben|zwischen)\\s+(dem|der|einem|einer)\\b")) {
            a.caseName="Dativ"; a.caseReason="Wechselpräposition mit sichtbarer Dativform (Ort)";
        } else if(has(s,"\\b(in|auf|an|unter|über|vor|hinter|neben|zwischen)\\s+(den|einen|meinen)\\b")) {
            a.caseName="Akkusativ (wahrscheinlich)"; a.caseReason="Wechselpräposition mit Akkusativform; Kontext prüfen";
        }
        if(has(s,"\\b(in|auf|an|unter|über|vor|hinter|neben|zwischen)\\b") && a.caseName.equals("nicht eindeutig")) {
            a.caseReason="Wechselpräposition erkannt. Ohne eindeutigen Artikel und Kontext kein sicherer Kasus.";
        }
        if(has(s,"\\b(der|die|das|ein|eine|ich|du|er|sie|wir)\\b") && a.caseName.equals("nicht eindeutig") && a.caseReason.isEmpty()) {
            a.caseReason="Nominativ/Akkusativ ohne Satzanalyse nicht sicher unterscheidbar.";
        }
        if(has(s,"\\b(ich wohne in|ich lebe in)\\s+[A-ZÄÖÜ]\\p{L}+")) {
            a.caseName="Dativ (lokativ, ohne sichtbare Endung)";
            a.caseReason="Wohnen in + Ort: Dativ bei statischer Ortsangabe; Ortsname ohne Artikel zeigt keine Kasusendung.";
        }
        a.tags=a.grammar+" "+a.caseName+" "+a.verb+" "+a.category;
        if(s.split("\\s+").length>16 && rank(a.level)<2)raise(a,2,"Längerer Satz (Niveau nur geschätzt)");
        return a;
    }
    public void setLevel(long id,String level){if(level.matches("A1|A2|B1|B2|C1"))prefs.edit().putString("level_"+id,level).apply();}
    public String level(long id,String original){String override=prefs.getString("level_"+id,"");return override.isEmpty()?analyze(original).level:override;}
    public boolean isOverridden(long id){return !prefs.getString("level_"+id,"").isEmpty();}
    // Generated sentences are ONLY from approved complete models. The user's original is never modified.
    public List<String> variants(String original){
        ArrayList<String> variants=new ArrayList<>();String s=original==null?"":original.trim();
        if(s.matches("(?iu)Ich wohne in (Düsseldorf|Berlin|Köln|Hamburg)\\.?")){
            for(String city:new String[]{"Berlin","Köln","Hamburg"}){
                String example="Ich wohne in "+city+".";if(!example.replace(".","").equalsIgnoreCase(s.replace(".","")))variants.add(example);
            }
        } else if(s.matches("(?iu)Ich lerne (Deutsch|Englisch|Französisch)\\.?")){
            for(String lang:new String[]{"Deutsch","Englisch","Französisch"}){
                String example="Ich lerne "+lang+".";if(!example.replace(".","").equalsIgnoreCase(s.replace(".","")))variants.add(example);
            }
        } else if(s.matches("(?iu)Meiner Meinung nach ist (Homeoffice|Sport|Weiterbildung) sinnvoll\\.?")){
            for(String subject:new String[]{"Homeoffice","Sport","Weiterbildung"}){
                String example="Meiner Meinung nach ist "+subject+" sinnvoll.";if(!example.replace(".","").equalsIgnoreCase(s.replace(".","")))variants.add(example);
            }
        } else if(s.matches("(?iu)Ich habe heute (Zeit|frei|Unterricht)\\.?")){
            for(String thing:new String[]{"Zeit","frei","Unterricht"}){
                String example="Ich habe heute "+thing+".";if(!example.replace(".","").equalsIgnoreCase(s.replace(".","")))variants.add(example);
            }
        }
        return variants;
    }
    public List<JSONObject> cards(long id,String original){
        ArrayList<JSONObject> result=new ArrayList<>();String sentence=original==null?"":original.trim();
        if(sentence.isEmpty())return result;
        if(sentence.indexOf(' ')==-1){
            String word=sentence.toLowerCase(Locale.GERMAN);
            String example="";
            if(word.equals("wohnen"))example="Ich wohne in Berlin.";
            else if(word.equals("lernen"))example="Ich lerne Deutsch.";
            else if(word.equals("arbeiten"))example="Ich arbeite heute.";
            else if(word.equals("sein"))example="Ich bin heute zu Hause.";
            else if(word.equals("haben"))example="Ich habe heute Zeit.";
            else if(word.equals("bewerben"))example="Ich bewerbe mich um eine Stelle.";
            if(example.isEmpty())return result; // no invented exercises for unknown words
            Analysis wordAnalysis=analyze(example);
            result.add(card("PERSONAL_"+id,example,level(id,example),wordAnalysis,"Geprüftes Wortbeispiel"));
            return result;
        }
        Analysis a=analyze(sentence);String lvl=level(id,sentence);
        result.add(card("PERSONAL_"+id,sentence,lvl,a,"Originalsatz (unverändert)"));
        int index=0;for(String variant:variants(sentence))result.add(card("PVAR_"+id+"_"+(++index),variant,lvl,a,"Geprüfte Satzvariante"));
        return result;
    }
    private static JSONObject card(String id,String sentence,String level,Analysis a,String label){
        JSONObject c=new JSONObject();try{
            c.put("id",id);c.put("mode","A");c.put("level",level);c.put("title",a.verb.isEmpty()?a.grammar:a.verb+" • "+a.grammar);
            c.put("explain",label+". "+a.detail);c.put("model",sentence);c.put("translation","");c.put("accepted",new JSONArray());
        }catch(Exception ignored){}return c;
    }
}
