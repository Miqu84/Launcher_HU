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
        targetSdk = 33
        // Wird vom GitHub-Workflow gesetzt (Tag v1.2.3 ergibt Version 1.2.3)
        versionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("appVersion") as String?) ?: "0.1.0"
    }

    // Fester Schluessel, damit Updates ueber eine installierte Version moeglich sind.
    // Fuer eine oeffentliche Verteilung spaeter durch einen Key aus GitHub-Secrets ersetzen.
    signingConfigs {
        create("miqu") {
            storeFile = file("miqu.keystore")
            storePassword = "GEHEIM"
            keyAlias = "miqu"
            keyPassword = "GEHEIM"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("miqu")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("miqu")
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
    // Erlaubt den Zugriff auf versteckte Android-Funktionen (Freeform-Start) ohne Root
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
}
