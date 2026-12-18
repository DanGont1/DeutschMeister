package com.deutschmeister.desktop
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
