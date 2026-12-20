package com.deutschmeister.core;
import java.util.*;
import java.util.regex.Pattern;
/** Conservative offline sorting aid, not a standardized CEFR assessment or grammar validator. */
public final class LevelEstimate {
    private LevelEstimate(){}
    private static final Pattern WORD=Pattern.compile("[\\p{L}]+");
    private static final Set<String> BASIC=set("ich du er sie es wir ihr der die das den dem des ein eine einer einen einem eines ist sind bin bist war waren habe hast hat haben hatte hatten und oder aber in im am an auf bei von zu zum zur mit für nach aus nicht kein keine auch noch schon sehr hier dort heute morgen gestern jetzt so dann ja nein bitte danke gut groß klein neu alt viel viele mehr wenig was wie wo wann wer warum mein meine dein deine sein seine unser unsere ihr ihre sich man kann können muss müssen möchte will wollen soll sollen darf dürfen gehen kommen machen sagen sehen essen trinken kaufen wohnen leben arbeiten lernen lesen schreiben sprechen hören finden geben nehmen bleiben fahren zeit tag haus mann frau kind kinder familie freund freunde schule arbeit kurs geld jahr stunde termin");
    private static final Set<String> SUB=set("weil dass wenn als obwohl ob bevor nachdem während sobald solange falls damit sodass indem sofern zumal wenngleich obgleich weshalb sodass");
    private static final Set<String> ADV=set("infolgedessen nichtsdestotrotz diesbezüglich demzufolge folglich hinsichtlich angesichts ungeachtet vorausgesetzt wohingegen insofern zumal vielmehr dennoch dementsprechend beziehungsweise insbesondere grundsätzlich gegebenenfalls erforderlich offensichtlich nachvollziehbar zweckmäßig verhältnismäßig");
    private static final Set<String> JOB=set("arbeitsvertrag arbeitgeber arbeitnehmer abteilung mitarbeiter mitarbeiterin vorgesetzte vorgesetzten leitung geschäftsführung unternehmen betriebsrat betriebsvereinbarung zusatzvereinbarung schichtdienst schichtplan dienstplan lieferung lieferfrist lieferschein auftrag auftragsbestätigung rechnung reklamation beschwerde kunde kunden kundin kundinnen kundendienst sicherheitsvorschriften arbeitsschutz arbeitsplatz besprechung vorstellungsgespräch bewerbung bewerbungsunterlagen personalabteilung vertragsbedingungen kündigungsfrist qualitätskontrolle qualitätssicherung dokumentation projekt projektleitung projektfortschritt frist fristen zuständigkeit zuständig maßnahmen gewährleistung erstattung garantie ersatzlieferung angebot angebote bestellung rückmeldung rückfrage rücksicht arbeitsablauf arbeitsprozesse aufgabenbereich verantwortungsbereich fortbildung weiterbildung arbeitszeit urlaubstag urlaubsantrag genehmigung buchhaltung budget kostenaufstellung lieferant lieferanten entfällt");
    private static final Set<String> GERMAN=set("der die das den dem des ein eine einer einen ich du wir sie ihr er es man ist sind bin bist war waren hat haben habe hast hatte hatten wird werden wurde wurden wäre wäre würden würde kann können muss müssen soll sollten möchten möchte nicht kein keine und oder aber weil dass wenn als bei mit für nach vor von zu auf aus im am sich auch noch schon sehr wie was wo wer warum");
    private static Set<String> set(String v){return new HashSet<>(Arrays.asList(v.split(" ")));}
    public static String sentence(String raw){
        if(raw==null||raw.length()>3000)return "Offen";
        String s=raw.trim().toLowerCase(Locale.GERMAN);if(s.isEmpty()||!s.matches("(?s).*\\p{L}.*"))return "Offen";
        if(s.matches("(?:mein name ist|ich heiße|ich heisse) [\\p{L}’-]+(?: [\\p{L}’-]+)?[.!]?"))return "A1";
        java.util.regex.Matcher m=WORD.matcher(s);int n=0,common=0,signal=0,sub=0,adv=0,job=0,longWords=0;
        while(m.find()){String w=m.group();n++;if(BASIC.contains(w))common++;if(GERMAN.contains(w))signal++;if(SUB.contains(w))sub++;if(ADV.contains(w))adv++;if(JOB.contains(w))job++;if(w.length()>=11)longWords++;}
        if(n<3||signal==0||signal*9<n)return "Offen";
        if((adv>=2&&n>=14)||(adv>=1&&sub>=2&&n>=22)||(sub>=2&&n>=30&&longWords>=3))return "C1";
        if(job>=1&&(sub>=1||n>=12||longWords>=2||job>=2))return "B2 Beruf";
        if(adv>=1||sub>=2||(n>=16&&longWords>=2)||(n>=23&&common*2<n))return "B2";
        if(sub>=1||n>=12||longWords>=2||job>=1)return "B1";
        if(n<=7&&common*3>=n*2&&longWords==0)return "A1";
        return "A2";
    }
    /** Predominant route across meaningful sentences. No automatic C2 claim. */
    public static String material(String raw){
        if(raw==null||raw.trim().length()<20)return "Offen";Map<String,Integer> counts=new LinkedHashMap<>();
        for(String s:JournalStore.sentences(raw)){String v=sentence(s);if(!v.equals("Offen"))counts.put(v,counts.getOrDefault(v,0)+1);}
        if(counts.isEmpty())return sentence(JournalStore.excerpt(raw));
        int max=0;String best="Offen";for(String l:JournalStore.LEVELS){int n=counts.getOrDefault(l,0);if(n>max){best=l;max=n;}}return best;
    }
}
