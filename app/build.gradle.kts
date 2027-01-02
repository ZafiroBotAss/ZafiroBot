import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// local.properties (optional, debug builds only): TELEGRAM_BOT_TOKEN, TELEGRAM_DEFAULT_CHAT_ID
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun buildConfigString(value: String?): String =
    "\"" + (value ?: "").replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.dremarc.zafiro"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dremarc.grokbot" + (providers.gradleProperty("testSuffix").orNull ?: "")
        manifestPlaceholders["appLabel"] = providers.gradleProperty("testSuffix").orNull
            ?.let { "Zafiro " + it.trimStart('.') } ?: "@string/app_name"
        minSdk = 26
        // 28: los binarios descargados (proot, Ubuntu) solo se ejecutan con targetSdk <= 28
        // por la restricción de ejecución desde el directorio de datos (Android 10+).
        targetSdk = 28
        versionCode = 37
        versionName = "2.1.0"

        // Solo arm64-v8a: el motor Linux y el PTY de Termux se prueban solo en ese ABI.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "TELEGRAM_BOT_TOKEN", buildConfigString(localProps.getProperty("TELEGRAM_BOT_TOKEN")))
            buildConfigField("String", "TELEGRAM_DEFAULT_CHAT_ID", buildConfigString(localProps.getProperty("TELEGRAM_DEFAULT_CHAT_ID")))
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            buildConfigField("String", "TELEGRAM_BOT_TOKEN", "\"\"")
            buildConfigField("String", "TELEGRAM_DEFAULT_CHAT_ID", "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    lint {
        // targetSdk 28 es a propósito (ver arriba): el lint de release lo marca como error y frena la build.
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            // El motor de Vosk (~10 MB) no va en la APK: se baja aparte si el usuario lo pide.
            excludes += "**/libvosk.so"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
    implementation(libs.androidx.work.runtime)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.haze)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.exifinterface)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.termux.terminal.emulator)
    implementation(libs.termux.terminal.view)

    // Voz sin conexión con Vosk: sin dependencias transitivas para no traer la JNA de escritorio.
    implementation(libs.vosk.android) { isTransitive = false }
    implementation(libs.jna) { artifact { type = "aar" } }

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
