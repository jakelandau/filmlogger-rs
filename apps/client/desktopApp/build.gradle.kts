import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
}

val repoRoot = rootProject.projectDir.parentFile.parentFile
val hostCdylib = repoRoot.resolve(
    if (System.getProperty("os.name").startsWith("Windows")) {
        "target/debug/filmlogger_rs_ffi.dll"
    } else {
        "target/debug/libfilmlogger_rs_ffi.so"
    },
)

// The packaged app ships the uniffi library in its resources directory. The
// launcher exposes that directory through `compose.application.resources.dir`;
// Main.kt points JNA at `resources/native` before the first FFI call.
val copyDesktopNativeLib = tasks.register<Copy>("copyDesktopNativeLib") {
    from(hostCdylib)
    // Compose's appResourcesRootDir recognizes common/<...>, <os>/<...>, and
    // <os>-<arch>/<...>; `common` covers Windows x64 and both Linux legs.
    into(layout.buildDirectory.dir("appResources/common/native"))
    dependsOn(":shared:buildHostCdylib")
}

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(copyDesktopNativeLib)
}

// Dev runs load the cdylib directly from the Cargo workspace target directory.
tasks.withType<JavaExec>().configureEach {
    if (name == "run") {
        systemProperty("jna.library.path", repoRoot.resolve("target/debug").absolutePath)
    }
}

compose.desktop {
    application {
        mainClass = "ca.jakelandau.filmlogger.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "FilmLogger"
            packageVersion = "0.1.0"
            description = "FilmLogger desktop client"
            vendor = "Jakelandau"

            appResourcesRootDir.set(layout.buildDirectory.dir("appResources"))

            // Windows screen-reader support; see docs/KMP_MIGRATION.md.
            modules("jdk.accessibility")
        }
    }
}
