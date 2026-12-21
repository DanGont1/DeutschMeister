package com.deutschmeister.desktop

import java.util.prefs.Preferences

/** Same voice list and selected default across all Windows lessons. One speaker per exercise;
 * change only on explicit speaker labels, never in the middle of spelling or a number. */
internal object VoiceRotation {
    const val AUTO="Automatisch · wechselnde Stimmen"
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/AudioEngines")
    private var last=""
    private val role=Regex("^(Sprecher(?:in)?\\s*[A-Z0-9]+|Person\\s*[A-Z0-9]+|[AB]|Kunde|Kundin|Mitarbeiter|Mitarbeiterin|Verkäufer|Verkäuferin|Interviewer|Interviewerin|Herr\\s+[\\p{L}-]+|Frau\\s+[\\p{L}-]+):\\s*",RegexOption.IGNORE_CASE)
    fun saved()=prefs.get("voice_choice_legacy_v3",prefs.get("voice_choice",AUTO)).let{if(!legacy(it))AUTO else it}
    fun save(v:String){if(legacy(v)){prefs.put("voice_choice_legacy_v3",v);prefs.flush()}}
    fun display(v:String)=v.removePrefix(ExamVoiceCatalog.PREFIX)
    private fun legacy(v:String)=!v.startsWith("Pocket DE · ")&&!v.contains("de_DE-mls-medium")
    fun options(voices:List<String>):List<String>{val old=voices.filter{legacy(it)&&it!=AUTO}.distinct();return if(old.isEmpty())emptyList() else listOf(AUTO)+old}
    fun selected(voices:List<String>):Set<String>{
        val actual=voices.filter{it.isNotBlank()&&it!=AUTO&&legacy(it)}.toSet()
        val raw=prefs.get("rotation_pool_v1",null)
        return if(raw==null)actual.filter{it.startsWith("Piper · ")}.toSet().ifEmpty{actual} else (raw.split("\n").toSet() intersect actual).ifEmpty{actual}
    }
    fun savePool(voices:Set<String>){require(voices.isNotEmpty());prefs.put("rotation_pool_v1",voices.sorted().joinToString("\n"));save(AUTO);prefs.flush()}
    private fun pool(voices:List<String>):List<String>{val selected=selected(voices);return voices.filter{it in selected}}
    @Synchronized fun choose(selected:String,voices:List<String>):String{
        if(selected!=AUTO&&selected in voices&&legacy(selected))return selected
        val p=pool(voices);if(p.isEmpty())return ""
        val next=p[(p.indexOf(last)+1).coerceAtLeast(0)%p.size];last=next;return next
    }
    fun spoken(text:String)=role.replaceFirst(text,"")
    fun dialogueParts(text:String):List<String>? {
        val lines=text.lines().map{it.trim()}.filter{it.isNotBlank()}
        return if(lines.count{role.containsMatchIn(it)}>=2)lines else null
    }
    fun roleVoices(parts:List<String>,primary:String,voices:List<String>):List<String>{
        val candidates=(listOf(primary)+pool(voices)).filter{it.isNotBlank()}.distinct();if(candidates.isEmpty())return parts.map{primary}
        val assigned=linkedMapOf<String,String>();var current=primary
        return parts.map{text->val label=role.find(text)?.groupValues?.get(1)?.lowercase(java.util.Locale.GERMAN);if(label!=null){current=assigned.getOrPut(label){candidates[assigned.size%candidates.size]}};current}
    }
    private val letters=mapOf("A" to "Ah","B" to "Beh","C" to "Zeh","D" to "Deh","E" to "Eh","F" to "Eff","G" to "Geh","H" to "Ha","I" to "Ih","J" to "Jot","K" to "Ka","L" to "Ell","M" to "Emm","N" to "Enn","O" to "Oh","P" to "Peh","Q" to "Kuh","R" to "Err","S" to "Ess","T" to "Teh","U" to "Uh","V" to "Vau","W" to "Weh","X" to "Iks","Y" to "Ypsilon","Z" to "Zett","Ä" to "Äh","Ö" to "Öh","Ü" to "Üh","ẞ" to "Eszett","ß" to "Eszett")
    fun spelling(text:String)=letters[text.trim()]?.plus(".")?:text
}
