import java.io.File

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val repoRoot = rootProject.projectDir.parentFile.parentFile
val ffiCrateDir = repoRoot.resolve("apps/android/rust")
val cargoBin = providers.gradleProperty("cargoBin")
    .orElse(providers.environmentVariable("CARGO"))
    .orElse("cargo")
    .get()
val ndkRoot = providers.gradleProperty("ndkRoot")
    .orElse(providers.environmentVariable("ANDROID_NDK_HOME"))
    .orElse(providers.environmentVariable("ANDROID_NDK_LATEST_HOME"))
    .orElse("C:/Users/jakel/AppData/Local/Android/Sdk/ndk/30.0.15729638")
    .get()
val tmdbApiKey = providers.gradleProperty("tmdbApiKey").orElse("").get()
val cargoBinDir: File? = File(cargoBin).parentFile
val pathWithCargo: String = listOfNotNull(
    System.getenv("PATH"),
    cargoBinDir?.takeIf { it.exists() }?.absolutePath,
).joinToString(File.pathSeparator)

val buildArmCdylib = tasks.register<Exec>("buildArmCdylib") {
    workingDir = ffiCrateDir
    environment("NDK_HOME", ndkRoot)
    environment("PATH", pathWithCargo)
    if (tmdbApiKey.isNotEmpty()) {
        environment("TMDB_API_KEY", tmdbApiKey)
    }
    commandLine(
        cargoBin,
        "ndk",
        "-t", "aarch64-linux-android",
        "--platform", "26",
        "build", "--release",
    )
}

val copyNativeLib = tasks.register<Copy>("copyNativeLib") {
    from(repoRoot.resolve("target/aarch64-linux-android/release/libfilmlogger_rs_ffi.so"))
    into(layout.projectDirectory.dir("src/main/jniLibs/arm64-v8a"))
    dependsOn(buildArmCdylib)
}

android {
    namespace = "ca.jakelandau.filmlogger"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        applicationId = "ca.jakelandau.filmlogger"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            // The Rust cdylib and JNA's jnidispatch are arm64 only for now.
            abiFilters += "arm64-v8a"
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}

tasks.named("preBuild") {
    dependsOn(copyNativeLib)
}
