package com.deutschmeister.app;

/** Original B2-Beruf practice cards. Open answers are self-assessed, never exact-string graded. */
final class LernplanMaterial {
    // Each row: prompt, model solution, explanation / transfer task.
    static final String[][] WORDS={
        {"erhalten / behalten / enthalten", "erhalten = a primi; behalten = a păstra; enthalten = a conține. Ich habe Ihre Nachricht erhalten. Sie dürfen die Kopie behalten. Das Paket enthält zehn Ordner.", "Scrie trei propoziții noi, câte una pentru fiecare verb."},
        {"einhalten / anhalten / aufhalten", "einhalten = a respecta; anhalten = a opri; aufhalten = a întârzia / a reține. Wir halten die Frist ein. Der Bus hält an. Der Stau hält uns auf.", "Verbe separabile: prefixul merge la final în propoziția principală."},
        {"bekommen / empfangen / entgegennehmen", "bekommen = a primi; empfangen = a primi (persoane/semnale); entgegennehmen = a prelua. Wir nehmen die Lieferung entgegen.", "Formulează o propoziție cu eine Beschwerde entgegennehmen."},
        {"anbieten / anbieten lassen / Angebot", "anbieten = a oferi; das Angebot = oferta. Wir bieten Ihnen einen Ersatztermin an. Lassen Sie sich ein Angebot erstellen.", "Scrie o ofertă profesională într-o propoziție."},
        {"beantragen / Antrag / genehmigen", "beantragen = a solicita oficial; der Antrag = cererea; genehmigen = a aproba. Ich beantrage Urlaub. Die Leitung genehmigt den Antrag.", "Scrie o solicitare politicoasă."},
        {"vereinbaren / verschieben / absagen", "a conveni; a amâna; a anula. Wir vereinbaren einen Termin. Wir müssen ihn verschieben. Die Veranstaltung wurde abgesagt.", "Transformă ultima propoziție în activ."},
        {"die Rückmeldung / die Rückfrage / der Rückruf", "feedback/răspuns; întrebare suplimentară; apel înapoi. Ich freue mich über Ihre Rückmeldung. Für Rückfragen stehe ich zur Verfügung. Ich bitte um einen Rückruf.", "Scrie trei formule de încheiere."},
        {"die Voraussetzung / die Anforderung / die Bedingung", "condiție prealabilă; cerință; condiție. Gute Deutschkenntnisse sind eine Voraussetzung. Die Stelle hat hohe Anforderungen. Wir akzeptieren die Bedingungen.", "Scrie un exemplu din domeniul muncii."},
        {"zuständig / verantwortlich / verfügbar", "competent/responsabil pentru; răspunzător; disponibil. Wer ist dafür zuständig? Ich bin für die Kontrolle verantwortlich. Der Techniker ist verfügbar.", "Învață für + Akkusativ."},
        {"die Lieferung / die Lieferfrist / der Lieferschein", "livrare; termen de livrare; aviz de livrare. Die Lieferung verspätet sich. Die Lieferfrist beträgt fünf Tage. Bitte prüfen Sie den Lieferschein.", "Formulează o reclamație scurtă."},
        {"erledigen / durchführen / umsetzen", "a rezolva; a efectua; a pune în aplicare. Ich erledige die Aufgabe. Wir führen eine Kontrolle durch. Die Firma setzt den Plan um.", "Folosește fiecare verb la Perfekt."},
        {"vermeiden / verhindern / reduzieren", "a evita; a împiedica; a reduce. Wir vermeiden Fehler. Kontrollen verhindern Unfälle. Wir reduzieren die Kosten.", "Scrie un avantaj pentru un forum."},
        {"berücksichtigen / beachten / sich beziehen auf", "a lua în considerare; a respecta/observa; a se referi la. Wir berücksichtigen Ihre Wünsche. Beachten Sie die Frist. Ich beziehe mich auf Ihre E-Mail.", "Scrie o introducere de e-mail."},
        {"die Abweichung / der Mangel / der Schaden", "abatere; defect; pagubă. Wir haben eine Abweichung festgestellt. Das Gerät weist einen Mangel auf. Der Schaden wird behoben.", "Scrie o informare despre un produs defect."},
        {"ersetzen / erstatten / entschädigen", "a înlocui; a rambursa; a despăgubi. Wir ersetzen das Gerät. Wir erstatten den Betrag. Wir entschädigen den Kunden.", "Oferă două soluții alternative unui client."},
        {"die Maßnahme / die Verbesserung / die Umsetzung", "măsură; îmbunătățire; implementare. Die Maßnahme dient der Sicherheit. Wir planen eine Verbesserung. Die Umsetzung dauert zwei Wochen.", "Scrie o propunere pentru conducere."},
        {"die Schicht / die Vertretung / einspringen", "tură; înlocuire; a ține locul. Ich habe Frühschicht. Wir brauchen eine Vertretung. Kannst du für mich einspringen?", "Transformă întrebarea într-o solicitare formală."},
        {"die Fortbildung / die Einarbeitung / die Fachkraft", "perfecționare; integrare în post; personal calificat. Die Fortbildung dauert zwei Tage. Die Einarbeitung erfolgt im Team. Wir suchen eine Fachkraft.", "Descrie de ce este utilă o formare."},
        {"die Nachfrage / nachfragen / anfragen", "cerere (economică); a întreba suplimentar; a solicita informații. Die Nachfrage steigt. Ich frage beim Lieferanten nach. Wir fragen einen Termin an.", "Compară Nachfrage cu Anfrage."},
        {"die Frist / fristgerecht / rechtzeitig", "termen-limită; în termen; la timp. Bitte halten Sie die Frist ein. Der Antrag wurde fristgerecht eingereicht. Informieren Sie uns rechtzeitig.", "Scrie un mesaj de avertizare privind termenul."},
        {"die Verfügung / zur Verfügung stehen / zur Verfügung stellen", "dispoziție; a fi la dispoziție; a pune la dispoziție. Ich stehe Ihnen zur Verfügung. Wir stellen Ihnen einen Laptop zur Verfügung.", "Folosește Dativ pentru destinatar."},
        {"die Beschwerde / die Reklamation / sich beschweren", "plângere; reclamație comercială; a se plânge. Der Kunde reicht eine Beschwerde ein. Wir bearbeiten die Reklamation. Er beschwert sich über die Wartezeit.", "Scrie o propoziție cu über + Akkusativ."},
        {"die Zuverlässigkeit / sorgfältig / eigenständig", "fiabilitate; atent; independent. Zuverlässigkeit ist wichtig. Ich kontrolliere die Unterlagen sorgfältig. Ich arbeite eigenständig.", "Folosește aceste expresii într-o prezentare."},
        {"aufgrund / hinsichtlich / bezüglich", "din cauza; în privința; referitor la. Aufgrund des Ausfalls verschieben wir den Termin. Hinsichtlich der Kosten gibt es Fragen. Bezüglich Ihrer Anfrage melden wir uns.", "Scrie trei introduceri profesionale."}
    };
    static final String[][] GRAMMAR={
        {"Weil: Wir verschieben den Termin. Der Techniker ist krank.", "Wir verschieben den Termin, weil der Techniker krank ist.", "În subordonata cu weil, verbul conjugat stă la final."},
        {"Obwohl: Das Gerät ist teuer. Wir kaufen es.", "Obwohl das Gerät teuer ist, kaufen wir es.", "Subordonata pe poziția 1: imediat după virgulă vine verbul principal."},
        {"Deshalb: Die Lieferung fehlt. Wir rufen an.", "Die Lieferung fehlt. Deshalb rufen wir an.", "Deshalb ocupă poziția 1; verbul conjugat pe 2."},
        {"Dass: Wir bestätigen. Der Termin findet statt.", "Wir bestätigen, dass der Termin stattfindet.", "În subordonată, prefixul separabil revine lângă verb."},
        {"Wenn: Sie haben Fragen. Sie können uns anrufen.", "Wenn Sie Fragen haben, können Sie uns anrufen.", "Condițională cu verb la final; inversiune în principală."},
        {"Damit: Wir prüfen alles. Der Kunde erhält die richtige Ware.", "Wir prüfen alles, damit der Kunde die richtige Ware erhält.", "Damit exprimă scopul; poate avea alt subiect."},
        {"Um ... zu: Ich lerne Deutsch. Ich möchte mich beruflich verbessern.", "Ich lerne Deutsch, um mich beruflich zu verbessern.", "Același subiect; infinitivul cu zu la final."},
        {"Aufgrund + Genitiv: technische Störung / Termin absagen", "Aufgrund einer technischen Störung müssen wir den Termin absagen.", "Genitiv feminin: einer technischen Störung."},
        {"Wegen + Genitiv: der Ausfall des Systems / warten", "Wegen des Ausfalls des Systems müssen wir warten.", "În limbajul formal, wegen + Genitiv."},
        {"Mit + Dativ: neu / Mitarbeiter (Plural) / sprechen", "Ich spreche mit den neuen Mitarbeitern.", "Dativ plural: den + adjectiv -en + substantiv adesea -n."},
        {"Für + Akkusativ: ein / wichtig / Kunde / Termin", "Wir vereinbaren einen Termin für einen wichtigen Kunden.", "Akkusativ masculin: einen wichtigen Kunden."},
        {"Passiv Präsens: Die Kollegin prüft die Rechnung.", "Die Rechnung wird von der Kollegin geprüft.", "werden + Partizip II; obiectul devine subiect."},
        {"Passiv Präteritum: Die Firma lieferte das Gerät.", "Das Gerät wurde von der Firma geliefert.", "wurde + Partizip II."},
        {"Passiv Perfekt: Wir haben den Fehler behoben.", "Der Fehler ist behoben worden.", "sein + Partizip II + worden."},
        {"Konjunktiv II höflich: Schicken Sie uns die Unterlagen.", "Könnten Sie uns bitte die Unterlagen schicken?", "Formulare politicoasă cu könnten + infinitiv."},
        {"Relativsatz: Der Techniker kommt morgen. Er hat das Gerät installiert.", "Der Techniker, der das Gerät installiert hat, kommt morgen.", "Pronumele relativ este subiect; verbul conjugat la final."},
        {"Relativsatz Dativ: Die Kollegin ist nett. Ich arbeite mit ihr.", "Die Kollegin, mit der ich arbeite, ist nett.", "mit cere Dativ; feminin relativ: der."},
        {"Perfekt: Wir / die Frist / einhalten", "Wir haben die Frist eingehalten.", "einhalten este separabil: eingehalten."},
        {"Perfekt: Der Lieferant / die Ware / erhalten", "Der Lieferant hat die Ware erhalten.", "Prefix inseparabil er-: fără ge-."},
        {"Modalverb Präteritum: Wir müssen gestern länger arbeiten.", "Wir mussten gestern länger arbeiten.", "Modalverb conjugat pe poziția 2, infinitiv la final."},
        {"Adjektivdeklination: Ich benötige ein___ neu___ Drucker.", "Ich benötige einen neuen Drucker.", "Akkusativ masculin după ein: einen neuen."},
        {"Adjektivdeklination: Wir arbeiten in ein___ modern___ Büro.", "Wir arbeiten in einem modernen Büro.", "Loc static: in + Dativ; einem modernen Büro."},
        {"Doppelkonnektor: Die Lösung ist günstig. Sie ist zuverlässig.", "Die Lösung ist sowohl günstig als auch zuverlässig.", "sowohl ... als auch leagă elemente paralele."},
        {"Je ... desto: Wir üben mehr. Wir werden sicherer.", "Je mehr wir üben, desto sicherer werden wir.", "Je-subordonată cu verb final; desto + comparativ + verb."}
    };
    static final String[][] SENTENCE={
        {"aufgrund / Lieferverzögerung / Bestellung / stornieren", "Aufgrund der Lieferverzögerung müssen wir die Bestellung stornieren.", "Genitiv feminin; verbul modal pe poziția 2, infinitiv la final."},
        {"Kunde / defekt / Gerät / ersetzen", "Wir werden das defekte Gerät des Kunden ersetzen.", "Adjectiv la Akkusativ neutru; genitiv masculin des Kunden."},
        {"Termin / verschieben / weil / Techniker krank", "Wir müssen den Termin verschieben, weil der Techniker krank ist.", "Weil mută verbul conjugat la final."},
        {"Geschäftsleitung / Umfrage / Mitarbeiter / durchführen", "Die Geschäftsleitung sollte eine Umfrage unter den Mitarbeitern durchführen.", "Sollte + infinitiv; unter + Dativ în acest context."},
        {"Bedürfnisse / Mitarbeiter / berücksichtigen / wichtig", "Es ist wichtig, die unterschiedlichen Bedürfnisse der Mitarbeiter zu berücksichtigen.", "Infinitiv cu zu la final; genitiv plural der Mitarbeiter."},
        {"Angebot / Interesse / Rückmeldung / freuen", "Wenn Sie Interesse an unserem Angebot haben, freuen wir uns über Ihre Rückmeldung.", "Interesse an + Dativ; sich freuen über + Akkusativ."},
        {"Rechnung / Fehler / feststellen / korrigieren", "Wir haben einen Fehler in der Rechnung festgestellt und werden ihn korrigieren.", "Perfekt și Futur I; pronumele ihn se referă la Fehler."},
        {"obwohl / Arbeitsbelastung / hoch / motiviert", "Obwohl die Arbeitsbelastung hoch ist, bleiben wir motiviert.", "Subordonată concesivă, urmată de verbul principal."},
        {"Fortbildung / teilnehmen / beruflich / verbessern", "Ich möchte an einer Fortbildung teilnehmen, um meine beruflichen Kenntnisse zu verbessern.", "teilnehmen an + Dativ; um ... zu pentru scop."},
        {"Kunden / zufriedenstellend / Lösung / finden", "Wir möchten für unsere Kunden eine zufriedenstellende Lösung finden.", "Akkusativ feminin: eine zufriedenstellende Lösung."},
        {"Lieferant / Ware / rechtzeitig / liefern", "Der Lieferant hat versprochen, die Ware rechtzeitig zu liefern.", "Infinitiv cu zu după versprechen."},
        {"Problem / Ursache / untersuchen / Maßnahme", "Wir werden die Ursache des Problems untersuchen und geeignete Maßnahmen ergreifen.", "Colocație: Maßnahmen ergreifen."},
        {"Kollegin / Vertretung / übernehmen / Urlaub", "Meine Kollegin übernimmt die Vertretung, während ich im Urlaub bin.", "Während + subordonată; verbul la final."},
        {"Vorteil / darin bestehen / flexibel / arbeiten", "Ein großer Vorteil besteht darin, dass man flexibler arbeiten kann.", "darin, dass + verb conjugat la final."},
        {"Nachteil / Kosten / steigen / Unternehmen", "Ein Nachteil besteht darin, dass die Kosten für das Unternehmen steigen könnten.", "Konjunktiv II exprimă posibilitatea."},
        {"Rückfragen / selbstverständlich / Verfügung / stehen", "Für weitere Rückfragen stehe ich Ihnen selbstverständlich zur Verfügung.", "Dativ: Ihnen; stehen la poziția 2."},
        {"Anliegen / ernst nehmen / Lösung / anbieten", "Wir nehmen Ihr Anliegen sehr ernst und möchten Ihnen eine passende Lösung anbieten.", "anbieten: Dativ persoană, Akkusativ obiect."},
        {"aufgrund / Personalmangel / Schichtplan / ändern", "Aufgrund des Personalmangels muss der Schichtplan geändert werden.", "Modal + pasiv: geändert werden."},
        {"Besprechung / vorbereiten / Unterlagen / schicken", "Bitte schicken Sie mir die Unterlagen, damit ich die Besprechung vorbereiten kann.", "Damit exprimă scopul; vorbereiten kann la final."},
        {"Arbeitsplatz / Sicherheit / Vorschriften / beachten", "Am Arbeitsplatz müssen alle Mitarbeiter die Sicherheitsvorschriften beachten.", "Poziția 1: Am Arbeitsplatz; verb modal pe 2."},
        {"sowohl / Arbeitszeit / Gehalt / wichtig", "Sowohl die Arbeitszeit als auch das Gehalt sind für mich wichtig.", "Subiect coordonat, verb la plural."},
        {"Antrag / genehmigen / Personalabteilung / informieren", "Sobald der Antrag genehmigt worden ist, informiert uns die Personalabteilung.", "Pasiv Perfekt în subordonată; verb la final."},
        {"auf / Ihre Nachricht / beziehen / Anfrage", "Ich beziehe mich auf Ihre Nachricht bezüglich unserer Anfrage.", "sich beziehen auf + Akkusativ; bezüglich + Genitiv."},
        {"zunächst / Möglichkeiten / prüfen / anschließend entscheiden", "Zunächst sollten wir alle Möglichkeiten prüfen und anschließend eine Entscheidung treffen.", "Colocație: eine Entscheidung treffen; sollte + infinitiv."}
    };
    // Small original starter sets. Levels are intended teaching targets, not CEFR certification.
    private static final String[][] BASIC_WORDS={
        {"wohnen / leben", "Ich wohne in Düsseldorf. Meine Schwester lebt in Berlin.", "Bilde einen Satz über deinen Wohnort."},
        {"kaufen / bezahlen", "Ich kaufe Brot. Ich bezahle an der Kasse.", "Was kaufst du heute?"},
        {"brauchen / möchten", "Ich brauche einen Termin. Ich möchte einen Kaffee.", "Bilde je einen eigenen Satz."},
        {"beginnen / aufhören", "Der Kurs beginnt um neun. Ich höre um zwölf auf.", "Achte auf das trennbare Verb."},
        {"der Weg / die Haltestelle", "Wie komme ich zur Haltestelle? Der Weg ist nicht weit.", "Beschreibe deinen Weg zur Schule."},
        {"der Termin / die Uhrzeit", "Mein Termin ist am Montag um zehn Uhr.", "Nenne einen eigenen Termin."},
        {"einladen / besuchen", "Ich lade meine Freundin ein. Sie besucht mich morgen.", "Schreibe eine kurze Einladung."},
        {"verstehen / erklären", "Ich verstehe die Frage nicht. Können Sie das bitte erklären?", "Bitte höflich um eine Erklärung."}
    };
    private static final String[][] BASIC_GRAMMAR={
        {"Ich / kommen / aus Rumänien", "Ich komme aus Rumänien.", "Das konjugierte Verb steht auf Position zwei."},
        {"Heute / ich / lernen / Deutsch", "Heute lerne ich Deutsch.", "Wenn heute zuerst steht, folgt das Verb vor dem Subjekt."},
        {"Ich brauche (ein / der) Schlüssel.", "Ich brauche einen Schlüssel.", "Der maskuline Akkusativ lautet einen."},
        {"Ich fahre mit (der) Bus.", "Ich fahre mit dem Bus.", "Mit verlangt den Dativ."},
        {"Gestern / einkaufen / ich", "Gestern habe ich eingekauft.", "Perfekt: haben + Partizip II."},
        {"Ich gehe nach Hause. Ich bin müde. (weil)", "Ich gehe nach Hause, weil ich müde bin.", "Nach weil steht das konjugierte Verb am Ende."},
        {"Morgen / müssen / wir / arbeiten", "Morgen müssen wir arbeiten.", "Das Modalverb steht auf Position zwei, der Infinitiv am Ende."},
        {"Das ist die Frau. Sie wohnt nebenan. (Relativsatz)", "Das ist die Frau, die nebenan wohnt.", "Die ist hier das Relativpronomen im Nominativ."}
    };
    private static final String[][] BASIC_SENTENCE={
        {"ich / morgens / Kaffee / trinken", "Ich trinke morgens Kaffee.", "Bilde den Satz auch mit er."},
        {"wir / am Wochenende / einkaufen", "Am Wochenende kaufen wir ein.", "Trennbares Verb: kaufen … ein."},
        {"du / morgen / Zeit / haben?", "Hast du morgen Zeit?", "In einer Ja-Nein-Frage steht das Verb zuerst."},
        {"meine Schwester / gestern / anrufen", "Meine Schwester hat gestern angerufen.", "Verwende das Perfekt."},
        {"ich / zu Hause / bleiben / weil / krank", "Ich bleibe zu Hause, weil ich krank bin.", "Verb am Ende des Nebensatzes."},
        {"der Schlüssel / auf / Tisch / liegen", "Der Schlüssel liegt auf dem Tisch.", "Wo? Auf dem Tisch: Dativ."},
        {"wir / mit / Freunde / treffen", "Wir treffen uns mit Freunden.", "Mit + Dativ; reflexives Pronomen uns."},
        {"ich / gern / besser / Deutsch / sprechen", "Ich würde gern besser Deutsch sprechen.", "Wunsch mit würde + Infinitiv."}
    };
    private static final String[][] MID_WORDS={
        {"besorgen / sich sorgen", "Ich besorge die Zutaten. Ich sorge mich um meine Freundin.", "Erkläre den Bedeutungsunterschied."},
        {"sich erkundigen / nachfragen", "Ich erkundige mich nach den Kurszeiten. Falls etwas unklar ist, frage ich nach.", "Formuliere eine höfliche Frage."},
        {"vermeiden / verhindern", "Ich versuche, Fehler zu vermeiden. Die Regel soll Unfälle verhindern.", "Bilde zwei neue Beispiele."},
        {"sich entscheiden / berücksichtigen", "Ich muss mich entscheiden und dabei die Kosten berücksichtigen.", "Beschreibe eine Entscheidung."},
        {"die Voraussetzung / die Möglichkeit", "Zeit ist eine wichtige Voraussetzung. Es gibt mehrere Möglichkeiten, den Kurs zu besuchen.", "Nenne zwei Voraussetzungen für dein Lernziel."},
        {"nachvollziehen / begründen", "Ich kann deine Entscheidung nachvollziehen. Kannst du sie näher begründen?", "Formuliere eine eigene Begründung."},
        {"zuverlässig / rechtzeitig", "Sie ist zuverlässig und erledigt ihre Aufgaben rechtzeitig.", "Beschreibe eine Person."},
        {"sich gewöhnen an / sich bemühen um", "Ich gewöhne mich an den Alltag. Ich bemühe mich um eine Verbesserung.", "Achte auf die Präpositionen."}
    };
    private static final String[][] MID_GRAMMAR={
        {"Obwohl: Es regnet. Wir gehen spazieren.", "Obwohl es regnet, gehen wir spazieren.", "Konzessiver Nebensatz, Verb am Ende."},
        {"Nachdem: Ich habe gefrühstückt. Ich fahre zur Arbeit.", "Nachdem ich gefrühstückt habe, fahre ich zur Arbeit.", "Die frühere Handlung steht im Perfekt."},
        {"Um … zu: Ich übe täglich. Ich möchte flüssiger sprechen.", "Ich übe täglich, um flüssiger zu sprechen.", "Gleiches Subjekt, Infinitiv mit zu."},
        {"Relativsatz: Das ist die Nachbarin. Ich helfe ihr oft.", "Das ist die Nachbarin, der ich oft helfe.", "Helfen verlangt Dativ."},
        {"Passiv: Man repariert das Fahrrad.", "Das Fahrrad wird repariert.", "Werden + Partizip II."},
        {"Konjunktiv II: Ich habe mehr Zeit. Ich lese mehr.", "Wenn ich mehr Zeit hätte, würde ich mehr lesen.", "Irreale Bedingung."},
        {"Je … desto: Ich übe mehr. Ich werde sicherer.", "Je mehr ich übe, desto sicherer werde ich.", "Vergleich zweier Entwicklungen."},
        {"Wegen: der starke Regen / das Spiel absagen", "Wegen des starken Regens wurde das Spiel abgesagt.", "Genitiv und Passiv Präteritum."}
    };
    private static final String[][] MID_SENTENCE={
        {"obwohl / wenig Zeit / regelmäßig / üben", "Obwohl ich wenig Zeit habe, übe ich regelmäßig.", "Formuliere eine zweite Variante mit trotzdem."},
        {"sich erkundigen / ob / Kurs / stattfinden", "Ich möchte mich erkundigen, ob der Kurs morgen stattfindet.", "Indirekte Frage mit ob."},
        {"aufgrund / Verspätung / Termin / verpassen", "Aufgrund der Verspätung habe ich den Termin verpasst.", "Aufgrund + Genitiv."},
        {"damit / Kinder / selbstständig / lernen", "Ich erkläre die Aufgabe, damit die Kinder selbstständig lernen können.", "Damit drückt einen Zweck aus."},
        {"Vorteil / darin bestehen / flexibel / bleiben", "Ein Vorteil besteht darin, dass man flexibel bleiben kann.", "Darin, dass + Nebensatz."},
        {"bevor / entscheiden / Möglichkeiten / vergleichen", "Bevor ich mich entscheide, möchte ich die Möglichkeiten vergleichen.", "Reflexives Verb und Modalverb."},
        {"nicht nur / günstiger / sondern auch / praktischer", "Die Lösung ist nicht nur günstiger, sondern auch praktischer.", "Zweiteiliger Konnektor."},
        {"je / aufmerksam / zuhören / desto / verstehen", "Je aufmerksamer ich zuhöre, desto besser verstehe ich den Text.", "Vergleichskonstruktion mit zwei Komparativen."}
    };
    static String[][] forKind(LernplanEngine.Kind k,com.deutschmeister.core.StudyLevel route){
        if(route==com.deutschmeister.core.StudyLevel.A1_A2){switch(k){case WORDS:return BASIC_WORDS;case GRAMMAR:return BASIC_GRAMMAR;case SENTENCE:return BASIC_SENTENCE;default:throw new IllegalArgumentException();}}
        if(route==com.deutschmeister.core.StudyLevel.B1_B2){switch(k){case WORDS:return MID_WORDS;case GRAMMAR:return MID_GRAMMAR;case SENTENCE:return MID_SENTENCE;default:throw new IllegalArgumentException();}}
        return forKind(k);
    }
    private static String[][] combinedGrammar(){String[][] rows=java.util.Arrays.copyOf(GRAMMAR,GRAMMAR.length+BerufGrammar.DATA.length);System.arraycopy(BerufGrammar.DATA,0,rows,GRAMMAR.length,BerufGrammar.DATA.length);return rows;}
    static String[][] forKind(LernplanEngine.Kind k){switch(k){case WORDS:return WORDS;case GRAMMAR:return combinedGrammar();case SENTENCE:return SENTENCE;default:throw new IllegalArgumentException();}}
}
