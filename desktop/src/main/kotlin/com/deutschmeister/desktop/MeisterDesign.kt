package com.deutschmeister.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.deutschmeister.core.*
import java.io.File
import java.time.*
import java.util.prefs.Preferences
import kotlinx.coroutines.*

internal object MeisterDesign {
    val home=File(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister")
    val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/Study")
    var mode by mutableStateOf(SentenceStudio.readTheme(home))
    var name by mutableStateOf(prefs.get("displayName",""))
}

@Composable internal fun MeisterTheme(content:@Composable ()->Unit){
    val night=when(MeisterDesign.mode){0->false;1->true;else->isSystemInDarkTheme()}
    val ink=if(night)Color(0xfff0e5cf) else Color(0xff143b40)
    val bg=if(night)Color(0xff101f2d) else Color(0xfff5ecd9)
    val surface=if(night)Color(0xff192e40) else Color(0xfffff8ec)
    val colors=(if(night)darkColors() else lightColors()).copy(
        primary=if(night)Color(0xff9dddc4) else Color(0xff116b62),
        secondary=if(night)Color(0xffffc76b) else Color(0xff894c15),
        onPrimary=bg,background=bg,surface=surface,onSurface=ink,onBackground=ink,
        error=if(night)Color(0xffff9a88) else Color(0xffad3229))
    MaterialTheme(colors=colors,shapes=Shapes(RoundedCornerShape(12.dp),RoundedCornerShape(18.dp),RoundedCornerShape(24.dp)),content=content)
}

@Composable internal fun DesignSettings(){
    var failed by remember{mutableStateOf(false)}
    Text("Design",color=MaterialTheme.colors.secondary)
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        SentenceStudio.THEMES.forEachIndexed{i,title->
            OutlinedButton({
                failed=!SentenceStudio.saveTheme(MeisterDesign.home,i)
                if(!failed)MeisterDesign.mode=i
            }){Text((if(MeisterDesign.mode==i)"✓ " else "")+title)}
        }
    }
    if(failed)Text("Design konnte nicht gespeichert werden.",color=MaterialTheme.colors.error)
    OutlinedTextField(MeisterDesign.name,{MeisterDesign.name=it.take(32);MeisterDesign.prefs.put("displayName",MeisterDesign.name)},
        singleLine=true,label={Text("Dein Vorname (optional)")})
}

@Composable internal fun MeisterHome(open:(StudyLevel)->Unit){
    val prefs=MeisterDesign.prefs
    val levels=StudyLevel.categories()
    val last=levels.firstOrNull{it.name==prefs.get("lastArea","")}
    var stats by remember{mutableStateOf<LearningOverview?>(null)}
    LaunchedEffect(Unit){
        stats=withContext(Dispatchers.IO){
            LearningOverview(LocalDate.now()).apply{
                runCatching{prefs.keys().filter{it.startsWith("seconds_")}.forEach{add("",it,prefs.getLong(it,0L))}}
                readStudio(MeisterDesign.home)
            }
        }
    }
    Card(elevation=0.dp){
        Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(20.dp),verticalAlignment=Alignment.CenterVertically){
            StudioBanner(!MaterialTheme.colors.isLight,0,false,Modifier.weight(1f).height(176.dp))
            Column(Modifier.weight(1.25f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(LearningOverview.greeting(MeisterDesign.name,LocalTime.now().hour),fontSize=26.sp,fontFamily=FontFamily.Serif)
                stats?.let{s->
                    Text("Heute  "+s.minutes(0)+" min     ·     "+s.summary(),color=MaterialTheme.colors.primary)
                    Text(s.month(),fontSize=14.sp)
                    Text("Letzte 7 Tage",fontSize=12.sp,color=MaterialTheme.colors.secondary)
                    val peak=(0..6).maxOf{s.minutes(it)}.coerceAtLeast(1L)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.Bottom){
                        for(i in 6 downTo 0)Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                            val m=s.minutes(i)
                            Text(m.toString(),fontSize=12.sp)
                            Spacer(Modifier.fillMaxWidth().height((3+24f*m/peak).dp).background(if(m==0L)MaterialTheme.colors.onSurface.copy(alpha=.15f) else MaterialTheme.colors.primary,RoundedCornerShape(4.dp)))
                        }
                    }
                }
            }
        }
    }
    if(last!=null)Button({open(last)},modifier=Modifier.fillMaxWidth()){Text("Weiterlernen · "+last.title)}
    Text("Lernbereiche",fontSize=21.sp,fontFamily=FontFamily.Serif)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
        levels.forEach{l->OutlinedButton({open(l)},modifier=Modifier.weight(1f).heightIn(min=66.dp)){Text(l.title,fontSize=17.sp)}}
    }
}

@Composable internal fun PlanPath(done:List<Boolean>){
    val current=done.indexOf(false)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
        done.forEachIndexed{i,ok->
            val c=MaterialTheme.colors
            if(i>0)Spacer(Modifier.size(24.dp,2.dp).background(if(done[i-1])c.primary else c.onSurface.copy(alpha=.2f)))
            Surface(shape=CircleShape,color=if(ok)c.primary else c.surface,border=BorderStroke(2.dp,if(i==current)c.secondary else c.primary)){
                Box(Modifier.size(32.dp),contentAlignment=Alignment.Center){Text(if(ok)"✓" else (i+1).toString())}
            }
        }
    }
}
