package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutschmeister.app.JournalAI
import com.deutschmeister.core.ExerciseFeedback
import com.deutschmeister.core.StudyLevel
import kotlinx.coroutines.*

@Composable internal fun feedbackColor(result:Int)=when(result){
    ExerciseFeedback.CORRECT->MaterialTheme.colors.primary
    ExerciseFeedback.DIFFERENT->MaterialTheme.colors.error
    else->MaterialTheme.colors.secondary
}

/** The reference is revealed explicitly. Free answers are not exact-string graded as wrong. */
@Composable internal fun AnswerFeedback(task:String,expected:String,typed:String,mode:Int,enabled:Boolean=true,showReference:Boolean=true,compact:Boolean=false,editor:ReviewEditor?=null,onRetry:(()->Unit)?=null,moreActions:@Composable RowScope.()->Unit={},details:@Composable ()->Unit={}){
    val scope=rememberCoroutineScope()
    var checked by remember(task,expected,editor){mutableStateOf(false)}
    var consent by remember(task,expected,typed){mutableStateOf(false)}
    var result by remember(task,expected,typed){mutableStateOf<Array<String>?>(null)}
    var error by remember(task,expected,typed){mutableStateOf("")}
    var reviewJob by remember(task,expected,typed){mutableStateOf<Job?>(null)}
    var busy by remember(task,expected,typed){mutableStateOf(false)}
    DisposableEffect(task,expected,typed){onDispose{reviewJob?.cancel()}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton({checked=true;editor?.check()},enabled=enabled&&typed.isNotBlank()){Text("Antwort prüfen")}
        if(mode==0)OutlinedButton({consent=true},enabled=enabled&&!busy&&typed.isNotBlank()){Text(if(busy)"KI prüft …" else "Freie Antwort mit KI prüfen")}
        if(checked&&onRetry!=null)OutlinedButton({checked=false;editor?.reset("");onRetry.invoke()},enabled=enabled){Text("↻ Wiederholen")}
        moreActions()
    }
    val feedbackScroll=rememberScrollState()
    Column(Modifier.fillMaxWidth().then(if(compact)Modifier.heightIn(max=145.dp).verticalScroll(feedbackScroll) else Modifier),verticalArrangement=Arrangement.spacedBy(3.dp)){
    if(checked){
        if(editor!=null){
            if(mode==0)Text("Rot = Abweichung vom Beispiel. Andere Formulierungen können richtig sein.",fontSize=13.sp)
        }else if(!showReference){
            val local=runCatching{when(mode){2,3->ExerciseFeedback.phone(typed,expected,mode==3);else->ExerciseFeedback.compare(typed,expected,mode==1)}}.getOrNull()
            if(local!=null)Text(ExerciseFeedback.label(local),color=feedbackColor(local)) else Text("Vergleich nicht verfügbar · Antwort bleibt erhalten.")
        }
    }
    result?.let{r->val color=when(r[0]){"correct"->MaterialTheme.colors.primary;"needs_correction"->MaterialTheme.colors.error;else->MaterialTheme.colors.secondary};Text(when(r[0]){"correct"->"✓ KI: Richtig";"needs_correction"->"KI: Korrektur";else->"KI: Unsicher"},color=color);Text(r[2],color=color);if(r[1].isNotBlank())Text(r[1])}
    if(error.isNotBlank())Text(error,color=MaterialTheme.colors.secondary)
    details()
    }
    if(consent)AlertDialog(onDismissRequest={consent=false},title={Text("Antwort online prüfen?")},text={Text("Aufgabe, Musterlösung und deine Antwort werden an Groq übertragen. Nur mit deiner Zustimmung; API-Limits/Kosten sind möglich.")},confirmButton={TextButton({consent=false;busy=true;error="";reviewJob=scope.launch{try{result=withContext(Dispatchers.IO){JournalAI.checkExercise(JournalFiles.loadKey(),task,expected,typed)}}catch(e:CancellationException){throw e}catch(e:Exception){error="KI nicht verfügbar: ${e.message} · Antwort bleibt gespeichert."}finally{busy=false}}}){Text("Prüfen")}},dismissButton={TextButton({consent=false}){Text("Abbrechen")}})
}

@Composable internal fun OwnExerciseDialog(route:StudyLevel,module:String,onDismiss:()->Unit,onSaved:()->Unit){
    val scope=rememberCoroutineScope()
    var prompt by remember{mutableStateOf("")};var solution by remember{mutableStateOf("")};var note by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var saving by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest={if(!saving)onDismiss()},title={Text("Eigene Aufgabe hinzufügen")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedTextField(prompt,{prompt=it},label={Text("Aufgabe / Ausgangssatz")},modifier=Modifier.fillMaxWidth(),minLines=2)
            OutlinedTextField(solution,{solution=it},label={Text("Musterlösung auf Deutsch")},modifier=Modifier.fillMaxWidth(),minLines=3)
            OutlinedTextField(note,{note=it},label={Text("Erklärung / Notiz (optional)")},modifier=Modifier.fillMaxWidth(),minLines=2)
            if(error.isNotBlank())Text(error,color=MaterialTheme.colors.error)
        }
    },confirmButton={TextButton({saving=true;scope.launch{try{withContext(Dispatchers.IO){JournalFiles.store.addExercise(route.name,module,prompt,solution,note)};onSaved()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message.orEmpty()}finally{saving=false}}},enabled=!saving&&prompt.isNotBlank()&&solution.isNotBlank()){Text(if(saving)"Speichern …" else "Speichern")}},dismissButton={TextButton(onDismiss,enabled=!saving){Text("Abbrechen")}})
}
