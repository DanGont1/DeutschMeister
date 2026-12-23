package com.deutschmeister.desktop

import java.util.prefs.Preferences

/** Indexed assignment: recomposition, previews, pauses and repeats never advance the voice. */
internal object VoiceRotation {
    const val AUTO="Automatisch · wechselnde Stimmen"
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/AudioEngines")
    private val role=Regex("^(Sprecher(?:in)?\\s*[A-Z0-9]+|Person\\s*[A-Z0-9]+|[AB]|Kunde|Kundin|Mitarbeiter|Mitarbeiterin|Verkäufer|Verkäuferin|Interviewer|Interviewerin|Herr\\s+[\\p{L}-]+|Frau\\s+[\\p{L}-]+):\\s*",RegexOption.IGNORE_CASE)
    fun saved()=prefs.get("voice_choice_legacy_v3",prefs.get("voice_choice",AUTO)).let{if(!legacy(it))AUTO else it}
    fun save(v:String){if(legacy(v)){prefs.put("voice_choice_legacy_v3",v);prefs.flush()}}
    fun display(v:String)=v.removePrefix(ExamVoiceCatalog.PREFIX)
    private fun legacy(v:String)=!v.startsWith("Pocket DE · ")&&!v.contains("de_DE-mls-medium")
    fun options(voices:List<String>):List<String>{val old=voices.filter{legacy(it)&&it!=AUTO}.distinct();return if(old.isEmpty())emptyList() else listOf(AUTO)+old}
    fun selected(voices:List<String>):Set<String> = plan(AUTO,voices).toSet()
    fun savePool(voices:Set<String>){
        require(voices.isNotEmpty()&&voices.none{it==AUTO||it.isBlank()||!legacy(it)})
        prefs.put("rotation_pool_v1",voices.joinToString("\n"))
        save(if(voices.size==1)voices.first() else AUTO)
    }
    fun plan(choice:String,voices:List<String>):List<String>{
        val visible=voices.filter{it.isNotBlank()&&it!=AUTO&&legacy(it)&&!Listening.hidden(it)}
        return GermanSpeech.restore(choice,AUTO,prefs.get("rotation_pool_v1",null),visible)
    }
    fun choose(selected:String,voices:List<String>)=GermanSpeech.at(plan(selected,voices),0)
    fun at(choice:String,voices:List<String>,index:Int)=GermanSpeech.at(plan(choice,voices),index)
    fun spoken(text:String)=role.replaceFirst(text,"")
    fun dialogueParts(text:String):List<String>? {
        val lines=text.lines().map{it.trim()}.filter{it.isNotBlank()}
        return if(lines.count{role.containsMatchIn(it)}>=2)lines else null
    }
    fun sentences(text:String):List<String> = com.deutschmeister.core.Dw.sentences(text).ifEmpty{listOf(text)}
    fun sentenceVoices(parts:List<String>,choice:String,voices:List<String>,offset:Int=0):List<String>{
        val plan=plan(choice,voices)
        return parts.indices.map{GermanSpeech.at(plan,offset+it)}
    }
    private val letters=mapOf("A" to "Ah","B" to "Beh","C" to "Zeh","D" to "Deh","E" to "Eh","F" to "Eff","G" to "Geh","H" to "Ha","I" to "Ih","J" to "Jot","K" to "Ka","L" to "Ell","M" to "Emm","N" to "Enn","O" to "Oh","P" to "Peh","Q" to "Kuh","R" to "Err","S" to "Ess","T" to "Teh","U" to "Uh","V" to "Vau","W" to "Weh","X" to "Iks","Y" to "Ypsilon","Z" to "Zett","Ä" to "Äh","Ö" to "Öh","Ü" to "Üh","ẞ" to "Eszett","ß" to "Eszett")
    fun spelling(text:String)=letters[text.trim()]?.plus(".")?:text
}
