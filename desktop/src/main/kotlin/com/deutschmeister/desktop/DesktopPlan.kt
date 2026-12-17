package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deutschmeister.app.SharedStudy
import com.deutschmeister.core.StudyLevel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.prefs.Preferences

/** Desktop clock and calendar. Time is counted only in a started, unpaused block. */
internal class DesktopGuide {
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/Study")
    var route by mutableStateOf<StudyLevel?>(null)
        private set
    var kind by mutableStateOf<String?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var target by mutableStateOf(0L)
        private set
    var elapsed by mutableStateOf(0L)
        private set
    var running by mutableStateOf(false)
        private set
    var revision by mutableStateOf(0)
        private set
    var request by mutableStateOf<String?>(null)
        private set
    var breakLeft by mutableStateOf(0L)
        private set
    private var day=LocalDate.now()
    private var last=0L
    private var since=0L
    private var until=0L
    private fun suffix(r:StudyLevel)=if(r==StudyLevel.BERUF)"" else "_${r.name}"
    private fun key(r:StudyLevel,d:LocalDate,k:String)="seconds${suffix(r)}_${d}_$k"
    private fun doneKey(r:StudyLevel,d:LocalDate,k:String)="done${suffix(r)}_${d}_$k"
    private fun dayKey(r:StudyLevel,d:LocalDate)="budget_${r.name}_$d"
    fun anchor(r:StudyLevel):String {val k="anchor"+suffix(r);val today=LocalDate.now().toString();return prefs.get(k,today).also{prefs.put(k,it)}}
    fun budget(r:StudyLevel,d:LocalDate):Int=prefs.getInt(dayKey(r,d),prefs.getInt("budget_default_${r.name}",prefs.getInt("hours"+suffix(r),4)))
    fun blocks(r:StudyLevel,d:LocalDate):Array<Array<String>> = SharedStudy.plan(d.toString(),anchor(r),budget(r,d),r.name)
    fun setBudget(r:StudyLevel,d:LocalDate,minutes:Int){require(minutes in 30..720);if(r==route&&kind!=null)return;prefs.putInt(dayKey(r,d),minutes);prefs.putInt("budget_default_${r.name}",minutes);revision++}
    fun seconds(r:StudyLevel,d:LocalDate,k:String):Long = if(r==route&&d==day&&k==kind)elapsed else prefs.getLong(key(r,d,k),0)
    fun complete(r:StudyLevel,d:LocalDate,b:Array<String>):Boolean=prefs.getBoolean(doneKey(r,d,b[0]),false)||seconds(r,d,b[0])>=b[2].toLong()*60
    fun total(r:StudyLevel,d:LocalDate):Long=blocks(r,d).sumOf{seconds(r,d,it[0])}
    fun hasProgress(r:StudyLevel):Boolean=blocks(r,LocalDate.now()).any{seconds(r,LocalDate.now(),it[0])>0||complete(r,LocalDate.now(),it)}
    private fun save(){val r=route?:return;val k=kind?:return;prefs.putLong(key(r,day,k),elapsed);prefs.putLong("since_${r.name}_$day",since);prefs.putLong("break_${r.name}_$day",until);revision++}
    fun start(r:StudyLevel,b:Array<String>?=null){
        pause();val today=LocalDate.now();val next=b?:blocks(r,today).firstOrNull{!complete(r,today,it)}?:return
        route=r;day=today;kind=next[0];title=next[1];target=next[2].toLong()*60;elapsed=prefs.getLong(key(r,day,next[0]),0)
        // Freeze today's budget once learning starts, even if another day's profile is edited.
        prefs.putInt(dayKey(r,day),budget(r,day));since=prefs.getLong("since_${r.name}_$day",0);until=prefs.getLong("break_${r.name}_$day",0)
        breakLeft=((until-System.currentTimeMillis()+999)/1000).coerceAtLeast(0);if(breakLeft==0L&&until>0){since=0;until=0};request=kind;save()
    }
    fun consume(){request=null}
    fun resume(){if(kind==null||breakLeft>0||elapsed>=target)return;last=System.nanoTime();running=true}
    fun pause(){if(running){tick();running=false};save()}
    fun leave(){pause();route=null;kind=null;request=null;breakLeft=0}
    fun tick(){
        if(kind==null)return
        if(until>0){breakLeft=((until-System.currentTimeMillis()+999)/1000).coerceAtLeast(0);if(breakLeft==0L){until=0;since=0;save()}}
        if(!running)return
        if(day!=LocalDate.now()){running=false;save();return}
        val now=System.nanoTime();val delta=((now-last)/1_000_000_000L).coerceAtLeast(0);if(delta==0L)return;last+=delta*1_000_000_000L
        // A sleeping laptop is not learning time.
        if(delta>5){running=false;save();return}
        val credit=minOf(delta,(target-elapsed).coerceAtLeast(0));elapsed+=credit;since+=credit
        if(since>=45*60){until=System.currentTimeMillis()+10*60*1000L;breakLeft=600;running=false;save()}
        else if(elapsed>=target){running=false;save()}else if(elapsed%5L==0L)save()
    }
    fun next(){val r=route?:return;val k=kind?:return;if(elapsed<target||breakLeft>0)return;pause();prefs.putBoolean(doneKey(r,day,k),true);val next=blocks(r,day).firstOrNull{!complete(r,day,it)};if(next==null){leave()}else start(r,next)}
    fun rate(value:Int){val r=route?:return;val k=kind?:return;prefs.putInt("grade_${r.name}_${day}_$k",value)}
}
internal fun clock(s:Long)=String.format(Locale.ROOT,"%02d:%02d",s/60,s%60)

@Composable internal fun DesktopPlanPanel(route:StudyLevel,guide:DesktopGuide){
    var day by remember(route){mutableStateOf(LocalDate.now())};var month by remember(route){mutableStateOf(YearMonth.now())}
    val revision=guide.revision
    val rows=remember(day,route,revision){guide.blocks(route,day)}
    val target=rows.sumOf{it[2].toInt()}
    var custom by remember(day,route,revision){mutableStateOf(target.toString())}
    val today=LocalDate.now();val active=guide.route==route&&guide.kind!=null
    val canChange=day==today&&!active&&!guide.hasProgress(route)
    Text("Lernplan · Kalender & tägliches Training",fontSize=24.sp)
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){OutlinedButton({month=month.minusMonths(1)}){Text("◀")};Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.GERMANY)),modifier=Modifier.weight(1f),fontSize=20.sp);OutlinedButton({month=month.plusMonths(1)}){Text("▶")};OutlinedButton({day=today;month=YearMonth.from(today)}){Text("Heute")}}
    Row(Modifier.fillMaxWidth()){listOf("Mo","Di","Mi","Do","Fr","Sa","So").forEach{Text(it,modifier=Modifier.weight(1f))}}
    val first=month.atDay(1);val offset=first.dayOfWeek.value-1;val count=(offset+month.lengthOfMonth()+6)/7
    repeat(count){week->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        repeat(7){col->val n=week*7+col-offset+1;if(n !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f))else{
            val d=month.atDay(n);val has=guide.total(route,d)>0;val done=guide.blocks(route,d).all{guide.complete(route,d,it)}
            val bg=if(d==day)Color(0xFF70552D) else if(done)Color(0xFF24694F) else if(has)Color(0xFF245B80) else Color(0xFF29394B)
            Button({day=d},modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(backgroundColor=bg,contentColor=Color.White)){Text(n.toString())}
        }}
    }}
    Text(day.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy",Locale.GERMANY)),fontSize=20.sp)
    val actual=guide.total(route,day);val completed=rows.count{guide.complete(route,day,it)}
    Text("${actual/60} min ${actual%60} s / ${target} min · $completed / ${rows.size} Lernblöcke")
    LinearProgressIndicator((actual.toFloat()/(target*60)).coerceIn(0f,1f),modifier=Modifier.fillMaxWidth())
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        listOf(4,5,6,8).forEach{h->OutlinedButton({guide.setBudget(route,day,h*60)},enabled=canChange){Text("$h Std.")}}
        OutlinedTextField(custom,{custom=it.filter{c->c.isDigit()}.take(3)},label={Text("Eigene Minuten (30–720)")},enabled=canChange,singleLine=true,modifier=Modifier.weight(1f))
        Button({custom.toIntOrNull()?.let{guide.setBudget(route,day,it)}},enabled=canChange&&(custom.toIntOrNull()?:0) in 30..720){Text("Speichern")}
    }
    Text("Gesamte Lernzeit ohne Pausen · Aufgaben automatisch verteilt. Nach Beginn bleibt das Tagesziel unverändert.")
    if(day==today)Button({guide.start(route)},enabled=completed<rows.size,modifier=Modifier.fillMaxWidth()){Text(if(guide.hasProgress(route))"▶ Weiterlernen" else "▶ Lernen starten")}
    Text("Tagesprogramm",fontSize=20.sp)
    rows.forEach{b->val done=guide.complete(route,day,b);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Text((if(done)"✓ " else "")+b[1]+" · ${clock(guide.seconds(route,day,b[0]))} / ${b[2]} min",modifier=Modifier.weight(1f))
        if(day==today)OutlinedButton({guide.start(route,b)},enabled=!done){Text("▶ Üben")}
    };Text(b[3],fontSize=13.sp,color=Color.LightGray)}
    val weekly=(0..6).sumOf{guide.total(route,today.minusDays(it.toLong()))}
    Text("Letzte 7 Tage: ${weekly/60} min gemessene Lernzeit",fontSize=18.sp)
}
