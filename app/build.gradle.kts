import java.util.Properties

plugins {
    id("com.android.application")
}

// Il gioco online usa Firebase. Il plugin google-services viene applicato solo se è presente
// app/google-services.json (vedi FIREBASE_SETUP.md): senza, l'app si compila e funziona
// normalmente, con la sola modalità online disattivata.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.example.myquarto"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.myquarto"
        minSdk = 28
        targetSdk = 34
        versionCode = 3
        versionName = "2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Chiave di debug fissa (nel repository): gli APK di prova si installano uno sopra l'altro e
    // l'impronta SHA-1 registrata su Firebase resta sempre la stessa. Non usarla per il Play Store.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Chiave privata per gli APK distribuiti: NON è nel repository. Si indica con
        // -PreleaseKeystore=/percorso/keystore.properties (storeFile, storePassword, keyAlias, keyPassword).
        val releaseProps = (project.findProperty("releaseKeystore") as String?)?.let { file(it) }
        if (releaseProps != null && releaseProps.exists()) {
            val props = Properties().apply { releaseProps.inputStream().use { load(it) } }
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Permette di indicare un mirror per i jar che Robolectric scarica a runtime.
                (project.findProperty("robolectricRepoUrl") as String?)?.let { url ->
                    test.systemProperty("robolectric.dependency.repo.url", url)
                }
                (project.findProperty("aiElo") as String?)?.let { n ->
                    test.systemProperty("aiElo", n)
                    test.maxHeapSize = "2g"
                }
                (project.findProperty("screenshotsDir") as String?)?.let { dir ->
                    test.systemProperty("screenshots.dir", dir)
                }
            }
        }
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")

    // Online: database in tempo reale + accesso anonimo
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-auth")

    // Accesso con Google (Credential Manager)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
