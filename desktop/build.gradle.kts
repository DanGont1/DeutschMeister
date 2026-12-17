import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
    id("org.jetbrains.compose") version "1.8.2"
}
kotlin { jvmToolchain(21) }
sourceSets { main { java.srcDir("../shared/src/main/java") } }
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20250107")
    // JavaFX Media provides MP3 and WAV playback independent of Android.
    val os = System.getProperty("os.name").lowercase()
    val fx = if (os.startsWith("win")) "win" else if (os.startsWith("mac")) {
        if (System.getProperty("os.arch") == "aarch64") "mac-aarch64" else "mac"
    } else if (System.getProperty("os.arch") == "aarch64") "linux-aarch64" else "linux"
    for (module in listOf("base", "graphics", "media")) implementation("org.openjfx:javafx-$module:21.0.6:$fx")
}
compose.desktop {
    application {
        mainClass = "com.deutschmeister.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "DeutschMeister"
            packageVersion = "0.1.0"
            description = "DeutschMeister Desktop – Diktat Vorschau"
            vendor = "DeutschMeister"
            includeAllModules = true
        }
    }
}
