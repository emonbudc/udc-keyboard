plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "xyz.repdoc.udckeyboard"
    compileSdk = 34

    defaultConfig {
        applicationId = "xyz.repdoc.udckeyboard"
        minSdk = 24
        targetSdk = 34
        versionCode = 23
        versionName = "0.7.7"
    }

    // Release signing (owner decision 2026-12-28): own keystore in the
    // owner's name, stored only as GitHub Secrets. Env vars are set by
    // the Actions release job; without them release stays unsigned and
    // debug builds are unaffected. Never commit a keystore or password.
    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("UDC_KEYSTORE_FILE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("UDC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("UDC_KEY_ALIAS") ?: "udckeyboard"
                keyPassword = System.getenv("UDC_KEYSTORE_PASSWORD")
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
            if (!System.getenv("UDC_KEYSTORE_FILE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // ML Kit ships native libraries per ABI; a universal APK was
    // 67 MB. Split per ABI instead (owner phone = arm64-v8a) so the
    // installable APK stays as small as the small-model choice meant.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets {
        getByName("main") {
            // Vendored Ridmik Parser (BSD-3-Clause, see THIRD_PARTY_NOTICES.md)
            java.srcDirs("src/main/java", "../third_party/ridmik-parser/src")
        }
    }
}

// Vendored parser's own JUnit tests are not part of the app compile.
tasks.withType<JavaCompile>().configureEach {
    exclude("net/hasnath/ridmikparser/test/**")
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    exclude("net/hasnath/ridmikparser/test/**")
}

dependencies {
    // Real-time translation (v0.7.0): Google ML Kit on-device
    // Translation, Bengali <-> English. Version verified against
    // Google's ML Kit Android docs (2026-12-27).
    implementation("com.google.mlkit:translate:17.0.3")
}
