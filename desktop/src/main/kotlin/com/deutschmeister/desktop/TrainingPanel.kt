package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.nio.file.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutschmeister.app.SharedStudy
import com.deutschmeister.core.StudyLevel
import com.deutschmeister.core.DictationText
import kotlinx.coroutines.*
import java.nio.file.Files
import java.time.LocalDate
import java.util.concurrent.ThreadLocalRandom
import java.util.prefs.Preferences

private val studyPrefs=Preferences.userRoot().node("DeutschMeister/Desktop/Study")
private data class Lesson(val id:String,val title:String)
private val lessons=listOf(Lesson("PARAPHRASE","B1–B2 · Umformulierungen"),Lesson("PROFESSIONAL","B2 Beruf · Synonyme"),Lesson("WORDS","Wortschatz"),Lesson("GRAMMAR","Grammatik"),Lesson("SENTENCE","Satzbau"),Lesson("FORUM","Forumsbeitrag"),Lesson("COMPLAINT","Beschwerde"),Lesson("PRESENT","Präsentation"),Lesson("NOTES","Telefonnotizen"),Lesson("NAME","Namen buchstabieren"),Lesson("PHONE","Telefonnummern"))
@Composable internal fun TrainingPanel(voices:List<String>,voice:String,setVoice:(String)->Unit,category:StudyLevel?,setCategory:(StudyLevel?)->Unit,guide:DesktopGuide,tracks:List<Track>,archive:Path?,openAudio:(StudyLevel,Boolean)->Unit){
    var module by remember(category){mutableStateOf("")}
    val route=category?:StudyLevel.BERUF
    val accent=androidx.compose.ui.graphics.Color(route.accent())
    fun open(id:String){if(id=="DIKTAT"||id=="DTB"||id=="HOEREN")openAudio(route,id!="DIKTAT")else module=id}
    LaunchedEffect(guide.request,category){val id=guide.request;if(id!=null&&category==guide.route){guide.consume();open(id)}}
    if(route==StudyLevel.BERUF&&module.startsWith("WEEK")){
        WeekPanel(module,voice,voices,tracks,archive){module="PLAN"}
        return
    }
    val focusLesson=category!=null&&module.isNotEmpty()&&module!="PLAN"&&(module=="KI_SATZ"||route.supports(module))
    val pageScroll=rememberScrollState()
    Column(Modifier.fillMaxSize().padding(8.dp).then(if(focusLesson)Modifier else Modifier.verticalScroll(pageScroll)),verticalArrangement=Arrangement.spacedBy(if(focusLesson)4.dp else 10.dp)){
        if(category==null&&(module=="JOURNAL"||module=="LIBRARY")){
            JournalPanel(module=="LIBRARY",tracks,archive,guide){module=""}
        }else if(category==null){
            Text("Willkommen! Wähle deinen Lernbereich.",fontSize=24.sp)
            StudyLevel.categories().forEach{l->Button({setCategory(l)},colors=ButtonDefaults.buttonColors(backgroundColor=androidx.compose.ui.graphics.Color(l.accent()),contentColor=androidx.compose.ui.graphics.Color.White),modifier=Modifier.fillMaxWidth().height(78.dp)){Text(l.title,fontSize=21.sp)}}
            Button({module="JOURNAL"},colors=ButtonDefaults.buttonColors(backgroundColor=Color(0xFF9A5C32),contentColor=Color.White),modifier=Modifier.fillMaxWidth().height(78.dp)){Text("Mein Lerntagebuch · KI-Sprachtrainer",fontSize=21.sp)}
            Button({module="LIBRARY"},colors=ButtonDefaults.buttonColors(backgroundColor=Color(0xFF385D68),contentColor=Color.White),modifier=Modifier.fillMaxWidth().height(60.dp)){Text("Meine Datenbank · Bestand / KI / Backup",fontSize=19.sp)}
        }else{
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedButton({guide.leave();if(module.isNotEmpty())module="" else setCategory(null)}){Text(if(module.isNotEmpty())"← Lernbereich" else "← Start")}
                MaterialButton(route,if(module=="PLAN")"" else module,voice,archive=archive,voices=voices)
                Text(category.title,fontSize=if(focusLesson)16.sp else 24.sp,modifier=Modifier.weight(1f))

            }
            if(module.isNotEmpty()){

                if(route==StudyLevel.BERUF&&module=="WORDS"){
                    var review by remember{mutableStateOf(false)}
                    OutlinedButton({review=!review}){Text(if(review)"← Wortschatz" else "DW · Wörter & Sätze wiederholen")}
                    if(review){
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){DwReview()}
                        return@Column
                    }
                }
                key(category,module){if(module=="PLAN"){
                    if(route==StudyLevel.BERUF) OutlinedButton({module="WEEK"}){Text("Hörtexte & Dialoge · Fragen / TELC")}
                    DesktopPlanPanel(route,guide)
                }else if(module=="KI_SATZ")LevelSentencePanel(route,voice,voices,setVoice,Modifier.weight(1f)) else if(!route.supports(module))Text("Für diesen Lernbereich sind noch keine geprüften Materialien vorhanden. Andere Niveaus werden nicht beigemischt.")
                else LessonPanel(module,voice,voices,route,guide,setVoice,Modifier.weight(1f))}
            }else{
                val hasProgress=guide.hasProgress(route)
                Button({module="PLAN"},colors=ButtonDefaults.buttonColors(backgroundColor=accent,contentColor=androidx.compose.ui.graphics.Color.White),modifier=Modifier.fillMaxWidth()){Text(if(hasProgress)"▶ Lernplan fortsetzen" else "▶ Lernplan starten")}
                DailyProgress(route,LocalDate.now(),guide)
                DailyProgress(route,LocalDate.now().minusDays(1),guide)
                Text("Hören & Sprechen",fontSize=20.sp)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button({openAudio(category,false)},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(backgroundColor=androidx.compose.ui.graphics.Color(StudyLevel.moduleAccent("DIKTAT")),contentColor=androidx.compose.ui.graphics.Color.White)){Text("Diktat")}
                    Button({openAudio(category,true)},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(backgroundColor=androidx.compose.ui.graphics.Color(StudyLevel.moduleAccent("HOEREN")),contentColor=androidx.compose.ui.graphics.Color.White)){Text("Hören")}
                }
                listOf(listOf("NAME","PHONE","NOTES","PRESENT"),listOf("WORDS","GRAMMAR","SENTENCE",if(route==StudyLevel.BERUF)"PROFESSIONAL" else "PARAPHRASE","FORUM","COMPLAINT")).forEachIndexed{section,ids->
                    if(section==1)Text("Sprache & Schreiben",fontSize=20.sp)
                    ids.chunked(2).forEach{pair->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){pair.forEach{id->val lesson=lessons.first{it.id==id};val color=androidx.compose.ui.graphics.Color(StudyLevel.moduleAccent(id));Button({open(id)},colors=ButtonDefaults.buttonColors(backgroundColor=color,contentColor=androidx.compose.ui.graphics.Color.White),modifier=Modifier.weight(1f)){Text((if(id=="PARAPHRASE"||id=="PROFESSIONAL")"Synonyme & Umformulierungen" else lesson.title)+(if(route.supports(id))"" else " · folgt"))}};if(pair.size==1)Spacer(Modifier.weight(1f))}}
                }
                OutlinedButton({open("KI_SATZ")}){Text("Geprüfte KI-Sätze · Diktat / Nachschreiben")};if(route==StudyLevel.BERUF){OutlinedButton({openAudio(route,true)}){Text("Prüfung · Hörmaterialien")}}
            }
        }
    }
}
@Composable private fun LessonPanel(module:String,voice:String,voices:List<String>,route:StudyLevel,guide:DesktopGuide,setVoice:(String)->Unit,modifier:Modifier){
    val scope=rememberCoroutineScope();val writing=module in listOf("FORUM","COMPLAINT","PRESENT");val para=module in listOf("PARAPHRASE","PROFESSIONAL");val phone=module in listOf("NOTES","NAME","PHONE")
    val baseRows:Array<Array<String>> = remember(module,route){when{writing->SharedStudy.writing(listOf("FORUM","COMPLAINT","PRESENT").indexOf(module));para->SharedStudy.paraphrases(module=="PROFESSIONAL");phone->emptyArray();else->SharedStudy.cards(listOf("WORDS","GRAMMAR","SENTENCE").indexOf(module),route.name)}}
    var ownRevision by remember{mutableStateOf(0)};var ownOpen by remember{mutableStateOf(false)};var taskMenu by remember{mutableStateOf(false)};var taskSearch by remember{mutableStateOf("")}
    val rows:Array<Array<String>> = remember(module,route,ownRevision){if(phone)baseRows else runCatching{SharedStudy.withPersonal(baseRows,JournalFiles.store.exercises(route.name,module),module)}.getOrDefault(baseRows)}
    var audioSettings by remember{mutableStateOf(false)}

    val indexKey=if(route==StudyLevel.BERUF)"index_$module" else "index_${route.name}_$module"
    var index by remember{mutableStateOf(studyPrefs.getInt(indexKey,0).coerceIn(0,(rows.size-1).coerceAtLeast(0)))}
    val phoneMode=when(module){"NAME"->1;"PHONE"->2;else->0}
    fun generateExercise():Array<Array<String>> {
        val random=ThreadLocalRandom.current()
        return SharedStudy.phone(phoneMode,random.nextLong(),random.nextInt(30))
    }
    var exerciseNumber by remember { mutableStateOf(1) }
    var phoneRows by remember { mutableStateOf(if(phone)generateExercise() else emptyArray<Array<String>>()) }
    var reveal by remember{mutableStateOf(false)};var translation by remember{mutableStateOf(false)};val draftKey="draft_"+route.name+"_"+module
    fun draftId(i:Int)=if(i<baseRows.size)draftKey+"_"+i else draftKey+"_"+com.deutschmeister.core.JournalStore.hash(rows[i].joinToString("|"))
    var typed by remember{mutableStateOf(if(phone)"" else Drafts.read(draftId(index)))};var job by remember{mutableStateOf<Job?>(null)};var busy by remember{mutableStateOf(false)};var generation by remember{mutableStateOf(0)};var status by remember{mutableStateOf("")};var repeats by remember{mutableStateOf(if(phone)1 else 2)};val speed=Listening.speed;var step by remember{mutableStateOf(0)}
    val row=if(phone)phoneRows[0] else rows[index.coerceIn(0,rows.lastIndex)]
    val canListen=row.size>1
    val plan=remember(voice,voices,Listening.revision){VoiceRotation.plan(voice,voices)}
    val firstSentence=if(phone)exerciseNumber-1 else if(writing)0 else index
    val sessionVoice=GermanSpeech.at(plan,firstSentence)
    val chosenExam=remember(phone,sessionVoice){
        if(phone&&sessionVoice.startsWith(ExamVoiceCatalog.PREFIX))
            ExamVoiceCatalog.list().firstOrNull{ExamVoiceCatalog.key(it)==sessionVoice} else null
    }
    val audioReady=sessionVoice.isNotBlank()
    val spoken=when{phone->phoneRows.drop(1).map{it[0]};writing->listOf(row[2]);para->listOf(row[1]);else->listOf(row[1])}
    fun stop(){generation++;job?.cancel();job=null;busy=false;if(guide.kind==module)guide.pause()}
    LaunchedEffect(guide.breakLeft>0){if(guide.breakLeft>0)stop()}
    fun next(delta:Int){
        stop()
        if(phone){
            val answerColumn=if(module=="NAME")1 else 2
            var candidate=generateExercise()
            for(attempt in 1..10){
                if(candidate[0][answerColumn]!=phoneRows[0][answerColumn])break
                candidate=generateExercise()
            }
            phoneRows=candidate
            exerciseNumber++
        }else{
            index=(index+delta).coerceIn(0,rows.lastIndex)
            studyPrefs.putInt(indexKey,index)
        }
        reveal=false
        translation=false
        typed=if(phone)"" else Drafts.read(draftId(index))
        step=0
        status=""
    }
    fun jump(i:Int){next(i-index)}
    LaunchedEffect(ownRevision){if(ownRevision>0&&!phone){jump(rows.lastIndex);status="Eigene Aufgabe gespeichert"}}
    val rawParts=remember(row,phoneRows){if(writing){VoiceRotation.dialogueParts(row[2])?:run{val words=row[2].trim().split(Regex("\\s+")).toTypedArray();DictationText.chunks(words,0,900).map{words.copyOfRange(it[0],it[1]).joinToString(" ")}}}else spoken}
    val parts=remember(rawParts,plan){
        if(phone||plan.size<2)rawParts else rawParts.flatMap{VoiceRotation.sentences(VoiceRotation.spoken(it))}
    }
    LaunchedEffect(parts){if(parts.isNotEmpty())step=step.coerceIn(parts.indices)}
    fun play(all:Boolean,once:Boolean=false){val readAll=all||(!writing&&!phone&&parts.size>1);val count=if(once)1 else repeats;if(!canListen||busy||!audioReady||guide.breakLeft>0)return;if(guide.kind==module)guide.resume();busy=true;val token=++generation;job=scope.launch{try{
        if(phone){val wav=withContext(Dispatchers.IO){Files.createTempFile("dm-phone-exercise-",".wav")};try{status="Übung wird vorbereitet · danach ohne Unterbrechungen";runInterruptible(Dispatchers.IO){val report:(Int,Int)->Unit={i,n->scope.launch{if(generation==token&&busy)status="Audio vorbereiten · $i/$n"}};if(chosenExam!=null)ExamVoiceCatalog.render(chosenExam,phoneRows,wav)else SpeechSequence.render(phoneRows,sessionVoice,speed,wav,report)};repeat(count){i->status="Wiedergabe ${i+1}/$count · ${chosenExam?.label?:sessionVoice}";withTimeout(180000){Playback.play(wav,0,null,if(chosenExam==null&&sessionVoice.startsWith("Piper · "))1.0 else AzureSpeech.playback(sessionVoice,speed))};if(i+1<count)delay(1200)}}finally{runCatching{Files.deleteIfExists(wav)}}
        }else if(TeacherAudio.enabled){
            val roles=VoiceRotation.sentenceVoices(parts,voice,voices,firstSentence)
            for(i in parts.indices){
                if((!readAll&&i!=step)||parts[i].isBlank())continue
                if(all)step=i
                TeacherAudio.read(VoiceRotation.spoken(parts[i]),roles[i],speed){status="Satz ${i+1} · $it"}
                if(all&&i<parts.lastIndex)delay(3000)
            }
        }else{val chosen=if(readAll)parts else listOf(parts[step.coerceIn(0,parts.lastIndex)]);val roleVoices=VoiceRotation.sentenceVoices(parts,voice,voices,firstSentence);val prepared=mutableListOf<Pair<Path,String>>();try{for((i,text) in chosen.withIndex()){if(text.isNotBlank()){val wav=withContext(Dispatchers.IO){Files.createTempFile("dm-training-",".wav")};val v=roleVoices[if(readAll)i else step.coerceIn(0,roleVoices.lastIndex)];prepared.add(wav to v);status="Audio vorbereiten · ${i+1}/${chosen.size}";runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(VoiceRotation.spoken(text),v,wav,speed)}}};for((i,pair) in prepared.withIndex()){ensureActive();if(all)step=i;repeat(count){rr->status="Wiedergabe ${i+1}/${prepared.size} · ${rr+1}";withTimeout(180000){Playback.play(pair.first,0,null,if(pair.second.startsWith("Piper · "))1.0 else AzureSpeech.playback(pair.second,speed))};if(rr+1<count)delay(1500)};if(all&&i+1<prepared.size)delay(3000)}}finally{prepared.forEach{runCatching{Files.deleteIfExists(it.first)}}}}
        status="Fertig · Lösung anzeigen, wenn du bereit bist."
    }catch(e:CancellationException){throw e}catch(e:Exception){status="Audio: ${e.message}"}finally{if(generation==token)busy=false}}}

    // Wait for recomposition so playback uses the new exercise and its selected voice.
    LaunchedEffect(exerciseNumber){
        if(phone && exerciseNumber>1){
            when {
                guide.breakLeft>0 -> status="Pause aktiv · danach auf Hören klicken."
                !audioReady -> status="Bitte unter Einstellungen eine deutsche Stimme auswählen."
                else -> play(false)
            }
        }
    }

    var studio by remember{mutableStateOf(false)}
    if(writing&&studio){
        key(row[2]){StudioPanel(module,lessons.first{it.id==module}.title+" · "+row[0],row[2],guide,voice,voices,setVoice,modifier.fillMaxWidth()){studio=false}}
        return
    }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
    Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Text(lessons.first{it.id==module}.title,fontSize=21.sp,modifier=Modifier.weight(1f))
        if(phone)Text("Aufgabe $exerciseNumber",color=MaterialTheme.colors.secondary)
        if(!phone){TextButton({taskMenu=true},enabled=!busy){Text("${index+1} / ${rows.size} ▾")};TextButton({ownOpen=true},enabled=!busy){Text("+ Eigene Aufgabe")}}
        if(canListen)OutlinedButton({audioSettings=true}){Text(String.format(java.util.Locale.GERMANY,"Tempo %.2f× · Stimme ▾",speed))}
        if(!phone)OutlinedButton({next(-1)},enabled=index>0){Text("←")}
        Button({next(1)},enabled=phone||index<rows.lastIndex){Text(if(phone)"Neue Aufgabe" else "Weiter →")}
    }
    if(!phone){
        if(ownOpen)OwnExerciseDialog(route,module,{ownOpen=false},{ownOpen=false;ownRevision++})
        if(taskMenu)AlertDialog(onDismissRequest={taskMenu=false},title={Text("Aufgaben auswählen")},text={Column(Modifier.height(390.dp)){
            OutlinedTextField(taskSearch,{taskSearch=it},label={Text("Thema / Satz suchen")},singleLine=true,modifier=Modifier.fillMaxWidth())
            val found=remember(rows,taskSearch){rows.indices.filter{rows[it][0].contains(taskSearch,true)||(writing&&rows[it][1].contains(taskSearch,true))}}
            val listState=androidx.compose.foundation.lazy.rememberLazyListState()
            Row(Modifier.weight(1f)){LazyColumn(Modifier.weight(1f),state=listState){items(found){i->TextButton({jump(i);taskMenu=false},modifier=Modifier.fillMaxWidth()){Text((if(i>=baseRows.size)"Eigene · " else "")+"${i+1}. "+(if(writing)rows[i][1] else rows[i][0]),modifier=Modifier.fillMaxWidth())};Divider()}};androidx.compose.foundation.VerticalScrollbar(androidx.compose.foundation.rememberScrollbarAdapter(listState),Modifier.fillMaxHeight())}
        }},confirmButton={TextButton({taskMenu=false}){Text("Schließen")}})
    }
    if(writing){
        Button({stop();studio=true},modifier=Modifier.fillMaxWidth()){Text("Satz für Satz · Mit Lehrer üben")}
        Column(Modifier.heightIn(max=104.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(row[0],fontSize=18.sp);Text(row[1],fontSize=14.sp)
        }
    }else if(para)Text("Höre den Satz, schreibe ihn und formuliere ihn um.",fontSize=15.sp)
    else if(phone)Text(when(module){
        "NAME" -> "Höre zu und schreibe den buchstabierten Namen."
        "PHONE" -> "Höre zu und notiere die Telefonnummer."
        else -> "Notiere Name, Telefonnummer und Gesprächsinformationen."
    },fontSize=15.sp)
    else Column(Modifier.heightIn(max=120.dp).verticalScroll(rememberScrollState())){
        Text(row[0],fontSize=20.sp)
        if(module=="WORDS"&&row.size>1)Text(row[1].substringBefore(". "),color=MaterialTheme.colors.primary)
    }
    if(module=="WORDS")WordExamples(row[0])
    if(audioSettings&&canListen)AlertDialog(onDismissRequest={audioSettings=false},title={Text("Audio & Stimmen")},text={
        Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
    GermanVoicePicker(voice,voices,!busy,setVoice)
    Tempo(!busy,teacherAvailable=!phone)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton({repeats=if(repeats>=5)1 else repeats+1},enabled=!busy){Text("$repeats×")}

    }
        }
    },confirmButton={TextButton({audioSettings=false}){Text("Schließen")}})
    if(canListen)Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Button({play(false)},enabled=!busy&&audioReady&&guide.breakLeft==0L){Text(if(writing)"Satz hören" else "▶ Hören")}
        if(writing)OutlinedButton({play(true)},enabled=!busy&&audioReady&&guide.breakLeft==0L){Text("Alle Sätze")}
        OutlinedButton({stop();play(false,true)},enabled=audioReady&&guide.breakLeft==0L){Text("↻ Noch einmal")}
        OutlinedButton({stop()},enabled=busy){Text("Stop")}
    }
    if(canListen&&writing)Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        if(writing){OutlinedButton({stop();step=(step-1).coerceAtLeast(0)},enabled=step>0){Text("← Satz")};Text("${step+1}/${parts.size}")
            if(parts.size>1)Slider(step.toFloat(),{stop();step=kotlin.math.round(it).toInt().coerceIn(parts.indices)},valueRange=0f..parts.lastIndex.toFloat(),steps=parts.size-2,modifier=Modifier.weight(1f))
            OutlinedButton({stop();step=(step+1).coerceAtMost(parts.lastIndex)},enabled=step<parts.lastIndex){Text("Satz →")}}
    }
    if(canListen&&!audioReady)Text("Keine deutsche Stimme verfügbar · schriftliches Training möglich.",fontSize=13.sp)
    if(status.isNotBlank())Text(status,color=MaterialTheme.colors.secondary,fontSize=13.sp,maxLines=2)
    val answerTask=when{phone->lessons.first{it.id==module}.title;writing->row[1];para->"Formuliere um: "+row[0];else->row[0]}
    val answerReference=when{module=="NAME"->row[1];module=="PHONE"->row[2];module=="NOTES"->row.drop(1).joinToString("\n");writing->row[2];else->row[1]}
    val comparisonMode=when(module){"NAME"->2;"PHONE"->3;else->0}
    val editor=rememberReview(if(phone)exerciseNumber else draftId(index),typed,answerReference,comparisonMode)
    ReviewField(editor,{typed=it;if(!phone)Drafts.write(draftId(index),it)},"Eigene Antwort / Notizen",
        if(module=="NAME"||module=="PHONE")Modifier.widthIn(max=400.dp).fillMaxWidth() else Modifier.fillMaxWidth())
    ReviewStatus(editor)
    AnswerFeedback(answerTask,answerReference,typed,comparisonMode,!busy,compact=true,editor=editor,onRetry={
        if(!phone){Drafts.write(draftId(index)+"_previous",typed);Drafts.write(draftId(index),"")}
        typed="";reveal=false;translation=false;step=0
        if(writing||para||phone)play(writing)
    },moreActions={
        OutlinedButton({reveal=!reveal}){Text(if(reveal)"Lösung verbergen" else "Lösung anzeigen")}
    },details={
    if(reveal)SelectionContainer{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){val state=when(module){"NAME"->com.deutschmeister.core.ExerciseFeedback.phone(typed,answerReference,false);"PHONE"->com.deutschmeister.core.ExerciseFeedback.phone(typed,answerReference,true);else->com.deutschmeister.core.ExerciseFeedback.compare(typed,answerReference,false)};Text(com.deutschmeister.core.ExerciseFeedback.label(state),color=feedbackColor(state));when{writing->parts.forEachIndexed{i,s->Text("${i+1}. $s",fontSize=18.sp)};para->{Text("B2: ${row[1]}",fontSize=19.sp);Text("Vergleich: ${row[0]}");Text(row[3]);OutlinedButton({translation=!translation}){Text("Rumänische Bedeutung")};if(translation)Text("${row[2]}\n${row[4]}")};phone->{if(module!="PHONE")Text("Name: ${row[1]}");if(module!="NAME")Text("Telefon: ${row[2]}");if(module=="NOTES")Text("${row[3]}\n${row[4]}\n${row[5]}");Text(row[0])};else->{Text(row[1],fontSize=18.sp);Text(row[2])}}}}
    })
    }
    DisposableEffect(Unit){onDispose{job?.cancel()}}
}
