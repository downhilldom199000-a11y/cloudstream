plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly(project(":desktopApp"))
    compileOnly(project(":library"))
    compileOnly(libs.jsoup)
    // Jsoup annotates nullable JVM APIs with JSpecify; Kotlin needs the annotation
    // classes available while compiling the provider source.
    compileOnly("org.jspecify:jspecify:1.0.0")
    compileOnly(libs.json)
    compileOnly(libs.kotlinx.coroutines.core)
    compileOnly(libs.jackson.module.kotlin)
    compileOnly(libs.nicehttp)
    compileOnly(libs.rhino)
    compileOnly(libs.ktor.client.java)
}

tasks.jar {
    archiveBaseName.set("asia2tv-desktop")
}

tasks.register<Zip>("packageAsia2tvDesktop") {
    dependsOn(tasks.jar)
    archiveFileName.set("Asia2tv-Desktop.cs3")
    destinationDirectory.set(layout.buildDirectory.dir("desktop-packages"))
    from(tasks.jar) { rename { "classes.jar" } }
    from("src/main/plugin/manifest.json")
}
