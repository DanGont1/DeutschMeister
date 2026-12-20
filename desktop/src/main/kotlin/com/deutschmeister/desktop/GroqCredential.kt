package com.deutschmeister.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Base64
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.WinCrypt
import com.sun.jna.platform.win32.Win32Exception

/** Windows current-user DPAPI; key is never part of export, settings or release. */
internal object GroqCredential {
    private val lock=Any()
    private fun path(root:Path)=root.resolve("credentials").resolve("groq.dpapi")
    internal fun transform(value:String,protect:Boolean):String {
        require(System.getProperty("os.name").startsWith("Windows",true)){"Windows DPAPI erforderlich"}
        val input=if(protect) value.toByteArray(Charsets.US_ASCII) else Base64.getDecoder().decode(value)
        try {
            val result=try {
                if(protect) Crypt32Util.cryptProtectData(input,WinCrypt.CRYPTPROTECT_UI_FORBIDDEN)
                else Crypt32Util.cryptUnprotectData(input,WinCrypt.CRYPTPROTECT_UI_FORBIDDEN)
            }catch(e:Win32Exception){
                throw IllegalStateException("Windows DPAPI Fehlercode ${e.errorCode} · Benutzerprofil prüfen",e)
            }
            try {
                check(result.isNotEmpty()&&result.size<=12000){"Windows-Schlüsselspeicher lieferte ungültige Daten"}
                return if(protect) Base64.getEncoder().encodeToString(result) else String(result,Charsets.US_ASCII)
            }finally{result.fill(0)}
        }finally{input.fill(0)}
    }
    fun load(root:Path):String=synchronized(lock){val p=path(root);if(!Files.isRegularFile(p))return@synchronized "";require(Files.size(p) in 1..16384){"Ungültige Schlüsseldaten"};val key=transform(Files.readString(p).trim(),false);require(valid(key)){"Gespeicherter Groq-Schlüssel ungültig"};key}
    private fun valid(key:String)=key.matches(Regex("gsk_[A-Za-z0-9_-]{10,512}"))
    fun save(root:Path,key:String)=synchronized(lock){val p=path(root);if(key.isEmpty()){Files.deleteIfExists(p);return@synchronized};require(valid(key)){"Bitte gültigen Groq API-Schlüssel (gsk_…) eingeben"};val protected=transform(key,true);check(!protected.contains(key)){"Schlüssel konnte nicht verschlüsselt werden"};Files.createDirectories(p.parent);val tmp=Files.createTempFile(p.parent,"groq-",".tmp");try{Files.writeString(tmp,protected,Charsets.US_ASCII);try{Files.move(tmp,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}catch(e:java.nio.file.AtomicMoveNotSupportedException){Files.move(tmp,p,StandardCopyOption.REPLACE_EXISTING)}}finally{Files.deleteIfExists(tmp)}}
}
