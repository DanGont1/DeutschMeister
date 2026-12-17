package com.deutschmeister.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Bundled offline engines; explicit user overrides remain optional. */
internal object NativeAudio {
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/AudioEngines")
    private fun valid(s:String?):Path?=runCatching{if(s.isNullOrBlank())null else Path.of(s).takeIf{Files.isRegularFile(it)}}.getOrNull()
    private fun bundledRoot():Path? {
        val candidates=mutableListOf<Path>()
        runCatching { ProcessHandle.current().info().command().ifPresent { Path.of(it).parent?.let(candidates::add) } }
        runCatching { Path.of(System.getProperty("java.home")).parent?.let(candidates::add) }
        runCatching { Path.of(NativeAudio::class.java.protectionDomain.codeSource.location.toURI()).parent?.parent?.let(candidates::add) }
        return candidates.map{it.resolve("audio-tools")}.firstOrNull{Files.isDirectory(it)}
    }
    private fun bundled(relative:String):Path? = bundledRoot()?.resolve(relative)?.takeIf{Files.isRegularFile(it)}
    private fun piper():Path?=bundled("piper/piper.exe")?:valid(prefs.get("piper",""))
    fun ffmpeg():Path? {
        bundled("ffmpeg/ffmpeg.exe")?.let{return it}
        valid(prefs.get("ffmpeg",""))?.let{return it}
        val local=System.getenv("LOCALAPPDATA")
        if(local!=null)valid(Path.of(local,"Microsoft","WinGet","Links","ffmpeg.exe").toString())?.let{return it}
        for(dir in System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator))if(dir.isNotBlank())valid(runCatching{Path.of(dir.trim('"'),"ffmpeg.exe").toString()}.getOrNull())?.let{return it}
        return null
    }
    fun setFfmpeg(path:Path){require(path.fileName.toString().equals("ffmpeg.exe",true)&&Files.isRegularFile(path));prefs.put("ffmpeg",path.toAbsolutePath().toString())}
    private fun run(command:List<String>,input:Path?=null,timeout:Long=180){
        val log=Files.createTempFile("dm-engine-",".log")
        try{
            val p=ProcessBuilder(command).apply{directory(Path.of(command.first()).toAbsolutePath().parent.toFile());redirectErrorStream(true);redirectOutput(log.toFile());if(input!=null)redirectInput(input.toFile())}.start()
            try{if(input==null)p.outputStream.close();if(!p.waitFor(timeout,TimeUnit.SECONDS))error("Audio-Engine: Zeitlimit überschritten");check(p.exitValue()==0){"Audio-Engine: "+runCatching{Files.readString(log).takeLast(1200)}.getOrDefault("Fehler")}}
            finally{if(p.isAlive){p.destroyForcibly();runCatching{p.waitFor(5,TimeUnit.SECONDS)}}}
        }finally{Files.deleteIfExists(log)}
    }
    suspend fun tempo(file:Path,start:Int,stop:Int?,speed:Double,play:suspend(Path)->Unit){
        require(speed in 0.5..2.0)
        val exe=ffmpeg()?:error("FFmpeg fehlt im Anwendungspaket. Bitte DeutschMeister aktualisieren. Tempo 1,00× bleibt verfügbar.")
        val wav=withContext(Dispatchers.IO){Files.createTempFile("dm-tempo-",".wav")}
        fun seconds(ms:Int)=String.format(Locale.ROOT,"%.3f",ms/1000.0)
        try{
            runInterruptible(Dispatchers.IO){
                val args=mutableListOf(exe.toString(),"-hide_banner","-loglevel","error","-nostdin","-y","-ss",seconds(start.coerceAtLeast(0)))
                if(stop!=null)args.addAll(listOf("-t",seconds((stop-start).coerceAtLeast(1))))
                args.addAll(listOf("-i",file.toAbsolutePath().toString(),"-map","0:a:0","-vn","-af","atempo="+String.format(Locale.ROOT,"%.3f",speed),"-c:a","pcm_s16le",wav.toString()))
                run(args,timeout=300);check(Files.size(wav)>44){"Keine Audiodaten erzeugt."}
            }
            play(wav)
        }finally{runCatching{Files.deleteIfExists(wav)}}
    }
    private fun models():List<Path> {
        val shipped=listOf("de_DE-thorsten-high.onnx","de_DE-kerstin-low.onnx").mapNotNull{bundled("voices/"+it)}
        val extras=prefs.get("models","").lineSequence().mapNotNull{valid(it)}.toList()
        return (shipped+extras).filter{Files.isRegularFile(Path.of(it.toString()+".json"))}.distinctBy{label(it)}
    }
    private fun label(model:Path)="Piper · "+model.fileName.toString().removeSuffix(".onnx")
    private val mlsSpeakers=listOf(0,25,50,75,100,125)
    private fun labels(model:Path):List<String> = if(model.fileName.toString()=="de_DE-mls-medium.onnx")mlsSpeakers.map{label(model)+" · Sprecher "+it} else listOf(label(model))
    private val pocketNames=listOf("juergen","alba","anna","vera","charles","paul")
    private fun pocketExe()=bundled("pocket/pocket-tts.exe")
    private fun pocketVoices():List<String>{val exe=pocketExe()?:return emptyList();val dir=exe.parent;return if(!Files.isRegularFile(dir.resolve("german-local.yaml"))||!Files.isRegularFile(dir.resolve("model.safetensors"))||!Files.isRegularFile(dir.resolve("tokenizer.json")))emptyList() else pocketNames.filter{Files.isRegularFile(dir.resolve("$it.safetensors"))}.map{"Pocket DE · $it"}}
    fun voices():List<String> = pocketVoices()+(if(piper()==null)emptyList() else models().flatMap{labels(it)})
    fun pocketSynthesize(text:String,voice:String,wav:Path){
        val exe=pocketExe()?:error("Pocket TTS fehlt im Anwendungspaket")
        require(voice in pocketVoices()){"Pocket-Stimme fehlt"}
        val dir=exe.parent;val name=voice.substringAfter("Pocket DE · ")
        val raw=Files.createTempFile("dm-pocket-raw-",".wav")
        try{
            run(listOf(exe.toString(),"generate","--config",dir.resolve("german-local.yaml").toString(),"--voice",dir.resolve("$name.safetensors").toString(),"--text",text,"--output-path",raw.toAbsolutePath().toString()),timeout=240)
            val ff=ffmpeg()?:error("FFmpeg fehlt")
            run(listOf(ff.toString(),"-nostdin","-y","-loglevel","error","-i",raw.toString(),"-ac","1","-ar","24000","-c:a","pcm_s16le",wav.toAbsolutePath().toString()),timeout=60)
            check(Files.size(wav)>44){"Pocket TTS hat keine Audiodaten erzeugt"}
        }finally{Files.deleteIfExists(raw)}
    }
    fun registerModel(model:Path){
        val exe=piper()?:error("Piper fehlt im Anwendungspaket.")
        registerPiper(exe,model)
    }
    fun registerPiper(exe:Path,model:Path){
        require(Files.isRegularFile(exe)&&exe.fileName.toString().equals("piper.exe",true)){"piper.exe auswählen"}
        require(Files.isRegularFile(model)&&model.fileName.toString().endsWith(".onnx")&&Files.isRegularFile(Path.of(model.toString()+".json"))){"ONNX-Modell und gleichnamige .onnx.json erforderlich"}
        prefs.put("piper",exe.toAbsolutePath().toString());prefs.put("models",(models().filter{label(it)!=label(model)}+listOf(model.toAbsolutePath())).joinToString("\n"))
    }
    fun synthesize(text:String,voice:String,wav:Path,speed:Double=1.0){
        require(speed in 0.5..2.0)
        val exe=piper()?:error("Piper fehlt im Anwendungspaket.");val model=models().firstOrNull{voice in labels(it)}?:error("Piper-Modell fehlt.")
        val input=Files.createTempFile("dm-piper-",".txt")
        val config=JSONObject(Files.readString(Path.of(model.toString()+".json")));val base=config.optJSONObject("inference")?.optDouble("length_scale",1.0)?:1.0
        try{Files.writeString(input,text+"\n",Charsets.UTF_8);val args=mutableListOf(exe.toString(),"--model",model.toString(),"--output_file",wav.toAbsolutePath().toString(),"--length_scale",String.format(Locale.ROOT,"%.4f",base/speed),"--sentence_silence","0.12");if(model.fileName.toString()=="de_DE-mls-medium.onnx"){args.addAll(listOf("--speaker",voice.substringAfterLast(" ")))};run(args,input,180);check(Files.size(wav)>44){"Piper hat keine Audiodaten erzeugt."}}finally{Files.deleteIfExists(input)}
    }
}
