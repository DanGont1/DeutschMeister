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
import javafx.application.Platform
import javafx.scene.media.*
import javafx.util.Duration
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
    var section by remember{mutableStateOf(-1)}
    var rows by remember{mutableStateOf(emptyList<Dw>())}
    var index by remember{mutableStateOf(0)}
    var error by remember{mutableStateOf(false)}
    LaunchedEffect(section){
        if(section>=0)try{
            rows=withContext(Dispatchers.IO){Dw.list(section)}
        }catch(e:Exception){error=true}
    }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            OutlinedButton({
                if(section<0)exit() else {section=-1;rows=emptyList();index=0;error=false}
            }){Text(if(section<0)"← Lernbereich" else "← Diktat")}
            if(section==0&&rows.isNotEmpty())OutlinedButton({rows=emptyList();index=0;section=1}){Text("Weiter · Alltagsdeutsch →")}
            if(index+1<rows.size)OutlinedButton({index++}){Text(if(section==1)"Nächstes Thema →" else "Ältere Ausgabe →")}
        }
        if(section<0){
            Text("Diktat · B2 Beruf",style=MaterialTheme.typography.h5)
            Dw.sections.forEachIndexed{i,name->
                Button({section=i},modifier=Modifier.fillMaxWidth().height(64.dp),
                    colors=ButtonDefaults.buttonColors(backgroundColor=androidx.compose.ui.graphics.Color(if(i==0)0xFF205665 else 0xFF255B48),contentColor=androidx.compose.ui.graphics.Color.White)){
                    Text(name)
                }
            }
        }else if(rows.isEmpty())Text(if(error)"DW nicht erreichbar. Bitte Verbindung prüfen." else "Lade aktuelle Ausgabe …")
        else key(rows[index]){DwPlayer(rows[index],section==1,guide,voice,voices,selectVoice)}
    }
}

@Composable private fun DwPlayer(item:Dw,topic:Boolean,guide:DesktopGuide,voice:String,voices:List<String>,selectVoice:(String)->Unit){
    var lesson by remember{mutableStateOf<Dw.Lesson?>(null)}
    var state by remember{mutableStateOf("Lade …")}
    var revealed by remember{mutableStateOf(false)}
    var draft by remember{mutableStateOf("")}
    var feedback by remember{mutableStateOf("")}
    var term by remember{mutableStateOf("")}
    var saved by remember{mutableStateOf("")}
    var ready by remember{mutableStateOf(false)}
    var playing by remember{mutableStateOf(false)}
    var player by remember{mutableStateOf<MediaPlayer?>(null)}
    LaunchedEffect(item){
        try{lesson=withContext(Dispatchers.IO){item.lesson(topic)};state="Verbinde mit DW …"}
        catch(e:Exception){state="Beitrag nicht verfügbar."}
    }
    Text(item.title,style=MaterialTheme.typography.h6)
    if(lesson==null){Text(state);return}
    val data=lesson!!
    val portions=remember{Dw.portions(data.script)}
    var part by remember{mutableStateOf(0)}
    val answers=remember{mutableStateListOf<String>().apply{repeat(data.test.size){add(if(data.generated)"" else "Nein")}}}
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    val lines=remember{Dw.sentences(data.script)}
    var sentence by remember{mutableStateOf(0)}
    var repeats by remember{mutableStateOf(2)}
    var duration by remember{mutableStateOf(0f)}
    var position by remember{mutableStateOf(0f)}
    var dragging by remember{mutableStateOf(false)}
    val editor=rememberReview(part,draft,if(part==0)data.script else portions[part-1])
    val blanks=remember(data){if(data.generated)answers.indices.map{ReviewEditor(data.solution(it),2,answers[it])} else emptyList()}
    var words by remember{mutableStateOf(false)}
    var quiz by remember{mutableStateOf(false)}
    var speaking by remember{mutableStateOf(false)}
    var automatic by remember{mutableStateOf(false)}
    var preferred by remember(voice,Listening.revision){mutableStateOf("")}
    fun stopSentences(){
        job?.cancel();job=null
        speaking=false
        state="DW"
    }
    fun speak(n:Int,once:Boolean=false){
        if(lines.isEmpty())return
        val old=job
        stopSentences()
        Platform.runLater{player?.pause()}
        sentence=n.coerceIn(lines.indices)
        val count=if(once)1 else repeats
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
                val first=preferred.ifBlank{VoiceRotation.choose(voice,available)}
                // An explicit voice must never silently become another speaker.
                val options=(if(voice.isNotBlank()&&voice!=VoiceRotation.AUTO)listOf(voice)
                    else listOf(first)+VoiceRotation.selected(available).sortedBy{it.startsWith("Piper")})
                    .filter{it.isNotBlank()&&it!=VoiceRotation.AUTO}.distinct()
                if(options.isEmpty()){state="Keine deutsche Stimme · Audio & Stimmen";return@launch}
                val sequence=Dw.Sequence(lines.size,sentence)
                while(isActive){
                    sentence=sequence.index
                    val line=lines[sentence]
                    val number=sentence+1
                    state="Satz $number · Vorbereitung …"
                    var success=false
                    var failure=""
                    for(candidate in options.sortedBy{it!=preferred}){
                        ensureActive()
                        val file=java.nio.file.Files.createTempFile("dw-satz-",".wav")
                        try{
                            if(!TeacherAudio.enabled)runInterruptible(Dispatchers.IO){
                                WindowsSpeech.synthesize(line,candidate,file,1.0)
                                check(java.nio.file.Files.size(file)>44){"Leere Sprachdatei"}
                            }
                            while(true){
                                ensureActive()
                                state="Satz $number · "+(sequence.played+1)+" / "+count
                                if(TeacherAudio.enabled)TeacherAudio.read(line,candidate,speed){state="Satz $number · $it"}
                                else if(speed==1.0)playSentenceAudio(file) else Playback.play(file,0,null,speed)
                                preferred=candidate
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
                                if(advance){success=true;break}
                            }
                        }catch(e:CancellationException){throw e}
                        catch(e:Exception){
                            failure=e.message.orEmpty().lineSequence().first().take(85)
                            state="Andere Stimme wird geladen …"
                        }finally{
                            runCatching{java.nio.file.Files.deleteIfExists(file)}.onFailure{file.toFile().deleteOnExit()}
                        }
                        if(success)break
                    }
                    if(!success){state="Satz $number · "+failure.ifBlank{"Audiofehler"};break}
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){state="Audiofehler · "+e.message.orEmpty().take(80)}
            finally{if(isActive)speaking=false}
        }
    }
    DisposableEffect(item){
        var active=true
        Platform.runLater {
            if(active)try{
                val p=MediaPlayer(Media(item.media))
                player=p
                p.setOnError{state="Medienfehler";playing=false}
                p.setOnReady{ready=true;state="DW";duration=p.totalDuration.toSeconds().toFloat().takeIf{it.isFinite()}?:0f}
                p.currentTimeProperty().addListener{_,_,at->if(!dragging&&at.toSeconds().isFinite())position=at.toSeconds().toFloat()}
                p.setOnPlaying{playing=true}
                p.setOnPaused{playing=false}
                p.setOnEndOfMedia{state="Audio beendet";playing=false;p.stop()}
            }catch(e:Exception){state="Wiedergabe nicht verfügbar"}
        }
        onDispose{Platform.runLater{active=false;player?.dispose()}}
    }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Button({
                stopSentences();if(!playing)guide.resume()
                Platform.runLater{if(playing)player?.pause() else player?.apply{rate=Listening.speed;play()}}
            },enabled=ready){Text(if(playing)"Ⅱ Pause" else "▶ DW")}
            OutlinedButton({stopSentences();Platform.runLater{player?.let{
                it.seek(Duration.seconds((it.currentTime.toSeconds()-5).coerceAtLeast(0.0)))
            }}},enabled=ready){Text("↶ 5 s")}
            if(!topic&&portions.size>1){
                var expanded by remember{mutableStateOf(false)}
                Box{
                    OutlinedButton({expanded=true}){Text(if(part==0)"Ganze Ausgabe ▾" else "Meldung $part ▾")}
                    DropdownMenu(expanded,{expanded=false}){
                        for(i in 0..portions.size)DropdownMenuItem({part=i;expanded=false}){Text(if(i==0)"Ganze Ausgabe" else "Meldung $i")}
                    }
                }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            GermanVoicePicker(voice,voices,true,selectVoice){
                stopSentences()
                Platform.runLater{player?.pause()}
            }
            Text(state,maxLines=2,modifier=Modifier.weight(1f))
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Tempo(!speaking&&!playing,teacherAvailable=false)}
            TeacherButton(!speaking&&!playing,explicitLabel=true)
            if(topic)OutlinedButton({quiz=!quiz}){Text(if(quiz)"Mitschrift" else "Test")}
            OutlinedButton({words=!words}){Text("Nicht verstanden")}
        }
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Text("DW · "+Dw.time(position.toInt()))
            Slider(position.coerceIn(0f,duration.coerceAtLeast(1f)),{
                if(!dragging&&speaking)stopSentences();dragging=true;position=it
            },modifier=Modifier.weight(1f),enabled=duration>0f,valueRange=0f..duration.coerceAtLeast(1f),onValueChangeFinished={
                val at=position.toDouble()
                Platform.runLater{player?.seek(Duration.seconds(at));dragging=false}
            })
            Text(Dw.time(duration.toInt()))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedButton({speak(sentence-1)},enabled=sentence>0){Text("◀")}
            Button({if(speaking)stopSentences() else speak(sentence)}){Text((if(speaking)"Ⅱ Satz " else "▶ Satz ")+(sentence+1)+" / "+lines.size)}
            OutlinedButton({speak(sentence,true)}){Text("↻ Noch einmal")}
            OutlinedButton({speak(sentence+1)},enabled=sentence<lines.lastIndex){Text("Weiter ▶")}
            OutlinedButton({repeats=repeats%4+1},enabled=!speaking){Text("$repeats×")}
            OutlinedButton({automatic=!automatic},enabled=!speaking){Text(if(automatic)"Auto" else "Manuell")}
        }
        if(lines.size>1)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
            Text("Satz ${sentence+1} / ${lines.size}")
            Slider(sentence.toFloat(),{
            stopSentences()
            sentence=kotlin.math.round(it).toInt().coerceIn(lines.indices)
            },modifier=Modifier.weight(1f),valueRange=0f..lines.lastIndex.toFloat(),steps=lines.size-2)
        }
        if(!quiz){
            ReviewField(editor,{draft=it},"Meine Mitschrift",Modifier.weight(1f,fill=false).fillMaxWidth(),maxLines=16)
            ReviewStatus(editor)
        }else Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
            Text(data.instruction())
            answers.indices.forEach{i->
                if(data.generated){
                    Text(data.prompt(i))
                    ReviewField(blanks[i],{answers[i]=it},"Antwort")
                    ReviewStatus(blanks[i])
                }else Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Checkbox(answers[i]=="Ja",{answers[i]=if(it)"Ja" else "Nein"})
                    Text(data.prompt(i))
                }
            }
            if(feedback.isNotEmpty())Text(feedback,color=MaterialTheme.colors.primary)
        }
        if(revealed){
            val manuscript=remember(editor.expected){editor.expected.lines()}
            val scroll=rememberLazyListState()
            AlertDialog(onDismissRequest={revealed=false},title={Text("Manuskript · Deutsche Welle")},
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
            Button({
                if(quiz){
                    val grade=data.grade(answers)
                    feedback=if(data.generated)grade.substringBefore("\n") else grade
                    blanks.forEach{it.check(false)}
                }else editor.check()
            },enabled=quiz||draft.isNotBlank()){Text(if(quiz)"Test prüfen" else "Mitschrift prüfen")}
            if(!quiz&&editor.review!=null)OutlinedButton({editor.check()}){Text("↻ Ab Anfang")}
            TextButton({revealed=true}){Text("Manuskript")}
            if(words){
                OutlinedTextField(term,{term=it;saved=""},singleLine=true,label={Text("Nicht verstanden · Wort oder Satz einfügen")},modifier=Modifier.weight(1f))
                OutlinedButton({saved=runCatching{cards().add(term,data.script)}.getOrDefault("Speichern fehlgeschlagen")},enabled=term.isNotBlank()){Text("Im Wortschatz speichern")}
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
