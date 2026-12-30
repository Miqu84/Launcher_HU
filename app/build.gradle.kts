// Änderungen je Version: siehe CHANGELOG.md im Hauptordner (Release 1.81)
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "de.miqu.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "de.miqu.launcher"
        minSdk = 26
        targetSdk = 34
        // Wird vom GitHub-Workflow gesetzt (Tag v1.2.3 ergibt Version 1.2.3)
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("appVersion") as String?) ?: "0.1.0"
    }

    // Eigener privater Schluessel: kommt aus GitHub-Secrets (siehe README, "Signieren").
    // Ohne diese Angaben wird mit dem Standard-Debug-Schluessel signiert.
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
    // Eigene Vektorkarte (dunkel, 3D-Gebäude, gekippt), ohne API-Schlüssel
    implementation("org.maplibre.gl:android-sdk:11.8.8")
}
