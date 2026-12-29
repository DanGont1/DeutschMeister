package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.dp
import com.deutschmeister.core.LibraryPublisher
import com.deutschmeister.core.Practice
import com.deutschmeister.core.SharedLibrary
import com.deutschmeister.core.StudyLevel
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import java.awt.FileDialog
import java.awt.Frame

@Composable internal fun PracticeDiff(typed:String,expected:String,mode:Int){
    val palette=MaterialTheme.colors
    val body=remember(typed,expected,mode,palette.isLight){
        buildAnnotatedString {
            for(part in Practice.diff(typed,expected,mode)){
                val c=if(part.color>0)palette.primary else if(part.color<0)palette.error else palette.secondary
                withStyle(SpanStyle(color=c)){append(part.text)}
            }
        }
    }
    Text(body)
}

private fun readPracticeText(file:File):String{
    require(file.length()<=64L*1024*1024){"Maximal 64 MB für Dokumente"}
    if(file.extension.equals("txt",true)){require(file.length()<500000);return file.readText()}
    require(file.extension.equals("pdf",true)){"Bitte PDF, TXT oder MP3 wählen"}
    return org.apache.pdfbox.Loader.loadPDF(file).use{doc->
        require(doc.numberOfPages<=200&&doc.currentAccessPermission.canExtractContent()){"PDF nicht geeignet"}
        org.apache.pdfbox.text.PDFTextStripper().getText(doc).also{require(it.isNotBlank()){"Keine Textebene · OCR erforderlich"}}
    }
}
@Composable internal fun MaterialButton(level:StudyLevel,initial:String,voice:String,enabled:Boolean=true,archive:java.nio.file.Path?=null,voices:List<String> = listOf(voice)){
    var open by remember(level,initial){mutableStateOf(false)}
    TextButton({open=true},enabled=enabled){Text("+ Material · Übungen")}
    if(open)key(level,initial){
        val scope=rememberCoroutineScope()
        var module by remember{mutableStateOf(initial)}
        var admin by remember{mutableStateOf(false)}
        var writing by remember{mutableStateOf(false)}
        var lines by remember{mutableStateOf("")}
        var exported by remember{mutableStateOf(false)}
        var edit by remember{mutableStateOf(false)}
        var current by remember{mutableStateOf<Practice.Item?>(null)}
        var items by remember{mutableStateOf<List<Practice.Item>>(emptyList())}
        var title by remember{mutableStateOf("")}
        var prompt by remember{mutableStateOf("")}
        var solution by remember{mutableStateOf("")}
        var audio by remember{mutableStateOf<File?>(null)}
        var status by remember{mutableStateOf("")}
        var busy by remember{mutableStateOf(false)}
        var job by remember{mutableStateOf<Job?>(null)}
        val store=remember(module,level){if(module.isEmpty())null else Practice(JournalFiles.root.resolve("practice-v3").toFile(),level.name,module)}
        fun work(block:suspend ()->Unit){
            if(busy)return
            busy=true;status=""
            job=scope.launch{try{block()}catch(e:CancellationException){throw e}catch(e:Exception){status=e.message?:"Fehler"}finally{busy=false}}
        }
        LaunchedEffect(store,edit,current,writing){if(store!=null&&!edit&&current==null)try{items=withContext(Dispatchers.IO){store.list()}}catch(e:Exception){status=e.message.orEmpty()}}
        fun play(item:Practice.Item)=work{
            if(item.audio!=null)Playback.play(item.audio.toPath(),0,null,Listening.speed)
            else{
                val plan=VoiceRotation.plan(voice,voices)
                require(plan.isNotEmpty()){"Bitte deutsche Stimme auswählen"}
                val text=Practice.spoken(module,item.answer)
                val sentences=if(plan.size>1)VoiceRotation.sentences(text) else listOf(text)
                val start=items.indexOf(item).coerceAtLeast(0)
                for((n,sentence) in sentences.withIndex()){
                    val speaker=GermanSpeech.at(plan,start+n)
                    if(TeacherAudio.enabled){
                        TeacherAudio.read(sentence,speaker,Listening.speed){status=it}
                        status="Bereit"
                        continue
                    }
                    val wav=Files.createTempFile("dm-own-",".wav")
                    try{for(piece in sentence.chunked(2500)){
                        runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(piece,speaker,wav,if(AzureSpeech.nativeRate(speaker))Listening.speed else 1.0)}
                        Playback.play(wav,0,null,AzureSpeech.playback(speaker,Listening.speed))
                    }}finally{Files.deleteIfExists(wav)}
                }
            }
        }
        AlertDialog(onDismissRequest={if(!busy)open=false},title={Text(level.title+" · "+if(module.isEmpty())"Material" else Practice.label(module))},text={
            Column(Modifier.fillMaxWidth().heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                if(status.isNotBlank())Text(status,color=MaterialTheme.colors.secondary)
                val item=current
                if(admin){
                    PublisherPanel(archive,module,busy, { task -> work { status=withContext(Dispatchers.IO){task()} } }, {admin=false;status=""})
                }else if(module.isEmpty()){
                    Practice.IDS.forEach{m->TextButton({module=m}){Text(Practice.label(m))}}
                }else if(item!=null){
                    Text(item.toString());if(item.prompt.isNotBlank())Text(item.prompt)
                    val key="own_"+level.name+"_"+module+"_"+item.id
                    var typed by remember(key){mutableStateOf(Drafts.read(key))}
                    Tempo(!busy)
                    Row{Button({play(item)},enabled=!busy){Text("▶ Hören")};OutlinedButton({job?.cancel()},enabled=busy){Text("Stop")}}
                    val editor=rememberReview(key,typed,item.answer,Practice.mode(module))
                    ReviewField(editor,{typed=it;Drafts.write(key,it)},"Deine Antwort")
                    ReviewStatus(editor)
                    if(item.answer.isBlank())Text("Keine Referenz · Selbstkontrolle")
                    else Row{
                        Button({editor.check()},enabled=typed.isNotBlank()){Text("Prüfen")}
                        if(editor.review!=null)TextButton({editor.check()}){Text("↻ Ab Anfang")}
                    }
                    if(editor.review!=null&&Practice.mode(module)==0)Text("Wortvergleich mit dem Beispiel · Alternativen möglich")
                    TextButton({
                        val dlg=FileDialog(null as Frame?,"Bibliothek exportieren",FileDialog.SAVE)
                        dlg.file=SharedLibrary.filename(level.name,module,item)
                        dlg.isVisible=true
                        val file=dlg.files.firstOrNull();dlg.dispose()
                        if(file!=null)work{
                            withContext(Dispatchers.IO){
                                Files.newOutputStream(file.toPath(),java.nio.file.StandardOpenOption.CREATE_NEW).use{
                                    SharedLibrary.exportItem(it,level.name,module,item)
                                }
                            }
                            exported=true
                        }
                    },enabled=!busy){Text("Für Bibliothek exportieren")}
                    if(exported){
                        Text("Nur freigegebene Inhalte veröffentlichen. Die gespeicherte .dmzip in library hochladen und bestätigen. Sie wird öffentlich.")
                        TextButton({runCatching{java.awt.Desktop.getDesktop().browse(java.net.URI(SharedLibrary.UPLOAD))}.onFailure{status=SharedLibrary.UPLOAD}}){Text("GitHub öffnen")}
                    }
                }else if(writing){
                    OutlinedTextField(lines,{lines=it},label={Text("Ein Satz pro Zeile")},modifier=Modifier.fillMaxWidth(),minLines=1,maxLines=14,enabled=!busy)
                    if(module!="PHONE"&&module!="NAME"){
                        Text("Offline nach Niveau sortieren · Modul bleibt erhalten. Unklare Sätze bleiben im aktuellen Bereich.")
                        Button({work{
                            status=withContext(Dispatchers.IO){store!!.classify(lines)}
                            lines="";writing=false
                        }},enabled=!busy&&lines.isNotBlank()){Text("Sätze einstufen und einzeln speichern")}
                    }
                    Button({work{
                        status=withContext(Dispatchers.IO){store!!.addLines(lines)}
                        lines="";writing=false
                    }},enabled=!busy&&lines.isNotBlank()){Text("Zeilen im aktuellen Niveau speichern")}
                }else if(edit){
                    OutlinedTextField(title,{title=it},label={Text("Titel")},singleLine=true)
                    OutlinedTextField(prompt,{prompt=it},label={Text("Aufgabe / Thema (optional)")},maxLines=3)
                    OutlinedTextField(solution,{solution=it},label={Text("Text / Lösung / Transkript")},minLines=2,maxLines=6)
                    TextButton({
                        val dlg=FileDialog(null as Frame?,"PDF, TXT oder MP3",FileDialog.LOAD)
                        dlg.isVisible=true
                        val f=dlg.files.firstOrNull();dlg.dispose()
                        if(f!=null){if(title.isBlank())title=f.nameWithoutExtension
                            if(f.extension.equals("mp3",true))audio=f else work{val t=withContext(Dispatchers.IO){readPracticeText(f)};solution=(solution+"\n"+t).trim()}}
                    },enabled=!busy){Text(audio?.name?:"PDF / TXT / MP3 auswählen")}
                    Button({work{val saved=withContext(Dispatchers.IO){store!!.save(title,prompt,solution,audio)};current=saved;edit=false}},enabled=!busy){Text("Speichern und üben")}
                }else{
                    OutlinedButton({admin=true;status=""},enabled=!busy){Text("Bibliothek veröffentlichen · Admin")}
                    Button({writing=true;status=""},enabled=!busy){Text("✎ Sätze schreiben")}
                    Button({title="";prompt="";solution="";audio=null;edit=true;status=""},enabled=!busy){Text("Text / PDF / TXT / MP3")}
                    TextButton({work{
                        status=withContext(Dispatchers.IO){SharedLibrary.sync(JournalFiles.root.resolve("practice-v3").toFile(),true)}
                        items=withContext(Dispatchers.IO){store!!.list()}
                    }},enabled=!busy){Text("Bibliothek aktualisieren")}
                    items.forEach{entry->TextButton({current=entry}){Text(entry.toString())}}
                }
            }
        },confirmButton={TextButton({job?.cancel();open=false},enabled=!admin||!busy){Text("Schließen")}},dismissButton={
            if(writing||edit||current!=null)TextButton({writing=false;exported=false;edit=false;current=null;status=""},enabled=!busy){Text("Meine Übungen")}
        })
    }
}

@Composable private fun PublisherPanel(archive:java.nio.file.Path?,module:String,busy:Boolean,runTask:(()->String)->Unit,back:()->Unit){
    var secret by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<LibraryPublisher?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var data by remember { mutableStateOf(false) }
    var audio by remember { mutableStateOf(false) }
    var listen by remember { mutableStateOf(module=="HOEREN") }
    val plan=preview
    val selected=remember(plan){mutableStateListOf<LibraryPublisher.Entry>()}
    var offset by remember(plan){mutableStateOf(0)}
    val path=JournalFiles.root.resolve("credentials").resolve("library.dpapi")
    TextButton(back,enabled=!busy){Text("← Meine Übungen")}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(plan==null){
        Text("DanGont1 · Fine-grained GitHub-Token für DeutschMeister mit Contents: Read and write. Leer lassen für die gespeicherte Anmeldung.")
        Row { Checkbox(data,{data=it},enabled=!busy); Text("Meine Datenbank · eigene Texte, Aufgaben, Wortschatz") }
        if(archive!=null){
            Row { Checkbox(audio,{audio=it},enabled=!busy); Text("Audio-Bibliothek · Texte und MP3") }
            if(audio)Row { Checkbox(listen,{listen=it},enabled=!busy); Text("Audio-Bibliothek an Hören statt Diktat senden") }
        }else Text("Für importierte Tracks zuerst Backup / ZIP öffnen.")
        OutlinedTextField(secret,{secret=it},enabled=!busy,singleLine=true,label={Text("GitHub-Token")},
            visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
        Button({
            val entered=secret.trim()
            secret=""
            runTask {
                val key=entered.ifEmpty {
                    require(Files.exists(path)){"Bitte zuerst GitHub-Token eingeben."}
                    GroqCredential.transform(Files.readString(path),false)
                }
                val result=LibraryPublisher(JournalFiles.root.resolve("practice-v3").toFile(),key){sources ->
                    collectMaterials(sources,archive,data,audio,listen)
                }
                if(entered.isNotEmpty()){
                    Files.createDirectories(path.parent)
                    Files.writeString(path,GroqCredential.transform(key,true))
                }
                preview=result
                "GitHub · DanGont1 verbunden · "+result.summary()
            }
        },enabled=!busy){Text("Vorschau · nur neue Inhalte")}
        TextButton({secret="";runTask{Files.deleteIfExists(path);"Anmeldung gelöscht"}},enabled=!busy){
            Text("Anmeldung auf diesem Gerät löschen")
        }
    }else{
        Text("Nur freigegebene Inhalte auswählen. Titel, Aufgabe, Lösung und ggf. MP3 werden öffentlich.")
        TextButton({preview=null},enabled=!busy){Text("Zurück zur Anmeldung")}
        val page=plan.entries.drop(offset).take(40)
        Row{
            TextButton({offset-=40},enabled=!busy&&offset>0){Text("←")}
            TextButton({selected.addAll(page.filterNot { it in selected })},enabled=!busy){Text("Seite auswählen")}
            TextButton({offset+=40},enabled=!busy&&offset+40<plan.entries.size){Text("→")}
        }
        Button({confirm=true},enabled=!busy&&selected.isNotEmpty()){Text("Auswahl veröffentlichen · "+selected.size)}
        page.forEach { entry ->
            var details by remember(entry){mutableStateOf(false)}
            Row{
                Checkbox(entry in selected,{if(it)selected.add(entry) else selected.remove(entry)},enabled=!busy)
                TextButton({details=!details}){Text(if(details)entry.details() else entry.toString())}
            }
        }
        if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Öffentlich teilen?")},
            text={Text("Alle können diese "+selected.size+" Übungen auf GitHub lesen und herunterladen.")},
            confirmButton={Button({
                confirm=false
                val snapshot=selected.toList()
                runTask{val result=plan.publish(snapshot);preview=null;result}
            }){Text("Veröffentlichen")}},
            dismissButton={TextButton({confirm=false}){Text("Abbrechen")}})
    }
}

private fun collectMaterials(out:com.deutschmeister.core.LibrarySources,archive:java.nio.file.Path?,data:Boolean,audio:Boolean,listen:Boolean){
    if(data){
        out.exercises(JournalFiles.store)
        out.vocabulary(JournalFiles.lex.read().optJSONArray("entries"))
        if(archive!=null)java.util.zip.ZipFile(archive.toFile()).use { z ->
            z.getEntry("personal.json")?.let { file ->
                require(file.size in 1..16000000)
                val bytes=z.getInputStream(file).use{it.readNBytes(16000001)}
                require(bytes.size<=16000000)
                val texts=org.json.JSONObject(bytes.toString(Charsets.UTF_8)).getJSONArray("materials")
                for(i in 0 until texts.length())out.sentences(texts.getString(i))
            }
        }
    }
    if(!audio||archive==null)return
    for(track in BackupLibrary.open(archive).tracks){
        if(DesktopState.trashed(track))continue
        val source=track.audioEntry?.let { name ->
            com.deutschmeister.core.LibrarySources.Audio {
                val zip=java.util.zip.ZipFile(archive.toFile())
                try {
                    object:java.io.FilterInputStream(zip.getInputStream(zip.getEntry(name)?:error("MP3 fehlt"))){
                        override fun close(){try{super.close()}finally{zip.close()}}
                    }
                }catch(e:Exception){zip.close();throw e}
            }
        }
        out.track(track.title,track.words.joinToString(" "),DesktopState.level(track),listen,source)
    }
}
