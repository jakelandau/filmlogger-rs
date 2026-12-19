import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.io.File

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val repoRoot = rootProject.projectDir.parentFile.parentFile
val ffiCrateDir = repoRoot.resolve("crates/filmlogger-ffi")
val workspaceTargetDir = repoRoot.resolve("target")
val isWindows = System.getProperty("os.name").startsWith("Windows")
val hostCdylib = workspaceTargetDir.resolve(
    if (isWindows) "debug/filmlogger_rs_ffi.dll" else "debug/libfilmlogger_rs_ffi.so",
)
val cargoBin = providers.gradleProperty("cargoBin").orElse("cargo").get()
val tmdbApiKey = providers.gradleProperty("tmdbApiKey").orElse("").get()
val generatedUniffiDir = layout.buildDirectory.dir("generated/uniffi")
val appVersion = providers.gradleProperty("appVersion")
    .orElse(providers.gradleProperty("appVersionName"))
    .orElse("0.1.0")
    .get()
val generatedBuildInfoDir = layout.buildDirectory.dir("generated/buildinfo")

val generateBuildInfo = tasks.register("generateBuildInfo") {
    val version = appVersion
    val outputDir = generatedBuildInfoDir.get().asFile
    inputs.property("version", version)
    outputs.dir(outputDir)
    doLast {
        val file = File(outputDir, "ca/jakelandau/filmlogger/BuildInfo.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            package ca.jakelandau.filmlogger

            /** The client version, set from the release tag by Gradle. */
            const val APP_VERSION: String = "$version"
            """.trimIndent() + "\n",
        )
    }
}

val buildHostCdylib = tasks.register<Exec>("buildHostCdylib") {
    workingDir = ffiCrateDir
    if (tmdbApiKey.isNotEmpty()) {
        environment("TMDB_API_KEY", tmdbApiKey)
    }
    commandLine(cargoBin, "build")
}

// The packaged desktop app ships the release cdylib; dev runs use the debug one.
val buildReleaseHostCdylib = tasks.register<Exec>("buildReleaseHostCdylib") {
    workingDir = ffiCrateDir
    if (tmdbApiKey.isNotEmpty()) {
        environment("TMDB_API_KEY", tmdbApiKey)
    }
    commandLine(cargoBin, "build", "--release")
}

val generateUniffiBindings = tasks.register<Exec>("generateUniffiBindings") {
    workingDir = ffiCrateDir
    commandLine(
        cargoBin, "run", "--example", "bindgen",
        "--", "generate", "-l", "kotlin", "--no-format",
        "--crate", "filmlogger_rs_ffi",
        "--out-dir", generatedUniffiDir.get().asFile.absolutePath,
        hostCdylib.absolutePath,
    )
    dependsOn(buildHostCdylib)
}

kotlin {
    android {
        namespace = "ca.jakelandau.filmlogger.shared"
        compileSdk {
            version = release(libs.versions.androidCompileSdk.get().toInt()) {
                minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.androidMinSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }

        // Keeps Android resource processing on for this library. Bundled SVG
        // art lives in jvmCommonMain/resources (packaged as APK assets); future
        // Compose resources land here too.
        androidResources {
            enable = true
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain = getByName("commonMain")
        val commonTest = getByName("commonTest")
        val jvmCommonMain = create("jvmCommonMain") {
            dependsOn(commonMain)
            kotlin.srcDir(generatedUniffiDir)
            kotlin.srcDir(generatedBuildInfoDir)
        }
        val jvmCommonTest = create("jvmCommonTest") {
            dependsOn(commonTest)
        }
        getByName("androidMain").dependsOn(jvmCommonMain)
        getByName("desktopMain").dependsOn(jvmCommonMain)
        getByName("desktopTest").dependsOn(jvmCommonTest)
        getByName("desktopTest").dependencies {
            // Supplies the Skiko native so SVG decoding (cert icons, TMDB
            // logo) is exercised by the desktop tests, not just text layout.
            implementation(libs.compose.ui)
        }

        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.kotlinx.coroutines.core)
        }

        jvmCommonMain.dependencies {
            // Compile against JNA; each platform supplies its runtime artifact.
            compileOnly(libs.jna)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.okhttp)
            implementation(libs.coil.svg)
            implementation(libs.gson)
        }

        getByName("desktopMain").dependencies {
            implementation(libs.jna)
            // Desktop verifies Ed25519 update signatures; Android hands the
            // download to the browser and does not ship Bouncy Castle.
            implementation(libs.bouncycastle)
        }

        getByName("androidMain").dependencies {
            implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.withType<KotlinCompile>().configureEach {
    dependsOn(generateUniffiBindings, generateBuildInfo)
}

// Print the failing assertion or exception message in CI, where the HTML test
// report is not available.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    // Pure-FFI tests (catalog helpers, snapshot conversion) load the host debug
    // cdylib through JNA, just like desktop runs do.
    systemProperty("jna.library.path", workspaceTargetDir.resolve("debug").absolutePath)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
