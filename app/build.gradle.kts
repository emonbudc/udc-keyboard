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
        versionCode = 18
        versionName = "0.7.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
