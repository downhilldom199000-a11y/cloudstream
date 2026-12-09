import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm {}
    sourceSets {
        jvmMain.dependencies {
            implementation(libs.bundles.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.kotlinx.collections.immutable)
            implementation(libs.kotlinx.serialization.json)
            implementation("de.femtopedia.dex2jar:dex2jar:2.4.39")
            implementation("org.openani.mediamp:mediamp-all:0.5.3")
            // Windows-only native playback runtime: MPV + FFmpeg, loaded from bundled runtime jars.
            runtimeOnly("org.openani.mediamp:mediamp-mpv-runtime-windows-x64:0.5.3")
            runtimeOnly("org.openani.mediamp:mediamp-ffmpeg-runtime-windows-x64:0.5.3")
            implementation(compose.desktop.currentOs) {
                // compose.desktop.currentOs imports the wrong material 2, so we exclude it
                exclude(group = "org.jetbrains.compose.material", module = "material")
            }
            implementation(project(":shared"))
            implementation(project(":library"))
        }
    }
}

// java.lang.System::load has been called by org.jetbrains.skiko.LibraryLoader in an unnamed module
tasks.withType<JavaExec> {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

compose.desktop {
    application {
        mainClass = "com.lagradost.cloudstream4.MainKt"

        // Keep release packaging unminified for now. ProGuard 7.8.0 fails on
        // optional integrations referenced by shared JVM dependencies (OkHttp's
        // Graal/Conscrypt/OpenJSSE adapters, BouncyCastle, Jsoup RE2J, and the
        // Compose Material 2 classes intentionally excluded above). These are
        // not required by the desktop runtime; skipping shrinking avoids
        // stripping or rejecting classes needed at runtime. The release
        // EXE/MSI packaging tasks still produce optimized native installers
        // through jpackage, without ProGuard shrinking.
        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            // This fork targets Windows desktop only. Keep Android builds in :app unchanged.
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "CloudStream"
            packageVersion = "1.0.2"

            // Bundle the official Windows VLC runtime alongside the application.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            // Do not set iconFile until a real .ico asset is committed.
            // Compose Desktop/jpackage uses its default application icon otherwise.
            windows {
                // Keep this UUID stable so future MSI releases upgrade this installation.
                upgradeUuid = "6f3b2a91-8d74-4c16-a5e2-91b7d03f6248"
            }
        }
    }
}
