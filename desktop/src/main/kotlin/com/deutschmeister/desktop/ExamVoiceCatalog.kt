package com.deutschmeister.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences
import javax.sound.sampled.AudioSystem

/** Windows offline voices for exam prompts and ordinary German text. */
internal object ExamVoiceCatalog {
    data class Voice(val family:String,val speaker:String,val label:String){val id get()="$family-$speaker"}
    const val AUTO="AUTO"
    private val families=setOf("supertonic","scylla","pocket")
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/ExamVoiceCatalogV1")
    private fun root():Path? {
        val paths=mutableListOf<Path>()
        runCatching{Path.of(System.getProperty("java.home")).parent?.let(paths::add)}
        runCatching{Path.of(javaClass.protectionDomain.codeSource.location.toURI()).parent?.parent?.let(paths::add)}
        return paths.map{it.resolve("audio-tools/exam")}.firstOrNull{Files.isRegularFile(it.resolve("catalog.tsv"))}
    }
    private fun catalog():List<Voice> = root()?.let{r->Files.readAllLines(r.resolve("catalog.tsv")).mapNotNull{line->
        val s=line.split('\t');if(s.size==3&&s[0] in families&&s[1].matches(Regex("[a-zA-Z0-9_]+")))Voice(s[0],s[1],s[2])else null
    }.distinctBy{it.id}}?:emptyList()
    private fun removed(v:Voice)=prefs.getBoolean("removed_"+v.id,false)
    fun list():List<Voice>{val r=root()?:return emptyList();return catalog().filter{!removed(it)&&Files.isRegularFile(r.resolve("${it.family}/demo/${it.speaker}.wav"))}}
    fun report():String= root()?.resolve("validation.txt")?.let{runCatching{Files.readString(it)}.getOrDefault("")}.orEmpty()
    fun termsAccepted()=prefs.getBoolean("supertonic_terms_v1",false)
    fun acceptTerms(){prefs.putBoolean("supertonic_terms_v1",true);prefs.flush()}
    fun terms():String=root()?.parent?.resolve("licenses/Supertonic-OpenRAIL-M.txt")?.let{runCatching{Files.readString(it)}.getOrDefault("")}.orEmpty()
    fun usable(v:Voice)=v.family!="supertonic"||termsAccepted()
    fun saved()=prefs.get("choice",AUTO)
    fun save(id:String){prefs.put("choice",id);prefs.flush()}
    fun selectedIds(voices:List<Voice>):Set<String>{
        val allowed=voices.filter(::usable).map{it.id}.toSet()
        val raw=prefs.get("selected_ids_v2",null)
        val stored=if(raw!=null)raw.split("|").filter{it.isNotBlank()}.toSet() else if(saved()==AUTO)allowed else setOf(saved())
        return if(raw!=null)stored intersect allowed else (stored intersect allowed).ifEmpty{allowed}
    }
    fun saveSelected(ids:Set<String>){require(ids.isNotEmpty());prefs.put("selected_ids_v2",ids.sorted().joinToString("|"));save(AUTO)}
    fun rotation(voices:List<Voice>,ids:Set<String>):Voice?{
        val allowed=voices.filter{usable(it)&&it.id in ids}
        return choose(allowed,AUTO)
    }
    private var last=""
    @Synchronized fun choose(voices:List<Voice>,id:String):Voice?{
        val allowed=voices.filter{usable(it)}
        if(allowed.isEmpty())return null
        if(id!=AUTO)allowed.firstOrNull{it.id==id}?.let{return it}
        val v=allowed[(allowed.indexOfFirst{it.id==last}+1)%allowed.size];last=v.id;return v
    }
    fun demo(v:Voice):Path{val r=root()?:error("Stimmenpaket fehlt");require(v in list()&&usable(v));return r.resolve("${v.family}/demo/${v.speaker}.wav")}
    private fun deleteTree(path:Path){if(Files.exists(path)){Files.walk(path).use{it.sorted(Comparator.reverseOrder()).forEach{p->Files.deleteIfExists(p)}}}}
    /** Shared weights are retained until the last speaker of the family is deleted. */
    fun cleanup():String {
        val r=root()?:return "";val all=catalog();var failed=false
        for(v in all.filter{removed(it)}){try{Files.deleteIfExists(r.resolve("${v.family}/demo/${v.speaker}.wav"));if(v.family=="pocket")Files.deleteIfExists(r.resolve("pocket/${v.speaker}.safetensors"))}catch(e:Exception){failed=true}}
        for(f in families)if(all.any{it.family==f}&&all.filter{it.family==f}.all{removed(it)})try{deleteTree(r.resolve(f))}catch(e:Exception){failed=true}
        if(all.none{it.family in setOf("supertonic","scylla")&&!removed(it)})try{deleteTree(r.resolve("py"))}catch(e:Exception){failed=true}
        return if(failed)"Auswahl gespeichert; einige Dateien konnten nicht gelöscht werden. Nach Neustart erneut versuchen." else ""
    }
    fun remove(v:Voice):String{require(v in catalog());prefs.putBoolean("removed_"+v.id,true);if(saved()==v.id)save(AUTO);prefs.get("selected_ids_v2",null)?.let{raw->prefs.put("selected_ids_v2",raw.split("|").filter{it!=v.id}.joinToString("|"))};prefs.flush();return cleanup()}
    /** Explicit letter names grouped into a complete utterance; no isolated-letter model starts. */
    fun text(rows:Array<Array<String>>):String {
        require(rows.size>1)
        val out=StringBuilder();var spelling=false
        for(row in rows.drop(1)){
            val t=row[0].trim();if(t.isBlank())continue
            if(row[2]=="true"){
                if(spelling)out.append(", ")else if(out.isNotEmpty())out.append(' ')
                out.append(VoiceRotation.spelling(t).trimEnd('.'));spelling=true
            }else{
                if(spelling){out.append('.');spelling=false}
                if(out.isNotEmpty())out.append(' ');out.append(VoiceRotation.spoken(t))
            }
        }
        if(spelling)out.append('.')
        return out.toString().also{require(it.isNotBlank())}
    }
    // Distinguish the packaged engine from older, separately installed Pocket models.
    const val PREFIX="Offline · "
    fun key(v:Voice)=PREFIX+v.label
    fun available()=list().filter(::usable).map(::key)
    fun render(v:Voice,rows:Array<Array<String>>,wav:Path)=renderText(v,text(rows),wav)
    fun renderText(v:Voice,phrase:String,wav:Path){
        require(phrase.isNotBlank()&&phrase.length<=5000){"Text muss 1 bis 5000 Zeichen enthalten."}
        val r=root()?:error("Stimmenpaket fehlt");require(v in list()&&usable(v)){"Stimme nicht verfügbar oder Lizenz noch nicht akzeptiert"}
        val input=Files.createTempFile("dm-exam-text-",".txt");val log=Files.createTempFile("dm-exam-engine-",".log");val raw=Files.createTempFile("dm-exam-raw-",".wav")
        try{
            Files.writeString(input,phrase,Charsets.UTF_8)
            val cmd=if(v.family=="pocket")listOf(r.resolve("pocket/pocket-tts.exe").toString(),"generate","--config",r.resolve("pocket/german-local.yaml").toString(),"--voice",r.resolve("pocket/${v.speaker}.safetensors").toString(),"--text",phrase,"--output-path",raw.toString()) else listOf(r.resolve("py/python.exe").toString(),r.resolve("runner.py").toString(),v.family,v.speaker,input.toString(),raw.toString())
            run(cmd,r.resolve(v.family),log)
            val ff=NativeAudio.ffmpeg()?:error("FFmpeg fehlt")
            run(listOf(ff.toString(),"-nostdin","-y","-loglevel","error","-i",raw.toString(),"-ac","1","-ar","24000","-c:a","pcm_s16le",wav.toString()),r,log)
            AudioSystem.getAudioInputStream(wav.toFile()).use{require(it.frameLength>2400){"Keine brauchbare Audiodatei"}}
        }finally{Files.deleteIfExists(input);Files.deleteIfExists(log);Files.deleteIfExists(raw)}
    }
    private fun run(cmd:List<String>,dir:Path,log:Path){
        val p=ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).apply{environment()["HF_HUB_OFFLINE"]="1";environment()["HF_HUB_DISABLE_TELEMETRY"]="1";environment()["PYTHONUTF8"]="1";environment().remove("HF_TOKEN")}.start()
        try{p.outputStream.close();check(p.waitFor(240,TimeUnit.SECONDS)){"Zeitlimit für Stimme überschritten"};check(p.exitValue()==0){"Stimme: "+runCatching{Files.readString(log).takeLast(800)}.getOrDefault("Engine-Fehler")}}
        finally{if(p.isAlive){p.destroyForcibly();runCatching{p.waitFor(5,TimeUnit.SECONDS)}}}
    }
}
