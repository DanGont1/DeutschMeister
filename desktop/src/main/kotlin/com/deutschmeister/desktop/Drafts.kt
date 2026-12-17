package com.deutschmeister.desktop
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
/** Local private drafts, independent of the installed executable. */
internal object Drafts {
    private fun path(key:String):Path {
        val root=Path.of(System.getenv("LOCALAPPDATA")?:System.getProperty("user.home"),"DeutschMeister","Drafts")
        Files.createDirectories(root)
        val hash=MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)}
        return root.resolve(hash+".txt")
    }
    fun read(key:String):String=runCatching{Files.readString(path(key))}.getOrDefault("")
    fun write(key:String,text:String){val target=path(key);val part=Files.createTempFile(target.parent,"draft-",".tmp");try{Files.writeString(part,text);Files.move(part,target,StandardCopyOption.REPLACE_EXISTING)}finally{Files.deleteIfExists(part)}}
}
