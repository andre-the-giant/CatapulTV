import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Identifiants Google (YouTube) : dans local.properties, jamais commité. Voir docs/PROGRESS.md, étape 7.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun localProp(name: String) = "\"" + (localProps.getProperty(name) ?: "").trim() + "\""

android {
    namespace = "com.catapultv"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.yourwebsquad.catapultv"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "YOUTUBE_CLIENT_ID", localProp("youtube.clientId"))
        buildConfigField("String", "YOUTUBE_CLIENT_SECRET", localProp("youtube.clientSecret"))
    }

    buildTypes {
        release {
            // Version optimisée pour la télé : la version de test (debuggable) tourne en grande partie
            // sans optimisations d'ART, ce qui rend Compose très lent sur ce processeur.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug") // même clé : réinstallation sans perte de données
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Tests sur l'ordinateur : les appels à Android (Log) ne font rien au lieu de planter.
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true // tests de l'accueil (Robolectric)
        unitTests.all { it.maxHeapSize = "4g" } // images de fond de l'accueil
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.tv:tv-material:1.1.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.18.0")
    // Chargement des images (affiches et fonds Plex).
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    // Couleurs dominantes de l'image de fond.
    implementation("androidx.palette:palette-ktx:1.1.0")
    // Code QR de l'écran de fin de l'accueil guidé (lien vers Your Web Squad).
    implementation("com.google.zxing:core:3.5.3")
    // Tests sur le Mac (./gradlew testDebugUnitTest) ; org.json : le vrai, car celui d'Android est vide hors de la télé.
    testImplementation("junit:junit:4.13.2")
    // Tests de l'accueil sur le Mac, avec un Android simulé.
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.json:json:20250517")
}
