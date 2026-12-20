# Publicarea materialelor în DeutschMeister

## Configurare pentru DanGont1

Pe fiecare dispozitiv creează un [token GitHub cu acces limitat](https://github.com/settings/personal-access-tokens/new). Alege proprietarul DanGont1, o dată de expirare și **Only select repositories → DeutschMeister**. Acordă **Contents → Read and write**. GitHub adaugă accesul de citire la metadate. Permisiunea de scriere acoperă întregul repo, inclusiv codul. Folosește un token separat pe fiecare dispozitiv și revocă-l din GitHub dacă îl pierzi. Nu îl trimite în chat.

Pe Android intră în modul → Meine Übungen · Bibliothek → Bibliothek veröffentlichen · Admin. Pe Windows intră în modul → + Material · Übungen → Bibliothek veröffentlichen · Admin. Introdu tokenul în câmpul mascat și apasă Vorschau. Aplicația verifică identificatorul contului și salvează tokenul criptat local prin Android Keystore sau Windows DPAPI. La următoarea utilizare lasă câmpul gol. Ștergerea locală nu revocă tokenul la GitHub.

## Crearea și publicarea

1. Alege modulul, de exemplu Diktat. Scrie propozițiile în + Material (pe Windows, Sätze schreiben). Apasă Sätze einstufen und einzeln speichern. Aplicația estimează nivelul offline, păstrează modulul și salvează câte un exercițiu pentru fiecare propoziție. A1 și A2 merg la Anfänger, B1 și B2 la Mittelstufe, B2 Beruf și C1 la Beruf. Verifică manual eticheta Offen, care rămâne în categoria curentă. Pentru nume și numere folosește salvarea pe rânduri în nivelul selectat.
2. Deschide Vorschau în panoul Admin. Lista include exerciții din Meine Übungen de pe dispozitivul curent, din toate cele trei categorii. Un fișier deja publicat cu același nivel, modul și identificator este omis. Modificarea titlului nu înlocuiește versiunea publicată.
3. Verifică detaliile prin apăsare lungă pe Android sau clic pe titlu pe Windows. Selectează doar conținut propriu ori autorizat. Confirmarea publică pe GitHub titlul, cerința, soluția și eventualul MP3. Fișierele rămân în istoricul public. Videoclipurile, progresul și jurnalul nu fac parte din selecție. Limite per publicare de 500 de exerciții și 50 MB audio, cu maximum 23 MB per MP3.
4. Dacă alt dispozitiv a publicat între timp, reîncarcă previzualizarea. GitHub Actions actualizează catalogul după publicare. Pe celelalte dispozitive folosește Bibliothek aktualisieren sau redeschide aplicația după intervalul de verificare de o oră. Materialele apar în Meine Übungen din modulul și nivelul aferente. Progresul rămâne local.

## Surse suplimentare opționale

Înainte de **Vorschau**, poți bifa separat **Meine Datenbank** și **Audio-Bibliothek**. Previzualizarea nu publică nimic. Verifică fiecare exercițiu înainte de confirmare, mai ales dacă ai importat texte cu nume reale, date personale sau materiale protejate.

- **Meine Datenbank** include exerciții create manual, exemple din vocabularul salvat și propoziții din materialele personale. Pe Windows, textele personale provin din personal.json din arhiva de materiale deschisă. Propozițiile cu nivel estimat se distribuie la Diktat. Exercițiile își păstrează modulul. Textul jurnalului, conversațiile, răspunsurile și corpusul mixt care poate conține fragmente de jurnal nu sunt citite pentru publicare.
- **Audio-Bibliothek** utilizează pachetele importate pe telefon sau arhiva deschisă în Windows. Bifează Hören pentru a trimite selecția de piste acolo. Altfel, destinația este Diktat. Alege separat pistele și repetă previzualizarea pentru cealaltă destinație. Pistele din coș sunt ignorate. O pistă fără nivel și fără text clasificabil trebuie încadrată înainte de publicare.
- Verifică transcrierea și drepturile asupra MP3-urilor. Distribuirea transferă textul disponibil și fișierul audio eligibil în Meine Übungen. Nu transferă marcaje de timp sau setările playerului.
