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
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
            java.exclude("net/hasnath/ridmikparser/test/**")
        }
    }
}
