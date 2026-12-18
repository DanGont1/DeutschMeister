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

internal object JournalFiles {
    val root:Path=Path.of(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister")
    val store=JournalStore.open(root.resolve("dm_journal_v1.properties"))
    val lex=DesktopLexicon(root.resolve("daily_knowledge_v36.json"))
    // Encrypted outside Application; never included in exports.
    var keyError=""
        private set
    @Volatile var apiKey=""
        private set
    private var loaded=false
    @Synchronized fun loadKey():String{if(!loaded){apiKey=runCatching{GroqCredential.load(root)}.getOrElse{keyError="Groq-Schlüssel konnte nicht entschlüsselt werden. Bitte erneut eingeben.";""};loaded=true};return apiKey}
    @Synchronized fun saveKey(value:String){GroqCredential.save(root,value);apiKey=value;keyError="";loaded=true}
    fun choose(save:Boolean,name:String):Path?{val dialog=FileDialog(null as Frame?,if(save)"Private Sicherung speichern" else "Datei auswählen",if(save)FileDialog.SAVE else FileDialog.LOAD);dialog.file=name;dialog.isVisible=true;return dialog.file?.let{Path.of(dialog.directory,it)}.also{dialog.dispose()}}
    fun oldCorpus(archive:Path?):List<String>{if(archive==null||!Files.isRegularFile(archive))return emptyList();return ZipFile(archive.toFile()).use{z->val e=z.getEntry("corpus.json")?:return@use emptyList();require(e.size in 1L..40_000_000L){"Satzarchiv >40 MB: separat prüfen"};val bytes=z.getInputStream(e).use{it.readNBytes(40_000_001)};require(bytes.size<=40_000_000);val rows=JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("sentences");List(rows.length()){i->rows.getJSONArray(i).getString(1)}}}
    fun restoreLevels(tracks:List<Track>){val map=store.materialLevels();for(t in tracks){if(DesktopState.level(t)==StudyLevel.UNKNOWN&&!DesktopState.hasLevelOverride(t)){val l=StudyLevel.parse(JournalStore.route(map[JournalStore.hash(t.key)]?:"Offen"));if(l!=StudyLevel.UNKNOWN)DesktopState.setLevel(t,l)}}}
    fun importLex(archive:Path):Int=ZipFile(archive.toFile()).use{z->val e=z.getEntry("lexicon.json")?:error("Keine lexicon.json im Materialbackup. Lexikon separat exportieren.");require(e.size in 1L..30_000_000L);z.getInputStream(e).use{lex.importFrom(it)}}
}

@Composable internal fun JournalPanel(library:Boolean,tracks:List<Track>,archive:Path?,guide:DesktopGuide,onBack:()->Unit){
    val scope=rememberCoroutineScope();val store=JournalFiles.store;val lex=JournalFiles.lex
    var date by remember{mutableStateOf(LocalDate.now())};var dateInput by remember{mutableStateOf(date.toString())}
    var text by remember{mutableStateOf("")};var revision by remember{mutableStateOf(0)};var busy by remember{mutableStateOf(false)};var status by remember{mutableStateOf(JournalFiles.keyError.ifBlank{"Lokal gespeichert · Online nur auf Wunsch"})}
    var secret by remember{mutableStateOf(JournalFiles.apiKey)};var keyOpen by remember{mutableStateOf(false)};var action by remember{mutableStateOf("")};var consent by remember{mutableStateOf(false)};var browse by remember{mutableStateOf<List<String>?>(null)};var progress by remember{mutableStateOf("")};var snapshot by remember{mutableStateOf<Map<String,Int>?>(null)}
    var section by remember{mutableStateOf("")};var diaryReady by remember(library){mutableStateOf(library)}
    var currentKey by remember{mutableStateOf("")};var keyReady by remember{mutableStateOf(false)};var estimated by remember{mutableStateOf(0)};var estimatedAudio by remember{mutableStateOf(0)};var errors by remember{mutableStateOf<Map<String,Int>>(emptyMap())}
    val wordPrefs=remember{java.util.prefs.Preferences.userRoot().node("DeutschMeister/Desktop/WordUpdates")}
    var autoLex by remember{mutableStateOf(wordPrefs.getBoolean("daily",false))}
    var browsePage by remember(browse){mutableStateOf(0)}
    val stopRequested=remember{java.util.concurrent.atomic.AtomicBoolean(false)}
    fun save(){runCatching{store.text(date,text)}.onFailure{status="Speichern: ${it.message}"}}
    fun day(d:LocalDate){date=d;dateInput=d.toString();text=runCatching{store.text(d)}.getOrElse{status="Lesen: ${it.message}";""};revision++}
    LaunchedEffect(library){currentKey=withContext(Dispatchers.IO){JournalFiles.loadKey()};keyReady=true;if(JournalFiles.keyError.isNotBlank())status=JournalFiles.keyError;if(!library){text=withContext(Dispatchers.IO){runCatching{store.text(date)}.getOrDefault("")};diaryReady=true;revision++}}
    // Source list is built only when requested. Existing original archives are never altered.
    fun sources():List<String>{val rows=LinkedHashMap<String,String>();for(s in JournalFiles.oldCorpus(archive))rows.putIfAbsent(JournalStore.key(s),s);for(t in tracks)for(s in JournalStore.sentences(t.words.joinToString(" ")))rows.putIfAbsent(JournalStore.key(s),s);val entries=lex.read().optJSONArray("entries");if(entries!=null)for(i in 0 until entries.length()){val v=entries.optJSONObject(i)?.optString("example").orEmpty();if(v.isNotBlank())rows.putIfAbsent(JournalStore.key(v),v)};for(v in store.exerciseSources())rows.putIfAbsent(JournalStore.key(v),v);return rows.values.toList()}
    fun perform(which:String){if(busy)return;stopRequested.set(false);busy=true;progress="KI wird vorbereitet …";scope.launch{try{
        val d=date;val original=text;val secretKey=if(which.startsWith("local_")||which=="lex")"" else withContext(Dispatchers.IO){JournalFiles.loadKey()}
        status=withContext(Dispatchers.IO){when(which){
            "lex"->lex.update()
            "local_sentences"->{withContext(Dispatchers.Main){progress="Offline · Sätze werden gesammelt und eingestuft …"};val all=sources();val n=if(stopRequested.get())0 else store.estimateAll(all);"$n Sätze lokal eingestuft · keine Grammatikprüfung"}
            "local_material"->{withContext(Dispatchers.Main){progress="Offline · Transkripte werden eingestuft …"};JournalFiles.restoreLevels(tracks);val values=linkedMapOf<String,String>();for(t in tracks){ensureActive();if(stopRequested.get())break;if(DesktopState.level(t)==StudyLevel.UNKNOWN&&!DesktopState.hasLevelOverride(t)&&t.words.isNotEmpty()){val l=com.deutschmeister.core.LevelEstimate.material(t.words.joinToString(" "));if(l!="Offen")values[t.key]=l}};val n=store.putMaterialEstimates(values);JournalFiles.restoreLevels(tracks);"$n Tracks lokal eingestuft · ohne ausreichenden Text bleiben offen"}
            "classify","retry"->{
                val seen=store.classifiedKeys(which!="retry")
                val candidates=(sources()+if(which=="retry")store.uncertainTexts() else emptyList()).filter{it.length<=3000&&JournalStore.key(it).isNotBlank()&&seen.add(JournalStore.key(it))}
                var n=0
                try{for(batch in candidates.chunked(12)){ensureActive();if(stopRequested.get())break;withContext(Dispatchers.Main){progress="Satzbestand · $n / ${candidates.size} geprüft …"};val levels=JournalAI.classifyBatch(secretKey,batch,false);store.classifyBatch(batch,levels,"Altbibliothek");n+=batch.size}
                    "$n / ${candidates.size} Sätze gespeichert"+if(stopRequested.get())" · pausiert" else " · fertig"
                }catch(e:CancellationException){throw e}catch(e:Exception){"$n gespeichert · ${e.message} · beim nächsten Start fortsetzen"}
            }
            "material","material_retry"->{
                JournalFiles.restoreLevels(tracks);val previous=store.materialLevels()
                val candidates=tracks.filter{DesktopState.level(it)==StudyLevel.UNKNOWN&&it.reviewed&&it.words.joinToString(" ").isNotBlank()&&(which=="material_retry"||!previous.containsKey(JournalStore.hash(it.key)))}
                var n=0;var processed=0
                try{for(batch in candidates.chunked(3)){ensureActive();if(stopRequested.get())break;withContext(Dispatchers.Main){progress="Audio-Niveau · $processed / ${candidates.size} Texte geprüft …"};val levels=JournalAI.classifyBatch(secretKey,batch.map{JournalStore.excerpt(it.words.joinToString(" "))},true)
                    batch.forEachIndexed{i,t->if(DesktopState.level(t)==StudyLevel.UNKNOWN){store.putMaterialLevel(t.key,levels[i]);val l=StudyLevel.parse(JournalStore.route(levels[i]));if(l!=StudyLevel.UNKNOWN){DesktopState.setLevel(t,l);n++}};processed++}}
                    "$n Tracks zugeordnet · $processed / ${candidates.size} geprüft · unsichere bleiben offen"
                }catch(e:CancellationException){throw e}catch(e:Exception){"$n Tracks zugeordnet · ${e.message} · Fortsetzen möglich"}
            }
            "vocab"->{
                val seen=store.vocabularyTerms();val entries=lex.read().getJSONArray("entries");var done=0;var checked=0
                val terms=(0 until entries.length()).mapNotNull{entries.optJSONObject(it)}.filter{it.optString("level") in listOf("B2","C1")&&seen.add(JournalStore.key(it.optString("term")))}
                try{for(e in terms){ensureActive();if(stopRequested.get())break;val term=e.optString("term");withContext(Dispatchers.Main){progress="Wortschatz · $checked / ${terms.size} · $term"};val v=JournalAI.vocabularyExample(secretKey,term,e.optString("level"));if(v.size==2){store.classify(v[0],v[1],"KI geprüft · Wortschatz: $term");done++};checked++}
                    "$done neue geprüfte Beispielsätze · $checked / ${terms.size} Wörter geprüft"
                }catch(e:CancellationException){throw e}catch(e:Exception){"$done Sätze gespeichert · ${e.message}"}
            }
            else->{val v=JournalAI.checkText(secretKey,original){msg->scope.launch{progress=msg}};store.putFull(d,v);if(v.approved)"Gesamter Text geprüft und gespeichert" else "Text gespeichert · KI-Prüfung nicht freigegeben"}
        }};revision++
    }catch(e:CancellationException){throw e}catch(e:Exception){status="Fehler: ${e.message}";revision++}finally{busy=false}}}
    LaunchedEffect(section,autoLex){if(library&&section=="vocabulary"&&autoLex&&!busy){val due=withContext(Dispatchers.IO){runCatching{lex.read().optString("last_run")!=LocalDate.now().toString()}.getOrDefault(false)};if(due)perform("lex")}}
    fun loadBrowse(loader:()->List<String>){scope.launch{status="Einträge werden geladen …";try{browse=withContext(Dispatchers.IO){loader()};status="Lokal gespeichert"}catch(e:CancellationException){throw e}catch(e:Exception){status="Bibliothek: ${e.message}"}}}
    fun request(which:String){action=which;if(which!="lex"&&currentKey.isBlank()){secret="";keyOpen=true}else consent=true}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({if(library&&section.isNotEmpty())section="" else onBack()},enabled=!busy){Text(if(library&&section.isNotEmpty())"← Datenbank" else "← Start")};Text(if(library)"Meine Datenbank · Bestand / KI / Backup" else "Mein Lerntagebuch · KI-Sprachtrainer",fontSize=24.sp);OutlinedButton({secret=currentKey;action="";keyOpen=true},enabled=!busy&&keyReady){Text(if(currentKey.isNotBlank())"Groq ✓ gespeichert" else "Groq-Schlüssel")}}
    Text(if(busy)progress else status,color=MaterialTheme.colors.secondary)
    if(busy&&library)OutlinedButton({stopRequested.set(true)}){Text("Nach aktuellem Paket pausieren")}
    if(library){
        LaunchedEffect(revision,tracks,archive){try{val data=withContext(Dispatchers.IO){JournalFiles.restoreLevels(tracks);val c=store.inventory(sources());Triple(c,store.estimatedCount(),store.estimatedMaterialCount())};snapshot=data.first;estimated=data.second;estimatedAudio=data.third;errors=withContext(Dispatchers.IO){store.errors()}}catch(e:CancellationException){throw e}catch(e:Exception){status="Bestand: ${e.message}"}}
        val counts=snapshot.orEmpty()
        if(snapshot==null)Text("Bestand wird im Hintergrund geladen …",color=MaterialTheme.colors.secondary)
        if(section.isEmpty()){
            Text("GESAMTBESTAND · ${counts["Gesamt"]?:"…"} unterschiedliche Sätze",fontSize=24.sp,color=MaterialTheme.colors.primary)
            Text("${counts["Nicht geprüft"]?:"…"} noch ungeprüft · ${tracks.size} Audio-/Textmaterialien")
            listOf(Triple("inventory","Gesamtbestand · Niveaus & Materialien",0xFF22694F),Triple("analysis","KI · Niveauanalyse",0xFF245E91),Triple("vocabulary","Online-Wortschatz & Offline-Lexikon",0xFF765299),Triple("backup","Datensicherung · private Dateien",0xFF865735)).forEach{(id,title,col)->
                Button({section=id},enabled=!busy,modifier=Modifier.fillMaxWidth().height(64.dp),colors=ButtonDefaults.buttonColors(backgroundColor=Color(col),contentColor=Color.White)){Text(title,fontSize=18.sp)}
            }
        }
        if(section=="inventory"){
            Text("Gesamtbestand · ${counts["Gesamt"]?:"…"} unterschiedliche Sätze",fontSize=22.sp)
            Text("Noch nicht eingestuft: ${counts["Nicht geprüft"]?:"…"} · Offen: ${counts["Offen"]?:"…"}")
            Text("$estimated Sätze lokal geschätzt · keine Grammatikprüfung",color=MaterialTheme.colors.secondary)
            for(l in StudyLevel.categories()){
                val levels=when(l){StudyLevel.A1_A2->listOf("A1","A2");StudyLevel.B1_B2->listOf("B1","B2");else->listOf("B2 Beruf","C1","C2")}
                Card(backgroundColor=MaterialTheme.colors.surface){Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(l.title,color=MaterialTheme.colors.onSurface,fontSize=20.sp)
                    Text("${levels.sumOf{counts[it]?:0}} eingestufte Sätze · ${tracks.count{DesktopState.level(it)==l}} Tracks")
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){levels.forEach{level->OutlinedButton({loadBrowse{store.library(level,40000)}},enabled=!busy){Text("$level · ${counts[level]?:0}")}}}
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        OutlinedButton({browse=tracks.filter{DesktopState.level(it)==l}.map{it.title}},enabled=!busy){Text("Audio / Texte")}
                        listOf("Wortschatz","Grammatik","Satzbau").forEachIndexed{i,title->OutlinedButton({loadBrowse{val module=listOf("WORDS","GRAMMAR","SENTENCE")[i];com.deutschmeister.app.SharedStudy.withPersonal(com.deutschmeister.app.SharedStudy.cards(i,l.name),store.exercises(l.name,module),module).map{it.joinToString("\n")}}},enabled=!busy){Text(title)}}
                    }
                }}
            }
            OutlinedButton({loadBrowse{store.library("Offen",40000)}},enabled=!busy){Text("Offene Sätze · ${counts["Offen"]?:0}")}
            OutlinedButton({browse=tracks.filter{DesktopState.level(it)==StudyLevel.UNKNOWN}.map{it.title}},enabled=!busy){Text("Offene Tracks · ${tracks.count{DesktopState.level(it)==StudyLevel.UNKNOWN}}")}
            OutlinedButton({revision++},enabled=!busy){Text("Bestand neu zählen")}
        }
        if(section=="analysis"){
            Text("Niveauanalyse · lokal oder KI",fontSize=22.sp)
            Button({perform("local_sentences")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Offline · alle Sätze jetzt nach Niveau sortieren")}
            Button({perform("local_material")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Offline · Audio / Texte nach Niveau sortieren")}
            Text("$estimated Sätze / $estimatedAudio Tracks lokal geschätzt · ${tracks.count{DesktopState.level(it)==StudyLevel.UNKNOWN&&it.words.isEmpty()}} offene Tracks ohne Text")
            Text("Offline ist eine Schätzung, keine sprachliche Freigabe. Originaldaten bleiben unverändert.",color=MaterialTheme.colors.secondary)
            Text("${counts["Nicht geprüft"]?:"…"} Sätze noch nicht eingestuft · ${counts["Offen"]?:0} offen")
            StudyLevel.assignments().forEach{l->Text("${l.shortTitle()}: ${tracks.count{DesktopState.level(it)==l}} Tracks")}
            Button({request("classify")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Alle ungeprüften Sätze prüfen / fortsetzen")}
            OutlinedButton({request("retry")},enabled=!busy){Text("Unsichere Sätze erneut prüfen")}
            Button({request("material")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Alle Audio-/Textniveaus zuordnen / fortsetzen")}
            OutlinedButton({request("material_retry")},enabled=!busy){Text("Offene Tracks erneut prüfen")}
            Text("Nur geprüfte, vorhandene Transkripte. Unsichere Ergebnisse bleiben offen. Originalaudio und manuelle Niveaus bleiben erhalten.")
            Text("Fehlerprofil · bisherige Einzelkorrekturen",fontSize=18.sp)
            if(errors.isEmpty())Text("Noch keine bestätigten Fehler.") else errors.forEach{(k,v)->Text("$k: $v")}
        }
        if(section=="vocabulary"){
            Text("Online-Wortschatz · B2 / C1",fontSize=21.sp);Text(remember(revision){runCatching{lex.summary()}.getOrElse{it.message.orEmpty()}})
            Button({request("lex")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Wörter aktualisieren")}
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Checkbox(autoLex,{autoLex=it;wordPrefs.putBoolean("daily",it);wordPrefs.flush()},enabled=!busy);Text("Täglich beim Öffnen aktualisieren · nur Wörter, keine privaten Texte")}
            Button({request("vocab")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("KI · neue Beispiele erzeugen und einordnen")}
            Text("Geprüfte KI-Beispiele werden ihrem Satzniveau zugeordnet. Wörter und Quellen bleiben im Lexikon.")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("B2","C1").forEach{l->OutlinedButton({loadBrowse{lex.entries(l,40000)}},enabled=!busy){Text("$l Wörter & Quellen")}}}
            OutlinedButton({loadBrowse{store.library("Alle",40000).filter{it.contains("KI geprüft · Wortschatz:")}}},enabled=!busy){Text("KI-Beispielsätze ansehen")}
        }
        if(section=="backup"){
            Text("Datensicherung · private Dateien",fontSize=21.sp)
            Text("Journal + Niveauindex: im Lerntagebuch. Hier bleiben Lexikon und Materialbackup getrennt.")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({JournalFiles.choose(true,"DeutschMeister-Lexikon.json")?.let{p->runCatching{Files.newOutputStream(p).use{lex.exportTo(it)}}.onSuccess{status="Lexikon gesichert"}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon exportieren")};OutlinedButton({JournalFiles.choose(false,"*.json")?.let{p->runCatching{Files.newInputStream(p).use{lex.importFrom(it)}}.onSuccess{status="$it Wörter ergänzt";revision++}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon zusammenführen")};OutlinedButton({JournalFiles.choose(false,"*.zip")?.let{p->runCatching{JournalFiles.importLex(p)}.onSuccess{status="$it Wörter ergänzt";revision++}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Lexikon aus Android-Materialbackup")}}
            Text("Die ursprüngliche Audio-/Material-ZIP bleibt separat unverändert. Sicherungen enthalten private Texte, niemals den API-Schlüssel.")
        }
    }else{
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({day(date.minusDays(1))},enabled=!busy&&diaryReady){Text("◀")};OutlinedButton({day(LocalDate.now())},enabled=!busy&&diaryReady){Text("Heute")};OutlinedButton({day(date.plusDays(1))},enabled=!busy&&diaryReady){Text("▶")};OutlinedTextField(dateInput,{dateInput=it},label={Text("Datum (JJJJ-MM-TT)")},enabled=!busy,singleLine=true,modifier=Modifier.width(180.dp));OutlinedButton({runCatching{LocalDate.parse(dateInput)}.onSuccess{day(it)}.onFailure{status="Datum ungültig"}},enabled=!busy){Text("Öffnen")}}
        Text(date.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY)),fontSize=20.sp)
        StudyLevel.categories().forEach{l->Text(l.shortTitle(),color=MaterialTheme.colors.secondary);DailyProgress(l,date,guide,true)}
        OutlinedTextField(text,{if(it.length<=100000){text=it;save()}},label={Text("Was hast du heute gemacht? Freie Notizen auf Deutsch")},modifier=Modifier.fillMaxWidth(),minLines=6,enabled=!busy&&diaryReady)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button({save();status="Tag gespeichert"},enabled=!busy&&diaryReady){Text("Speichern")};Button({save();request("check")},enabled=!busy&&diaryReady&&keyReady){Text("Gesamten Text prüfen · KI")}}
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
        Button({save();status="Tag und alle Korrekturen lokal gespeichert"},enabled=!busy&&diaryReady){Text("Alles speichern · Original + Korrektur + Grammatik")}
        Divider();Text("Journal sichern / zusammenführen",fontSize=18.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton({JournalFiles.choose(true,"DeutschMeister-Journal.properties")?.let{p->runCatching{Files.newOutputStream(p).use{store.exportTo(it)}}.onSuccess{status="Journal gesichert"}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Journal + Niveauindex exportieren")};OutlinedButton({JournalFiles.choose(false,"*.properties")?.let{p->runCatching{Files.newInputStream(p).use{store.importFrom(it)}}.onSuccess{status="$it Felder ergänzt";JournalFiles.restoreLevels(tracks);day(date)}.onFailure{status=it.message.orEmpty()}}},enabled=!busy){Text("Journal zusammenführen")}}
        OutlinedButton({browse=runCatching{store.conflicts()}.getOrDefault(emptyList())},enabled=!busy){Text("Import-Konflikte ansehen")}

    }
    if(keyOpen)AlertDialog(onDismissRequest={keyOpen=false},title={Text("Groq API-Schlüssel")},text={Column{Text("Windows DPAPI · verschlüsselt für dieses Benutzerkonto gespeichert. Bleibt nach Neustart und Update erhalten. Nicht im Backup. Leer speichern zum Entfernen.");OutlinedTextField(secret,{secret=it},visualTransformation=PasswordVisualTransformation(),singleLine=true,label={Text("gsk_…")})}},confirmButton={TextButton({runCatching{JournalFiles.saveKey(secret.trim())}.onSuccess{currentKey=JournalFiles.apiKey;secret="";keyOpen=false;status=if(JournalFiles.apiKey.isNotEmpty())"Groq-Schlüssel verschlüsselt gespeichert" else "Groq-Schlüssel entfernt";if(action.isNotEmpty()&&JournalFiles.apiKey.isNotEmpty())consent=true}.onFailure{status="Schlüsselspeicher: ${it.message}";keyOpen=false;secret=""}}){Text("Dauerhaft speichern")}},dismissButton={TextButton({keyOpen=false;secret=""}){Text("Abbrechen")}})
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Online-Aktualisierung?")},text={Text(if(action=="lex")"Nur Wörter aus der kuratierten Liste werden bei Wiktionary abgefragt. Keine privaten Notizen." else (when(action){"classify","retry"->"Alle noch zu prüfenden Sätze der Bibliothek in Paketen zu 12";"material","material_retry"->"Alle geeigneten unzugeordneten Transkriptausschnitte (kein Audio)";"vocab"->"Öffentliche Wörter und Beispielkandidaten (keine Tagebuchtexte)";else->"Der gesamte aktuelle Tagesentwurf (max. 8000 Zeichen)"})+" werden an Groq gesendet. Nur Inhalte senden, die du weitergeben darfst. Zwei Modelle prüfen; CEFR ist eine Schätzung. Je nach Tarif können Kosten entstehen.")},confirmButton={TextButton({consent=false;perform(action)}){Text("Jetzt prüfen")}},dismissButton={TextButton({consent=false}){Text("Abbrechen")}})
    browse?.let{rows->AlertDialog(onDismissRequest={browse=null},title={Text("Bibliothek · ${rows.size} Einträge")},text={Column(Modifier.height(370.dp)){if(rows.isEmpty())Text("Noch keine Einträge.") else {Row{TextButton({browsePage--},enabled=browsePage>0){Text("←")};Text("Seite ${browsePage+1} / ${(rows.size+49)/50}");TextButton({browsePage++},enabled=(browsePage+1)*50<rows.size){Text("→")}};key(browsePage){Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){rows.drop(browsePage*50).take(50).forEach{Text(it);Spacer(Modifier.height(10.dp))}}}}}},confirmButton={TextButton({browse=null}){Text("Schließen")}})}
}

@Composable internal fun LevelSentencePanel(route:StudyLevel,voice:String,voices:List<String>,setVoice:(String)->Unit,modifier:Modifier){
    val levels=when(route){StudyLevel.A1_A2->arrayOf("A1","A2");StudyLevel.B1_B2->arrayOf("B1","B2");else->arrayOf("B2 Beruf","C1","C2")}
    var includeEstimated by remember(route){mutableStateOf(false)}
    var rows by remember(route,includeEstimated){mutableStateOf<List<String>>(emptyList())}
    LaunchedEffect(route,includeEstimated){rows=withContext(Dispatchers.IO){runCatching{JournalFiles.store.practiceTexts(levels,40000,includeEstimated)}.getOrDefault(emptyList())}}
    var index by remember(route,includeEstimated){mutableStateOf(0)}
    var typed by remember(index,route,includeEstimated){mutableStateOf("")}
    var dictation by remember{mutableStateOf(false)};var reveal by remember(index,dictation){mutableStateOf(false)}
    var speed by remember{mutableStateOf(1f)};var job by remember{mutableStateOf<Job?>(null)};var busy by remember{mutableStateOf(false)};var status by remember{mutableStateOf("")}
    var settings by remember{mutableStateOf(false)};var menu by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    DisposableEffect(Unit){onDispose{job?.cancel()}}
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Text("KI-Sätze · ${levels.joinToString(" / ")}",fontSize=19.sp,modifier=Modifier.weight(1f))
            OutlinedButton({settings=true}){Text("Einstellungen ▾")}
            if(rows.isNotEmpty()){
                Text("${index+1} / ${rows.size}")
                OutlinedButton({index=Math.floorMod(index-1,rows.size);status=""},enabled=!busy){Text("←")}
                Button({index=(index+1)%rows.size;status=""},enabled=!busy){Text("Weiter →")}
            }
        }
        if(settings)AlertDialog(onDismissRequest={settings=false},title={Text("KI-Sätze · Einstellungen")},text={
            Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                TextButton({includeEstimated=!includeEstimated;settings=false},enabled=!busy){Text(if(includeEstimated)"Nur KI-geprüfte Sätze" else "Auch lokal geschätzte Sätze üben")}
                Text("Lokale Niveauschätzungen sind keine sprachliche Prüfung.",fontSize=13.sp)
                Text(String.format(Locale.ROOT,"Tempo %.2f×",speed));Slider(speed,{speed=it},valueRange=0.5f..2f,enabled=!busy)
                Box{OutlinedButton({menu=true},enabled=!busy&&voices.isNotEmpty()){Text("Stimme auswählen ▾")};DropdownMenu(menu,{menu=false}){voices.forEach{v->DropdownMenuItem({setVoice(v);menu=false}){Text(VoiceRotation.display(v))}}}}
                VoiceSelection(voices,enabled=!busy){setVoice(VoiceRotation.AUTO)}
            }
        },confirmButton={TextButton({settings=false}){Text("Schließen")}})
        if(includeEstimated)Text("Auch lokal geschätzte, ungeprüfte Sätze.",color=MaterialTheme.colors.secondary,fontSize=13.sp)
        if(rows.isEmpty())Text("Keine Sätze in dieser Auswahl. In der Datenbank lokal einstufen oder online prüfen lassen.") else {
            val expected=rows[index];val n=JournalStore.prefix(expected,typed)
            val sessionVoice=remember(index,voice,voices){VoiceRotation.choose(voice,voices)}
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton({dictation=false},enabled=!busy){Text("Nachschreiben")}
                Button({dictation=true},enabled=!busy){Text("Diktat")}
                if(dictation){
                    Button({busy=true;status="Audio vorbereiten …";job=scope.launch{var wav:Path?=null;try{
                        val file=withContext(Dispatchers.IO){Files.createTempFile("dm-indexed-satz-",".wav")};wav=file
                        runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(expected,sessionVoice,file,speed.toDouble())}
                        Playback.play(file,0,null,if(sessionVoice.startsWith("Piper · "))1.0 else speed.toDouble());status="Bereit"
                    }catch(e:CancellationException){throw e}catch(e:Exception){status="Audio: ${e.message}"}finally{wav?.let{runCatching{Files.deleteIfExists(it)}};busy=false}}},enabled=!busy&&sessionVoice.isNotBlank()){Text("▶ Satz hören")}
                    OutlinedButton({job?.cancel();busy=false},enabled=busy){Text("Stop")}
                }
            }
            if(status.isNotBlank())Text(status,fontSize=13.sp)
            if(!dictation)Column(Modifier.heightIn(max=100.dp).verticalScroll(rememberScrollState())){Text(expected,fontSize=21.sp)}
            OutlinedTextField(typed,{typed=it},label={Text("Eigene Antwort")},modifier=Modifier.fillMaxWidth().weight(1f),minLines=1)
            if(dictation)OutlinedButton({reveal=!reveal}){Text(if(reveal)"Lösung verbergen" else "Lösung anzeigen")}
            if(!dictation||reveal)Column(Modifier.heightIn(max=120.dp).verticalScroll(rememberScrollState())){
                Text(if(typed==expected)"✓ Richtig" else "$n / ${expected.length} Zeichen richtig",color=if(typed==expected)Color(0xFF76DC93) else MaterialTheme.colors.secondary)
                Text(buildAnnotatedString{withStyle(SpanStyle(color=Color(0xFF76DC93))){append(expected.take(n))};if(n<expected.length&&typed.length>n){withStyle(SpanStyle(color=Color(0xFFFF7979))){append(expected[n])};append(expected.drop(n+1))}else append(expected.drop(n))},fontSize=18.sp)
            }
        }
    }
}
