package com.deutschmeister.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deutschmeister.core.Dw
import com.deutschmeister.core.BerufDiktat
import com.deutschmeister.core.DiktatProgress
import kotlinx.coroutines.*
import java.io.File

private fun cards()=Dw.Cards(File(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister"))

@Composable internal fun DwReview(){
    var revision by remember { mutableStateOf(0) }
    var cursor by remember { mutableStateOf(0) }
    val store=remember(revision){runCatching{cards()}.getOrNull()}
    val due=store?.due().orEmpty()
    Text("DW · Wortschatz · "+if(store==null)"Lesefehler" else "${due.size} fällig")
    if(store==null||due.isEmpty())return
    val term=due[cursor%due.size]
    key(revision){
        var answer by remember{mutableStateOf("")}
        var result by remember{mutableStateOf("")}
        fun rate(known:Boolean){
            try{store.rate(term,known);if(!known)cursor++;revision++}
            catch(e:Exception){result="Speichern fehlgeschlagen"}
        }
        Text(store.prompt(term))
        val review=rememberReview(term,answer,term)
        ReviewField(review,{answer=it},"Wort oder Wendung")
        Button({review.check();result="checked"},enabled=answer.isNotBlank()){Text("Antwort prüfen")}
        ReviewStatus(review)
        if(result.isNotEmpty()){
            if(result!="checked")Text(result)
            WordExamples(term)
            Row{
                OutlinedButton({rate(false)}){Text("Noch einmal")}
                Button({rate(true)}){Text("Gewusst · später wiederholen")}
            }
        }
    }
}

@Composable internal fun DwPanel(guide:DesktopGuide,voice:String,voices:List<String>,selectVoice:(String)->Unit,exit:()->Unit){
    val store=remember{DiktatProgress(File(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister"))}
    var level by remember{mutableStateOf(-1)}
    var topic by remember{mutableStateOf(-1)}
    var session by remember{mutableStateOf<DiktatProgress.Session?>(null)}
    var error by remember{mutableStateOf(false)}
    fun open(id:Int){
        try{
            val next=store.open(id)
            level=BerufDiktat.level(id)
            topic=BerufDiktat.topic(id)
            session=next
            error=false
        }catch(e:Exception){error=true}
    }
    val current=session
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
            OutlinedButton({
                error=false
                when{
                    current!=null -> session=null
                    topic>=0 -> topic=-1
                    level>=0 -> level=-1
                    else -> exit()
                }
            }){Text(when{current!=null->"← Texte";topic>=0->"← Themen";level>=0->"← Niveau";else->"← Lernbereich"})}
            StudioBanner(!MaterialTheme.colors.isLight,0,false,Modifier.width(74.dp).height(40.dp))
            Text(when{
                current!=null -> BerufDiktat.title(current.id)
                topic>=0 -> BerufDiktat.LEVELS[level]+" · "+BerufDiktat.TOPICS[topic]
                level>=0 -> "Berufsdiktat · "+BerufDiktat.LEVELS[level]
                else -> "Berufsdiktat · Niveau wählen"
            },modifier=Modifier.weight(1f),style=MaterialTheme.typography.h6)
            if(current!=null&&current.id%BerufDiktat.COUNT<BerufDiktat.COUNT-1)
                OutlinedButton({open(current.id+1)}){Text("Nächster Text →")}
        }
        if(error)Text("Mitschrift konnte nicht geladen werden.",color=MaterialTheme.colors.error)
        if(current!=null)key(current){BerufPlayer(current,guide,voice,voices,selectVoice)}
        else key(level,topic){
            val last=remember{store.last()}
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(level<0){
                    if(last>=0)Button({open(last)},modifier=Modifier.fillMaxWidth()){Text("▶ Fortsetzen · "+BerufDiktat.title(last))}
                    BerufDiktat.LEVELS.forEachIndexed{i,name->
                        OutlinedButton({level=i},modifier=Modifier.fillMaxWidth().height(54.dp)){Text("$name · 10 Themen · 250 Texte")}
                    }
                }else if(topic<0){
                    BerufDiktat.TOPICS.forEachIndexed{i,name->
                        OutlinedButton({topic=i},modifier=Modifier.fillMaxWidth()){Text("$name · 25 Texte")}
                    }
                }else repeat(BerufDiktat.COUNT){i->
                    val id=BerufDiktat.id(level,topic,i)
                    val mark=remember(id){if(store.started(id))" · Fortsetzen" else ""}
                    OutlinedButton({open(id)},modifier=Modifier.fillMaxWidth()){Text(BerufDiktat.title(id)+mark)}
                }
            }
        }
    }
}

@Composable private fun BerufPlayer(session:DiktatProgress.Session,guide:DesktopGuide,voice:String,voices:List<String>,selectVoice:(String)->Unit){
    var state by remember{mutableStateOf("Bereit")}
    var revealed by remember{mutableStateOf(false)}
    var draft by remember{mutableStateOf(session.draft)}
    var term by remember{mutableStateOf("")}
    var saved by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    val lines=remember{Dw.sentences(session.script)}
    var sentence by remember{mutableStateOf(session.sentence)}
    var repeats by remember{mutableStateOf(session.repeats)}
    var automatic by remember{mutableStateOf(session.automatic)}
    val editor=rememberReview(session.id,draft,session.script)
    var words by remember{mutableStateOf(false)}
    var speaking by remember{mutableStateOf(false)}
    var failed by remember{mutableStateOf(false)}
    fun persist(){
        session.sentence=sentence
        session.draft=draft
        session.repeats=repeats
        session.automatic=automatic
        failed=!session.save()
    }
    LaunchedEffect(session){
        editor.field=editor.field.copy(selection=androidx.compose.ui.text.TextRange(draft.length))
        if(draft.isNotEmpty()||sentence>0)persist()
    }
    fun stopSentences(){
        job?.cancel();job=null
        speaking=false
        state="Bereit"
    }
    fun speak(n:Int,once:Boolean=false){
        if(lines.isEmpty())return
        val old=job
        stopSentences()
        sentence=n.coerceIn(lines.indices);persist()
        val count=if(once||TeacherAudio.enabled)1 else repeats
        val speed=Listening.speed
        speaking=true
        guide.resume()
        state="Stimme wird vorbereitet …"
        job=scope.launch{
            try{
                old?.join()
                val available=if(voices.isEmpty())runInterruptible(Dispatchers.IO){
                    WindowsSpeech.voices().filterNot(Listening::hidden)
                }else voices
                val options=VoiceRotation.plan(voice,available)
                if(options.isEmpty()){state="Keine deutsche Stimme · Audio & Stimmen";return@launch}
                val sequence=Dw.Sequence(lines.size,sentence)
                while(isActive){
                    sentence=sequence.index;persist()
                    val line=lines[sentence]
                    val number=sentence+1
                    state="Satz $number · Vorbereitung …"
                    val candidate=GermanSpeech.at(options,sentence)
                    val rate=AzureSpeech.playback(candidate,speed)
                    ensureActive()
                    val file=java.nio.file.Files.createTempFile("dw-satz-",".wav")
                    try{
                        if(!TeacherAudio.enabled)runInterruptible(Dispatchers.IO){
                            WindowsSpeech.synthesize(line,candidate,file,if(AzureSpeech.nativeRate(candidate))speed else 1.0)
                            check(java.nio.file.Files.size(file)>44){"Leere Sprachdatei"}
                        }
                        while(true){
                            ensureActive()
                            state="Satz $number · "+(sequence.played+1)+" / "+count+" · "+VoiceRotation.display(candidate)
                            if(TeacherAudio.enabled)TeacherAudio.read(line,candidate,speed){state="Satz $number · $it"}
                            else if(rate==1.0)playSentenceAudio(file) else Playback.play(file,0,null,rate)
                            val wait=sequence.afterPlayback(count,automatic,once)
                            if(wait==Dw.Sequence.HOLD){
                                state="Satz $number · ↻ oder weiter →"
                                return@launch
                            }
                            if(wait<0){
                                state="Audio beendet"
                                state="Diktat beendet"
                                return@launch
                            }
                            val advance=sequence.index!=sentence
                            if(advance)state="Schreibpause · 5 s"
                            delay(wait.toLong())
                            if(advance)break
                        }
                    }catch(e:CancellationException){throw e}
                    catch(e:Exception){
                        state="Satz $number · "+VoiceRotation.display(candidate)+" · "+e.message.orEmpty().take(85)
                        break
                    }finally{
                        runCatching{java.nio.file.Files.deleteIfExists(file)}.onFailure{file.toFile().deleteOnExit()}
                    }
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){state="Audiofehler · "+e.message.orEmpty().take(80)}
            finally{if(isActive)speaking=false}
        }
    }
    var studio by remember{mutableStateOf(false)}
    if(studio){
        StudioPanel("DIKTAT",BerufDiktat.title(session.id),session.script,guide,voice,voices,selectVoice,Modifier.fillMaxSize()){studio=false}
        return
    }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Button({stopSentences();studio=true}){Text("Satz für Satz · Mit Lehrer üben")}

        if(failed)Text("Nicht gespeichert! Bitte freien Speicher prüfen.",color=MaterialTheme.colors.error)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            GermanVoicePicker(voice,voices,true,selectVoice){
                stopSentences()
            }
            Text(state,maxLines=2,modifier=Modifier.weight(1f))
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Tempo(!speaking,teacherAvailable=false)}
            TeacherButton(!speaking,explicitLabel=true)
            OutlinedButton({words=!words}){Text("Nicht verstanden")}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedButton({speak(sentence-1)},enabled=sentence>0){Text("◀")}
            Button({if(speaking)stopSentences() else speak(sentence)}){Text((if(speaking)"Ⅱ Satz " else "▶ Satz ")+(sentence+1)+" / "+lines.size)}
            OutlinedButton({speak(sentence,true)}){Text("↻ Noch einmal")}
            OutlinedButton({speak(sentence+1)},enabled=sentence<lines.lastIndex){Text("Weiter ▶")}
            OutlinedButton({repeats=repeats%4+1;persist()},enabled=!speaking){Text("$repeats×")}
            OutlinedButton({automatic=!automatic;persist()},enabled=!speaking){Text(if(automatic)"Auto" else "Manuell")}
        }
        if(lines.size>1)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text("Satz ${sentence+1} / ${lines.size}")
            Slider(sentence.toFloat(),{
            stopSentences()
            sentence=kotlin.math.round(it).toInt().coerceIn(lines.indices);persist()
            },modifier=Modifier.weight(1f),valueRange=0f..lines.lastIndex.toFloat(),steps=lines.size-2)
        }
        ReviewField(editor,{draft=it;persist()},"Meine Mitschrift",Modifier.weight(1f,fill=false).fillMaxWidth(),maxLines=16)
        ReviewStatus(editor)
        if(revealed){
            val manuscript=remember(editor.expected){editor.expected.lines()}
            val scroll=rememberLazyListState()
            AlertDialog(onDismissRequest={revealed=false},title={Text("Manuskript · Berufsdiktat")},
                text={
                    Box(Modifier.fillMaxWidth().height(360.dp)){
                        SelectionContainer{
                            LazyColumn(Modifier.fillMaxSize().padding(end=16.dp),state=scroll){
                                items(manuscript.size){line->Text(manuscript[line].ifEmpty{" "})}
                            }
                        }
                        VerticalScrollbar(rememberScrollbarAdapter(scroll),Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                },confirmButton={TextButton({revealed=false}){Text("Schließen")}})
        }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Button({editor.check()},enabled=draft.isNotBlank()){Text("Mitschrift prüfen")}
            if(editor.review!=null)OutlinedButton({editor.check()}){Text("↻ Ab Anfang")}
            TextButton({revealed=true}){Text("Manuskript")}
            if(words){
                OutlinedTextField(term,{term=it;saved=""},singleLine=true,label={Text("Nicht verstanden · Wort oder Satz einfügen")},modifier=Modifier.weight(1f))
                OutlinedButton({saved=runCatching{cards().add(term,session.script)}.getOrDefault("Speichern fehlgeschlagen")},enabled=term.isNotBlank()){Text("Im Wortschatz speichern")}
            }
        }
        if(saved.isNotEmpty())Text(saved)
    }
}

// Play PCM from memory so Windows can release the temporary WAV before the next sentence.
internal suspend fun playSentenceAudio(file:java.nio.file.Path){
    try{
        withContext(Dispatchers.IO){
            val clip=javax.sound.sampled.AudioSystem.getClip()
            try{
                javax.sound.sampled.AudioSystem.getAudioInputStream(file.toFile()).use{clip.open(it)}
                check(clip.frameLength>0)
                clip.start()
                val deadline=System.nanoTime()+clip.microsecondLength*1000L+3_000_000_000L
                while(clip.framePosition<clip.frameLength){
                    delay(30)
                    if(!clip.isRunning&&clip.framePosition>0)break
                    check(System.nanoTime()<deadline){"Wiedergabe blockiert"}
                }
            }finally{clip.close()}
        }
    }catch(e:CancellationException){throw e}
    catch(e:Exception){Playback.play(file,0,null,1.0)}
}
