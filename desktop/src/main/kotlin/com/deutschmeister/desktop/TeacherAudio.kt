package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.deutschmeister.core.DictationText
import java.nio.file.Files
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal object TeacherAudio {
    private val prefs=java.util.prefs.Preferences.userRoot().node("DeutschMeister/Desktop/Listening")
    var enabled by mutableStateOf(prefs.getBoolean("teacher",false))
        private set
    var words by mutableStateOf(prefs.getInt("teacherWords",3).coerceIn(1,DictationText.WHOLE_SENTENCE))
        private set
    var seconds by mutableStateOf(DictationText.teacherPause(prefs.getInt("teacherPause",10)))
        private set
    fun save(on:Boolean,size:Int,pause:Int){
        enabled=on
        words=size
        seconds=pause
        prefs.putBoolean("teacher",on)
        prefs.putInt("teacherWords",size)
        prefs.putInt("teacherPause",pause)
    }

    // One call is one normal playback for the caller's repeat/advance logic.
    // Prepare the next clip during the writing pause. Playback speed never scales the pause.
    suspend fun read(text:String,voice:String,speed:Double,report:(String)->Unit){
        val groups=DictationText.teacherPlayback(text,words)
        val pause=seconds
        val file=Files.createTempFile("dm-lehrer-",".wav")
        try{
            for((i,phrase) in groups.withIndex()){
                currentCoroutineContext().ensureActive()
                val progress="Gruppe ${i+1}/${groups.size}"
                report(if(i==0)progress else "Schreibpause · $pause s")
                val start=System.nanoTime()
                runInterruptible(Dispatchers.IO){
                    WindowsSpeech.synthesize(phrase,voice,file,if(AzureSpeech.nativeRate(voice))speed else 1.0)
                    check(Files.size(file)>44){"Leere Sprachdatei"}
                }
                if(i>0)delay((pause*1000L-(System.nanoTime()-start)/1_000_000L).coerceAtLeast(0L))
                currentCoroutineContext().ensureActive()
                report(progress)
                val rate=AzureSpeech.playback(voice,speed)
                if(rate==1.0)playSentenceAudio(file) else Playback.play(file,0,null,rate)
            }
        }finally{
            runCatching{Files.deleteIfExists(file)}.onFailure{file.toFile().deleteOnExit()}
        }
    }
}

@Composable internal fun TeacherButton(available:Boolean,explicitLabel:Boolean=false,onEnable:()->Unit={}){
    var open by remember{mutableStateOf(false)}
    val group=if(TeacherAudio.words==DictationText.WHOLE_SENTENCE)"Ganzer Satz" else "${TeacherAudio.words} W"
    if(explicitLabel)OutlinedButton({open=true},enabled=available){
        Text(if(TeacherAudio.enabled)"Lehrer · $group · ${TeacherAudio.seconds} s" else "Lehrer · Schreibpausen")
    }else TextButton({open=true},enabled=available){
        Text(if(TeacherAudio.enabled)"Lehrer · $group · ${TeacherAudio.seconds} s" else "Lehrer")
    }
    if(open){
        var on by remember{mutableStateOf(TeacherAudio.enabled)}
        var size by remember{mutableStateOf(TeacherAudio.words)}
        var pause by remember{mutableStateOf(TeacherAudio.seconds)}
        AlertDialog(onDismissRequest={open=false},title={Text("Lehrer · in Gruppen diktieren")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Switch(checked=on,onCheckedChange={on=it})
                    Text("  Schreibpausen aktiv")
                }
                Text("Wörter pro Abschnitt · "+DictationText.teacherSizeLabel(size))
                Slider(size.toFloat(),{size=it.roundToInt();on=true},
                    valueRange=1f..DictationText.WHOLE_SENTENCE.toFloat(),steps=DictationText.WHOLE_SENTENCE-2)
                Text("1–15 Wörter · ganz rechts: Ganzer Satz",style=MaterialTheme.typography.caption)
                Text("Pause zwischen Gruppen · $pause s")
                Slider(pause.toFloat(),{pause=it.roundToInt();on=true},valueRange=1f..30f,steps=28)
                Text("Die Stimme sagt am Satzende „Punkt“, wenn ein Punkt steht. Bei DW „▶ Satz“ wählen. Originalaufnahmen bleiben unverändert.")
            }
        },confirmButton={TextButton({TeacherAudio.save(on,size,pause);if(on)onEnable();open=false}){Text("Speichern")}},
          dismissButton={TextButton({open=false}){Text("Abbrechen")}})
    }
}
