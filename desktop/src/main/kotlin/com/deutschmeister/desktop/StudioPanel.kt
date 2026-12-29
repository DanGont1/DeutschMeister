package com.deutschmeister.desktop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import com.deutschmeister.core.*
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.*

private class PortraitPainter: StudioPortrait(){
    lateinit var target:DrawScope
    override fun fill(argb:Int, xy:FloatArray){
        val p=Path()
        p.moveTo(xy[0],xy[1])
        for(i in 2 until xy.size step 2)p.lineTo(xy[i],xy[i+1])
        p.close()
        target.drawPath(p,Color(argb))
    }
}
@Composable internal fun StudioBanner(night:Boolean,phase:Int,talking:Boolean,modifier:Modifier){
    val portrait=remember{PortraitPainter()}
    val landscape=remember{
        runCatching{SentenceStudio::class.java.getResourceAsStream("/studio.jpg")!!.use{
            org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()
        }}.getOrNull()
    }
    var now by remember{mutableStateOf(0L)}
    val start=remember(phase){System.nanoTime()}
    LaunchedEffect(Unit){while(isActive){now=System.nanoTime();delay(40)}}
    Canvas(modifier.clip(RoundedCornerShape(18.dp))){
        drawRect(if(night)Color(0xff263c55) else Color(0xffedc985))
        landscape?.let{img->
            val w=img.width
            val h=img.height/2
            val sw=minOf(w,(h*size.width/size.height).toInt()).coerceAtLeast(1)
            drawImage(img,srcOffset=IntOffset(w-sw,if(night)h else 0),srcSize=IntSize(sw,h),
                dstSize=IntSize(size.width.toInt(),size.height.toInt()))
        }
        translate(size.width*.045f,0f){
            scale(size.height/200f,pivot=androidx.compose.ui.geometry.Offset.Zero){
                portrait.target=this
                portrait.paint((now%100000000000L)/1e9,phase,(now-start).coerceAtLeast(0L)/1e9,talking)
            }
        }
    }
}

@Composable internal fun StudioPanel(module:String,title:String,script:String,guide:DesktopGuide,
    voice:String,voices:List<String>,selectVoice:(String)->Unit,modifier:Modifier,exit:()->Unit){
    val model=remember(module,script){
        runCatching{SentenceStudio(File(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister"),module,script)}.getOrNull()
    }
    if(model==null){Button(exit){Text("Satztraining nicht verfügbar · Zurück")};return}
    var revision by remember{mutableStateOf(0)}
    val focus=remember{FocusRequester()}
    var field by remember(model){mutableStateOf(TextFieldValue(model.draft(),TextRange(model.draft().length)))}
    var refocus by remember{mutableStateOf(false)}
    LaunchedEffect(refocus){if(refocus){focus.requestFocus();refocus=false}}
    var alert by remember{mutableStateOf("")}
    var settings by remember{mutableStateOf(false)}
    var audio by remember{mutableStateOf<Job?>(null)}
    val scope=rememberCoroutineScope()
    val phase=remember(revision){model.state()}
    val followSystem=isSystemInDarkTheme()
    val night=when(model.theme()){0->false;1->true;else->followSystem}
    val ink=if(night)Color(0xfff0e5cf) else Color(0xff143b40)
    val bg=if(night)Color(0xff101f2d) else Color(0xfff5ecd9)
    val accent=if(night)Color(0xff9dddc4) else Color(0xff116b62)
    val red=if(night)Color(0xffff9a88) else Color(0xffb33529)
    fun stop(){audio?.cancel();audio=null}
    fun listen(){
        val speaker=VoiceRotation.at(voice,voices,model.index())
        if(speaker.isBlank()){alert="Bitte eine Stimme auswählen.";settings=true;return}
        val sentence=model.expected()
        val speed=Listening.speed
        alert=""
        guide.resume()
        audio=scope.launch{
            try{
                if(TeacherAudio.enabled)TeacherAudio.read(sentence,speaker,speed){alert=it}
                else{
                    val file=Files.createTempFile("dm-studio-",".wav")
                    try{
                        runInterruptible(Dispatchers.IO){WindowsSpeech.synthesize(sentence,speaker,file,speed)}
                        ensureActive()
                        Playback.play(file,0,null,if(speaker.startsWith("Piper · "))1.0 else AzureSpeech.playback(speaker,speed))
                    }finally{runCatching{Files.deleteIfExists(file)}}
                }
                alert=""
            }catch(e:CancellationException){throw e}
            catch(e:Exception){alert="Wiedergabe fehlgeschlagen. Bitte Stimme prüfen."}
            finally{if(isActive)audio=null}
        }
    }
    LaunchedEffect(guide.breakLeft>0){if(guide.breakLeft>0)stop()}
    val palette=if(night)darkColors(primary=accent,onPrimary=bg,surface=bg,onSurface=ink,background=bg,onBackground=ink)
        else lightColors(primary=accent,onPrimary=bg,surface=bg,onSurface=ink,background=bg,onBackground=ink)
    MaterialTheme(colors=palette){
        Surface(modifier,color=bg,contentColor=ink,shape=RoundedCornerShape(18.dp)){
            val saved=remember(revision){!model.failed()}
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton({stop();exit()}){Text("← Klassisch")}
                    Text(title,fontFamily=FontFamily.Serif,fontSize=23.sp,modifier=Modifier.weight(1f),maxLines=2)
                    TextButton({if(!model.theme((model.theme()+1)%3))alert="Design konnte nicht gespeichert werden" else MeisterDesign.mode=model.theme();revision++}){
                        Text("Design · "+SentenceStudio.THEMES[model.theme()])
                    }
                    TextButton({stop();settings=true}){Text("Einstellungen")}
                }
                Row{
                    Text("Level "+model.level()+" · "+model.xp()+" XP",Modifier.weight(1f))
                    Text("Satz "+(model.index()+1)+" von "+model.count())
                }
                LinearProgressIndicator(model.progress(),Modifier.fillMaxWidth().height(6.dp))
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(20.dp)){
                    StudioBanner(night,phase,audio!=null,Modifier.weight(1.2f).height(161.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(model.heading(),fontFamily=FontFamily.Serif,fontSize=24.sp,color=accent)
                        Text(model.help())
                        if(phase!=SentenceStudio.DONE)OutlinedButton({
                            if(audio!=null){stop();alert=""}else listen()
                        },enabled=guide.breakLeft==0L){Text(if(audio==null)"▶ Satz hören" else "Stopp")}
                    }
                }
                if(phase==SentenceStudio.DONE)SelectionContainer{Text(model.assembled(),fontSize=19.sp)}
                else{
                    if(phase!=SentenceStudio.RETRY){
                        OutlinedTextField(field,{field=it;model.edit(it.text);revision++},Modifier.fillMaxWidth().focusRequester(focus),
                            label={Text("Dein Satz")},readOnly=phase>=SentenceStudio.RIGHT,
                            textStyle=LocalTextStyle.current.copy(fontSize=21.sp,color=if(phase==SentenceStudio.RIGHT)accent else ink))
                    }else{
                        val review=model.feedback()
                        Text(buildAnnotatedString{
                            model.expected().forEachIndexed{i,c->
                                withStyle(SpanStyle(color=if(review.color(i)==InlineReview.WRONG)red else ink)){append(c)}
                            }
                        },modifier=Modifier.fillMaxWidth().border(1.dp,accent,RoundedCornerShape(8.dp)).padding(14.dp),fontSize=20.sp)
                    }
                }
                if(!saved)Text("Nicht gespeichert. Speicherplatz prüfen.",color=red)
                if(alert.isNotBlank())Text(alert)
                Button({
                    stop();alert=""
                    if(phase==SentenceStudio.RETRY){
                        model.correct()
                        field=TextFieldValue(model.draft(),TextRange(model.correctionOffset()))
                        refocus=true
                    }else{
                        model.act()
                        field=TextFieldValue(model.draft(),TextRange(model.draft().length))
                    }
                    revision++
                },enabled=field.text.isNotBlank()||phase==SentenceStudio.DONE,
                    modifier=Modifier.fillMaxWidth().height(48.dp),shape=RoundedCornerShape(14.dp)){Text(model.button(),fontSize=17.sp)}
            }
        }
        if(settings)AlertDialog(onDismissRequest={settings=false},title={Text("Audio & Stimmen")},
            text={Column{GermanVoicePicker(voice,voices,true,selectVoice);Tempo(true,teacherAvailable=false);TeacherButton(true,explicitLabel=true)}},
            confirmButton={TextButton({settings=false}){Text("Schließen")}})
    }
}
