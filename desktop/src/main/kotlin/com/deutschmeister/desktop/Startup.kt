package com.deutschmeister.desktop

import javafx.application.Platform
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import javafx.scene.paint.Color
import javafx.scene.text.Text
import javafx.stage.Stage
import javafx.stage.StageStyle
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences

internal object Startup {
    private val prefs by lazy { Preferences.userRoot().node("com/deutschmeister/startup") }
    var enabled: Boolean
        get() = runCatching { prefs.getBoolean("intro", true) }.getOrDefault(true)
        set(value) { prefs.putBoolean("intro", value) }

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
        if (!enabled) return
        runCatching {
            val file = Files.createTempFile("dm-intro-", ".mp4").toFile()
            file.deleteOnExit()
            Startup::class.java.getResourceAsStream("/dm-intro.mp4")!!.use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            val done = CountDownLatch(1)
            var stage: Stage? = null
            var player: MediaPlayer? = null
            fun finish() {
                if (done.count == 0L) return
                runCatching { stage?.hide() }
                runCatching { player?.dispose() }
                done.countDown()
            }
            Platform.runLater {
                runCatching {
                    val media = Media(file.toURI().toString())
                    val mp = MediaPlayer(media)
                    player = mp
                    val view = MediaView(mp)
                    val hint = Text("Überspringen  ›")
                    hint.fill = Color.WHITE
                    hint.style = "-fx-font-size: 19px; -fx-effect: dropshadow(gaussian,black,5,1,0,1);"
                    val root = StackPane(view, hint)
                    StackPane.setAlignment(hint, javafx.geometry.Pos.BOTTOM_RIGHT)
                    StackPane.setMargin(hint, javafx.geometry.Insets(32.0))
                    view.fitWidthProperty().bind(root.widthProperty())
                    view.fitHeightProperty().bind(root.heightProperty())
                    view.isPreserveRatio = true
                    val scene = Scene(root, Color.BLACK)
                    scene.setOnMouseClicked { finish() }
                    scene.setOnKeyPressed { finish() }
                    val win = Stage(StageStyle.UNDECORATED)
                    stage = win
                    win.scene = scene
                    win.fullScreenExitHint = ""
                    win.fullScreenExitKeyCombination = javafx.scene.input.KeyCombination.NO_MATCH
                    win.isFullScreen = true
                    win.setOnCloseRequest { finish() }
                    mp.setOnEndOfMedia { finish() }
                    mp.setOnError { finish() }
                    media.setOnError { finish() }
                    mp.setOnReady {
                        if (done.count > 0) runCatching { win.show(); mp.play() }.onFailure { finish() }
                    }
                    if (mp.error != null || media.error != null) finish()
                }.onFailure { finish() }
            }
            if (!done.await(8, TimeUnit.SECONDS)) Platform.runLater { finish() }
        }.onFailure { System.err.println("Intro: $it") }
    }
}
