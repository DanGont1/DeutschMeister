package com.deutschmeister.desktop
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
@Composable internal fun VoiceSelection(voices:List<String>,enabled:Boolean=true,onSaved:()->Unit){
    var open by remember{mutableStateOf(false)}
    var selected by remember(voices){mutableStateOf(VoiceRotation.selected(voices))}
    OutlinedButton({selected=VoiceRotation.selected(voices);open=true},enabled=enabled&&voices.any{it!=VoiceRotation.AUTO}){Text("Stimmenrotation · Auswahl")}
    if(open)AlertDialog(onDismissRequest={open=false},title={Text("Stimmen für normale TTS-Übungen")},text={
        Column(Modifier.fillMaxWidth().height(330.dp)){
            Text("Nur künstliche Sprachausgabe; Originalaudio bleibt unverändert. Wechsel nur beim nächsten Satz.",fontSize=13.sp)
            val state=rememberLazyListState()
            Row(Modifier.weight(1f)){
                LazyColumn(Modifier.weight(1f),state=state){items(voices.filter{it!=VoiceRotation.AUTO}){v->
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(v in selected,{checked->selected=if(checked)selected+v else selected-v});Text(v,fontSize=14.sp)}
                }}
                VerticalScrollbar(rememberScrollbarAdapter(state),modifier=Modifier.fillMaxHeight())
            }
            Text("${selected.size} ausgewählt",fontSize=13.sp)
        }
    },confirmButton={TextButton({VoiceRotation.savePool(selected);onSaved();open=false},enabled=selected.isNotEmpty()){Text("Speichern")}},dismissButton={TextButton({open=false}){Text("Abbrechen")}})
}

@Composable internal fun GermanVoicePicker(
    current:String,voices:List<String>,enabled:Boolean,select:(String)->Unit,beforeOpen:()->Unit={}
){
    var open by remember{mutableStateOf(false)}
    OutlinedButton({beforeOpen();open=true},enabled=enabled){
        val revision=Listening.revision
        val active=remember(current,voices,revision){VoiceRotation.plan(current,voices)}
        Text("Stimme · "+when{
            active.isEmpty()->"Bitte auswählen ▾"
            current==VoiceRotation.AUTO->"Wechsel (${active.size}) ▾"
            else->VoiceRotation.display(current)+" ▾"
        },maxLines=1)
    }
    if(!open)return
    val catalog=remember{ExamVoiceCatalog.list().associateBy(ExamVoiceCatalog::key)}
    var azure by remember{mutableStateOf(false)}
    val all=remember(voices,Listening.revision){
        (AzureSpeech.names()+catalog.keys+voices+Listening.removedNames()).distinct()
            .filter{it!=VoiceRotation.AUTO&&(!GermanSpeech.online(it)||it in AzureSpeech.names())}
    }
    var removed by remember{mutableStateOf(false)}
    val choices=remember(all,removed,Listening.revision){all.filter{Listening.hidden(it)==removed}}
    var checked by remember{mutableStateOf(VoiceRotation.plan(current,voices).toSet())}
    var license by remember{mutableStateOf(false)}
    var accepted by remember{mutableStateOf(ExamVoiceCatalog.termsAccepted())}
    var playing by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var preview by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
    val scope=rememberCoroutineScope()
    fun close(){preview?.cancel();open=false}
    if(azure)AzureDialog({azure=false}){
        azure=false
        Listening.revision++
        select(current)
        checked=checked.filterTo(linkedSetOf<String>()){!GermanSpeech.online(it)||it in AzureSpeech.names()}
    }
    fun listen(name:String){
        val old=preview
        old?.cancel()
        if(playing==name){playing="";return}
        playing=name;message=""
        preview=scope.launch{
            try{
                old?.join()
                val v=catalog[name]
                if(v!=null)Playback.play(ExamVoiceCatalog.demo(v),0,null,Listening.speed)
                else{
                    val file=java.nio.file.Files.createTempFile("dm-probe-",".wav")
                    try{
                        kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO){
                            WindowsSpeech.synthesize("Wegen der Lieferverzögerung müssen wir den Termin verschieben.",name,file,if(AzureSpeech.nativeRate(name))Listening.speed else 1.0)
                        }
                        Playback.play(file,0,null,AzureSpeech.playback(name,Listening.speed))
                    }finally{runCatching{java.nio.file.Files.deleteIfExists(file)}}
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){message="Hörprobe nicht verfügbar · "+e.message.orEmpty().take(80)}
            finally{if(isActive)playing=""}
        }
    }
    AlertDialog(onDismissRequest={close()},title={Text("Deutsche Stimmen · "+choices.count{it!=VoiceRotation.AUTO})},
        text={
            Column(Modifier.fillMaxWidth().heightIn(max=440.dp)){
                Row{
                    TextButton({preview?.cancel();playing="";azure=true}){Text("Microsoft Azure")}
                    TextButton({removed=!removed}){Text(if(removed)"Zurück" else "Entfernte Stimmen")}
                }
                if(!removed)Row{
                    TextButton({
                        checked=choices.filter{catalog[it]?.let(ExamVoiceCatalog::usable)!=false}.toSet()
                    }){Text("Alle auswählen")}
                    TextButton({checked=emptySet()}){Text("Alle abwählen")}
                }
                if(!removed&&choices.any{GermanSpeech.online(it)}){
                    TextButton({checked=choices.filter{GermanSpeech.online(it)}.toSet()}){Text("Nur alle Azure-Stimmen")}
                }
                Text("Name = Einzelstimme · Häkchen = Auswahl · Wechsel nur beim nächsten Satz",fontSize=13.sp)
                if(VoiceRotation.plan(current,voices).isEmpty()&&!removed)
                    Text("Gespeicherte Stimme nicht verfügbar. Bitte neu auswählen.",color=MaterialTheme.colors.error)
                if(message.isNotEmpty())Text(message,color=MaterialTheme.colors.error)
                val state=rememberLazyListState()
                Row(Modifier.weight(1f)){
                    LazyColumn(Modifier.weight(1f),state=state){
                        items(choices){name->
                            val locked=catalog[name]?.family=="supertonic"&&!accepted
                            Row(verticalAlignment=Alignment.CenterVertically){
                                if(!removed&&name!=VoiceRotation.AUTO)Checkbox(name in checked,{on->
                                    if(locked)license=true else checked=if(on)checked+name else checked-name
                                })
                                TextButton({if(locked)license=true else checked=setOf(name)},enabled=!removed,modifier=Modifier.weight(1f)){
                                    Text((if(checked==setOf(name))"✓ " else "")+VoiceRotation.display(name))
                                }
                                if(name!=VoiceRotation.AUTO)TextButton({
                                    preview?.cancel();playing=""
                                    if(!removed&&choices.count{it!=VoiceRotation.AUTO&&catalog[it]?.let(ExamVoiceCatalog::usable)!=false}<=1){
                                        message="Eine verfügbare Stimme muss bleiben."
                                        return@TextButton
                                    }
                                    message=""
                                    Listening.hide(name,!removed)
                                    checked=checked-name
                                    if(current==name)message="Bitte neue Stimme auswählen und speichern."
                                }){Text(if(removed)"Wiederherstellen" else "×")}
                                if(!removed&&name!=VoiceRotation.AUTO)OutlinedButton({if(locked)license=true else listen(name)}){
                                    Text(if(locked)"Lizenz" else if(playing==name)"Stop" else "▶ Probe")
                                }
                            }
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(state),modifier=Modifier.fillMaxHeight())
                }
            }
        },confirmButton={
            TextButton({
                VoiceRotation.savePool(checked)
                Listening.revision++
                close()
                select(VoiceRotation.saved())
            },enabled=!removed&&checked.isNotEmpty()){Text("Auswahl speichern (${checked.size})")}
        },dismissButton={TextButton({close()}){Text("Schließen")}})
    if(license){
        val terms=remember{ExamVoiceCatalog.terms()}
        AlertDialog(onDismissRequest={license=false},title={Text("Supertonic · OpenRAIL-M")},
            text={Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState())){Text(terms.ifBlank{"Lizenzdatei fehlt."})}},
            confirmButton={TextButton({ExamVoiceCatalog.acceptTerms();accepted=true;license=false;Listening.revision++;select(current)},enabled=terms.isNotBlank()){Text("Akzeptieren")}},
            dismissButton={TextButton({license=false}){Text("Abbrechen")}})
    }
}

internal object Listening {
    private val prefs=java.util.prefs.Preferences.userRoot().node("DeutschMeister/Desktop/Listening")
    var speed by mutableStateOf(prefs.getDouble("speed",1.0).coerceIn(0.5,2.0))
        private set
    fun update(value:Double){
        speed=(kotlin.math.round(value*20)/20).coerceIn(0.5,2.0)
        prefs.putDouble("speed",speed)
    }
    var revision by mutableStateOf(0)
    private fun key(name:String)=java.util.UUID.nameUUIDFromBytes(name.toByteArray()).toString()
    fun hidden(name:String)=prefs.get(key(name),null)!=null
    fun removedNames()=prefs.keys().filter{it.length==36}.mapNotNull{prefs.get(it,null)}
    fun hide(name:String,hide:Boolean){
        if(hide)prefs.put(key(name),name) else prefs.remove(key(name))
        revision++
    }
}

@Composable internal fun Tempo(enabled:Boolean=true,teacherAvailable:Boolean=true){
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val narrow=maxWidth<530.dp
        Column{
            TempoRow(enabled,teacherAvailable&&!narrow)
            if(teacherAvailable&&narrow)TeacherButton(enabled)
        }
    }
}

@Composable private fun TempoRow(enabled:Boolean,teacherAvailable:Boolean){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(String.format(java.util.Locale.GERMANY,"Tempo %.2f×",Listening.speed))
        Slider(Listening.speed.toFloat(),{Listening.update(it.toDouble())},modifier=Modifier.weight(1f),
            valueRange=0.5f..2f,steps=29,enabled=enabled)
        TextButton({Listening.update(0.75)},enabled=enabled){Text("Langsam")}
        if(teacherAvailable)TeacherButton(enabled)
        TextButton({Listening.update(1.0)},enabled=enabled){Text("1×")}
    }
}

@Composable internal fun WordExamples(word:String){
    val key=remember(word){"examples_"+java.util.UUID.nameUUIDFromBytes(word.trim().toByteArray())}
    var value by remember(key){mutableStateOf(Drafts.read(key))}
    var failed by remember(key){mutableStateOf(false)}
    OutlinedTextField(value,{text->
        value=text
        failed=runCatching{Drafts.write(key,text)}.isFailure
    },isError=failed,
        modifier=Modifier.fillMaxWidth(),minLines=1,maxLines=6,
        label={Text(if(failed)"Speichern fehlgeschlagen" else "Meine Beispielsätze · ein Satz pro Zeile · lokal gespeichert")})
}
