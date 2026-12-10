plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// O chat usa o Firebase. Sem o arquivo google-services.json o app compila normalmente,
// só que o chat fica desligado (veja docs/CHAT.md).
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Versões usadas (aparecem na tela Sobre do app)
val kotlinVersion = "2.0.21"
val agpVersion = "8.7.3"
val gradleVersion = "8.9"
val javaVersion = "17"
val composeBomVersion = "2024.10.01"
val media3Version = "1.5.1"
val newPipeVersion = "0.26.5"
val okhttpVersion = "4.12.0"
val coilVersion = "2.7.0"

android {
    namespace = "com.ordeliduarte.walksound"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ordeliduarte.walksound"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.7.0"

        buildConfigField("String", "KOTLIN_VERSION", "\"$kotlinVersion\"")
        buildConfigField("String", "AGP_VERSION", "\"$agpVersion\"")
        buildConfigField("String", "GRADLE_VERSION", "\"$gradleVersion\"")
        buildConfigField("String", "JAVA_VERSION", "\"$javaVersion\"")
        buildConfigField("String", "COMPOSE_BOM_VERSION", "\"$composeBomVersion\"")
        buildConfigField("String", "MEDIA3_VERSION", "\"$media3Version\"")
        buildConfigField("String", "NEWPIPE_VERSION", "\"$newPipeVersion\"")
        buildConfigField("String", "OKHTTP_VERSION", "\"$okhttpVersion\"")
        buildConfigField("String", "COIL_VERSION", "\"$coilVersion\"")
        buildConfigField("int", "COMPILE_SDK", "35")
    }

    // Se houver uma chave própria (GitHub Secrets), assina com ela.
    // Caso contrário, assina com a chave de debug para o APK ser instalável.
    val keystorePath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (keystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // Necessário para o NewPipeExtractor em Androids antigos
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module"
            )
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.3")

    implementation(platform("androidx.compose:compose-bom:$composeBomVersion"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")

    // Reprodução de áudio
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("com.google.guava:guava:33.3.1-android")

    // Busca e links de áudio (YouTube Music)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v$newPipeVersion")
    implementation("com.squareup.okhttp3:okhttp:$okhttpVersion")

    // Chat privado (Firebase) e proteção do app
    implementation(platform("com.google.firebase:firebase-bom:33.5.1"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore") {
        exclude(group = "com.google.firebase", module = "protolite-well-known-types")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.8.5")

    // Capas
    implementation("io.coil-kt:coil-compose:$coilVersion")
}
