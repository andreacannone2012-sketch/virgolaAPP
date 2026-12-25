import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// La chiave delle release sta fuori dal repository (~/.config/tratto/firma.properties). Senza,
// la release esce non firmata: e' quello che si aspetta F-Droid, che firma con la sua chiave.
val firma = File(System.getProperty("user.home"), ".config/tratto/firma.properties")
    .takeIf { it.isFile }
    ?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    namespace = "it.frumorn.tratto"
    compileSdk = 37

    defaultConfig {
        applicationId = "it.virgola.app"
        minSdk = 34
        targetSdk = 36
        versionCode = 12
        versionName = "1.12"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    signingConfigs {
        if (firma != null) create("release") {
            storeFile = File(firma.getProperty("storeFile"))
            storeType = firma.getProperty("storeType")
            storePassword = firma.getProperty("storePassword")
            keyAlias = firma.getProperty("keyAlias")
            keyPassword = firma.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (firma != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    // BuildConfig.DEBUG tiene accese le diagnostiche solo nelle build di debug.
    buildFeatures { compose = true; buildConfig = true }

    // Due versioni con lo stesso applicationId. "completa" ha il riconoscimento della scrittura
    // (ML Kit) e il backup su Google Drive (Play services), librerie non libere. "libera" e' solo
    // software libero, per F-Droid: niente trascrizione ne' calcoli, backup automatico in una
    // cartella scelta dall'utente. Il codice che cambia sta in src/completa e src/libera.
    flavorDimensions += "distribuzione"
    productFlavors {
        create("completa") {
            dimension = "distribuzione"
            isDefault = true
            proguardFile("proguard-completa.pro")
        }
        create("libera") {
            dimension = "distribuzione"
        }
    }

    // Il blocco delle dipendenze cifrato con la chiave di Google: F-Droid rifiuta gli APK che lo contengono.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // PDFBox viene usato anche per estrarre testo e coordinate dei link: gli asset font/CMap
    // del namespace tom_roush sono necessari per i PDF con font CID e caratteri non latini.

    // I test JVM usano PdfBox-Android, che chiama android.util.Log: senza questo gli stub lanciano eccezioni.
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.ink.authoring)
    implementation(libs.ink.brush)
    implementation(libs.ink.strokes)
    implementation(libs.ink.rendering)
    implementation(libs.ink.geometry)
    implementation(libs.androidx.motionprediction)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // Solo per l'esportazione in PDF. BouncyCastle serve solo ai PDF cifrati con certificato
    // (PublicKeySecurityHandler): quelli con password usano javax.crypto e funzionano lo stesso.
    implementation(libs.pdfbox.android) { exclude(group = "org.bouncycastle") }
    implementation(libs.zxing.core)
    implementation(libs.androidx.work.runtime.ktx)

    // Solo nella versione completa: librerie Google non libere.
    "completaImplementation"(libs.mlkit.digital.ink)
    // Lezioni (solo completa): voce neurale offline con sherpa-onnx. Il file .aar non e' nel repository:
    // va scaricato dalle release di k2-fsa/sherpa-onnx e messo in app/libs (vedi docs/LEZIONI.md).
    "completaImplementation"(files("libs/sherpa-onnx.aar"))
    "completaImplementation"(libs.commons.compress)
    "completaImplementation"(libs.play.services.auth)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
