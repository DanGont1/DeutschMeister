package com.deutschmeister.desktop

import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object Playback {
    fun init(){Platform.startup { Platform.setImplicitExit(false) }}
    data class Position(val elapsedMs:Double=0.0,val totalMs:Double=0.0){val fraction:Float get()=if(totalMs>0)(elapsedMs/totalMs).toFloat().coerceIn(0f,1f) else 0f}
    class Control(initial:Float=0f){
        private val position=AtomicReference(Position())
        private val pending=AtomicReference<Float?>(initial.coerceIn(0f,0.999f))
        private var player:MediaPlayer?=null // accessed only on JavaFX thread
        private var lo=0.0;private var hi=0.0
        fun snapshot():Position=position.get()
        fun seek(fraction:Float){val f=fraction.coerceIn(0f,0.999f);pending.set(f);Platform.runLater{applySeek()}}
        private fun applySeek(){val p=player?:return;val f=pending.getAndSet(null)?:return;val ms=(hi-lo)*f;position.set(Position(ms,hi-lo));p.seek(Duration.millis(lo+ms))}
        internal fun attach(p:MediaPlayer,start:Double,end:Double){player=p;lo=start;hi=end;position.set(Position(0.0,end-start));p.currentTimeProperty().addListener{_,_,value->if(player===p&&pending.get()==null)position.set(Position((value.toMillis()-lo).coerceIn(0.0,hi-lo),hi-lo))};applySeek()}
        internal fun detach(p:MediaPlayer,ended:Boolean){if(player===p){if(ended)position.set(Position(hi-lo,hi-lo));player=null}}
    }
    suspend fun play(file:Path, start:Int, stop:Int?, speed:Double,control:Control?=null){
        if(kotlin.math.abs(speed-1.0)<0.0001)playNormal(file,start,stop,control) else NativeAudio.tempo(file,start,stop,speed){wav->playNormal(wav,0,null,control)}
    }
    private suspend fun playNormal(file:Path, start:Int, stop:Int?,control:Control?)=suspendCancellableCoroutine<Unit>{ c ->
        val ref=AtomicReference<MediaPlayer?>();val done=AtomicBoolean(false)
        fun complete(e:Throwable?=null,ended:Boolean=false){if(!done.compareAndSet(false,true))return;ref.getAndSet(null)?.let{control?.detach(it,ended);it.dispose()};if(c.isActive){if(e==null)c.resume(Unit)else c.resumeWithException(e)}}
        c.invokeOnCancellation { Platform.runLater { complete() } }
        Platform.runLater {
            if(!c.isActive||done.get())return@runLater
            try {
                val media=Media(file.toUri().toString());val player=MediaPlayer(media);ref.set(player)
                player.setOnError { complete(player.error ?: IllegalStateException("Audiofehler")) }
                media.setOnError { complete(media.error ?: IllegalStateException("Audiofehler")) }
                player.setOnReady {
                    try {
                        if(!c.isActive){complete();return@setOnReady}
                        val len=media.duration.toMillis();require(len.isFinite()&&len>0){"Ungültige Audio-Dauer"};val lo=start.toDouble().coerceIn(0.0,(len-1).coerceAtLeast(0.0));val hi=stop?.toDouble()?.coerceIn((lo+1).coerceAtMost(len),len) ?: len
                        if(lo>0)player.startTime=Duration.millis(lo)
                        if(hi.isFinite()&&hi>lo)player.stopTime=Duration.millis(hi)
                        player.rate=1.0;control?.attach(player,lo,hi);player.play()
                    }catch(e:Throwable){complete(e)}
                }
                player.setOnEndOfMedia { complete(ended=true) }
            }catch(e:Throwable){complete(e)}
        }
    }
}
internal object WindowsSpeech {
    private fun execute(script: String, env: Map<String, String>): String {
        require(System.getProperty("os.name").startsWith("Windows", true)) { "Windows-Sprachausgabe nur unter Windows verfügbar." }
        val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        val output = Files.createTempFile("dm-speech-", ".out")
        val errors = Files.createTempFile("dm-speech-", ".err")
        try {
            val p = ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded).apply {
                environment().putAll(env)
                redirectOutput(output.toFile())
                redirectError(errors.toFile())
            }.start()
            try {
                if (!p.waitFor(90, TimeUnit.SECONDS)) error("Windows-Sprachausgabe antwortet nicht.")
                val stdout = Files.readString(output, Charsets.UTF_8)
                val failure = stdout.lineSequence().firstOrNull { it.startsWith("DM_ERROR:") }
                check(p.exitValue() == 0 && failure == null) {
                    failure?.let { decodeSpeechRecord(it, "DM_ERROR:") }
                        ?: "Windows-Sprachausgabe fehlgeschlagen. Bitte deutsche Windows-Stimme prüfen."
                }
                return stdout
            } finally { if (p.isAlive) p.destroyForcibly() }
        } finally { Files.deleteIfExists(output); Files.deleteIfExists(errors) }
    }
    private val setup = """
      ${'$'}ErrorActionPreference = 'Stop'
      ${'$'}ProgressPreference = 'SilentlyContinue'
      ${'$'}WarningPreference = 'SilentlyContinue'
      ${'$'}InformationPreference = 'SilentlyContinue'
      [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new(${'$'}false)
      function Write-DmRecord([string]${'$'}prefix, [string]${'$'}value) {
          [Console]::WriteLine(${'$'}prefix + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(${'$'}value)))
      }
    """.trimIndent()
    private fun runSpeech(body: String, env: Map<String, String> = emptyMap()): String = execute(setup + "\n" + """
      ${'$'}s = ${'$'}null
      try {
          Add-Type -AssemblyName System.Speech
          ${'$'}s = New-Object System.Speech.Synthesis.SpeechSynthesizer
          $body
      } catch {
          Write-DmRecord 'DM_ERROR:' ${'$'}_.Exception.Message
          exit 1
      } finally { if (${'$'}null -ne ${'$'}s) { ${'$'}s.Dispose() } }
    """.trimIndent(), env)
    private fun sapiVoices(): List<String> = parseVoiceRecords(runSpeech("""
        ${'$'}s.GetInstalledVoices() | Where-Object { ${'$'}_.Enabled -and ${'$'}_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'de' } | ForEach-Object { Write-DmRecord 'DM_VOICE:' ${'$'}_.VoiceInfo.Name }
    """.trimIndent()))
    fun voices():List<String> = (AzureSpeech.names()+NativeAudio.voices()+ExamVoiceCatalog.available()+runCatching{sapiVoices()}.getOrDefault(emptyList())).distinct()
    fun synthesize(text: String, voice: String, wav: Path, speed:Double=1.0) {
        if(GermanSpeech.online(voice)){AzureSpeech.render(text,voice,wav,speed);return}
        if(voice.startsWith(ExamVoiceCatalog.PREFIX)){
            val speaker=ExamVoiceCatalog.list().firstOrNull{ExamVoiceCatalog.key(it)==voice}
                ?:error("Stimme nicht mehr installiert. Bitte neu auswählen.")
            ExamVoiceCatalog.renderText(speaker,text,wav)
            return
        }
        if(voice.startsWith("Pocket DE · ")){NativeAudio.pocketSynthesize(text,voice,wav);return}
        if(voice.startsWith("Piper · ")){NativeAudio.synthesize(text,voice,wav,speed);return}
        require(voice.isNotBlank()) { "Bitte zuerst eine deutsche Windows-Stimme auswählen." }
        val input = Files.createTempFile("dm-speech-", ".txt")
        try {
            Files.writeString(input, text, Charsets.UTF_8)
            runSpeech("""
                ${'$'}match = @(${'$'}s.GetInstalledVoices() | Where-Object { ${'$'}_.Enabled -and ${'$'}_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'de' -and ${'$'}_.VoiceInfo.Name -eq ${'$'}env:DM_VOICE })
                if (${'$'}match.Count -eq 0) { throw 'Deutsche Stimme nicht mehr verfügbar. Bitte Stimmen neu laden.' }
                ${'$'}s.SelectVoice(${'$'}match[0].VoiceInfo.Name)
                ${'$'}s.SetOutputToWaveFile(${'$'}env:DM_WAV)
                ${'$'}s.Speak([System.IO.File]::ReadAllText(${'$'}env:DM_TEXT, [System.Text.Encoding]::UTF8))
            """.trimIndent(), mapOf("DM_VOICE" to voice, "DM_WAV" to wav.toAbsolutePath().toString(), "DM_TEXT" to input.toAbsolutePath().toString()))
            check(Files.size(wav) > 44) { "Keine Sprachdatei erzeugt." }
        } finally { Files.deleteIfExists(input) }
    }
}
