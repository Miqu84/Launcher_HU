// Änderungen: siehe CHANGELOG.md im Hauptverzeichnis
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "de.miqu.launcher.phone"
    compileSdk = 34

    defaultConfig {
        applicationId = "de.miqu.launcher.phone"
        minSdk = 26
        targetSdk = 34
        versionCode = (project.findProperty("phoneVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("phoneVersion") as String?) ?: "1.0"
    }

    // Gleicher private Schluessel wie der Launcher (aus GitHub-Secrets), sonst Debug-Schluessel
    val ksPath = System.getenv("MIQU_KEYSTORE_FILE")
    val ownKey = ksPath != null && file(ksPath).exists()
    signingConfigs {
        if (ownKey) {
            create("miqu") {
                storeFile = file(ksPath!!)
                storePassword = System.getenv("MIQU_STORE_PASSWORD")
                keyAlias = System.getenv("MIQU_KEY_ALIAS")
                keyPassword = System.getenv("MIQU_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.findByName("miqu") ?: signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("miqu") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}
