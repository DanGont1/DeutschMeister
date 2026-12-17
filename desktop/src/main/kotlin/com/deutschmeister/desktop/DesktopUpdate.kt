package com.deutschmeister.desktop

import com.deutschmeister.core.UpdateFeed
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.zip.ZipInputStream
import java.io.IOException

internal object DesktopUpdate {
    private val config = Properties().apply { DesktopUpdate::class.java.getResourceAsStream("/update-build.properties")?.use { load(it) } }
    val version: String = config.getProperty("versionName", "2.8.0")
    private val code: Long = config.getProperty("versionCode", "14").toLong()
    private val repo: String = config.getProperty("repository", "DanGont1/DeutschMeister")
    fun check(): UpdateFeed.Release? = UpdateFeed.latest(repo).takeIf { it.code > code }
    fun prepare(release: UpdateFeed.Release): Path {
        check(System.getProperty("os.name").startsWith("Windows", ignoreCase=true)) { "Windows-Update ist nur unter Windows verfügbar." }
        val local = System.getenv("LOCALAPPDATA") ?: throw IOException("LOCALAPPDATA fehlt.")
        val base = Path.of(local, "DeutschMeister").toAbsolutePath().normalize()
        val currentArchive=DesktopState.lastArchive()
        if(currentArchive.isNotBlank() && Path.of(currentArchive).toAbsolutePath().normalize().startsWith(base.resolve("Application")))
            throw IOException("Bitte die Bibliotheks-ZIP außerhalb des Anwendungsordners speichern und erneut öffnen.")
        val root = base.resolve("Updates")
        Files.createDirectories(root)
        val stage = Files.createTempDirectory(root, "dm-${release.code}-")
        val zip = stage.resolve("package.zip")
        val image = stage.resolve("image"); Files.createDirectory(image)
        try {
            UpdateFeed.download(repo, release, true, zip.toFile(), null)
            var bytes = 0L; var entries = 0
            ZipInputStream(Files.newInputStream(zip).buffered()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("/") || name.contains(':') || name.split('/').any { it == ".." }) throw IOException("Ungültiger ZIP-Pfad.")
                    val target = image.resolve(name).normalize()
                    if (!target.startsWith(image) || ++entries > 100_000) throw IOException("Ungültiges Update-Archiv.")
                    if (entry.isDirectory) Files.createDirectories(target) else {
                        Files.createDirectories(target.parent)
                        Files.newOutputStream(target,java.nio.file.StandardOpenOption.CREATE_NEW,java.nio.file.StandardOpenOption.WRITE).use { out ->
                            val buffer=ByteArray(65536)
                            while(true){val n=input.read(buffer);if(n<0)break;if(Thread.currentThread().isInterrupted)throw IOException("Update abgebrochen.");bytes+=n;if(bytes>3_000_000_000L)throw IOException("Update-Archiv ist zu groß.");out.write(buffer,0,n)}
                        }
                    }
                    input.closeEntry()
                }
            }
            val exe = image.resolve("DeutschMeister.exe")
            if(!Files.isRegularFile(exe) || !Files.isDirectory(image.resolve("app")) || !Files.isDirectory(image.resolve("runtime"))) throw IOException("Windows-Anwendung unvollständig.")
            Files.delete(zip)
            return stage
        } catch(e: Exception) { runCatching { stage.toFile().deleteRecursively() }; throw e }
    }
    fun launchInstaller(stage:Path) {
        val script=stage.resolve("install.ps1")
        DesktopUpdate::class.java.getResourceAsStream("/install-update.ps1")!!.use { Files.copy(it,script,StandardCopyOption.REPLACE_EXISTING) }
        val powershell=Path.of(System.getenv("SystemRoot")?:"C:\\Windows","System32","WindowsPowerShell","v1.0","powershell.exe")
        val p=ProcessBuilder(powershell.toString(),"-NoProfile","-NonInteractive","-ExecutionPolicy","Bypass","-File",script.toString())
        p.environment()["DM_UPDATE_STAGE"]=stage.toString()
        p.environment()["DM_UPDATE_PID"]=ProcessHandle.current().pid().toString()
        p.directory(stage.toFile());p.redirectErrorStream(true);p.redirectOutput(stage.resolve("install.log").toFile());p.start()
    }
}
