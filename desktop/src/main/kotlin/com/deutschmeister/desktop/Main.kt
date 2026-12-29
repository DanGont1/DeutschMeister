package com.deutschmeister.desktop

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.deutschmeister.core.AudioBounds
import com.deutschmeister.core.DictationText
import com.deutschmeister.core.StudyLevel
import kotlinx.coroutines.*
import java.awt.FileDialog
import java.awt.Frame
import java.nio.file.Files
import java.nio.file.Path

fun main() {
    Playback.init()
    Startup.launch()
    application {
        Window(onCloseRequest={exitApplication();javafx.application.Platform.exit()},title="DeutschMeister",state=rememberWindowState(width=1150.dp,height=820.dp)) {
            LaunchedEffect(window) {
                val logo = Thread.currentThread().contextClassLoader.getResource("dm_teeth.png")
                if (logo != null) runCatching { window.setIconImage(javax.imageio.ImageIO.read(logo)) }
            }

            MeisterTheme { Surface(Modifier.fillMaxSize(),color=MaterialTheme.colors.background) { App { exitApplication(); javafx.application.Platform.exit() } } }
        }
    }
}
private fun chooseEngineFile(title:String, pattern:String):Path? {
    val dialog=FileDialog(null as Frame?,title,FileDialog.LOAD);dialog.file=pattern;dialog.isVisible=true
    return dialog.file?.let{Path.of(dialog.directory,it)}.also{dialog.dispose()}
}
private fun chooseArchive():Path? {
    val dialog=FileDialog(null as Frame?,"DeutschMeister Vollbackup / Material-ZIP öffnen",FileDialog.LOAD)
    dialog.file="*.zip";dialog.isVisible=true
    return dialog.file?.let{Path.of(dialog.directory,it)}.also{dialog.dispose()}
}
@Composable private fun <T> Choice(label:String, items:List<T>, selected:T, text:(T)->String, onChange:(T)->Unit,enabled:Boolean=true,modifier:Modifier=Modifier) {
    var open by remember{mutableStateOf(false)}
    Box(modifier){OutlinedButton({open=true},enabled=enabled,modifier=Modifier.fillMaxWidth()){Text("$label: ${text(selected)}",maxLines=2)};DropdownMenu(open,{open=false}){items.forEach{item->DropdownMenuItem({open=false;onChange(item)}){Text(text(item))}}}}
}
@Composable private fun App(closeForUpdate:()->Unit) {
    val scope=rememberCoroutineScope()
    val guide=remember{DesktopGuide()}
    LaunchedEffect(Unit){while(true){delay(1000);guide.tick()}}
    DisposableEffect(Unit){onDispose{guide.pause()}}
    var availableUpdate by remember { mutableStateOf<com.deutschmeister.core.UpdateFeed.Release?>(null) }
    var updateBusy by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var enginesOpen by remember{mutableStateOf(false)}
    var previewBusy by remember{mutableStateOf(false)}
    var previewStatus by remember{mutableStateOf("")}
    fun checkUpdate(manual:Boolean) {
        if(updateBusy)return
        updateBusy=true
        scope.launch {
            try {
                val r=runInterruptible(Dispatchers.IO){DesktopUpdate.check()}
                if(r!=null)availableUpdate=r else if(manual)updateMessage="Installiert: "+DesktopUpdate.version+" · Kein neueres Update gefunden."
            } catch(e:CancellationException){throw e} catch(e:Exception){if(manual)updateMessage="Update: ${e.message}"}
            finally {updateBusy=false}
        }
    }
    LaunchedEffect(Unit){checkUpdate(false)}
    LaunchedEffect(Unit){
        withContext(Dispatchers.IO){
            runCatching { com.deutschmeister.core.SharedLibrary.sync(JournalFiles.root.resolve("practice-v3").toFile(),false) }
                .onFailure { System.err.println("Bibliothek: $it") }
        }
    }
    var library by remember { mutableStateOf<BackupLibrary?>(null) };var active by remember{mutableStateOf<List<Track>>(emptyList())}
    var selected by remember{mutableStateOf<Track?>(null)};var loading by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("Android-Vollbackup oder Material-ZIP vom Laptop öffnen.")}
    var allVoices by remember{mutableStateOf<List<String>>(emptyList())};var voice by remember{mutableStateOf(VoiceRotation.saved())}
    val voiceList=remember(allVoices,Listening.revision){allVoices.filterNot(Listening::hidden)}
    fun selectVoice(v:String){
        allVoices=VoiceRotation.options(AzureSpeech.names()+allVoices.filterNot{it.startsWith(ExamVoiceCatalog.PREFIX)||GermanSpeech.online(it)}+ExamVoiceCatalog.available())
        voice=v
        VoiceRotation.save(v)
    }
    var mode by remember{mutableStateOf("Original · Satzdiktat")};val speed=Listening.speed;var repeats by remember{mutableStateOf(3)}
    var pause by remember{mutableStateOf(5)};var between by remember{mutableStateOf(2)};var padding by remember{mutableStateOf(500)};var spell by remember{mutableStateOf(true)}
    var index by remember{mutableStateOf(0)};var rep by remember{mutableStateOf(0)};var show by remember{mutableStateOf(false)};var finished by remember{mutableStateOf(false)}
    var job by remember{mutableStateOf<Job?>(null)};var running by remember{mutableStateOf(false)};var trashOpen by remember{mutableStateOf(false)};var confirmTrash by remember{mutableStateOf(false)}
    var filter by remember{mutableStateOf("")};var onlyActive by remember{mutableStateOf(true)}
    var databaseOpen by remember{mutableStateOf(false)};var trainingOpen by remember{mutableStateOf(true)};var route by remember{mutableStateOf<StudyLevel?>(null)};var listening by remember{mutableStateOf(false)};var levelFilter by remember{mutableStateOf(StudyLevel.ALL)};var labelRevision by remember{mutableStateOf(0)}
    fun matchesLevel(t:Track):Boolean=levelFilter.matches(DesktopState.level(t)) &&
        (levelFilter==StudyLevel.ALL || levelFilter==StudyLevel.BERUF || DesktopState.module(t).let{it==0 || it==(if(listening)2 else 1)})

    fun refresh(prefer:Track?=selected){val rows=library?.tracks.orEmpty().filter{!DesktopState.trashed(it)};active=rows;val eligible=rows.filter{matchesLevel(it)&&(!onlyActive||!DesktopState.excluded(it))};selected=eligible.firstOrNull{it.key==prefer?.key}?:eligible.firstOrNull()}
    var playbackControl by remember{mutableStateOf<Playback.Control?>(null)}
    var playhead by remember{mutableStateOf(0f)}
    var playbackDuration by remember{mutableStateOf(0L)}
    var dragging by remember{mutableStateOf(false)}
    LaunchedEffect(playbackControl,running){while(running){val pos=playbackControl?.snapshot();if(pos!=null&&pos.totalMs>0){playbackDuration=pos.totalMs.toLong();if(!dragging)playhead=pos.fraction};delay(120)}}
    fun stop(){if(mode=="Original · ganzer Track"){playbackControl?.snapshot()?.let{if(it.totalMs>0&&!dragging)playhead=it.fraction};status="Pausiert · Weiter ab aktueller Position."}else status="Pausiert · Satz wird bei Weiter vollständig wiederholt.";job?.cancel();job=null;playbackControl=null;running=false;dragging=false}
    fun reset(){stop();index=0;rep=0;show=false;finished=false;playhead=0f;playbackDuration=0L}
    fun select(t:Track){reset();selected=t;if(t.audioEntry==null)mode="Lehrer · Stimme";else if(listening||t.timing==null)mode="Original · ganzer Track";else mode="Original · Satzdiktat";status="Bereit · ${t.words.size} Wörter"}
    fun chooseLevel(l:StudyLevel){reset();levelFilter=l;val first=active.firstOrNull{matchesLevel(it)&&(!onlyActive||!DesktopState.excluded(it))};if(first!=null)select(first)else{selected=null;status="Keine Tracks dieses Niveaus. Alle Materialien öffnen und Niveau zuordnen."}}
    fun load(path:Path){if(loading)return;reset();loading=true;status="Bibliothek wird gelesen …";scope.launch{try{val l=withContext(Dispatchers.IO){BackupLibrary.open(path).also{runCatching{JournalFiles.restoreLevels(it.tracks)}}};library=l;DesktopState.saveArchive(path);refresh(null);selected?.let{select(it)};status="${active.size} aktive Tracks · Quelle bleibt unverändert."}catch(e:Exception){status="Import fehlgeschlagen: ${e.message}"}finally{loading=false}}}
    fun getVoices(){scope.launch{try{val found=runInterruptible(Dispatchers.IO){WindowsSpeech.voices()};allVoices=VoiceRotation.options(found);status=if(found.isEmpty())"Keine deutsche Stimme gefunden. Bitte DeutschMeister aktualisieren. Originalaudio bleibt verfügbar." else "${found.size} deutsche Stimme(n) gefunden."}catch(e:CancellationException){throw e}catch(e:Exception){allVoices=VoiceRotation.options(AzureSpeech.names());status="Windows-Stimmen: ${e.message}"}}}
    fun skip(){val t=selected?:return;val candidates=active.filter{matchesLevel(it)&&(!onlyActive||!DesktopState.excluded(it))};val pos=candidates.indexOfFirst{it.key==t.key};val next=if(candidates.isEmpty())null else candidates[(pos+1)%candidates.size];if(next==null||next.key==t.key){reset();status="Kein weiterer aktiver Track."}else select(next)}
    val modes=listOf("Original · Satzdiktat","Original · ganzer Track","Lehrer · Stimme")
    val track=selected
    val chunks=remember(track,mode){if(track==null)emptyList()else if(mode==modes[1])listOf(intArrayOf(0,track.words.size))else DictationText.chunks(track.words,0,if(mode==modes[2])900 else 0)}
    val teacherPlan=remember(voice,voiceList,Listening.revision){VoiceRotation.plan(voice,voiceList)}
    var automatic by remember{mutableStateOf(false)}
    fun start(once:Boolean=false){
        val t=selected?:return;val l=library?:return
        if(running||loading||guide.breakLeft>0)return
        if(!matchesLevel(t)){status="Bitte einen Track des ausgewählten Niveaus wählen.";return}
        if(mode!=modes[2]&&t.audioEntry==null){status="Kein Original-Audio. Lehrer-Stimme wählen.";return}
        if(mode==modes[0]&&t.timing==null){status="Keine geprüften/gespeicherten Zeitmarken. Ganzen Track hören oder Lehrer-Stimme verwenden.";return}
        if(mode==modes[2]&&teacherPlan.isEmpty()){status="Deutsche Stimme auswählen.";return}
        if(chunks.isEmpty()){status="Kein Hörtext verfügbar.";return}
        if(finished){index=0;rep=0;show=false;finished=false;playhead=0f}
        val sessionMode=mode;val seekable=sessionMode==modes[1];val sessionSpeed=speed;val sessionRepeats=if(once||(sessionMode==modes[2]&&TeacherAudio.enabled))1 else repeats;val sessionPause=pause;val sessionBetween=between;val sessionPadding=padding
        if(rep>=sessionRepeats){rep=0;playhead=0f}
        running=true
        if(seekable)playbackControl=Playback.Control(playhead)
        job=scope.launch {
            var temp:Path?=null;var speech:Path?=null
            try{
                if(sessionMode!=modes[2]){temp=withContext(Dispatchers.IO){Files.createTempFile("dm-original-",".mp3")};val destination=temp!!;destination.toFile().deleteOnExit();runInterruptible(Dispatchers.IO){l.extractAudio(t,destination)}}
                while(index<chunks.size){
                    val sessionVoice=GermanSpeech.at(teacherPlan,index)
                    val c=chunks[index];val spoken=t.words.copyOfRange(c[0],c[1]).joinToString(" ")
                    val limits=if(sessionMode==modes[0])AudioBounds.segment(t.timing!!,c[0],c[1],t.duration,sessionPadding)else intArrayOf(0,t.duration)
                    if(sessionMode==modes[2]&&!TeacherAudio.enabled){speech=withContext(Dispatchers.IO){Files.createTempFile("dm-voice-",".wav")};val wav=speech!!;wav.toFile().deleteOnExit();status="Stimme wird vorbereitet …";runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(spoken,sessionVoice,wav,sessionSpeed)}}
                    while(rep<sessionRepeats){status="Satz ${index+1}/${chunks.size} · Wiederholung ${rep+1}/$sessionRepeats";if(sessionMode==modes[2]&&TeacherAudio.enabled){
                            TeacherAudio.read(spoken,sessionVoice,sessionSpeed){status="Satz ${index+1}/${chunks.size} · $it"}
                        }else withTimeout(60_000L+((when(sessionMode){modes[0]->(limits[1]-limits[0]).toDouble();modes[1]->t.duration.toDouble();else->spoken.length*200.0})/sessionSpeed).toLong().coerceAtLeast(0L)){Playback.play(if(sessionMode==modes[2])speech!! else temp!!,limits[0],if(sessionMode==modes[0])limits[1] else null,if(sessionMode==modes[2]&&(sessionVoice.startsWith("Piper · ")||AzureSpeech.nativeRate(sessionVoice)))1.0 else sessionSpeed,if(seekable)playbackControl else null)};if(seekable){playhead=1f};rep++;if(rep<sessionRepeats){status="Wiederholung folgt";delay(sessionBetween*1000L);if(seekable){playhead=0f;playbackControl=Playback.Control()}}}
                    speech?.let{Files.deleteIfExists(it)};speech=null
                    if(once || (!automatic && index<chunks.lastIndex)){
                        rep=0;playhead=0f;playbackControl=null;running=false
                        status=if(sessionMode==modes[1])"Track wiederholt" else "Satz ${index+1} · ↻ oder weiter →"
                        return@launch
                    }
                    status="Schreibpause";delay(sessionPause*1000L)
                    if(index==chunks.lastIndex)break
                    index++;rep=0
                }
                DesktopState.done(t);finished=true;show=false;status=if(listening)"Hören abgeschlossen · Hörtext zur Korrektur" else "Diktat abgeschlossen · Hörtext zur Korrektur";running=false
            }catch(e:TimeoutCancellationException){status="Wiedergabe antwortet nicht. Bitte Satz erneut starten.";running=false}catch(e:CancellationException){throw e}catch(e:Exception){status="Wiedergabe: ${e.message}";running=false}finally{runCatching{temp?.let{Files.deleteIfExists(it)}};runCatching{speech?.let{Files.deleteIfExists(it)}}}
        }
    }
    fun playAt(target:Int,once:Boolean=false){
        if(target !in chunks.indices || guide.breakLeft>0 || loading)return
        stop()
        index=target;rep=0;finished=false;playhead=0f
        start(once)
        if(running)guide.resume()
    }
    LaunchedEffect(guide.breakLeft>0){if(guide.breakLeft>0&&running)stop()}
    LaunchedEffect(Unit){getVoices();val last=DesktopState.lastArchive();if(last.isNotEmpty()&&Files.isRegularFile(Path.of(last)))load(Path.of(last))}
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        val dwOnly=!trainingOpen&&!databaseOpen&&levelFilter==StudyLevel.BERUF&&!listening
        var settings by remember{mutableStateOf(false)}
        if(!dwOnly){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically){
                if(!trainingOpen||databaseOpen)StudioBanner(!MaterialTheme.colors.isLight,0,false,Modifier.width(74.dp).height(40.dp))
                Text("DeutschMeister",fontSize=25.sp,color=MaterialTheme.colors.primary,modifier=Modifier.weight(1f))
                if(!trainingOpen && levelFilter!=StudyLevel.ALL) MaterialButton(levelFilter,if(listening)"HOEREN" else "DIKTAT",voice,!running,library?.archive,voiceList)
                if(!trainingOpen)Button({stop();guide.leave();trainingOpen=true}){Text("← Lernbereich")}
                OutlinedButton({settings=true}){Text("⚙ Einstellungen")}
            }
            Divider();Spacer(Modifier.height(8.dp))
        }
        if(settings)AlertDialog(onDismissRequest={settings=false},title={Text("Einstellungen · Windows "+DesktopUpdate.version)},
            text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                DesignSettings()
                Divider()
                OutlinedButton({settings=false;enginesOpen=true},enabled=!running){Text("Audio & Stimmen")}
                OutlinedButton({settings=false;databaseOpen=false;guide.leave();trainingOpen=false;listening=false;chooseLevel(StudyLevel.ALL)}){Text("Audio-Bibliothek")}
                OutlinedButton({settings=false;stop();guide.leave();databaseOpen=true},enabled=!databaseOpen){Text("Meine Datenbank")}
                if(!trainingOpen&&levelFilter==StudyLevel.ALL){
                    Button({settings=false;chooseArchive()?.let{load(it)}},enabled=!loading){Text("Backup / ZIP öffnen")}
                    OutlinedButton({settings=false;trashOpen=true}){Text("Papierkorb")}
                }
                OutlinedButton({settings=false;checkUpdate(true)},enabled=!updateBusy&&!running){Text(if(updateBusy)"Update …" else "Update prüfen")}
            }},confirmButton={TextButton({settings=false}){Text("Fertig")}})
        if(guide.kind!=null){
            Text("Lernplan · ${guide.title} · ${clock(guide.elapsed)} / ${clock(guide.target)}",color=MaterialTheme.colors.secondary,fontSize=18.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({if(guide.running)guide.pause() else guide.resume()},enabled=guide.breakLeft==0L){Text(if(guide.running)"Ⅱ Lernzeit pausieren" else "▶ Lernzeit starten")}
                OutlinedButton({stop();trainingOpen=true;guide.next()},enabled=guide.elapsed>=guide.target&&guide.breakLeft==0L){Text("Fertig – Weiter")}
                listOf("Schwer","Mittel","Einfach").forEachIndexed{i,label->OutlinedButton({guide.rate(i)}){Text(label)}}
                OutlinedButton({stop();guide.leave();trainingOpen=true}){Text("Lernplan verlassen")}
            }
            if(guide.breakLeft>0){Text("15 Minuten Lernpause · noch "+clock(guide.breakLeft));return@Column}
            if(guide.since>=2700)Text("Nach dieser Aufgabe · 15 Minuten Pause")
        }
        if(databaseOpen){Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){JournalPanel(true,active,library?.archive,guide){databaseOpen=false;labelRevision++}}}else if(trainingOpen){Box(Modifier.weight(1f).fillMaxWidth()){TrainingPanel(voiceList,voice,::selectVoice,route,{guide.leave();route=it},guide,active,library?.archive){l,listen->trainingOpen=false;listening=listen;if(listen){if(l==StudyLevel.BERUF){onlyActive=false;filter=""};repeats=1};chooseLevel(l)}}}else Column(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                if(dwOnly){
                    DwPanel(guide,voice,voiceList,::selectVoice){guide.leave();trainingOpen=true}
                    return@Column
                }
                var manage by remember{mutableStateOf(false)}
                if(manage) AlertDialog(onDismissRequest={manage=false},title={Text(track?.title?:"Audio-Bibliothek")},text={
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        if(track!=null){
                            if(levelFilter!=StudyLevel.BERUF){
                            val targets=listOf("Beide Module","Diktat","Hören")
                            Choice("Verschieben",targets,targets[DesktopState.module(track)],{it},{target->
                                DesktopState.setModule(track,targets.indexOf(target))
                                labelRevision++
                                chooseLevel(levelFilter)
                                manage=false
                            },true,Modifier.fillMaxWidth())
                            }
                            Choice("Niveau",StudyLevel.assignments().toList(),DesktopState.level(track),{it.title},{l->
                                DesktopState.setLevel(track,l)
                                labelRevision++
                                chooseLevel(levelFilter)
                                manage=false
                            },true,Modifier.fillMaxWidth())
                            OutlinedButton({manage=false;confirmTrash=true}){Text("Audio löschen · Papierkorb")}
                        }
                        OutlinedButton({manage=false;trashOpen=true}){Text("Papierkorb öffnen")}
                    }
                },confirmButton={TextButton({manage=false}){Text("Schließen")}})
                var trackMenu by remember{mutableStateOf(false)}
                var settingsMenu by remember{mutableStateOf(false)}
                val eligible=remember(active,onlyActive,levelFilter,labelRevision,listening){active.filter{matchesLevel(it)&&(!onlyActive||!DesktopState.excluded(it))}}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedButton({trackMenu=true},modifier=Modifier.weight(1f),enabled=!loading){Text((track?.title?:"Track auswählen")+"  ▾",maxLines=2)}
                    OutlinedButton({manage=true},enabled=!running&&!loading){Text(if(levelFilter==StudyLevel.BERUF)"Löschen / Papierkorb" else "Verschieben / Löschen")}
                    OutlinedButton({settingsMenu=true},enabled=!running){Text(String.format(java.util.Locale.GERMANY,"Tempo %.2f× · Einstellungen ▾",speed))}
                    OutlinedButton({skip()},enabled=track!=null&&!running){Text("Nächster Track →")}
                }
                Text("${levelFilter.shortTitle()} · ${eligible.size} Tracks · "+if(track==null)"" else "${track.words.size} Wörter · ${if(track.timing!=null)"Zeitmarken" else "ohne Zeitmarken"}",color=MaterialTheme.colors.onSurface.copy(alpha=.78f),fontSize=13.sp)
                if(trackMenu)AlertDialog(onDismissRequest={trackMenu=false},title={Text("Track auswählen · ${eligible.size}")},
                    text={Column(Modifier.fillMaxWidth().height(440.dp)){
                        OutlinedTextField(filter,{filter=it},label={Text("Tracks suchen")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(onlyActive,{onlyActive=it});Text("Zu einfache ausblenden")}
                        val filtered=remember(eligible,filter){eligible.filter{it.title.contains(filter,true)}}
                        val listState=androidx.compose.foundation.lazy.rememberLazyListState()
                        Row(Modifier.weight(1f).fillMaxWidth()){
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxHeight(),state=listState){
                                items(filtered.size){i->val t=filtered[i];TextButton({select(t);trackMenu=false},modifier=Modifier.fillMaxWidth()){Text((if(t.key==selected?.key)"▶ " else "")+"[${DesktopState.level(t).shortTitle()}] "+t.title,modifier=Modifier.fillMaxWidth(),color=if(t.key==selected?.key)MaterialTheme.colors.secondary else MaterialTheme.colors.onSurface)};Divider()}
                            }
                            VerticalScrollbar(rememberScrollbarAdapter(listState),Modifier.fillMaxHeight())
                        }
                        if(filtered.isEmpty())Text("Keine passenden Tracks.")
                    }},confirmButton={TextButton({trackMenu=false}){Text("Schließen")}})
                if(settingsMenu)AlertDialog(onDismissRequest={settingsMenu=false},title={Text("Audio-Einstellungen")},text={Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(track!=null&&levelFilter==StudyLevel.ALL){val level=remember(track,labelRevision){DesktopState.level(track)};Choice("Track-Niveau",StudyLevel.assignments().toList(),level,{it.title},{l->DesktopState.setLevel(track,l);labelRevision++;if(!matchesLevel(track))chooseLevel(levelFilter)},!running,Modifier.fillMaxWidth())}
                Choice("Modus",modes,mode,{it},{reset();mode=it},!running,Modifier.fillMaxWidth())
                TeacherButton(!running){if(mode!=modes[2]){reset();mode=modes[2]}}
                if(mode==modes[2])GermanVoicePicker(voice,allVoices,!running,::selectVoice)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Choice("Tempo",(10..40).map{it/20.0},speed,{"${it}×"},{Listening.update(it)},!running,Modifier.weight(1f));Choice("Wiederholung",(1..5).toList(),repeats,{"${it}×"},{repeats=it},!running,Modifier.weight(1f));Choice("Puffer",listOf(200,500,900),padding,{"$it ms"},{padding=it},!running,Modifier.weight(1f))}
                if(!listening)Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Choice("Schreibpause",listOf(3,5,8,10,15,20,30),pause,{"$it s"},{pause=it},!running,Modifier.weight(1f));Choice("Zwischen Wiederholungen",listOf(0,1,2,3,5),between,{"$it s"},{between=it},!running,Modifier.weight(1f))}
                Row(verticalAlignment=Alignment.CenterVertically){Checkbox(spell,{spell=it});Text("Zahlen ausschreiben")}
                if(track!=null){OutlinedButton({val v=!DesktopState.excluded(track);DesktopState.setExcluded(track,v);labelRevision++;if(v)skip()else status="Wieder aktiv.";refresh(selected);settingsMenu=false}){Text(if(DesktopState.excluded(track))"Aktivieren" else "Zu einfach")};OutlinedButton({stop();settingsMenu=false;confirmTrash=true}){Text("Audio löschen · Papierkorb")}}
                }},confirmButton={TextButton({settingsMenu=false}){Text("Fertig")}})
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button({if(running){stop();guide.pause()}else{start();if(running)guide.resume()}},enabled=track!=null&&matchesLevel(track)&&!loading&&guide.breakLeft==0L){Text(if(running)"Ⅱ Pause" else "▶ Start / Weiter")};OutlinedButton({reset();status="Sitzung zurückgesetzt."},enabled=track!=null){Text("Stop")}
                    if(mode!=modes[1])OutlinedButton({playAt(index-1)},enabled=index>0){Text("◀")}
                    OutlinedButton({playAt(index,true)},enabled=track!=null&&chunks.isNotEmpty()){
                        Text(if(mode==modes[1])"↻ Track" else "↻ Noch einmal")
                    }
                    if(mode!=modes[1]){
                        OutlinedButton({playAt(index+1)},enabled=index < chunks.lastIndex){Text("Weiter ▶")}
                        OutlinedButton({automatic=!automatic},enabled=!running){Text(if(automatic)"Auto" else "Manuell")}
                    }
                }
                if(mode==modes[1]&&track!=null){
                    val sourceMs=if(track.duration>0)track.duration.toLong() else (playbackDuration*speed).toLong()
                    fun audioClock(ms:Long)=clock((ms.coerceAtLeast(0)+999)/1000)
                    Text("Audio verbleibend  ${audioClock((sourceMs*(1f-playhead)).toLong())} / ${audioClock(sourceMs)}",fontSize=20.sp,color=MaterialTheme.colors.secondary)
                    Slider(value=playhead,onValueChange={dragging=true;playhead=it.coerceIn(0f,0.999f)},onValueChangeFinished={playbackControl?.seek(playhead);dragging=false;if(!running&&finished){finished=false;index=0;rep=0}},enabled=sourceMs>0,modifier=Modifier.fillMaxWidth())
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Text(audioClock((sourceMs*playhead).toLong()),color=MaterialTheme.colors.onSurface.copy(alpha=.78f),modifier=Modifier.weight(1f));listOf(-10,10).forEach{delta->OutlinedButton({playhead=(playhead+delta*1000f/sourceMs).coerceIn(0f,0.999f);playbackControl?.seek(playhead);if(!running&&finished){finished=false;index=0;rep=0}},enabled=sourceMs>0){Text(if(delta<0)"↶ 10 s" else "10 s ↷")}}}
                }else if(chunks.isNotEmpty()){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Satz ${index+1} / ${chunks.size}")
                        if(chunks.size>1)Slider(index.toFloat(),{value->
                            stop();index=kotlin.math.round(value).toInt().coerceIn(chunks.indices)
                            rep=0;finished=false;status="▶ Start oder ↻ Noch einmal"
                        },valueRange=0f..chunks.lastIndex.toFloat(),steps=chunks.size-2,modifier=Modifier.weight(1f))
                    }
                }
                Text(status,color=MaterialTheme.colors.secondary)
                var digital by remember(track,listening){mutableStateOf(levelFilter!=StudyLevel.ALL)}
                val draftKey=track?.let{(if(listening)"hoeren_" else "diktat_")+it.key}.orEmpty()
                var answer by remember(draftKey){mutableStateOf(if(draftKey.isEmpty())"" else Drafts.read(draftKey))}
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    if(track!=null)TextButton({digital=!digital}){Text(if(digital)"Papiertraining" else "Digital schreiben")}
                    TextButton({show=!show},enabled=track?.words?.isNotEmpty()==true){Text(if(show)"Korrektur verbergen" else "Hörtext / Korrektur anzeigen")}
                }
                val reference=remember(track,spell){track?.let{DictationText.format(it.words,spell,false)}.orEmpty()}
                val editor=rememberReview(draftKey,answer,reference,if(listening)0 else 1)
                if(digital&&track!=null){
                    ReviewField(editor,{answer=it;Drafts.write(draftKey,it)},if(listening)"Eigene Antwort / Notizen" else "Eigene Mitschrift")
                    ReviewStatus(editor)
                    if(track.reviewed&&reference.isNotBlank())Button({show=false;editor.check()},enabled=answer.isNotBlank()){
                        Text(if(listening)"Wortgetreu prüfen" else "Mitschrift prüfen")
                    }
                        if(!running && answer.isNotBlank()){
                            OutlinedButton({Drafts.write(draftKey+"_previous",answer);answer="";Drafts.write(draftKey,"");reset();start()}){Text("↻ Wiederholen")}
                        }
                    Text("${answer.trim().split(Regex("\\s+")).count{it.isNotBlank()}} Wörter · lokal gespeichert",fontSize=12.sp,color=MaterialTheme.colors.onSurface.copy(alpha=.78f))
                }
                if(show&&track!=null){
                    val expected=reference
                    val textScroll=rememberScrollState()
                    Column((if(digital)Modifier.heightIn(max=190.dp) else Modifier.weight(1f)).fillMaxWidth().verticalScroll(textScroll),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        if(!track.reviewed)Text("Ungeprüftes Transkript · keine sichere Bewertung",color=MaterialTheme.colors.secondary)
                        if(digital&&listening&&track.reviewed)AnswerFeedback("Notiere die relevanten Informationen aus dem Hörtext.",expected,answer,0,!running,false,editor=editor)
                        SelectionContainer{Text(expected,fontSize=18.sp,lineHeight=24.sp)}
                    }
                }else if(!digital){Text("Hörtext verborgen · zuerst zuhören und schreiben.",color=MaterialTheme.colors.onSurface.copy(alpha=.78f));Spacer(Modifier.weight(1f))}
        }
        Divider();Text("Gesamttext-Journal v3 · Groq DPAPI · Pocket DE · lokale Bibliothek",color=MaterialTheme.colors.onSurface.copy(alpha=.78f),fontSize=12.sp)
    }
    if(enginesOpen)AlertDialog(onDismissRequest={if(!previewBusy)enginesOpen=false},title={Text("Audio & Stimmen")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(if(NativeAudio.ffmpeg()!=null)"FFmpeg integriert · Tonhöhe bleibt beim Tempo erhalten." else "FFmpeg im Paket fehlt. Bitte DeutschMeister aktualisieren. Ohne FFmpeg ist Tempo 1,00× verfügbar.")
        if(NativeAudio.ffmpeg()==null)OutlinedButton({chooseEngineFile("FFmpeg auswählen","ffmpeg.exe")?.let{p->runCatching{NativeAudio.setFfmpeg(p)}.onSuccess{enginesOpen=false;status="FFmpeg ausgewählt."}.onFailure{enginesOpen=false;updateMessage=it.message}}}){Text("ffmpeg.exe auswählen")}
        Text("Die gewählte Stimme liest Lerntexte und Berufsdiktate. Originalaufnahmen bleiben unverändert.")
        Tempo(!previewBusy&&!running)
        GermanVoicePicker(voice,allVoices,!previewBusy&&!running,::selectVoice)

        OutlinedButton({previewBusy=true;scope.launch{var wav:Path?=null;try{val chosen=VoiceRotation.choose(voice,voiceList);previewStatus=VoiceRotation.display(chosen);val target=withContext(Dispatchers.IO){Files.createTempFile("dm-voice-test-",".wav")};wav=target;runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize("Guten Tag, hier spricht Frau Schneider von der Personalabteilung. Ich rufe wegen Ihres Bewerbungsgesprächs an. Ich freue mich auf Ihren Rückruf.",chosen,target,if(AzureSpeech.nativeRate(chosen))speed else 1.0)};Playback.play(target,0,null,AzureSpeech.playback(chosen,speed))}catch(e:CancellationException){throw e}catch(e:Exception){previewStatus="Audio: ${e.message}"}finally{wav?.let{runCatching{Files.deleteIfExists(it)}};previewBusy=false}}},enabled=!previewBusy&&voiceList.isNotEmpty()){Text(if(previewBusy)"Stimme läuft …" else "Stimme testen")};Text(previewStatus)
        OutlinedButton({val model=chooseEngineFile("Deutsches Piper-Modell auswählen","*.onnx");if(model!=null)runCatching{NativeAudio.registerModel(model)}.onSuccess{enginesOpen=false;getVoices()}.onFailure{enginesOpen=false;updateMessage=it.message}}){Text("Eigene Piper-Stimme hinzufügen")}
    }},confirmButton={TextButton({enginesOpen=false},enabled=!previewBusy){Text("Schließen")}})
    if(availableUpdate!=null){
        val release=availableUpdate!!
        AlertDialog(onDismissRequest={if(!updateBusy)availableUpdate=null},title={Text("Neue Version: ${release.version}")},text={Text(if(updateBusy)"Download und Prüfung laufen …" else "DeutschMeister aktualisieren? Bibliothek und Einstellungen bleiben erhalten. Die Anwendung wird anschließend neu gestartet.")},confirmButton={TextButton(enabled=!updateBusy&&!running&&!loading,onClick={
            updateBusy=true;scope.launch {
                try {val stage=runInterruptible(Dispatchers.IO){DesktopUpdate.prepare(release)};DesktopUpdate.launchInstaller(stage);closeForUpdate()}
                catch(e:CancellationException){throw e}catch(e:Exception){availableUpdate=null;updateMessage="Update fehlgeschlagen: ${e.message}"}finally{updateBusy=false}
            }
        }){Text("Jetzt aktualisieren")}},dismissButton={TextButton({availableUpdate=null},enabled=!updateBusy){Text("Später")}})
    }
    if(updateMessage!=null)AlertDialog(onDismissRequest={updateMessage=null},title={Text("App-Update")},text={Text(updateMessage.orEmpty())},confirmButton={TextButton({updateMessage=null}){Text("OK")}})
    if(confirmTrash)AlertDialog(onDismissRequest={confirmTrash=false},title={Text("Audio entfernen?")},text={Text("Der Track wird aus der aktiven Desktop-Bibliothek entfernt. Die Original-ZIP-Datei bleibt unverändert.")},confirmButton={TextButton({confirmTrash=false;track?.let{DesktopState.setTrash(it,true)};reset();refresh(null);selected?.let{select(it)}}){Text("Entfernen")}},dismissButton={TextButton({confirmTrash=false}){Text("Abbrechen")}})
    if(trashOpen)AlertDialog(onDismissRequest={trashOpen=false},title={Text("Papierkorb · Wiederherstellen")},text={val trashed=library?.tracks.orEmpty().filter{DesktopState.trashed(it)};Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())){if(trashed.isEmpty())Text("Keine entfernten Tracks.");trashed.forEach{t->TextButton({DesktopState.setTrash(t,false);refresh();trashOpen=false}){Text("Wiederherstellen · ${t.title}")}}}},confirmButton={TextButton({trashOpen=false}){Text("Schließen")}})
}
