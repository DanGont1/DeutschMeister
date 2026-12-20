package com.deutschmeister.desktop

import org.json.JSONObject
import org.json.JSONArray
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import java.io.InputStream
import java.security.MessageDigest
import java.util.prefs.Preferences

/** Reads Android backup/material ZIP without changing it or copying its private data. */
internal data class Track(val key: String, val title: String, val audioEntry: String?, val words: Array<String>,
                          val duration: Int, val timing: Array<IntArray>?, val reviewed: Boolean,
                          val excluded: Boolean = false, val trashed: Boolean = false, val level: String = "UNKNOWN")
internal class BackupLibrary(val archive: Path, val tracks: List<Track>) {
    companion object {
        private val pack = Regex("diktat_library/pack_[0-9a-fA-F-]{36}/manifest\\.json")
        private val audio = Regex("[A-Za-z0-9_.-]+\\.mp3")
        private fun read(z: ZipFile, name: String, max: Int): JSONObject? {
            val entry = z.getEntry(name) ?: return null
            require(!entry.isDirectory && entry.size in 0..max.toLong()) { "Datei zu groß: $name" }
            return z.getInputStream(entry).use { input ->
                val bytes = input.readNBytes(max + 1)
                require(bytes.size <= max) { "Datei zu groß: $name" }
                JSONObject(bytes.toString(Charsets.UTF_8))
            }
        }
        private fun words(a: JSONArray?): Array<String> = if (a == null) emptyArray() else Array(a.length()) { a.getString(it) }
        private fun timing(a: JSONArray?, n: Int, duration: Int): Array<IntArray>? {
            if (a == null || n == 0 || a.length() != n || duration <= 0) return null
            val t = Array(n) { i -> a.getJSONArray(i).let { intArrayOf(it.getInt(0), it.getInt(1)) } }
            return if (t.indices.all { i -> t[i][0] >= 0 && t[i][0] < t[i][1] && t[i][1] <= duration &&
                        (i == 0 || (t[i][0] >= t[i-1][0] && t[i][1] >= t[i-1][1])) }) t else null
        }
        fun open(file: Path): BackupLibrary = ZipFile(file.toFile()).use { z ->
            val meta = read(z,"transfer.json",65536)
            val direct = z.getEntry("manifest.json") != null
            if (!direct) require(meta?.optString("format") == "DeutschMeister-Transfer-1") { "DeutschMeister Material-ZIP oder Vollbackup wählen." }
            val manifests = if (direct) listOf("manifest.json") else z.entries().asSequence().filter { pack.matches(it.name) }.map { it.name }.toList().sorted()
            require(manifests.isNotEmpty()) { "Keine Diktat-Bibliothek im ZIP gefunden." }
            // Only Diktat selection flags are read from the full state; the source archive stays unchanged.
            val flags = runCatching { read(z,"state.json",160*1024*1024)?.optJSONObject("preferences")?.optJSONObject("diktat_v1") }.getOrNull()
            fun flag(name: String): Boolean = flags?.optJSONObject(name)?.optBoolean("value",false) ?: false
            val result = mutableListOf<Track>()
            for (name in manifests) {
                val m = read(z,name,40*1024*1024) ?: continue
                require(m.optInt("format") == 1) { "Unbekanntes Audioformat" }
                val folder = name.substringBeforeLast('/', "")
                val prefix = if(folder.isEmpty()) "" else "$folder/"
                val packId = if(folder.isEmpty()) "pack_" + java.util.UUID.nameUUIDFromBytes(m.getString("collection").toByteArray(Charsets.UTF_8)) else folder.substringAfterLast('/')
                val rows = m.getJSONArray("tracks")
                require(rows.length() <= 500)
                for(i in 0 until rows.length()) {
                    val r = rows.getJSONObject(i)
                    val key = "$packId/${r.getString("id")}"; val text = r.optString("text")
                    var w = words(r.optJSONArray("words")); val duration = r.optInt("durationMs")
                    val audioName = r.optString("audio"); val a = if (r.optBoolean("textOnly")) null else {
                        require(audio.matches(audioName)) { "Ungültiger Audio-Dateiname" }; "$prefix$audioName"
                    }
                    if(a != null) require(z.getEntry(a)?.size?.let { it in 1..600L*1024*1024 } == true) { "Audio fehlt: $audioName" }
                    var t = if(r.optString("alignment") in setOf("verified","local-asr","generated-asr")) timing(r.optJSONArray("timings"),w.size,duration) else null
                    if(a != null) {
                        val cache = runCatching { read(z,a + if(w.isEmpty()) ".asr-transcript-v1.json" else ".asr-v4.json",40*1024*1024) }.getOrNull()
                        if(cache != null && cache.optLong("audioBytes",-1)==z.getEntry(a).size && (w.isEmpty() || cache.optString("text")==text)) {
                            val cw = if(w.isEmpty()) words(cache.optJSONArray("words")) else w
                            val ct = timing(cache.optJSONArray("timings"),cw.size,duration)
                            if(ct != null){w=cw;t=ct}
                        }
                    }
                    result += Track(key,"${m.getString("collection").replace(Regex(" · [0-9a-f]{16}$"),"")} · Track ${r.getInt("track")} · ${r.optString("title")}",a,w,duration,t,r.optJSONArray("words")?.length()?.let { it>0 } == true && r.optBoolean("textReviewed",true),flag("easy_$key"),flag("trash_$key"),flags?.optJSONObject("level_$key")?.optString("value","UNKNOWN") ?: "UNKNOWN")
                }
            }
            require(result.isNotEmpty()) { "Keine Tracks im Material-ZIP." }
            BackupLibrary(file,result)
        }
    }
    fun extractAudio(track: Track, target: Path): Path {
        val entry = track.audioEntry ?: error("Kein Original-Audio")
        ZipFile(archive.toFile()).use { z ->
            val e = z.getEntry(entry) ?: error("Original-Audio fehlt")
            require(e.size in 1..600L*1024*1024)
            z.getInputStream(e).use { input -> Files.newOutputStream(target).use { out ->
                val buffer = ByteArray(65536); var total=0L
                while(true){if(Thread.currentThread().isInterrupted) throw InterruptedException();val n=input.read(buffer);if(n<0)break;total+=n;require(total<=600L*1024*1024);out.write(buffer,0,n)}
            } }
        }
        return target
    }
}
internal object DesktopState {
    private val p=Preferences.userRoot().node("DeutschMeister/Desktop")
    private fun key(track: Track, prefix:String):String=prefix+MessageDigest.getInstance("SHA-256").digest(track.key.toByteArray()).joinToString(""){"%02x".format(it)}
    fun module(t:Track)=p.getInt(key(t,"m"),0)
    fun setModule(t:Track,v:Int){p.putInt(key(t,"m"),v);p.flush()}
    fun excluded(t:Track)=p.getBoolean(key(t,"e"),t.excluded)
    fun trashed(t:Track)=p.getBoolean(key(t,"t"),t.trashed)
    fun setExcluded(t:Track,v:Boolean){p.putBoolean(key(t,"e"),v);p.flush()}
    fun setTrash(t:Track,v:Boolean){p.putBoolean(key(t,"t"),v);p.flush()}
    fun done(t:Track){val k=key(t,"d");p.putInt(k,p.getInt(k,0)+1);p.flush()}
    fun sessions(t:Track)=p.getInt(key(t,"d"),0)
    fun level(t:Track):com.deutschmeister.core.StudyLevel {
        val raw=p.get(key(t,"l"),null)
        val l=com.deutschmeister.core.StudyLevel.parse(raw?:t.level)
        return if(raw==null&&l==com.deutschmeister.core.StudyLevel.UNKNOWN)com.deutschmeister.core.StudyLevel.sourceLevel(t.title) else l
    }
    fun hasLevelOverride(t:Track)=p.get(key(t,"l"),null)!=null
    fun setLevel(t:Track,l:com.deutschmeister.core.StudyLevel){p.put(key(t,"l"),l.name);p.flush()}
    fun lastArchive()=p.get("archive","")
    fun saveArchive(path:Path){p.put("archive",path.toAbsolutePath().toString());p.flush()}
}
