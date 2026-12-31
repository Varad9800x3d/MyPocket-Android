plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The workflow passes these in when the repository has a signing key.
val keystore = System.getenv("SIGNING_KEYSTORE").orEmpty()
val keystorePassword = System.getenv("SIGNING_PASSWORD").orEmpty()

android {
    namespace = "com.github.varad9800x3d.mypocket"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.github.varad9800x3d.mypocket"
        minSdk = 26 // Android 8.0
        targetSdk = 35
        // Goes up with every workflow run, so a newer APK installs over an older one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "1.1"
    }

    signingConfigs {
        if (keystore.isNotEmpty() && keystorePassword.isNotEmpty()) {
            create("own") {
                storeFile = file(keystore)
                storePassword = keystorePassword
                keyAlias = "mypocket"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Without your own key the APK still installs, signed with a throwaway one.
            signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        checkReleaseBuilds = false
    }
}

kotlin {
    jvmToolchain(17)
}

// The app itself needs no libraries beyond Android and Kotlin.
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // Android has it built in; the test computer does not
}
