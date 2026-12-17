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
    suspend fun play(file:Path, start:Int, stop:Int?, speed:Double)=suspendCancellableCoroutine<Unit>{ c ->
        val ref=AtomicReference<MediaPlayer?>();val done=AtomicBoolean(false)
        fun complete(e:Throwable?=null){if(!done.compareAndSet(false,true))return;ref.getAndSet(null)?.dispose();if(c.isActive){if(e==null)c.resume(Unit)else c.resumeWithException(e)}}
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
                        val len=media.duration.toMillis();val lo=start.toDouble().coerceIn(0.0,(len-1).coerceAtLeast(0.0));val hi=stop?.toDouble()?.coerceIn(lo+1,len) ?: len
                        if(lo>0)player.startTime=Duration.millis(lo)
                        if(hi.isFinite()&&hi>lo)player.stopTime=Duration.millis(hi)
                        player.rate=speed;player.play()
                    }catch(e:Throwable){complete(e)}
                }
                player.setOnEndOfMedia { complete() }
            }catch(e:Throwable){complete(e)}
        }
    }
}
internal object WindowsSpeech {
    private fun execute(script:String,env:Map<String,String>):String {
        require(System.getProperty("os.name").startsWith("Windows",true)){"Windows-Sprachausgabe nur unter Windows verfügbar."}
        val encoded=Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        val log=Files.createTempFile("dm-speech-",".log")
        val p=ProcessBuilder("powershell.exe","-NoProfile","-NonInteractive","-EncodedCommand",encoded).apply{environment().putAll(env);redirectErrorStream(true);redirectOutput(log.toFile())}.start()
        try{if(!p.waitFor(90,TimeUnit.SECONDS)){p.destroyForcibly();error("Windows-Sprachausgabe antwortet nicht")};val text=Files.readString(log,Charsets.UTF_8).trim();check(p.exitValue()==0){text.ifBlank{"Windows-Sprachausgabe fehlgeschlagen"}};return text}
        finally{if(p.isAlive)p.destroyForcibly();Files.deleteIfExists(log)}
    }
    private val setup="""
      ${'$'}ErrorActionPreference = 'Stop'
      [Console]::OutputEncoding = [System.Text.UTF8Encoding]::new(${'$'}false)
      Add-Type -AssemblyName System.Speech
      ${'$'}s = New-Object System.Speech.Synthesis.SpeechSynthesizer
    """.trimIndent()
    fun voices():List<String> = execute(setup+"\n"+"""
      try { ${'$'}s.GetInstalledVoices() | Where-Object { ${'$'}_.Enabled -and ${'$'}_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'de' } | ForEach-Object { ${'$'}_.VoiceInfo.Name } } finally { ${'$'}s.Dispose() }
    """.trimIndent(),emptyMap()).lineSequence().map{it.trim()}.filter{it.isNotEmpty()}.toList()
    fun synthesize(text:String,voice:String,wav:Path){
        val input=Files.createTempFile("dm-speech-",".txt")
        try{Files.writeString(input,text,Charsets.UTF_8);execute(setup+"\n"+"""
          try { ${'$'}s.SelectVoice(${'$'}env:DM_VOICE); ${'$'}s.SetOutputToWaveFile(${'$'}env:DM_WAV); ${'$'}s.Speak([System.IO.File]::ReadAllText(${'$'}env:DM_TEXT,[System.Text.Encoding]::UTF8)) } finally { ${'$'}s.Dispose() }
        """.trimIndent(),mapOf("DM_VOICE" to voice,"DM_WAV" to wav.toAbsolutePath().toString(),"DM_TEXT" to input.toAbsolutePath().toString()));check(Files.size(wav)>44){"Keine Sprachdatei erzeugt"}}
        finally{Files.deleteIfExists(input)}
    }
}
