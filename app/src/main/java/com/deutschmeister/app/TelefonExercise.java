package com.deutschmeister.app;

import java.text.Normalizer;
import java.util.*;

/** Original, synthetic practice calls; no real contact records. */
final class TelefonExercise {
    static final int COMPLETE=0, NAME=1, NUMBER=2, BOTH=3;
    static final String[] NAMES={"Schmidt","Schmitt","Schmid","Schneider","Schreiber","Schröder","Schäfer","Scholz","Schulz","Schultz","Schuldt","Schütz","Schütte","Weiß","Weiss","Weise","Weber","Wegner","Wagner","Winkler","Winkelmann","Hoffmann","Hofmann","Hoffmeister","Müller","Möller","Müllner","Meyer","Meier","Maier","Mayer","Bäcker","Becker","Böcker","Böhm","Brehm","Brockmann","Brückner","Krüger","Küger","Krause","Kraus","Kreutz","Kreuz","Kunz","Kuntz","Kühn","Kuhn","Küster","Köster","Koch","Kopp","Köhler","Keller","Fischer","Fisher","Fiedler","Friedler","Frey","Frei","Fröhlich","Förster","Voss","Voß","Vogel","Vogt","Thiele","Tiele","Theis","Teich","Ziegler","Zöllner","Zimmermann","Zimermann","Jäger","Jaeger","Jahn","Hahn","Hain","Hein","Heinz","Heintz","Henz","Hesse","Häßler","Hassler","Lippold","Liebold","Arndt","Arnt","Nowak","Novak","Lewandowski","Kowalski","Wojciechowski","Majewski","Zielinski","Öztürk","Akyol","Yilmaz","Yıldız","Çelik","Sahin","Şahin","Kaya","Nguyen","Tran","Romanenko","Kovalenko","Petrenko","Popescu","Ionescu","Dumitrescu","Marin","Matei","Almeida","Pereira","Jiménez","García","Martínez","Rossi","Ricci","Bianchi","Esposito","Papadopoulou","Georgiou","Fadlalla","Hadri","Haddad","Mansour","Karimi","Rahimi","Nassar"};
    private static final String[] PREFIX={"0176","0157","0151","0172","0162","0179","030","040","0211","0221","089","069","0511","0711","0231","0341"};
    private static final String[] DIGITS={"null","eins","zwei","drei","vier","fünf","sechs","sieben","acht","neun"};
    private static final String[] LETTERS={"Aah","Beh","Tseh","Deh","Eh","Eff","Geh","Ha","Ih","Jott","Kah","Ell","Emm","Enn","Oh","Peh","Kuh","Err","Ess","Teh","Uh","Fau","Weh","Iks","Ypsilon","Zett"};
    private static final String[] DAYS={"Montag","Dienstag","Mittwoch","Donnerstag","Freitag"};
    static final class Part { final String spoken; final int gap; Part(String s,int g){spoken=s;gap=g;} }
    final String name,phone,formatted,info1,info2,message; final int mode; final List<Part> parts;
    private TelefonExercise(int mode,String name,String phone,String formatted,String a,String b,String message,List<Part> p){this.mode=mode;this.name=name;this.phone=phone;this.formatted=formatted;info1=a;info2=b;this.message=message;parts=Collections.unmodifiableList(p);}
    boolean hasName(){return mode!=NUMBER;} boolean hasPhone(){return mode!=NAME;} boolean hasNotes(){return mode==COMPLETE;}
    static TelefonExercise create(Random r,int mode,boolean exam){
        String name=NAMES[r.nextInt(NAMES.length)],prefix=PREFIX[r.nextInt(PREFIX.length)];
        StringBuilder tail=new StringBuilder();int len=prefix.startsWith("01")?8:6+r.nextInt(3);tail.append(1+r.nextInt(9));for(int i=1;i<len;i++)tail.append(r.nextInt(10));
        String digits=prefix+tail,formatted=prefix+" "+tail.substring(0,3)+" "+tail.substring(3,5)+" "+tail.substring(5);
        String day=DAYS[r.nextInt(DAYS.length)],time=(8+r.nextInt(9))+" Uhr",time2=(9+r.nextInt(8))+" Uhr";int qty=10+10*r.nextInt(15);
        String item=new String[]{"Bürostühle","Druckerpatronen","Arbeitsjacken","Visitenkarten","Ordner","Schreibtischlampen","Kartons","Handschuhe"}[r.nextInt(8)];
        String[] issue;
        switch(r.nextInt(10)){
            case 0: issue=new String[]{"Es geht um unsere Bestellung. Wir haben leider nur die Hälfte der Ware erhalten. Bitte schicken Sie die fehlenden "+qty+" "+item+" bis "+day+" nach.","Fehlende Lieferung: "+qty+" "+item,"Nachlieferung bis "+day};break;
            case 1: issue=new String[]{"Leider ist unsere Seminarleiterin erkrankt. Die Fortbildung am "+day+" muss ausfallen. Bitte schlagen Sie uns einen Ersatztermin vor.","Fortbildung am "+day+" fällt aus","Ersatztermin vorschlagen"};break;
            case 2: issue=new String[]{"Ich möchte den Termin für die Wartung verschieben. Am "+day+" um "+time+" wäre jemand im Büro. Bitte bestätigen Sie den neuen Termin per E-Mail.","Wartung: "+day+", "+time,"Termin per E-Mail bestätigen"};break;
            case 3: issue=new String[]{"Die Rechnung für unsere letzte Lieferung ist noch offen. Bitte prüfen Sie den Zahlungseingang und rufen Sie mich spätestens am "+day+" zurück.","Rechnung noch offen; Zahlungseingang prüfen","Rückruf spätestens "+day};break;
            case 4: issue=new String[]{"Wir benötigen kurzfristig "+qty+" "+item+". Können Sie uns bis "+day+" ein schriftliches Angebot mit Lieferkosten zusenden?", "Anfrage: "+qty+" "+item,"Schriftliches Angebot mit Lieferkosten bis "+day};break;
            case 5: issue=new String[]{"Unser Mitarbeiter ist am "+day+" krankheitsbedingt nicht da. Wir brauchen deshalb eine Vertretung ab "+time+". Geben Sie uns bitte Bescheid, ob Sie jemanden schicken können.","Mitarbeiter am "+day+" krank","Vertretung ab "+time+" organisieren"};break;
            case 6: issue=new String[]{"Bei der heutigen Lieferung sind mehrere Kartons beschädigt worden. Bitte schicken Sie uns ein Rücksendeetikett und teilen Sie uns mit, wann die Ware abgeholt werden kann.","Kartons beschädigt","Rücksendeetikett und Abholtermin mitteilen"};break;
            case 7: issue=new String[]{"Für unser Teammeeting am "+day+" brauchen wir einen Raum für "+qty+" Personen. Bitte reservieren Sie den Raum ab "+time+" und prüfen Sie, ob ein Beamer vorhanden ist.","Raum für "+qty+" Personen am "+day+" ab "+time,"Beamer prüfen"};break;
            case 8: issue=new String[]{"Unser Kopierer funktioniert seit heute Morgen nicht mehr. Wir brauchen dringend einen Techniker. Am "+day+" sind wir bis "+time2+" erreichbar.","Kopierer defekt; Techniker nötig","Erreichbar am "+day+" bis "+time2};break;
            default: issue=new String[]{"Wir müssen die Menge unserer Bestellung ändern. Bitte liefern Sie insgesamt "+qty+" "+item+" und senden Sie uns eine aktualisierte Auftragsbestätigung.","Bestellmenge ändern: "+qty+" "+item,"Aktualisierte Auftragsbestätigung senden"};
        }
        List<Part> p=new ArrayList<>();String intro="Guten Tag, hier spricht "+name+".";String phoneIntro="Meine Telefonnummer lautet:";int letterGap=exam?110:260,digitGap=exam?100:180,groupGap=exam?260:450;
        if(mode!=NUMBER)p.add(new Part(intro,350));else p.add(new Part("Guten Tag. Bitte notieren Sie meine Telefonnummer.",300));
        if(mode==COMPLETE)p.add(new Part(issue[0],400));
        if(mode!=NUMBER){p.add(new Part("Mein Name ist "+name+". Ich buchstabiere:",300));for(String letter:spell(name))p.add(new Part(letter,letterGap));}
        if(mode!=NAME){p.add(new Part(phoneIntro,300));for(String group:formatted.split(" ")){for(int j=0;j<group.length();j++)p.add(new Part(DIGITS[group.charAt(j)-'0'],j==group.length()-1?groupGap:digitGap));}}
        p.add(new Part("Vielen Dank. Auf Wiederhören.",0));
        String message=(mode==NUMBER?"Guten Tag. Bitte notieren Sie meine Telefonnummer.":intro)+(mode==COMPLETE?"\n\n"+issue[0]:"")+(mode!=NUMBER?"\n\nMein Name ist "+name+". Ich buchstabiere: "+String.join(" – ",name.replace("ß","ẞ").toUpperCase(Locale.GERMAN).split("(?!^)")):"")+(mode!=NAME?"\n\n"+phoneIntro+" "+formatted:"")+"\n\nVielen Dank. Auf Wiederhören.";
        return new TelefonExercise(mode,name,digits,formatted,issue[1],issue[2],message,p);
    }
    static List<String> spell(String name){List<String> result=new ArrayList<>();for(int cp:name.codePoints().toArray()){String s=new String(Character.toChars(cp));String upper=s.toUpperCase(Locale.ROOT);switch(s.toLowerCase(Locale.ROOT)){case "ß":result.add("Eszett");continue;case "ä":result.add("Ä Umlaut");continue;case "ö":result.add("Ö Umlaut");continue;case "ü":result.add("Ü Umlaut");continue;case "é":result.add("E mit Akut");continue;case "í":result.add("I mit Akut");continue;case "ç":result.add("C mit Cedille");continue;case "ş":result.add("S mit Cedille");continue;case "ı":result.add("I ohne Punkt");continue;default:}if(upper.length()==1&&upper.charAt(0)>='A'&&upper.charAt(0)<='Z')result.add(LETTERS[upper.charAt(0)-'A']);else result.add(s);}return result;}
    static String normName(String s){return Normalizer.normalize(s.trim(),Normalizer.Form.NFC).toLowerCase(Locale.GERMAN).replaceAll("\\s+"," ");}
    static String normPhone(String s){String d=s.replaceAll("[^0-9+]","");if(d.startsWith("+49"))d="0"+d.substring(3);else if(d.startsWith("0049"))d="0"+d.substring(4);return d;}
}
