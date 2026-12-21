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
            Text("Nur künstliche Sprachausgabe; Originalaudio bleibt unverändert. Eine Stimme je Aufgabe.",fontSize=13.sp)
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
        Text("Stimme · "+if(current.isBlank()||current==VoiceRotation.AUTO)"Automatisch ▾" else VoiceRotation.display(current)+" ▾",maxLines=1)
    }
    if(!open)return
    val catalog=remember{ExamVoiceCatalog.list().associateBy(ExamVoiceCatalog::key)}
    val choices=remember(voices){(catalog.keys+voices.filterNot{it.startsWith(ExamVoiceCatalog.PREFIX)}).toList()}
    var license by remember{mutableStateOf(false)}
    var accepted by remember{mutableStateOf(ExamVoiceCatalog.termsAccepted())}
    var playing by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var preview by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
    val scope=rememberCoroutineScope()
    fun close(){preview?.cancel();open=false}
    fun listen(name:String){
        val old=preview
        old?.cancel()
        if(playing==name){playing="";return}
        playing=name;message=""
        preview=scope.launch{
            try{
                old?.join()
                val v=catalog[name]
                if(v!=null)playSentenceAudio(ExamVoiceCatalog.demo(v))
                else{
                    val file=java.nio.file.Files.createTempFile("dm-probe-",".wav")
                    try{
                        kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO){
                            WindowsSpeech.synthesize("Wegen der Lieferverzögerung müssen wir den Termin verschieben.",name,file)
                        }
                        playSentenceAudio(file)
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
                Text("Hörprobe abspielen und mit einem Klick auf den Namen auswählen.",fontSize=14.sp)
                if(message.isNotEmpty())Text(message,color=MaterialTheme.colors.error)
                val state=rememberLazyListState()
                Row(Modifier.weight(1f)){
                    LazyColumn(Modifier.weight(1f),state=state){
                        items(choices){name->
                            val locked=catalog[name]?.family=="supertonic"&&!accepted
                            Row(verticalAlignment=Alignment.CenterVertically){
                                TextButton({if(locked)license=true else{close();select(name)}},modifier=Modifier.weight(1f)){
                                    Text((if(current==name)"✓ " else "")+VoiceRotation.display(name))
                                }
                                if(name!=VoiceRotation.AUTO)OutlinedButton({if(locked)license=true else listen(name)}){
                                    Text(if(locked)"Lizenz" else if(playing==name)"Stop" else "▶ Probe")
                                }
                            }
                        }
                    }
                    VerticalScrollbar(rememberScrollbarAdapter(state),modifier=Modifier.fillMaxHeight())
                }
            }
        },confirmButton={TextButton({close()}){Text("Schließen")}})
    if(license){
        val terms=remember{ExamVoiceCatalog.terms()}
        AlertDialog(onDismissRequest={license=false},title={Text("Supertonic · OpenRAIL-M")},
            text={Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState())){Text(terms.ifBlank{"Lizenzdatei fehlt."})}},
            confirmButton={TextButton({ExamVoiceCatalog.acceptTerms();accepted=true;license=false},enabled=terms.isNotBlank()){Text("Akzeptieren")}},
            dismissButton={TextButton({license=false}){Text("Abbrechen")}})
    }
}
