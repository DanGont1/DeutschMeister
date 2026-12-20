package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import com.deutschmeister.core.Dw
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Group
import javafx.scene.Scene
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
        OutlinedTextField(answer,{answer=it},label={Text("Wort oder Wendung")},modifier=Modifier.fillMaxWidth())
        Button({result=Dw.check(answer,term)+"\nLösung · "+term}){Text("Antwort prüfen")}
        if(result.isNotEmpty()){
            Text(result)
            Row{
                OutlinedButton({rate(false)}){Text("Noch einmal")}
                Button({rate(true)}){Text("Gewusst · später wiederholen")}
            }
        }
    }
}

@Composable internal fun DwPanel(guide:DesktopGuide,exit:()->Unit){
    var section by remember{mutableStateOf(-1)}
    var rows by remember{mutableStateOf(listOf(Dw.sample(false),Dw.sample(true)))}
    var index by remember{mutableStateOf(-1)}
    var status by remember{mutableStateOf("")}
    LaunchedEffect(section){
        index=-1
        if(section<0){rows=listOf(Dw.sample(false),Dw.sample(true));status=""}
        else {
            rows=emptyList();status="Lade DW …"
            try{rows=withContext(Dispatchers.IO){Dw.list(section)};status=""}
            catch(e:java.io.IOException){status="DW nicht erreichbar. Bitte Verbindung prüfen."}
        }
    }
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            OutlinedButton({if(index>=0)index=-1 else exit()}){Text(if(index>=0)"← Beiträge" else "← Tracks")}
            if(index<0){
                OutlinedButton({section=-1}){Text("Beispiele")}
                Dw.sections.forEachIndexed{i,name->Button({section=i}){Text(name)}}
            }else if(index+1<rows.size)Button({index++}){Text("Nächstes Thema →")}
        }
        if(index<0){
            Text("Deutsche Welle · Online · Manuskript nach der Wiedergabe. $status")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
                rows.forEachIndexed{i,item->OutlinedButton({index=i},modifier=Modifier.fillMaxWidth()){Text(item.title)}}
            }
        }else key(rows[index]){DwPlayer(rows[index],guide)}
    }
}

@Composable private fun DwPlayer(item:Dw,guide:DesktopGuide){
    var script by remember{mutableStateOf("")}
    var state by remember{mutableStateOf("Lade Manuskript …")}
    var revealed by remember{mutableStateOf(false)}
    val portions=remember(script){Dw.portions(script)}
    var part by remember{mutableStateOf(0)}
    var excerpt by remember{mutableStateOf("")}
    var draft by remember{mutableStateOf("")}
    var notes by remember{mutableStateOf("")}
    var feedback by remember{mutableStateOf("")}
    var term by remember{mutableStateOf("")}
    var saved by remember{mutableStateOf("")}
    var showQuestions by remember{mutableStateOf(false)}
    var slow by remember{mutableStateOf(false)}
    var ready by remember{mutableStateOf(false)}
    var player by remember{mutableStateOf<MediaPlayer?>(null)}
    val panel=remember{if(item.video)JFXPanel() else null}
    LaunchedEffect(item){
        try{script=withContext(Dispatchers.IO){item.transcript()};state="Verbinde mit DW …"}
        catch(e:Exception){state="Kein Manuskript verfügbar. Bitte anderen Beitrag wählen."}
    }
    if(script.isNotEmpty())DisposableEffect(item){
        var active=true
        Platform.runLater {
            if(active)try{
                val p=MediaPlayer(Media(item.media))
                player=p
                p.setOnError{state="Medienfehler · bitte anderen Beitrag wählen"}
                p.setOnReady{ready=true;state="Bereit"}
                p.setOnEndOfMedia{excerpt="";revealed=true;state="Manuskript verfügbar";p.stop()}
                if(panel!=null){
                    val view=MediaView(p);view.fitWidth=384.0;view.fitHeight=216.0
                    panel.scene=Scene(Group(view),384.0,216.0)
                }
            }catch(e:Exception){state="DW-Wiedergabe nicht verfügbar"}
        }
        onDispose{Platform.runLater{active=false;player?.dispose();panel?.scene=null}}
    }
    Text(item.title+" · "+state,color=MaterialTheme.colors.primary)
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Column(Modifier.weight(1f)){
            if(panel!=null)SwingPanel(factory={panel},modifier=Modifier.size(384.dp,216.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Button({guide.resume();Platform.runLater{player?.play()}},enabled=ready){Text("▶ Start")}
                OutlinedButton({Platform.runLater{player?.pause()}}){Text("Pause")}
                listOf(-5,5).forEach{seconds->OutlinedButton({Platform.runLater{player?.let{
                    it.seek(Duration.seconds((it.currentTime.toSeconds()+seconds).coerceAtLeast(0.0)))
                }}}){Text(if(seconds<0)"−5 s" else "+5 s")}}
            }
            TextButton({slow=!slow;Platform.runLater{player?.rate=if(slow)0.75 else 1.0}},enabled=ready){Text(if(slow)"Tempo · 0,75×" else "Tempo · 1×")}
            OutlinedTextField(draft,{draft=it},modifier=Modifier.fillMaxWidth().weight(1f),label={Text("Meine Mitschrift")})
            if(portions.size>1) Row{
                TextButton({part=(part+1)%(portions.size+1)}){Text(if(part==0)"Ganze Ausgabe ▾" else "Meldung $part ▾")}
            }
            Button({
                excerpt=if(part==0)"" else portions[part-1]
                revealed=true
                feedback=Dw.check(draft,excerpt.ifEmpty{script})
            },enabled=script.isNotEmpty()){Text("Prüfen · Manuskript anzeigen")}
        }
        Column(Modifier.weight(1f)){
            OutlinedTextField(term,{term=it},label={Text("Nicht verstanden · Wort oder Satz einfügen")},modifier=Modifier.fillMaxWidth())
            Button({saved=runCatching{cards().add(term,script)}.getOrDefault("Speichern fehlgeschlagen")},enabled=term.isNotBlank()){
                Text("Im Wortschatz speichern")
            }
            Text(saved)
            OutlinedButton({showQuestions=!showQuestions}){Text("Fragen · Selbstkontrolle")}
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
                if(showQuestions){
                    Text(item.questions())
                    OutlinedTextField(notes,{notes=it},label={Text("Meine Antworten")},modifier=Modifier.fillMaxWidth())
                }
                if(revealed)SelectionContainer{Text(feedback+"\n\nManuskript · Deutsche Welle\n"+excerpt.ifEmpty{script})}
                else Text("Das Manuskript erscheint am Ende automatisch.")
            }
        }
    }
}
