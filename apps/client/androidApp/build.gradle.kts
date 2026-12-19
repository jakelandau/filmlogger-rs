import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val repoRoot = rootProject.projectDir.parentFile.parentFile
val ffiCrateDir = repoRoot.resolve("crates/filmlogger-ffi")
val cargoBin = providers.gradleProperty("cargoBin")
    .orElse(providers.environmentVariable("CARGO"))
    .orElse("cargo")
    .get()
val ndkRoot = providers.gradleProperty("ndkRoot")
    .orElse(providers.environmentVariable("ANDROID_NDK_HOME"))
    .orElse(providers.environmentVariable("ANDROID_NDK_LATEST_HOME"))
    .orNull
val tmdbApiKey = providers.gradleProperty("tmdbApiKey").orElse("").get()
val appVersionName = providers.gradleProperty("appVersionName")
    .orElse(providers.gradleProperty("appVersion"))
    .orElse("0.1.0")
    .get()
val appVersionCode = providers.gradleProperty("appVersionCode").orElse("1").get().toInt()
val cargoBinDir: File? = File(cargoBin).parentFile
val pathWithCargo: String = listOfNotNull(
    System.getenv("PATH"),
    cargoBinDir?.takeIf { it.exists() }?.absolutePath,
).joinToString(File.pathSeparator)

val buildArmCdylib = tasks.register<Exec>("buildArmCdylib") {
    workingDir = ffiCrateDir
    environment("NDK_HOME", ndkRoot.orEmpty())
    environment("PATH", pathWithCargo)
    if (tmdbApiKey.isNotEmpty()) {
        environment("TMDB_API_KEY", tmdbApiKey)
    }
    doFirst {
        if (ndkRoot.isNullOrBlank()) {
            error(
                "Android NDK not configured: set ANDROID_NDK_HOME/ANDROID_NDK_LATEST_HOME " +
                    "or pass -PndkRoot=/path/to/ndk",
            )
        }
    }
    commandLine(
        cargoBin,
        "ndk",
        "-t", "aarch64-linux-android",
        "--platform", "26",
        "build", "--release",
    )
}

val generatedJniLibsDir = layout.buildDirectory.dir("generated/jniLibs")
val copyNativeLib = tasks.register<Copy>("copyNativeLib") {
    from(repoRoot.resolve("target/aarch64-linux-android/release/libfilmlogger_rs_ffi.so"))
    into(generatedJniLibsDir.map { it.dir("arm64-v8a") })
    dependsOn(buildArmCdylib)
}

val signingProperties = Properties().apply {
    val path = System.getenv("ANDROID_SIGNING_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.filmlogger/release-signing.properties"
    val file = file(path)
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val releaseStoreFile = System.getenv("ANDROID_KEYSTORE_PATH")
    ?: signingProperties.getProperty("storeFile")
val releaseStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
    ?: signingProperties.getProperty("storePassword")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
    ?: signingProperties.getProperty("keyAlias")
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    ?: signingProperties.getProperty("keyPassword")
val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "ca.jakelandau.filmlogger"
    compileSdk {
        version = release(libs.versions.androidCompileSdk.get().toInt()) {
            minorApiLevel = libs.versions.androidCompileSdkMinor.get().toInt()
        }
    }

    sourceSets {
        // Ignore any legacy src/main/jniLibs output from older checkouts; the
        // only packaged native library is the generated copy.
        val jniLibs = getByName("main").jniLibs
        jniLibs.directories.clear()
        jniLibs.directories.add("build/generated/jniLibs")
    }

    defaultConfig {
        applicationId = "ca.jakelandau.filmlogger"
        minSdk = libs.versions.androidMinSdk.get().toInt()
        targetSdk = libs.versions.androidTargetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            // The Rust cdylib and JNA's jnidispatch are arm64 only for now.
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        lintConfig = file("lint.xml")
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}

tasks.named("preBuild") {
    dependsOn(copyNativeLib)
}

val requireReleaseSigning = providers.gradleProperty("requireReleaseSigning")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get()
if (requireReleaseSigning) {
    tasks.matching {
        it.name.contains("Release") && (
            it.name.startsWith("assemble") ||
                it.name.startsWith("bundle") ||
                it.name.startsWith("package")
            )
    }.configureEach {
        doFirst {
            if (!hasReleaseSigning) {
                error(
                    "Release signing is not configured: set ANDROID_KEYSTORE_PATH, " +
                        "ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD " +
                        "or ~/.filmlogger/release-signing.properties.",
                )
            }
        }
    }
}
