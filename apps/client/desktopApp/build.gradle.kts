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
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    testImplementation(kotlin("test"))
}

val repoRoot = rootProject.projectDir.parentFile.parentFile
val isWindows = System.getProperty("os.name").startsWith("Windows")
val isLinux = System.getProperty("os.name").startsWith("Linux")
val releaseCdylib = repoRoot.resolve(
    if (isWindows) "target/release/filmlogger_rs_ffi.dll" else "target/release/libfilmlogger_rs_ffi.so",
)
val appVersion = providers.gradleProperty("appVersion")
    .orElse(providers.gradleProperty("appVersionName"))
    .orElse("0.1.0")
    .get()
val distPackageVersion = providers.gradleProperty("packageVersion")
    .orElse(appVersion.substringBefore('-').substringBefore('+'))
    .get()
val installerArch = System.getProperty("os.arch").lowercase().let {
    if (it.contains("aarch64") || it.contains("arm64")) "arm64" else "x64"
}
val numericVersion = distPackageVersion.split('.').let { parts ->
    val numeric = parts.take(4).map { it.filter(Char::isDigit).ifEmpty { "0" } }
    (numeric + List(4 - numeric.size) { "0" }).joinToString(".")
}

// The packaged app ships the release cdylib in its resources directory. The
// launcher exposes that directory through `compose.application.resources.dir`;
// Main.kt points JNA at `resources/native` before the first FFI call.
// `Sync` removes a stale cdylib from the other OS when the same checkout is
// packaged on both Windows and Linux.
val copyDesktopNativeLib = tasks.register<Sync>("copyDesktopNativeLib") {
    from(releaseCdylib)
    // Compose's appResourcesRootDir recognizes common/<...>, <os>/<...>, and
    // <os>-<arch>/<...>; `common` covers Windows x64/arm64 and both Linux legs.
    into(layout.buildDirectory.dir("appResources/common/native"))
    dependsOn(":shared:buildReleaseHostCdylib")
}

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(copyDesktopNativeLib)
}

// The Compose plugin does not treat app resources as an input of the app-image
// tasks, so a cross-OS rebuild could reuse a stale image with the wrong native
// library. Make the native library an explicit input and clean the image first.
val appImageDir = layout.buildDirectory.dir("compose/binaries/main/app")
tasks.matching { it.name == "createDistributableImpl" }.configureEach {
    inputs.file(releaseCdylib)
    doFirst { delete(appImageDir) }
}
tasks.matching {
    it.name in setOf("packageWindowsInstaller", "packageDeb", "packageRpm")
}.configureEach {
    inputs.file(releaseCdylib)
}

// Windows installers are built with Inno Setup from the jpackage app-image.
// This keeps the x64 and ARM64 installer path independent of WiX and works on
// ARM64 Windows with a GA ARM64 JDK.
val packageWindowsInstaller = tasks.register<Exec>("packageWindowsInstaller") {
    group = "compose desktop"
    description = "Builds the Windows Inno Setup installer from the app image."
    onlyIf { isWindows }
    val appImage = layout.buildDirectory.dir("compose/binaries/main/app/FilmLogger")
    val installerDir = layout.buildDirectory.dir("compose/binaries/main/inno")
    val script = layout.projectDirectory.file("installer/filmlogger.iss")
    val icon = layout.projectDirectory.file("icons/filmlogger.ico")
    val outputBase = "filmlogger-${appVersion}-windows-${installerArch}"
    dependsOn("createDistributable")
    inputs.dir(appImage)
    inputs.file(script)
    inputs.file(icon)
    outputs.dir(installerDir)
    doFirst {
        val explicitIscc = providers.gradleProperty("iscc").orNull
            ?: providers.environmentVariable("ISCC").orNull
        val iscc = if (!explicitIscc.isNullOrBlank()) {
            file(explicitIscc)
        } else {
            val roots = listOfNotNull(
                System.getenv("ProgramFiles"),
                System.getenv("ProgramFiles(x86)"),
                System.getenv("LOCALAPPDATA")?.let { "$it\\Programs" },
            )
            roots.flatMap { root ->
                listOf("Inno Setup 7", "Inno Setup 6").map { File(root, "$it\\ISCC.exe") }
            }.firstOrNull { it.isFile }
        }
        if (iscc == null || !iscc.isFile) {
            error("ISCC.exe not found; install Inno Setup 6/7 or pass -Piscc=/path/to/ISCC.exe")
        }
        val appImageDir = appImage.get().asFile
        if (!appImageDir.isDirectory) {
            error("Missing app image: $appImageDir")
        }
        val outDir = installerDir.get().asFile
        outDir.mkdirs()
        val args = mutableListOf(
            iscc.absolutePath,
            "/DAppVersion=$appVersion",
            "/DNumericVersion=$numericVersion",
            "/DSourceDir=${appImageDir.absolutePath}",
            "/DOutputDir=${outDir.absolutePath}",
            "/DOutputBaseFilename=$outputBase",
            "/DSetupIcon=${icon.asFile.absolutePath}",
        )
        if (installerArch == "arm64") {
            args += "/DArm64=1"
        }
        args += script.asFile.absolutePath
        commandLine(args)
    }
}

// Dev runs load the debug cdylib directly from the Cargo workspace target dir.
tasks.withType<JavaExec>().configureEach {
    if (name == "run") {
        systemProperty("jna.library.path", repoRoot.resolve("target/debug").absolutePath)
    }
}

compose.desktop {
    application {
        mainClass = "ca.jakelandau.filmlogger.desktop.MainKt"

        nativeDistributions {
            if (isLinux) {
                targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            }
            packageName = "FilmLogger"
            packageVersion = distPackageVersion
            description = "FilmLogger desktop client"
            vendor = "Jakelandau"
            copyright = "AGPL-3.0-or-later"

            appResourcesRootDir.set(layout.buildDirectory.dir("appResources"))

            // Windows screen-reader support; Linux CMP has no accessibility
            // bridge and the module is not present in Linux JDKs.
            if (isWindows) {
                modules("jdk.accessibility")
            }

            linux {
                packageName = "filmlogger"
                debMaintainer = "jakelandau"
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo"
                shortcut = true
                // A white plate keeps the black reel visible on dark panels.
                iconFile.set(project.file("src/main/resources/icons/filmlogger-linux.png"))
            }

            windows {
                iconFile.set(project.file("icons/filmlogger.ico"))
            }
        }
    }
}
