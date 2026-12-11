import java.util.Properties

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

fun getPropOrEnv(key: String): String? {
    return localProperties.getProperty(key)?.ifEmpty { null }
        ?: System.getenv(key)?.ifEmpty { null }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.walrus.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.walrus.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // youtubedl-android y ffmpeg empaquetan binarios nativos (.so) para estas arquitecturas
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    // Divide la APK por arquitectura para reducir el tamaño de ~200MB a ~40MB por APK
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("release") {
            val storeFilePath = getPropOrEnv("RELEASE_STORE_FILE")
                ?: getPropOrEnv("KEYSTORE_FILE")
            val storePass = getPropOrEnv("RELEASE_STORE_PASSWORD")
                ?: getPropOrEnv("KEYSTORE_PASSWORD")
            val keyAliasName = getPropOrEnv("RELEASE_KEY_ALIAS")
                ?: getPropOrEnv("KEY_ALIAS")
            val keyPass = getPropOrEnv("RELEASE_KEY_PASSWORD")
                ?: getPropOrEnv("KEY_PASSWORD")

            if (!storeFilePath.isNullOrEmpty()) {
                val expandedPath = storeFilePath.replace("~", System.getProperty("user.home"))
                val keystoreFile = file(expandedPath)
                if (keystoreFile.exists()) {
                    storeFile = keystoreFile
                    storePassword = storePass
                    keyAlias = keyAliasName
                    keyPassword = keyPass
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigningConfig = signingConfigs.getByName("release")
            if (releaseSigningConfig.storeFile?.exists() == true) {
                signingConfig = releaseSigningConfig
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "es")
    }

    // Equivalente moderno en AGP a android:extractNativeLibs="true".
    // Obligatorio para que youtubedl-android extraiga Python, yt-dlp y FFmpeg al instalar la app.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    // Nota: youtubedl-android migró oficialmente de JitPack (yausername) a Maven Central
    // bajo el grupo io.github.junkfood02.youtubedl-android manteniendo los paquetes com.yausername.*
    val youtubedlAndroidVersion = "0.18.1"

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // HTTP Client (GitHub Releases / Auto-update)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Jetpack Compose + Material 3 (Material You)
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Motor yt-dlp + FFmpeg local para Android
    implementation("io.github.junkfood02.youtubedl-android:library:$youtubedlAndroidVersion")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$youtubedlAndroidVersion")

    // Carga de miniaturas
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
