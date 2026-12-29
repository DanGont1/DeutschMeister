import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.20"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
    id("org.jetbrains.compose") version "1.8.2"
}
val releaseCode = System.getenv("DM_VERSION_CODE") ?: "14"
val releaseName = System.getenv("DM_VERSION_NAME") ?: "2.8.0"
val releaseRepository = System.getenv("DM_RELEASE_REPO") ?: "DanGont1/DeutschMeister"
tasks.processResources {
    from("../app/src/main/assets") { include("daily_knowledge_seed_v37.json","studio.jpg") }
    inputs.property("releaseCode", releaseCode)
    inputs.property("releaseName", releaseName)
    inputs.property("releaseRepository", releaseRepository)
    filesMatching("update-build.properties") {
        expand("releaseCode" to releaseCode, "releaseName" to releaseName, "releaseRepository" to releaseRepository)
    }
}
kotlin { jvmToolchain(21) }
sourceSets { main { java.srcDirs("../shared/src/main/java","../shared/src/publishing/java") } }
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("org.json:json:20250107")
    implementation("net.java.dev.jna:jna-platform:5.18.1")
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
            windows { iconFile.set(project.file("dm_teeth.ico")) }

            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "DeutschMeister"
            packageVersion = releaseName
            description = "DeutschMeister Desktop – Diktat Vorschau"
            vendor = "DeutschMeister"
            includeAllModules = true
        }
    }
}

// The release workflow packages this entire application image. Keep the offline
// audio engines in the image rather than the Gradle cache or the user's PATH.
if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
    tasks.matching { it.name == "createDistributable" }.configureEach {
        inputs.files("tools/bundle_audio.py", "tools/build-ffmpeg.sh")
        outputs.upToDateWhen { false }
        doLast {
            project.exec {
                workingDir(project.projectDir)
                commandLine("python", "tools/bundle_audio.py", "build/compose/binaries/main/app/DeutschMeister")
            }
        }
    }
}

// DM_PRACTICE_V3
dependencies { implementation("org.apache.pdfbox:pdfbox:3.0.4") }
