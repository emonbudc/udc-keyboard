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
        versionCode = 14
        versionName = "0.6.5"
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
