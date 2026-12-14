package com.deutschmeister.app;

import java.text.Normalizer;
import java.util.*;

/** Original, synthetic practice calls; no real contact records. */
final class TelefonExercise {
    static final int COMPLETE=0, NAME=1, NUMBER=2, BOTH=3;
    static final String[] NAMES={"Schmidt","Schmitt","Schmid","Schneider","Schreiber","Schröder","Schäfer","Scholz","Schulz","Schultz","Schuldt","Schütz","Schütte","Weiß","Weiss","Weise","Weber","Wegner","Wagner","Winkler","Winkelmann","Hoffmann","Hofmann","Hoffmeister","Müller","Möller","Müllner","Meyer","Meier","Maier","Mayer","Bäcker","Becker","Böcker","Böhm","Brehm","Brockmann","Brückner","Krüger","Küger","Krause","Kraus","Kreutz","Kreuz","Kunz","Kuntz","Kühn","Kuhn","Küster","Köster","Koch","Kopp","Köhler","Keller","Fischer","Fisher","Fiedler","Friedler","Frey","Frei","Fröhlich","Förster","Voss","Voß","Vogel","Vogt","Thiele","Tiele","Theis","Teich","Ziegler","Zöllner","Zimmermann","Zimermann","Jäger","Jaeger","Jahn","Hahn","Hain","Hein","Heinz","Heintz","Henz","Hesse","Häßler","Hassler","Lippold","Liebold","Arndt","Arnt","Nowak","Novak","Lewandowski","Kowalski","Wojciechowski","Majewski","Zielinski","Öztürk","Akyol","Yilmaz","Yıldız","Çelik","Sahin","Şahin","Kaya","Nguyen","Tran","Romanenko","Kovalenko","Petrenko","Popescu","Ionescu","Dumitrescu","Marin","Matei","Almeida","Pereira","Jiménez","García","Martínez","Rossi","Ricci","Bianchi","Esposito","Papadopoulou","Georgiou","Fadlalla","Hadri","Haddad","Mansour","Karimi","Rahimi","Nassar"};
    private static final String[][] CASES={
        {"0", "Wir planen im Frühjahr einen Tag der offenen Tür. Dafür könnten wir Ihnen 80 Stofftaschen mit Ihrem Firmenlogo zum Stückpreis von 4,20 Euro anbieten. Der Druck ist im Preis enthalten, der Versand allerdings nicht. Geben Sie uns bitte bis Donnerstag Bescheid, ob Sie ein Muster wünschen.", "80 Stofftaschen mit Logo; 4,20 € pro Stück; Druck inklusive, Versand extra", "Bis Donnerstag mitteilen, ob Muster gewünscht"},
        {"1", "Für zwei Kollegen, die an einer Schulung teilnehmen, brauchen wir vom 12. bis zum 15. März eine Unterkunft. Ein Doppelzimmer kommt nicht infrage, wir benötigen zwei Einzelzimmer mit Frühstück. Die Kollegen kommen erst gegen 20 Uhr an. Bitte bestätigen Sie die Reservierung und teilen Sie uns mit, wie der späte Check-in funktioniert.", "12.–15. März; 2 Einzelzimmer mit Frühstück; Ankunft ca. 20 Uhr", "Reservierung bestätigen und späten Check-in erklären"},
        {"2", "Wir haben für unsere Praxis zwölf neue Drehstühle bestellt. Die Lieferung kam gestern, aber bei drei Stühlen lassen sich die Rückenlehnen nicht einstellen. Die übrigen neun sind in Ordnung. Da wir nächste Woche neue Mitarbeiter bekommen, benötigen wir bis Montag Ersatz. Bitte organisieren Sie auch die Abholung der defekten Stühle.", "12 Stühle bestellt; 3 defekt; Ersatz bis Montag", "Ersatzlieferung und Abholung organisieren"},
        {"0", "Unsere Druckerei hat im Januar noch freie Kapazitäten. Für 600 farbige Broschüren mit 16 Seiten berechnen wir 390 Euro, wenn Sie die Druckdaten selbst liefern. Gegen einen kleinen Aufpreis können wir die Daten auch bearbeiten. Ich schicke Ihnen gern ein Muster. Bitte rufen Sie mich zurück, damit wir den Liefertermin abstimmen können.", "600 Broschüren, 16 Seiten; 390 € bei fertigen Druckdaten", "Zur Terminabsprache zurückrufen"},
        {"1", "Wir möchten am 18. Juni eine interne Fortbildung veranstalten. Ursprünglich waren 14 Teilnehmer vorgesehen, jetzt sind es 22. Wir brauchen deshalb einen größeren Raum mit einem Beamer und zwei Flipcharts. Die Veranstaltung dauert von neun bis sechzehn Uhr. Können Sie uns den Raum verbindlich reservieren und die Kosten schriftlich bestätigen?", "18. Juni, 9–16 Uhr; 22 Personen; Beamer und 2 Flipcharts", "Raum reservieren; Kosten schriftlich bestätigen"},
        {"2", "Für unsere Außendienstmitarbeiter haben wir 25 Arbeitsjacken in Größe L gekauft. Auf dem Lieferschein steht die richtige Größe, im Paket waren allerdings zehn Jacken in Größe M. Die anderen passen. Bitte schicken Sie die zehn richtigen Jacken bis zum 8. November nach und legen Sie einen Rücksendeschein bei.", "25 Jacken L bestellt; 10 in M geliefert; Frist 8. November", "10 Jacken L nachliefern; Rücksendeschein beilegen"},
        {"0", "Wir bieten diesen Monat eine Wartung für Ihre Klimaanlagen zum Festpreis an. Für drei Geräte kostet der Service 240 Euro inklusive Anfahrt, Ersatzteile sind nicht enthalten. Ein Termin wäre am kommenden Dienstagvormittag möglich. Bitte teilen Sie uns bis Freitag mit, ob Sie den Termin wahrnehmen möchten.", "Wartung 3 Klimaanlagen; 240 € inkl. Anfahrt, ohne Ersatzteile; Dienstagvormittag", "Bis Freitag Termin bestätigen oder absagen"},
        {"1", "Für unsere Messe im September möchte ich 150 Notizbücher und 200 Kugelschreiber bestellen. Beide sollen unser Logo tragen. Die Notizbücher bitte in Blau, die Stifte in Schwarz. Wir benötigen die Ware spätestens am 4. September. Bitte schicken Sie mir eine Auftragsbestätigung mit dem Lieferdatum.", "150 blaue Notizbücher; 200 schwarze Stifte; Logo; bis 4. September", "Auftragsbestätigung mit Lieferdatum schicken"},
        {"2", "Wir hatten bei Ihnen für den Betriebsausflug einen Bus mit 45 Sitzplätzen gebucht. In Ihrer Bestätigung steht jedoch ein Fahrzeug mit nur 30 Plätzen. Es fahren tatsächlich 42 Personen mit. Der Ausflug ist am 21. August, Abfahrt um sieben Uhr. Bitte korrigieren Sie die Buchung und schicken Sie eine neue Bestätigung.", "Bus 45 Plätze gebucht, 30 bestätigt; 42 Personen; 21. August, 7 Uhr", "Buchung korrigieren und neu bestätigen"},
        {"0", "Als Anbieter für Gebäudereinigung möchten wir Ihnen eine zusätzliche Reinigung Ihrer Büroräume anbieten. Für zwei Einsätze pro Woche würden wir 280 Euro im Monat berechnen. Die Reinigung kann jeweils nach 18 Uhr erfolgen. Die Fenster wären in diesem Preis nicht enthalten. Rufen Sie mich bitte an, wenn wir einen Besichtigungstermin vereinbaren sollen.", "2 Reinigungen pro Woche; 280 €/Monat; nach 18 Uhr; Fenster extra", "Bei Interesse Besichtigung vereinbaren"},
        {"1", "Ich möchte für unsere Abteilung einen Mietwagen buchen. Wir brauchen ihn von Montagmorgen bis Mittwochabend, weil zwei Mitarbeiter Kunden in verschiedenen Städten besuchen. Ein Kleinwagen reicht aus, aber er muss ein Navigationsgerät haben. Bitte reservieren Sie das Fahrzeug und senden Sie mir den Gesamtpreis einschließlich Versicherung.", "Mietwagen Montagmorgen–Mittwochabend; Kleinwagen mit Navi", "Reservieren; Gesamtpreis inkl. Versicherung senden"},
        {"2", "Unsere Bestellung über 300 Kaffeetassen ist heute angekommen. Leider ist auf allen Tassen das alte Firmenlogo abgebildet. Wir hatten Ihnen vor zwei Wochen die neue Datei geschickt. Die Tassen sind für eine Veranstaltung am 17. Mai vorgesehen. Bitte prüfen Sie, ob eine Neuproduktion bis zum 15. Mai möglich ist, und rufen Sie mich zurück.", "300 Tassen mit altem Logo; Veranstaltung 17. Mai; Ersatz bis 15. Mai", "Neuproduktion prüfen und zurückrufen"},
        {"0", "Wir haben ein neues Modell eines Büromonitors im Sortiment. Bei einer Abnahme von mindestens zehn Geräten liegt der Preis bei 165 Euro pro Stück. Die Lieferung ist kostenlos, und auf die Geräte geben wir drei Jahre Garantie. Falls Sie interessiert sind, schicken wir Ihnen bis morgen die technischen Daten. Melden Sie sich bitte kurz per E-Mail.", "Ab 10 Monitoren 165 €/Stück; gratis Lieferung; 3 Jahre Garantie", "Bei Interesse per E-Mail melden"},
        {"1", "Wir möchten für das Sommerfest unserer Firma ein Catering bestellen. Statt der ursprünglich geplanten 60 Gäste rechnen wir jetzt mit 75. Darunter sind zwölf Personen, die vegetarisch essen. Das Essen soll am Freitag um 17 Uhr geliefert werden. Bitte passen Sie die Bestellung an und bestätigen Sie die neue Teilnehmerzahl.", "75 Gäste statt 60; 12 vegetarisch; Freitag 17 Uhr", "Bestellung anpassen und Teilnehmerzahl bestätigen"},
        {"2", "Vor drei Wochen haben Sie in unserem Lager ein neues Rolltor eingebaut. Seit gestern schließt es nicht mehr vollständig. Das ist besonders problematisch, weil im Lager teure Geräte stehen. Unser Hausmeister ist morgen zwischen acht und zwölf Uhr vor Ort. Bitte schicken Sie in dieser Zeit einen Techniker und melden Sie sich vorher telefonisch.", "Rolltor schließt nicht; Hausmeister morgen 8–12 Uhr", "Techniker in diesem Zeitraum schicken; vorher anrufen"},
        {"0", "Für Ihre geplante Konferenz können wir Ihnen zwei Projektoren samt Leinwänden zur Verfügung stellen. Die Miete beträgt für das gesamte Wochenende 180 Euro. Aufbau und Abbau kosten zusätzlich 50 Euro. Die Geräte können wir bereits am Freitagnachmittag liefern. Bitte sagen Sie uns bis Mittwoch Bescheid, ob Sie das Angebot annehmen.", "2 Projektoren mit Leinwänden; Wochenende 180 €; Aufbau/Abbau 50 € extra; Lieferung Freitag", "Bis Mittwoch über Angebot entscheiden"},
        {"1", "Für die neue Niederlassung möchten wir 18 Namensschilder bestellen. Sechs sollen magnetisch sein, die restlichen zwölf mit einer Sicherheitsnadel. Die Liste mit den Namen schicke ich Ihnen heute per Mail. Die Schilder brauchen wir bis zum 3. Februar. Bitte senden Sie vor der Produktion einen Entwurf zur Freigabe.", "18 Schilder: 6 magnetisch, 12 mit Nadel; bis 3. Februar", "Entwurf zur Freigabe schicken"},
        {"2", "Wir haben gestern Ihre Rechnung für die Reparatur unserer Spülmaschine erhalten. Vereinbart waren 190 Euro für die Arbeit zuzüglich Material. Auf der Rechnung stehen jedoch zweimal die Anfahrtskosten, obwohl Ihr Monteur nur einmal bei uns war. Bitte prüfen Sie den Betrag und senden Sie uns bis Ende der Woche eine korrigierte Rechnung.", "190 € Arbeit plus Material vereinbart; Anfahrt doppelt berechnet", "Rechnung prüfen und bis Ende der Woche korrigieren"},
        {"0", "Unser Blumenservice bietet für Geschäftskunden wöchentlich frische Sträuße an. Für Ihren Empfang könnten wir jeden Montag zwei Sträuße liefern, jeweils für 25 Euro. Die Vasen stellen wir kostenlos zur Verfügung. In den Betriebsferien können Sie die Lieferung aussetzen. Bitte geben Sie uns bis morgen Bescheid, ob Sie einen Probemonat wünschen.", "2 Sträuße montags; je 25 €; Vasen gratis; Ferienpause möglich", "Bis morgen über Probemonat informieren"},
        {"1", "Für unsere Besprechung am 9. Oktober möchten wir im Restaurant einen Tisch für 16 Personen reservieren. Wir kommen um halb eins und müssen spätestens um 14 Uhr wieder im Büro sein. Zwei Teilnehmer haben eine Nussallergie. Bitte bestätigen Sie die Reservierung und informieren Sie die Küche über die Allergien.", "9. Oktober, 12:30 Uhr; 16 Personen; 2 Nussallergien; bis 14 Uhr", "Reservierung bestätigen und Küche informieren"},
        {"2", "Es geht um die 500 Flyer, die wir für unsere Neueröffnung bestellt haben. Die Vorderseite ist korrekt gedruckt, aber auf der Rückseite fehlt die Adresse unserer Filiale. Wir können die Flyer so nicht verteilen. Die Eröffnung findet am Samstag statt. Bitte lassen Sie die Flyer bis Donnerstag neu drucken und teilen Sie uns den Abholtermin mit.", "500 Flyer; Filialadresse fehlt hinten; Neudruck bis Donnerstag", "Neu drucken lassen und Abholtermin mitteilen"},
        {"0", "Wir haben für kleinere Betriebe ein Seminar zur IT-Sicherheit entwickelt. Die Veranstaltung dauert vier Stunden und kostet bei bis zu zwölf Teilnehmern insgesamt 480 Euro. Sie kann entweder online oder bei Ihnen im Betrieb stattfinden. Für einen Vor-Ort-Termin fallen 40 Euro Fahrtkosten an. Bitte melden Sie sich, wenn Sie einen Termin im Februar wünschen.", "IT-Seminar 4 Std.; bis 12 Personen, 480 €; vor Ort 40 € Fahrtkosten", "Bei Interesse Termin im Februar vereinbaren"},
        {"1", "Wir benötigen für unsere Veranstaltung drei Roll-up-Banner. Zwei davon sollen 85 Zentimeter breit sein, das dritte einen Meter. Die Grafiken liegen bereits im richtigen Format vor. Wir holen die Banner am Mittwoch nach 15 Uhr selbst ab. Bitte bestätigen Sie, dass die Produktion bis dahin abgeschlossen ist.", "3 Banner: 2 × 85 cm, 1 × 100 cm; Abholung Mittwoch nach 15 Uhr", "Fertigstellung bis Abholung bestätigen"},
        {"2", "Seit der letzten Wartung fällt unsere Telefonanlage immer wieder aus. Besonders zwischen zehn und elf Uhr erreichen uns Kunden häufig nicht. Ein Neustart hilft nur kurz. Unser IT-Verantwortlicher ist am Donnerstag den ganzen Tag im Haus. Bitte vereinbaren Sie mit ihm einen Reparaturtermin und nennen Sie uns vorab die voraussichtlichen Kosten.", "Telefonanlage fällt aus, besonders 10–11 Uhr; IT-Verantwortlicher Donnerstag da", "Reparaturtermin vereinbaren; Kosten vorab nennen"},
        {"0", "Für Ihre Mitarbeiter könnten wir ein vergünstigtes Monatsticket für den Nahverkehr anbieten. Ab einer Gruppe von 20 Personen beträgt der Preis 39 Euro je Person und Monat. Die Anmeldung muss bis zum 20. des Vormonats erfolgen. Bitte teilen Sie mir mit, wie viele Mitarbeiter teilnehmen möchten, damit ich Ihnen ein verbindliches Angebot erstellen kann.", "Ab 20 Personen 39 €/Monat je Person; Anmeldung bis 20. des Vormonats", "Teilnehmerzahl mitteilen"},
        {"1", "Für unser Lager möchte ich 40 stapelbare Kunststoffboxen bestellen. Wir brauchen 30 große und zehn kleine Boxen, alle mit Deckel. Die Lieferung soll nicht an unser Büro, sondern direkt an das Lager in der Industriestraße gehen. Bitte bestätigen Sie die Bestellung und die neue Lieferadresse schriftlich.", "40 Boxen mit Deckel: 30 groß, 10 klein; Lager Industriestraße", "Bestellung und Lieferadresse schriftlich bestätigen"},
        {"2", "Wir haben einen Konferenztisch für zwölf Personen bestellt. Geliefert wurde ein Tisch für acht Personen, und außerdem fehlt das Montagematerial. Am kommenden Dienstag haben wir eine wichtige Sitzung. Bitte sorgen Sie dafür, dass der richtige Tisch spätestens Montag aufgebaut wird, und nehmen Sie den falschen wieder mit.", "Tisch für 12 bestellt, für 8 erhalten; Montagematerial fehlt; bis Montag aufgebaut", "Richtigen Tisch liefern und montieren; falschen abholen"},
        {"0", "Unsere Firma bietet einen Expressdienst für Geschäftspost an. Wenn Sie täglich mindestens fünf Sendungen haben, kostet die Abholung pauschal 12 Euro pro Tag. Wir holen die Post zwischen 15 und 16 Uhr ab. Für besonders schwere Pakete gelten gesonderte Preise. Bitte melden Sie sich, wenn Sie den Service eine Woche testen möchten.", "Ab 5 Sendungen täglich; 12 €/Tag; Abholung 15–16 Uhr; schwere Pakete extra", "Bei Interesse Testwoche vereinbaren"},
        {"1", "Ich möchte für die Personalabteilung 120 Wandkalender für das nächste Jahr bestellen. Auf jedem Kalender soll unser Logo oben rechts stehen. Die Lieferung ist bis zum 10. Dezember erforderlich, weil wir die Kalender auf der Weihnachtsfeier verteilen. Bitte schicken Sie uns zunächst eine digitale Vorschau und den endgültigen Preis.", "120 Wandkalender; Logo oben rechts; Lieferung bis 10. Dezember", "Digitale Vorschau und endgültigen Preis schicken"},
        {"2", "Unsere Mitarbeiter haben gestern an Ihrer Online-Schulung teilgenommen. Allerdings funktionierte der Zugangslink bei vier von insgesamt zehn Personen nicht. Diese vier konnten deshalb nicht teilnehmen. Wir möchten für sie einen Ersatztermin ohne zusätzliche Gebühren. Bitte schlagen Sie uns zwei Termine in der kommenden Woche vor.", "4 von 10 konnten wegen defektem Link nicht teilnehmen; Ersatz kostenlos", "2 Ersatztermine nächste Woche vorschlagen"}
    };
    private static final String[] PREFIX={"0176","0157","0151","0172","0162","0179","030","040","0211","0221","089","069","0511","0711","0231","0341"};
    private static final String[] DIGITS={"null","eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun"};
    private static final String[] REASONS={"Angebot","Bestellung/Buchung","Beschwerde"};
    static final int BATCH=4;
    static final class Part {
        final String spoken; final int gap; final boolean letter; final boolean verbatim;
        Part(String s,int g){this(s,g,false,false);}
        Part(String s,int g,boolean letter,boolean verbatim){spoken=s;gap=g;this.letter=letter;this.verbatim=verbatim;}
    }
    final String name,phone,formatted,info1,info2,message,reason; final int mode; final List<Part> parts;
    private TelefonExercise(int mode,String name,String phone,String formatted,String a,String b,String message,String reason,List<Part> p){this.mode=mode;this.name=name;this.phone=phone;this.formatted=formatted;info1=a;info2=b;this.message=message;this.reason=reason;parts=Collections.unmodifiableList(p);}
    boolean hasName(){return mode!=NUMBER&&mode!=BATCH;} boolean hasPhone(){return mode!=NAME;} boolean hasNotes(){return mode==COMPLETE;}
    static int caseCount(){return CASES.length;}
    static TelefonExercise create(Random r,int mode,boolean exam,int caseIndex){
        String name=NAMES[r.nextInt(NAMES.length)];List<Part> p=new ArrayList<>();StringBuilder text=new StringBuilder();
        if(mode==BATCH){StringBuilder answer=new StringBuilder();HashSet<String> seen=new HashSet<>();for(int i=1;i<=5;i++){String phone;do{phone=phone(r);}while(!seen.add(phone));if(i>1)answer.append('\n');answer.append(i).append(". ").append(phone);add(p,text,"Nummer "+i+".",350);appendPhone(p,text,phone,r,exam);if(i<5)p.add(new Part("",exam?1500:2000));}return new TelefonExercise(mode,"","",answer.toString(),"","",text.toString(),"",p);}
        String formatted=phone(r),digits=formatted.replace(" ","");String[] c=CASES[Math.floorMod(caseIndex,CASES.length)];
        if(mode==NUMBER){add(p,text,"Meine Telefonnummer lautet:",100);}else if(mode==COMPLETE||mode==BOTH){add(p,text,"Guten Tag, hier spricht "+name+".",150);}
        if(mode==COMPLETE)add(p,text,c[1],280);
        if(mode!=NUMBER){
            String intro="Mein Name ist "+name+". Ich buchstabiere:";
            if(mode==NAME){String[] intros={"Hier spricht "+name+". Ich buchstabiere:","Mein Nachname ist "+name+". Und zwar:","Der Name lautet "+name+". Ich buchstabiere:","Sie können sich den Namen "+name+" notieren. Ich buchstabiere:",name+" ist mein Name. Ich buchstabiere:"};intro=intros[r.nextInt(intros.length)];}
            // The introduction and every letter are separate utterances. No invented
            // phonetic words or merged letter sequences for the speech engine to guess.
            p.add(new Part(intro,180));
            p.addAll(spellingParts(name));
            text.append(intro).append("\n\n").append(String.join(" – ",name.replace("ß","ẞ").toUpperCase(Locale.ROOT).split("(?!^)"))).append(".\n\n");
        }
        if(mode!=NAME){if(mode!=NUMBER)add(p,text,"Sie erreichen mich unter der Nummer:",120);appendPhone(p,text,formatted,r,exam);}
        if(mode==COMPLETE||mode==BOTH)add(p,text,"Vielen Dank. Auf Wiederhören.",0);
        return new TelefonExercise(mode,name,digits,formatted,c[2],c[3],text.toString(),REASONS[Integer.parseInt(c[0])],p);
    }
    private static void add(List<Part> p,StringBuilder t,String s,int gap){p.add(new Part(s,gap));t.append(s).append("\n\n");}
    // Every subscriber number contains unpredictable 1-, 2- and 3-digit groups.
    private static String phone(Random r){
        String prefix=PREFIX[r.nextInt(PREFIX.length)];
        int len=prefix.startsWith("01")?7+r.nextInt(2):6+r.nextInt(3);
        List<Integer> sizes=new ArrayList<>(Arrays.asList(1,2,3));
        int extra=len-6;
        if(extra==2&&r.nextBoolean()){sizes.add(1);sizes.add(1);}else if(extra>0)sizes.add(extra);
        Collections.shuffle(sizes,r);
        StringBuilder formatted=new StringBuilder(prefix);
        for(int size:sizes){formatted.append(' ');for(int j=0;j<size;j++){
            // Multi-digit groups start nonzero so they really are spoken as tens/hundreds.
            int d=j==0&&size>1?1+r.nextInt(9):r.nextInt(10);
            formatted.append(d);
        }}
        return formatted.toString();
    }
    static String spokenPhone(String formatted){
        String[] groups=formatted.split(" ");
        StringJoiner spoken=new StringJoiner(", ");
        spoken.add(digitWords(groups[0]));
        for(int i=1;i<groups.length;i++){
            String g=groups[i];StringBuilder phrase=new StringBuilder();int j=0;
            while(j<g.length()&&g.charAt(j)=='0'){phrase.append("null ");j++;}
            if(j<g.length())phrase.append(numberWord(Integer.parseInt(g.substring(j))));
            spoken.add(phrase.toString().trim());
        }
        return spoken.toString();
    }
    private static void appendPhone(List<Part> p,StringBuilder t,String formatted,Random r,boolean exam){
        // One utterance avoids a TTS restart (and artificial silence) for each digit.
        String spoken=spokenPhone(formatted);
        p.add(new Part(spoken+".",exam?120:180));
        t.append(spoken).append(".\n\n");
    }
    private static String digitWords(String s){StringJoiner j=new StringJoiner(" ");for(char c:s.toCharArray())j.add(DIGITS[c-'0']);return j.toString();}
    private static String numberWord(int n){String[] small={"null","eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun","zehn","elf","zwölf","dreizehn","vierzehn","fünfzehn","sechzehn","siebzehn","achtzehn","neunzehn"};String[] tens={"","","zwanzig","dreißig","vierzig","fünfzig","sechzig","siebzig","achtzig","neunzig"};if(n<20)return small[n];if(n<100)return (n%10==0?"":(n%10==1?"ein":small[n%10])+"und")+tens[n/10];return (n/100==1?"ein":small[n/100])+"hundert"+(n%100==0?"":numberWord(n%100));}
    static List<Part> spellingParts(String name){
        List<Part> result=new ArrayList<>();
        int[] cps=Normalizer.normalize(name,Normalizer.Form.NFC).codePoints().toArray();
        for(int i=0;i<cps.length;i++){
            String raw=new String(Character.toChars(cps[i]));
            String lower=raw.toLowerCase(Locale.ROOT), upper=raw.toUpperCase(Locale.ROOT);
            String spoken; boolean literal=false;
            switch(lower){
                case "ß": spoken="Eszett";break;
                case "ä": spoken="Ä wie Ärger";break;
                case "ö": spoken="Ö wie Öl";break;
                case "ü": spoken="Ü wie Übung";break;
                case "é": spoken="E mit Akut";break;
                case "í": spoken="I mit Akut";break;
                case "ç": spoken="C mit Cedille";break;
                case "ş": spoken="S mit Cedille";break;
                case "ı": spoken="I ohne Punkt";break;
                default: spoken=upper;literal=true;break;
            }
            // One callback per letter, including consecutive identical letters.
            result.add(new Part(spoken,i==cps.length-1?180:110,true,literal));
        }
        return result;
    }
    static List<String> spell(String name){List<String> result=new ArrayList<>();for(Part p:spellingParts(name))result.add(p.spoken);return result;}
    static String normName(String s){return Normalizer.normalize(s.trim(),Normalizer.Form.NFC).toLowerCase(Locale.GERMAN).replaceAll("\\s+"," ");}
    static String normPhone(String s){String d=s.replaceAll("[^0-9+]","");if(d.startsWith("+49"))d="0"+d.substring(3);else if(d.startsWith("0049"))d="0"+d.substring(4);return d;}
}
