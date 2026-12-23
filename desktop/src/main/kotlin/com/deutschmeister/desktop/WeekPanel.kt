package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutschmeister.core.BerufWeek
import com.deutschmeister.core.StudyLevel
import com.deutschmeister.app.JournalAI
import kotlinx.coroutines.*
import java.nio.file.Files
import java.nio.file.Path
import java.util.prefs.Preferences

private val weekProgress=Preferences.userRoot().node("DeutschMeister/BerufWeek")

@Composable internal fun WeekPanel(mode:String,voice:String,voices:List<String>,tracks:List<Track>,archive:Path?,exit:()->Unit){
    val today=BerufWeek.today()
    var current by remember { mutableStateOf(when(mode){
        "WEEK_DICT"->BerufWeek(today%5,0,null)
        "WEEK_LISTEN"->BerufWeek(today%5,6,null)
        else->null
    }) }
    var list by remember { mutableStateOf(if(mode=="WEEK_EXAM")"EXAM" else "") }
    val session=current
    if(session!=null){
        key(session){WeekLesson(session,voice,voices,tracks,archive){ current=null }}
        return
    }
    var own by remember { mutableStateOf<List<BerufWeek.Track>>(emptyList()) }
    var refresh by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(list,refresh){
        if(list=="HOEREN"||list=="DIKTAT"){
            own=emptyList()
            try{
                own=withContext(Dispatchers.IO){BerufWeek.own(JournalFiles.root.resolve("practice-v3").toFile(),list=="HOEREN")}
                message=if(own.isEmpty())"Keine eigenen Übungen. Nach dem Import aktualisieren." else ""
            }catch(e:Exception){message=e.message.orEmpty()}
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton({if(list.isEmpty())exit()else list=""}){Text(if(list.isEmpty())"← Lernplan" else "← Hörübungen")}
        when(list){
            ""->{
                Text("Hörübungen · B2 Beruf",fontSize=24.sp)
                Text("Mo–Fr · 45 Min. als Richtwert · 10 Min. Diktat · 10 Min. Dialog · 10 Min. Sprache · 15 Min. Schreiben und Sprechen")
                for(i in 0..4){
                    val step=weekProgress.getInt(BerufWeek.key(i),0)
                    Button({current=BerufWeek(i,if(step>=17)0 else step,null)},modifier=Modifier.fillMaxWidth()){
                        Text((if(i==today)"Heute · " else "")+BerufWeek.label(i)+when{step>=17->" ✓ · wiederholen";step>0->" · fortsetzen";else->""})
                    }
                }
                Text("Sa / So · Prüfungstraining",fontSize=20.sp)
                Button({list="EXAM"}){Text("TELC / DTB · Originalaudio")}
                Row{OutlinedButton({list="DIKTAT"}){Text("Eigene Diktate")};OutlinedButton({list="HOEREN"}){Text("Eigene Dialoge")}}
            }
            "EXAM"->{
                Text("TELC / DTB · Importe · keine offizielle Auswertung",fontSize=21.sp)
                if(tracks.isEmpty())Text("Bitte in der Audio-Bibliothek ein Material-ZIP öffnen.")
                tracks.forEach { track ->
                    TextButton({current=BerufWeek(maxOf(5,today),6,BerufWeek.Track(track.title,track.words.joinToString(" "),null,if(track.audioEntry==null)null else track.key,true))}){
                        Text((if(track.audioEntry==null)"[TTS] " else "")+track.title)
                    }
                }
            }
            else->{
                MaterialButton(StudyLevel.BERUF,list,voice,archive=archive,voices=voices)
                TextButton({refresh++}){Text("Aktualisieren")}
                Text(message)
                own.forEach { item->TextButton({current=BerufWeek(today%5,if(list=="HOEREN")6 else 0,item)}){Text(item.title)} }
            }
        }
    }
}

@Composable private fun WeekLesson(w:BerufWeek,voice:String,voices:List<String>,tracks:List<Track>,archive:Path?,back:()->Unit){
    val scope=rememberCoroutineScope()
    var step by remember{mutableStateOf(w.step)}
    var audio by remember{mutableStateOf<Job?>(null)}
    var status by remember{mutableStateOf("")}
    var part by remember(step){mutableStateOf(0)}
    val plan=remember(voice,voices,Listening.revision){VoiceRotation.plan(voice,voices)}
    fun stop(){audio?.cancel();audio=null;status=""}
    fun advance(){
        stop();w.next();step=w.step
        if(w.track==null){
            val key=BerufWeek.key(w.day)
            weekProgress.putInt(key,w.checkpoint(weekProgress.getInt(key,0)))
        }
    }
    fun play(single:Boolean){
        stop()
        audio=scope.launch{
            try{
                val item=w.track
                if(item?.file!=null)Playback.play(item.file.toPath(),0,null,Listening.speed)
                else if(item?.archiveKey!=null){
                    val track=tracks.first{it.key==item.archiveKey}
                    val file=Files.createTempFile("dm-week-",".mp3")
                    try{
                        runInterruptible(Dispatchers.IO){BackupLibrary(requireNotNull(archive),tracks).extractAudio(track,file)}
                        Playback.play(file,0,null,Listening.speed)
                    }finally{Files.deleteIfExists(file)}
                }else{
                    require(plan.isNotEmpty()){"Bitte eine deutsche Stimme auswählen."}
                    val lines=w.parts()
                    val sentences=lines.map{line->
                        val spoken=VoiceRotation.spoken(line)
                        if(plan.size>1)VoiceRotation.sentences(spoken) else listOf(spoken)
                    }
                    var offset=0
                    for(i in lines.indices){
                        val first=offset
                        offset+=sentences[i].size
                        if(single&&i!=part)continue
                        ensureActive();part=i
                        status=if(single)"Satz ${i+1} / ${lines.size}" else "Wiedergabe …"
                        for((n,sentence) in sentences[i].withIndex()){
                            val speaker=GermanSpeech.at(plan,first+n)
                            if(TeacherAudio.enabled){
                                TeacherAudio.read(sentence,speaker,Listening.speed){status="Satz ${i+1} · $it"}
                                continue
                            }
                            for(piece in sentence.chunked(2500)){
                                val file=Files.createTempFile("dm-week-",".wav")
                                try{
                                    runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(piece,speaker,file,if(AzureSpeech.nativeRate(speaker))Listening.speed else 1.0)}
                                    Playback.play(file,0,null,AzureSpeech.playback(speaker,Listening.speed))
                                }finally{Files.deleteIfExists(file)}
                            }
                        }
                    }
                }
                status="Fertig"
            }catch(e:CancellationException){throw e}catch(e:Exception){status="Audio: "+e.message}finally{if(isActive)audio=null}
        }
    }
    key(step){
        var input by remember{mutableStateOf("")}
        var feedback by remember{mutableStateOf("")}
        var confirm by remember{mutableStateOf(false)}
        var checking by remember{mutableStateOf(false)}
        val checkScope=rememberCoroutineScope()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row{
                OutlinedButton({stop();back()}){Text(if(w.track==null)"← Hörübungen" else "← Aufnahmen")}
                if(w.track==null&&step<12)MaterialButton(StudyLevel.BERUF,if(w.listening())"HOEREN" else "DIKTAT",voice,archive=archive,voices=voices)
            }
            Text(w.heading(),fontSize=23.sp,color=MaterialTheme.colors.primary)
            Text(w.prompt())
            if(w.complete()){
                Button(back){Text("Zur Übersicht")}
                return@Column
            }
            if(step<12){
                Tempo(audio?.isActive!=true)
                w.track?.let{Text(it.title)}
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Button({play(false)}){Text("▶ Anhören")}
                    OutlinedButton({stop()}){Text("Stopp")}
                    if(!w.original()&&w.parts().isNotEmpty()){
                        OutlinedButton({part=(part-1).coerceAtLeast(0);play(true)},enabled=part>0){Text("◀")}
                        OutlinedButton({play(true)}){Text("Satz wiederholen")}
                        OutlinedButton({part++;play(true)},enabled=part < w.parts().lastIndex){Text("Nächster Satz →")}
                    }
                }
                Text(status)
            }
            if(step==6){
                Button({advance()}){Text("Zu den fünf Fragen →")}
                return@Column
            }
            val editor=rememberReview(step,input,w.reference(),if(step==0)1 else 0)
            ReviewField(editor,{input=it;w.edit();feedback=""},"Deine Antwort",enabled=!checking)
            ReviewStatus(editor)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Button({
                    val ok=w.check(input)
                    if(ok&&editor.expected.isNotBlank()&&!(w.question()&&w.track!=null)){
                        editor.check()
                        feedback=if(step==0)"" else "Wortvergleich mit dem Beispiel · Alternativen möglich"
                    }else feedback=w.feedback
                },enabled=!checking){Text("Antwort prüfen")}
                if(w.aiAllowed())OutlinedButton({confirm=true},enabled=!checking&&input.isNotBlank()){Text("KI-Korrektur · Groq")}
                TextButton({w.edit();feedback=""},enabled=!checking){Text("Erneut versuchen")}
            }
            if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Online prüfen?")},
                text={Text("Aufgabe, Referenz, ggf. Transkript und Antwort an Groq senden? Nur freigegebene Texte. Kosten möglich.")},
                dismissButton={TextButton({confirm=false}){Text("Abbrechen")}},
                confirmButton={Button({
                    confirm=false;checking=true;feedback="KI prüft …"
                    checkScope.launch{
                        try{
                            val reply=withContext(Dispatchers.IO){JournalAI.checkExercise(JournalFiles.loadKey(),w.aiTask(),w.reference(),input)}
                            w.evaluation(reply);feedback=w.feedback
                        }catch(e:CancellationException){throw e}catch(e:Exception){feedback="KI: "+e.message}finally{checking=false}
                    }
                }){Text("Senden")}})
            Text(feedback,color=MaterialTheme.colors.secondary)
            Button({advance()},enabled=feedback.isNotBlank()&&w.reviewed&&!checking){Text(if(step==16)"Abschließen" else "Weiter →")}
        }
    }
}
