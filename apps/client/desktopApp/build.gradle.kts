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

// The packaged app ships the release cdylib in its resources directory. The
// launcher exposes that directory through `compose.application.resources.dir`;
// Main.kt points JNA at `resources/native` before the first FFI call.
// `Sync` removes a stale cdylib from the other OS when the same checkout is
// packaged on both Windows and Linux.
val copyDesktopNativeLib = tasks.register<Sync>("copyDesktopNativeLib") {
    from(releaseCdylib)
    // Compose's appResourcesRootDir recognizes common/<...>, <os>/<...>, and
    // <os>-<arch>/<...>; `common` covers Windows x64 and both Linux legs.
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
tasks.matching { it.name == "createDistributable" }.configureEach {
    inputs.file(releaseCdylib)
    doFirst { delete(appImageDir) }
}
tasks.matching {
    it.name in setOf("packageMsi", "packageDeb", "packageRpm")
}.configureEach {
    inputs.file(releaseCdylib)
}

// jpackage's WiX UI has an optional ExitDialog checkbox but no launch action
// wired to it. Patch the built MSI to show "Launch FilmLogger" (checked by
// default) and start the installed exe on Finish. Runs after packageMsi on
// Windows and is idempotent.
val patchMsiLaunchOption = tasks.register<Exec>("patchMsiLaunchOption") {
    group = "compose desktop"
    description = "Adds the Launch FilmLogger checkbox to the MSI exit dialog."
    onlyIf { isWindows }
    val msiDir = layout.buildDirectory.dir("compose/binaries/main/msi").get().asFile
    commandLine(
        "powershell",
        "-NoProfile",
        "-NonInteractive",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        file("scripts/patch-msi.ps1").absolutePath,
        "-MsiDir",
        msiDir.absolutePath,
    )
}
tasks.matching { it.name == "packageMsi" }.configureEach {
    finalizedBy(patchMsiLaunchOption)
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
            targetFormats(
                *buildList {
                    if (isWindows) add(TargetFormat.Msi)
                    if (isLinux) {
                        add(TargetFormat.Deb)
                        add(TargetFormat.Rpm)
                    }
                }.toTypedArray(),
            )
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
                menuGroup = "FilmLogger"
                shortcut = true
                iconFile.set(project.file("icons/filmlogger.ico"))
                // Keeps MSI upgrades in place instead of installing side by side.
                upgradeUuid = "6f2c5b3d-5c1e-4f2a-9b7e-2f6a1d8c4e90"
            }
        }
    }
}
