package com.deutschmeister.desktop

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.AudioFileFormat
import kotlin.math.abs
import kotlin.math.roundToInt

/** Phone exercises are pre-rendered and played as one PCM stream. No engine restarts while listening. */
internal object SpeechSequence {
    private data class Clip(val rate:Float,val pcm:ByteArray)
    private data class Key(val text:String,val voice:String,val speed:Double)
    private val cache=object:LinkedHashMap<Key,Clip>(64,0.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Key,Clip>?)=size>80}
    private fun sample(pcm:ByteArray,i:Int):Int=((pcm[2*i].toInt() and 255) or (pcm[2*i+1].toInt() shl 8)).toShort().toInt()
    private fun trim(pcm:ByteArray,rate:Float):ByteArray{
        val frames=pcm.size/2;val threshold=120;var first=0;var last=frames-1
        while(first<frames&&abs(sample(pcm,first))<threshold)first++
        while(last>=first&&abs(sample(pcm,last))<threshold)last--
        check(first<frames&&last>=first){"Stimme hat kein verständliches Sprachsignal erzeugt. Bitte andere Stimme testen."}
        val pad=(rate*.025).toInt();return pcm.copyOfRange((first-pad).coerceAtLeast(0)*2,(last+pad+1).coerceAtMost(frames)*2)
    }
    private fun clip(text:String,voice:String,speed:Double,letter:Boolean):Clip{
        val key=Key(text,voice,speed);if(letter)synchronized(cache){cache[key]?.let{return it}}
        val wav=Files.createTempFile("dm-phone-part-",".wav")
        try{WindowsSpeech.synthesize(text,voice,wav,speed);val clip=AudioSystem.getAudioInputStream(wav.toFile()).use{raw->val f=raw.format;require(f.sampleRate>0);val target=AudioFormat(f.sampleRate,16,1,true,false);val data=if(f.matches(target))raw.readBytes()else AudioSystem.getAudioInputStream(target,raw).use{it.readBytes()};require(data.size in 2..12_000_000&&data.size%2==0);Clip(f.sampleRate,trim(data,f.sampleRate))};if(letter)synchronized(cache){cache[key]=clip};return clip}finally{Files.deleteIfExists(wav)}
    }
    internal fun pocketText(rows:Array<Array<String>>):String{
        val out=StringBuilder();var letters=false
        for(row in rows.drop(1)){
            val text=row[0].trim();if(text.isBlank())continue
            if(row[2]=="true") {if(letters)out.append(", ") else if(out.isNotEmpty())out.append(" ");out.append(VoiceRotation.spelling(text).trimEnd('.'));letters=true}
            else {if(letters){out.append(".");letters=false};if(out.isNotEmpty())out.append(" ");out.append(VoiceRotation.spoken(text))}
        }
        if(letters)out.append(".");return out.toString()
    }
    fun render(rows:Array<Array<String>>,voice:String,speed:Double,wav:Path,progress:(Int,Int)->Unit){
        if(voice.startsWith("Pocket DE · ")){progress(1,1);WindowsSpeech.synthesize(pocketText(rows),voice,wav);return}
        require(rows.size>1&&voice.isNotBlank());val actual=if(voice.startsWith("Piper · ")||AzureSpeech.nativeRate(voice))speed else 1.0;val out=ByteArrayOutputStream();var rate=0f;var pendingGap=0
        for(i in 1 until rows.size){if(Thread.currentThread().isInterrupted)throw InterruptedException();val row=rows[i];val text=row[0];val letter=row[2]=="true";progress(i,rows.size-1)
            if(text.isBlank()){pendingGap+=row[1].toInt();continue}
            // Single-letter sound is cached after first generation. Preserve the actual requested letter.
            val c=clip(if(letter)VoiceRotation.spelling(text).trimEnd('.') else VoiceRotation.spoken(text),voice,actual,letter)
            if(rate==0f)rate=c.rate;check(c.rate==rate){"Uneinheitliches Sprachformat"}
            if(pendingGap>0){val ms=(pendingGap/actual).roundToInt().coerceIn(0,4000);out.write(ByteArray((rate*ms/1000).roundToInt()*2))}
            out.write(c.pcm);pendingGap=row[1].toInt().coerceAtLeast(0);check(out.size()<40_000_000){"Übung zu lang"}
        }
        require(rate>0&&out.size()>0);val pcm=out.toByteArray();val fmt=AudioFormat(rate,16,1,true,false);AudioInputStream(ByteArrayInputStream(pcm),fmt,pcm.size.toLong()/2).use{AudioSystem.write(it,AudioFileFormat.Type.WAVE,wav.toFile())}
    }
}
