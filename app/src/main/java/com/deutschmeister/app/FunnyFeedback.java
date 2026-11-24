package com.deutschmeister.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

/** German feedback with a persistent shuffled bag; phrases do not repeat until the bag is exhausted. */
public final class FunnyFeedback {
    private FunnyFeedback() {}
    private static final Random RNG=new Random();
    private static final String[] CORRECT={
        "Jawohl! Dein Gehirn hat gerade einen Volltreffer gelandet!",
        "Das war so sauber, dass sogar der Duden applaudieren würde!",
        "Super! Die deutsche Grammatik hat heute keine Chance gegen dich!",
        "Na bitte! Der Satz sitzt wie angegossen!",
        "Fantastisch! Dein innerer Deutschlehrer macht gerade einen Freudentanz!",
        "Du hast es geschafft, obwohl der Satz ziemlich knifflig war!",
        "Weiter so! Selbst komplizierte Sätze verlieren langsam ihren Schrecken.",
        "Sehr gut! Wenn du so weitermachst, wird Deutsch bald zum Kinderspiel.",
        "Treffer! Dieses Mal warst du schneller als dein innerer Schweinehund!",
        "Genial! Nicht einmal das Komma konnte dich aus der Ruhe bringen!",
        "Stark! Du hast die Aufgabe gemeistert, ohne lange zu zögern.",
        "Großartig! Dein Wortschatz bekommt heute ordentlich Muskelkater.",
        "Richtig! Das war nicht nur Glück, sondern echte Übung!",
        "Sauber gelöst! Darauf kannst du wirklich stolz sein!",
        "Das läuft! Deine Synapsen haben offenbar Frühschicht.",
        "Wunderbar! Sogar der Konjunktiv würde vor Freude hüpfen!",
        "Du bist auf dem richtigen Weg, und das hört man sogar!",
        "Achtung, Deutschkenntnisse im Anflug! Sehr schön gemacht!"
    };
    private static final String[] ADVANCED_CORRECT={
        "Hervorragend! Obwohl die Formulierung anspruchsvoll war, hast du sie gemeistert.",
        "Ausgezeichnet! Deine Argumentation klingt zunehmend überzeugend.",
        "Sehr elegant formuliert! Damit könntest du in einem Forum Eindruck machen.",
        "Respekt! Du hast nicht nur die Struktur erkannt, sondern sie auch korrekt angewendet.",
        "Treffsicher! Während andere noch überlegen, hast du den Satz schon geschafft.",
        "Das war überzeugend! Außerdem hast du den Satzbau unter Kontrolle.",
        "Du hast die Herausforderung angenommen und erfolgreich bewältigt!",
        "Bravo! Sowohl dein Wortschatz als auch deine Grammatik machen Fortschritte.",
        "Gelungen! Dennoch solltest du nicht vergessen, regelmäßig zu wiederholen.",
        "Spitze! Selbst wenn die Prüfung morgen wäre, wäre das ein gutes Zeichen.",
        "Deine Formulierung war präzise, obwohl der Satz nicht gerade einfach war.",
        "Starke Leistung! Je häufiger du übst, desto sicherer wirst du.",
        "So klingt Fortschritt! Schließlich kommt sprachliche Sicherheit durch Wiederholung.",
        "Ausgesprochen gut! Du hast dich von der Schwierigkeit nicht abschrecken lassen."
    };
    private static final String[] GUIDED={
        "Gut abgeschrieben! Jetzt verstecken wir die Stützräder und probieren es erneut.",
        "Mit Hilfe geschafft! Beim nächsten Mal überraschen wir dein Gedächtnis.",
        "Sehr gut! Die Vorlage war hilfreich, aber bald geht es auch ohne sie.",
        "Ein sauberer Anfang! Damit sich der Satz einprägt, wiederholen wir ihn später.",
        "Prima! Übung macht den Meister, selbst wenn man gelegentlich Hilfe braucht.",
        "Geschafft! Nun bekommt dein Gedächtnis die Chance, selbst zu arbeiten.",
        "Weiter so! Erst mit Unterstützung, anschließend ganz allein.",
        "Der Satz sitzt schon halb! Die andere Hälfte schaffen wir beim Wiederholen."
    };
    private static final String[] WRONG={
        "Hoppla! Die Grammatik hat dir gerade ein Bein gestellt. Wir üben weiter!",
        "Noch nicht! Aber wenn alles sofort klappen würde, wäre Lernen langweilig.",
        "Da hat sich ein Fehler eingeschlichen. Keine Sorge, wir erwischen ihn!",
        "Tja, ein kleiner Umweg. Trotzdem bleiben wir auf Kurs!",
        "Das war knapp daneben! Deshalb schauen wir uns die Lösung noch einmal an.",
        "Die deutsche Sprache spielt Verstecken. Wir finden die richtige Form!",
        "Ups! Dein Gedächtnis hatte wohl kurz Kaffeepause.",
        "Fehler entdeckt! Das bedeutet, dass wir jetzt genau wissen, was wir üben müssen.",
        "Nicht ganz richtig. Obwohl es schwierig ist, gibst du nicht auf!",
        "Eine Münze weniger, aber eine Lektion mehr. Das ist ein fairer Handel!",
        "Der Satz hat dich ausgetrickst. Beim nächsten Mal drehen wir den Spieß um!",
        "So wird das nichts mit dem Grammatikpokal! Also: noch eine Runde!",
        "Die Antwort war mutig, aber leider nicht richtig. Weiter geht es!",
        "Kleiner Fehlstart! Dafür wird die nächste Runde umso interessanter!",
        "Nicht verzweifeln! Schließlich lernt man besonders viel aus Fehlern!",
        "Dein Satz braucht noch etwas Training, bevor er die Prüfung besteht!"
    };
    private static final String[] ADVANCED_WRONG={
        "Das war noch nicht überzeugend. Deshalb lohnt es sich, die Satzstruktur erneut zu prüfen.",
        "Obwohl du die Idee verstanden hast, hat die Formulierung noch einen Haken.",
        "Ein kleiner Grammatikfehler, der allerdings leicht zu korrigieren ist.",
        "Der Satz war anspruchsvoll. Trotzdem solltest du beim nächsten Versuch auf die Wortstellung achten.",
        "Leider daneben! Je genauer du die Struktur überprüfst, desto sicherer wirst du.",
        "Nicht ganz korrekt. Schließlich ist auch ein schwieriger Satz lernbar!",
        "Damit die Formulierung sitzt, wiederholen wir sie nach einer kurzen Pause.",
        "Das war einen Versuch wert! Allerdings brauchen wir noch etwas Präzision.",
        "Auch wenn du heute eine Münze verlierst, gewinnst du wichtige Erfahrung.",
        "Die richtige Antwort liegt näher, als du denkst. Also bleib dran!",
        "Die Formulierung ist noch ausbaufähig. Mit anderen Worten: Wir trainieren weiter!",
        "Es fehlt noch das gewisse Etwas. Vielleicht hilft dir die nächste Wiederholung."
    };
    private static final String[] TIMEOUT={
        "Die Zeit ist um! Deine Gedanken waren wohl noch im Stau.",
        "Zu spät! Die Uhr war schneller. Beim nächsten Mal klappt es!",
        "Die Sekunden sind weg, aber die Übung bleibt. Wir versuchen es erneut!",
        "Zeit abgelaufen! Offenbar braucht dein Gehirn noch einen Espresso.",
        "Der Countdown hat gewonnen. Das nächste Duell gehört dir!",
        "Die Uhr kennt kein Mitleid. Dafür gibt es eine neue Chance!",
        "Keine Zeit mehr! Trotzdem ist jeder Versuch ein Schritt nach vorne.",
        "Ausgerechnet jetzt ist die Zeit vorbei! Also üben wir den Satz später noch einmal.",
        "Heute war die Uhr schneller als du. Morgen sieht das vielleicht anders aus!",
        "Die Zeit ist abgelaufen, obwohl du schon auf dem richtigen Weg warst.",
        "Der Timer sagt Schluss. Dein Lernfortschritt sagt weitermachen!",
        "Verpasst! Doch solange du weiterübst, ist noch nichts verloren."
    };
    public static synchronized String next(Context context,boolean correct,boolean timedOut,
            boolean model,boolean helped,String level){
        String key;
        String[] options;
        boolean advanced=level!=null && (level.startsWith("B2")||level.startsWith("C1"));
        if(correct && (model||helped)){key="guided";options=GUIDED;}
        else if(correct && advanced){key="advanced_correct";options=ADVANCED_CORRECT;}
        else if(correct){key="correct";options=CORRECT;}
        else if(timedOut){key="timeout";options=TIMEOUT;}
        else if(advanced){key="advanced_wrong";options=ADVANCED_WRONG;}
        else {key="wrong";options=WRONG;}
        SharedPreferences pref=context.getSharedPreferences("deutschmeister_sprueche_v1",Context.MODE_PRIVATE);
        ArrayList<Integer> remaining=new ArrayList<>();
        String saved=pref.getString("remaining_"+key,"");
        for(String token:saved.split(",")){
            try{int i=Integer.parseInt(token);if(i>=0 && i<options.length && !remaining.contains(i))remaining.add(i);}
            catch(NumberFormatException ignored){}
        }
        if(remaining.isEmpty()){
            for(int i=0;i<options.length;i++)remaining.add(i);
            Collections.shuffle(remaining,RNG);
            int previous=pref.getInt("last_"+key,-1);
            if(remaining.size()>1 && remaining.get(0)==previous)Collections.swap(remaining,0,1);
        }
        int chosen=remaining.remove(0);
        StringBuilder next=new StringBuilder();
        for(Integer i:remaining){if(next.length()>0)next.append(',');next.append(i);}
        pref.edit().putString("remaining_"+key,next.toString()).putInt("last_"+key,chosen).apply();
        return options[chosen];
    }
}
