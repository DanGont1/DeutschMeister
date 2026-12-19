package com.deutschmeister.desktop

import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences

internal object Startup {
    private val prefs by lazy { Preferences.userRoot().node("com/deutschmeister/startup") }

    fun launch() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        kotlin.concurrent.thread(isDaemon = true, name = "dm-links") {
            runCatching {
                val exe = System.getProperty("jpackage.app-path") ?: return@runCatching
                if (prefs.get("links", "") == exe) return@runCatching
                val ps = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe")
                val script = Startup::class.java.getResourceAsStream("/dm-links.ps1")!!.bufferedReader().use { it.readText() }
                val builder = ProcessBuilder(ps.toString(), "-NoProfile", "-NonInteractive", "-Command", script)
                builder.environment()["DM_LINK_EXE"] = exe
                val process = builder.inheritIO().start()
                if (!process.waitFor(15, TimeUnit.SECONDS)) process.destroy()
                else if (process.exitValue() == 0) prefs.put("links", exe)
            }.onFailure { System.err.println("Verknüpfungen: $it") }
        }
    }
}
