package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutschmeister.app.JournalAI
import com.deutschmeister.app.DesktopLexicon
import com.deutschmeister.core.JournalStore
import com.deutschmeister.core.StudyLevel
import kotlinx.coroutines.*
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipFile
import org.json.JSONObject

private object JournalFiles {
    val root:Path=Path.of(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister")
    val store=JournalStore.open(root.resolve("dm_journal_v1.properties"))
    val lex=DesktopLexicon(root.resolve("daily_knowledge_v36.json"))
    // Encrypted outside Application; never included in exports.
    var keyError=""
        private set
    var apiKey=runCatching{GroqCredential.load(root)}.getOrElse{keyError="Groq-Schlüssel konnte nicht entschlüsselt werden. Bitte erneut eingeben.";""}
        private set
    fun saveKey(value:String){GroqCredential.save(root,value);apiKey=value;keyError=""}
    fun choose(save:Boolean,name:String):Path?{val dialog=FileDialog(null as Frame?,if(save)"Private Sicherung speichern" else "Datei auswählen",if(save)FileDialog.SAVE else FileDialog.LOAD);dialog.file=name;dialog.isVisible=true;return dialog.file?.let{Path.of(dialog.directory,it)}.also{dialog.dispose()}}
    fun oldCorpus(archive:Path?):List<String>{if(archive==null||!Files.isRegularFile(archive))return emptyList();return ZipFile(archive.toFile()).use{z->val e=z.getEntry("corpus.json")?:return@use emptyList();require(e.size in 1L..40_000_000L){"Satzarchiv >40 MB: separat prüfen"};val bytes=z.getInputStream(e).use{it.readNBytes(40_000_001)};require(bytes.size<=40_000_000);val rows=JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("sentences");List(rows.length()){i->rows.getJSONArray(i).getString(1)}}}
    fun importLex(archive:Path):Int=ZipFile(archive.toFile()).use{z->val e=z.getEntry("lexicon.json")?:error("Keine lexicon.json im Materialbackup. Lexikon separat exportieren.");require(e.size in 1L..30_000_000L);z.getInputStream(e).use{lex.importFrom(it)}}
}

@Composable internal fun JournalPanel(library:Boolean,tracks:List<Track>,archive:Path?,onBack:()->Unit){
    val scope=rememberCoroutineScope();val store=JournalFiles.store;val lex=JournalFiles.lex
    var date by remember{mutableStateOf(LocalDate.now())};var dateInput by remember{mutableStateOf(date.toString())}
    var text by remember{mutableStateOf("")};var revision by remember{mutableStateOf(0)};var busy by remember{mutableStateOf(false)};var status by remember{mutableStateOf(JournalFiles.keyError.ifBlank{"Lokal gespeichert · Online nur auf Wunsch"})}
    var secret by remember{mutableStateOf(JournalFiles.apiKey)};var keyOpen by remember{mutableStateOf(false)};var action by remember{mutableStateOf("")};var consent by remember{mutableStateOf(false)};var browse by remember{mutableStateOf<List<String>?>(null)};var progress by remember{mutableStateOf("")};var snapshot by remember{mutableStateOf<Map<String,Int>?>(null)}
    fun save(){runCatching{store.text(date,text)}.onFailure{status="Speichern: ${it.message}"}}
    fun day(d:LocalDate){date=d;dateInput=d.toString();text=runCatching{store.text(d)}.getOrElse{status="Lesen: ${it.message}";""};revision++}
    LaunchedEffect(Unit){day(date)}
    // Source list is built only when requested. Existing original archives are never altered.
    fun sources():List<String>{val rows=LinkedHashMap<String,String>();for(s in JournalFiles.oldCorpus(archive))rows.putIfAbsent(JournalStore.key(s),s);for(t in tracks)for(s in JournalStore.sentences(t.words.joinToString(" ")))rows.putIfAbsent(JournalStore.key(s),s);return rows.values.toList()}
    fun perform(which:String){if(busy)return;busy=true;progress="KI wird vorbereitet …";scope.launch{try{
        val d=date;val original=text;val secretKey=JournalFiles.apiKey
        status=withContext(Dispatchers.IO){when(which){
            "lex"->lex.update()
            "classify"->{val seen=store.classifiedKeys();val candidates=sources().filter{it.length<=3000&&JournalStore.key(it).isNotBlank()&&seen.add(JournalStore.key(it))}.take(60);var n=0;try{for(batch in candidates.chunked(12)){ensureActive();withContext(Dispatchers.Main){progress="Satzbestand · $n / ${candidates.size} geprüft …"};val levels=JournalAI.classifyBatch(secretKey,batch,false);batch.forEachIndexed{i,v->val l=levels[i];store.classify(v,l,if(l=="Offen")"Nicht freigegeben · Altbibliothek" else "KI geprüft · Altbibliothek");n++}};"$n Sätze verarbeitet · nächstes Paket bei Bedarf"}catch(e:CancellationException){throw e}catch(e:Exception){"$n gespeichert · ${e.message}"}}
            "material"->{val previous=store.materialLevels();val candidates=tracks.filter{DesktopState.level(it)==StudyLevel.UNKNOWN&&it.reviewed&&it.words.joinToString(" ").length>=40&&!previous.containsKey(JournalStore.hash(it.key))}.take(12);var n=0;var processed=0;try{for(batch in candidates.chunked(3)){ensureActive();withContext(Dispatchers.Main){progress="Audio-Niveau · $processed / ${candidates.size} Texte geprüft …"};val levels=JournalAI.classifyBatch(secretKey,batch.map{JournalStore.excerpt(it.words.joinToString(" "))},true);batch.forEachIndexed{i,t->val l=StudyLevel.parse(JournalStore.route(levels[i]));if(DesktopState.level(t)==StudyLevel.UNKNOWN){if(l!=StudyLevel.UNKNOWN){DesktopState.setLevel(t,l);n++};store.putMaterialLevel(t.key,levels[i])};processed++}};"$n Tracks zugeordnet · $processed geprüft · unsichere bleiben offen"}catch(e:CancellationException){throw e}catch(e:Exception){"$n Tracks zugeordnet · ${e.message}"}}
            else->{val v=JournalAI.checkText(secretKey,original){msg->scope.launch{progress=msg}};store.putFull(d,v);if(v.approved)"Gesamter Text geprüft und gespeichert" else "Text gespeichert · KI-Prüfung nicht freigegeben"}
        }};revision++
    }catch(e:CancellationException){throw e}catch(e:Exception){status="Fehler: ${e.message}";revision++}finally{busy=false}}}
    fun request(which:String){action=which;if(which!="lex"&&JournalFiles.apiKey.isBlank()){secret="";keyOpen=true}else consent=true}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onBack,enabled=!busy){Text("← Start")};Text(if(library)"Meine Datenbank · Bestand / KI / Backup" else "Mein Lerntagebuch · KI-Sprachtrainer",fontSize=24.sp);OutlinedButton({secret=JournalFiles.apiKey;action="";keyOpen=true},enabled=!busy){Text(if(JournalFiles.apiKey.isNotBlank())"Groq ✓ gespeichert" else "Groq-Schlüssel")}}
    Text(if(busy)progress else status,color=MaterialTheme.colors.secondary)
    if(library){
        LaunchedEffect(revision,tracks,archive){try{snapshot=withContext(Dispatchers.IO){store.inventory(sources())}}catch(e:CancellationException){throw e}catch(e:Exception){status="Bestand: ${e.message}"}}
        val counts=snapshot.orEmpty()
        Text("GESAMTBESTAND · ${counts["Gesamt"]?:"…"} unterschiedliche Sätze",fontSize=24.sp,color=MaterialTheme.colors.primary)
        Text("Noch nicht nach Niveau geprüft: ${counts["Nicht geprüft"]?:"…"} · geprüft ohne sicheres Niveau: ${counts["Offen"]?:"…"}")
        Text("Audio & Textmaterial: ${tracks.size} Tracks (${tracks.count{it.audioEntry!=null}} Originalaudio)",fontSize=18.sp)
        StudyLevel.assignments().forEach{l->Text("${l.shortTitle()}: ${tracks.count{DesktopState.level(it)==l}} Tracks")}
        val materialLevels=remember(revision,tracks){runCatching{store.materialLevels()}.getOrDefault(emptyMap())};JournalStore.LEVELS.forEach{l->val n=tracks.count{t->materialLevels[JournalStore.hash(t.key)]==l&&DesktopState.level(t).name==JournalStore.route(l)};if(n>0)Text("KI-Schätzung $l: $n Tracks")}
        Button({request("material")},enabled=!busy){Text("Audio/Texte automatisch Niveaus zuordnen · KI")}
        OutlinedButton({revision++},enabled=!busy){Text("Bestand neu zählen")}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){JournalStore.LEVELS.take(4).forEach{l->OutlinedButton({browse=runCatching{store.library(l,200)}.getOrElse{listOf(it.message.orEmpty())}},enabled=!busy){Text("$l · ${counts[l]?:0}")}}}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){JournalStore.LEVELS.drop(4).forEach{l->OutlinedButton({browse=runCatching{store.library(l,200)}.getOrElse{listOf(it.message.orEmpty())}},enabled=!busy){Text("$l · ${counts[l]?:0}")}}}
        Text("Fehlerprofil: "+remember(revision){runCatching{store.errors().toString()}.getOrDefault("—")})
        Button({request("classify")},enabled=!busy){Text("Satzbestand nach Niveau prüfen · bis zu 60")}
        Divider();Text("Online-Wortschatz · B2 / C1",fontSize=21.sp);Text(remember(revision){runCatching{lex.summary()}.getOrElse{it.message.orEmpty()}})
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button({request("lex")},enabled=!busy){Text("Bibliothek aktualisieren")};listOf("B2","C1").forEach{l->OutlinedButton({browse=runCatching{lex.entries(l,200)}.getOrElse{listOf(it.message.orEmpty())}},enabled=!busy){Text("$l Wörter & Quellen")}}}
        Text("Niveau bezieht sich bei Lexik-Einträgen auf das kuratierte Beispiel. Wiktionary-Quellen und Abrufdatum werden erhalten.")
        Divider();Text("Datensicherung · private Dateien",fontSize=21.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({JournalFiles.choose(true,"DeutschMeister-Journal.properties")?.let{p->runCatching{Files.newOutputStream(p).use{store.exportTo(it)}}.onSuccess{status="Journal gesichert"}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Journal exportieren")};OutlinedButton({JournalFiles.choose(false,"*.properties")?.let{p->runCatching{Files.newInputStream(p).use{store.importFrom(it)}}.onSuccess{status="$it Felder ergänzt";revision++}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Journal zusammenführen")}}
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({JournalFiles.choose(true,"DeutschMeister-Lexikon.json")?.let{p->runCatching{Files.newOutputStream(p).use{lex.exportTo(it)}}.onSuccess{status="Lexikon gesichert"}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon exportieren")};OutlinedButton({JournalFiles.choose(false,"*.json")?.let{p->runCatching{Files.newInputStream(p).use{lex.importFrom(it)}}.onSuccess{status="$it Wörter ergänzt";revision++}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon zusammenführen")};OutlinedButton({JournalFiles.choose(false,"*.zip")?.let{p->runCatching{JournalFiles.importLex(p)}.onSuccess{status="$it Wörter ergänzt";revision++}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon aus Android-Materialbackup")}}
        Text("Die ursprüngliche Audio-/Material-ZIP bleibt separat unverändert. Sicherungen enthalten private Texte, niemals den API-Schlüssel.")
        OutlinedButton({browse=runCatching{store.conflicts()}.getOrDefault(emptyList())},enabled=!busy){Text("Import-Konflikte ansehen")}
    }else{
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({day(date.minusDays(1))},enabled=!busy){Text("◀")};OutlinedButton({day(LocalDate.now())},enabled=!busy){Text("Heute")};OutlinedButton({day(date.plusDays(1))},enabled=!busy){Text("▶")};OutlinedTextField(dateInput,{dateInput=it},label={Text("Datum (JJJJ-MM-TT)")},enabled=!busy,singleLine=true,modifier=Modifier.width(180.dp));OutlinedButton({runCatching{LocalDate.parse(dateInput)}.onSuccess{day(it)}.onFailure{status="Datum ungültig"}},enabled=!busy){Text("Öffnen")}}
        Text(date.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY)),fontSize=20.sp)
        OutlinedTextField(text,{if(it.length<=100000){text=it;save()}},label={Text("Was hast du heute gemacht? Freie Notizen auf Deutsch")},modifier=Modifier.fillMaxWidth(),minLines=6,enabled=!busy)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button({save();status="Tag gespeichert"},enabled=!busy){Text("Speichern")};Button({save();request("check")},enabled=!busy){Text("Gesamten Text prüfen · KI")}}
        Text("GESAMTTEXT · Original, Korrektur und Grammatik",fontSize=16.sp,color=MaterialTheme.colors.primary)
        Text(if(busy)progress else status,color=MaterialTheme.colors.secondary)
        val versions=remember(date,revision){runCatching{store.fullReviews(date)}.getOrDefault(emptyList())}
        Text("${JournalStore.sentences(text).size} Sätze im Original · ${versions.size} gespeicherte Textprüfungen",fontSize=18.sp)
        versions.firstOrNull()?.let{v->key(date,v.original,revision){
            if(v.original!=text)Text("Gespeicherte frühere Fassung · neue Änderungen noch nicht geprüft",color=MaterialTheme.colors.secondary)
            Text("Originaltext · unverändert",fontSize=19.sp);Text(v.original)
            Text("Grammatik & Fehleranalyse",fontSize=19.sp);Text(v.explanation);if(!v.approved&&v.corrected.isNotBlank()){Text("KI-Entwurf · noch nicht freigegeben",color=MaterialTheme.colors.secondary);Text(v.corrected)}
            if(v.approved){Text("✓ Vollständiger Text · doppelt geprüft",color=Color(0xFF76DC93));var typed by remember{mutableStateOf(v.typed)};val n=JournalStore.prefix(v.corrected,typed)
                Text("Gesamter korrigierter Text · Nachschreiben",fontSize=19.sp)
                Text(buildAnnotatedString{withStyle(SpanStyle(color=Color(0xFF76DC93))){append(v.corrected.take(n))};if(n<v.corrected.length&&typed.length>n){withStyle(SpanStyle(color=Color(0xFFFF7979))){append(v.corrected[n])};append(v.corrected.drop(n+1))}else append(v.corrected.drop(n))},fontSize=21.sp)
                OutlinedTextField(typed,{if(it.length<=32000){typed=it;runCatching{store.practiceFull(date,v.original,it)}.onFailure{status=it.message.orEmpty()}}},label={Text("Gesamten Text nachschreiben")},modifier=Modifier.fillMaxWidth(),minLines=6,enabled=!busy)
                Text(if(typed.trimEnd()==v.corrected)"✓ Genau nachgeschrieben · gespeichert" else "$n / ${v.corrected.length} Zeichen richtig",color=Color(0xFF76DC93))
            }
        }}
        if(versions.size>1)OutlinedButton({browse=versions.drop(1).map{v->"Original:\n${v.original}\n\nKorrektur:\n${v.corrected}\n\nAnalyse:\n${v.explanation}\n\nNachgeschrieben:\n${v.typed}"}},enabled=!busy){Text("Frühere Textfassungen (${versions.size-1})")}
        val legacy=remember(date,revision){runCatching{store.reviews(date)}.getOrDefault(emptyList())};if(legacy.isNotEmpty())OutlinedButton({browse=legacy.map{v->"${v.original}\n${v.corrected}\n${v.explanation}\n${v.typed}"}},enabled=!busy){Text("Frühere Einzelkorrekturen (${legacy.size})")}
        Button({save();status="Tag und alle Korrekturen lokal gespeichert"},enabled=!busy){Text("Alles speichern · Original + Korrektur + Grammatik")}

    }
    if(keyOpen)AlertDialog(onDismissRequest={keyOpen=false},title={Text("Groq API-Schlüssel")},text={Column{Text("Windows DPAPI · verschlüsselt für dieses Benutzerkonto gespeichert. Bleibt nach Neustart und Update erhalten. Nicht im Backup. Leer speichern zum Entfernen.");OutlinedTextField(secret,{secret=it},visualTransformation=PasswordVisualTransformation(),singleLine=true,label={Text("gsk_…")})}},confirmButton={TextButton({runCatching{JournalFiles.saveKey(secret.trim())}.onSuccess{secret="";keyOpen=false;status=if(JournalFiles.apiKey.isNotEmpty())"Groq-Schlüssel verschlüsselt gespeichert" else "Groq-Schlüssel entfernt";if(action.isNotEmpty()&&JournalFiles.apiKey.isNotEmpty())consent=true}.onFailure{status="Schlüsselspeicher: ${it.message}";keyOpen=false;secret=""}}){Text("Dauerhaft speichern")}},dismissButton={TextButton({keyOpen=false;secret=""}){Text("Abbrechen")}})
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Online-Aktualisierung?")},text={Text(if(action=="lex")"Nur Wörter aus der kuratierten Liste werden bei Wiktionary abgefragt. Keine privaten Notizen." else (when(action){"classify"->"Bis zu 60 Sätze aus der Bibliothek in Paketen zu 12";"material"->"Bis zu 12 unzugeordnete Transkriptausschnitte (kein Audio)";else->"Der gesamte aktuelle Tagesentwurf (max. 8000 Zeichen)"})+" werden an Groq gesendet. Nur Inhalte senden, die du weitergeben darfst. Zwei Modelle prüfen; CEFR ist eine Schätzung. Je nach Tarif können Kosten entstehen.")},confirmButton={TextButton({consent=false;perform(action)}){Text("Jetzt prüfen")}},dismissButton={TextButton({consent=false}){Text("Abbrechen")}})
    browse?.let{rows->AlertDialog(onDismissRequest={browse=null},title={Text("Bibliothek · bis zu 200 Einträge")},text={Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState())){if(rows.isEmpty())Text("Noch keine Einträge.");rows.forEach{Text(it);Spacer(Modifier.height(10.dp))}}},confirmButton={TextButton({browse=null}){Text("Schließen")}})}
}

@Composable internal fun LevelSentencePanel(route:StudyLevel){
    val levels=when(route){StudyLevel.A1_A2->arrayOf("A1","A2");StudyLevel.B1_B2->arrayOf("B1","B2");else->arrayOf("B2 Beruf","C1","C2")}
    val rows=remember(route){runCatching{JournalFiles.store.practiceTexts(levels,10000)}.getOrDefault(emptyList())}
    var index by remember(route){mutableStateOf(0)};var typed by remember(index,route){mutableStateOf("")}
    Text("Eigene KI-Sätze · Nachschreiben",fontSize=22.sp)
    if(rows.isEmpty())Text("Noch keine doppelt geprüften Sätze dieses Niveaus. Im Tagebuch oder in der Satzbibliothek prüfen lassen.") else {
        val expected=rows[index];val n=JournalStore.prefix(expected,typed)
        Text("${index+1} / ${rows.size} · ${levels.joinToString(" / ")}")
        Text(buildAnnotatedString{withStyle(SpanStyle(color=Color(0xFF76DC93))){append(expected.take(n))};if(n<expected.length&&typed.length>n){withStyle(SpanStyle(color=Color(0xFFFF7979))){append(expected[n])};append(expected.drop(n+1))}else append(expected.drop(n))},fontSize=23.sp)
        OutlinedTextField(typed,{typed=it},label={Text("Genau nachschreiben")},modifier=Modifier.fillMaxWidth())
        Text(if(typed==expected)"✓ Richtig" else "$n / ${expected.length} Zeichen richtig")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({index=Math.floorMod(index-1,rows.size)}){Text("← Satz")};Button({index=(index+1)%rows.size}){Text("Nächster Satz →")}}
    }
}
