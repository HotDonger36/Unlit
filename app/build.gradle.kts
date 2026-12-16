import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Leaderboard backend settings live in local.properties (never committed),
// or in environment variables on GitHub Actions. See backend/README.md.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(name: String): String =
    (localProps.getProperty(name) ?: System.getenv(name) ?: "").trim()

android {
    namespace = "com.unlit.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.unlit.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 3
        versionName = "0.1.1"
        buildConfigField("String", "SUPABASE_URL", "\"${secret("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${secret("SUPABASE_ANON_KEY")}\"")
    }

    // Release signing key: given by GitHub Actions (see .github/workflows/release.yml).
    // Without it, release builds fall back to the debug key so they still install.
    val keystoreFile = System.getenv("UNLIT_KEYSTORE_FILE")
    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("UNLIT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("UNLIT_KEY_ALIAS")
                keyPassword = System.getenv("UNLIT_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // Test builds install as a separate app ("Unlit (debug)"), next to the real one.
        debug {
            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Unlit (debug)")
        }
        release {
            // Premium test branch: installs beside the real Unlit, with its own data.
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            resValue("string", "app_name", "Unlit Test")
            signingConfig = if (keystoreFile != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true // the app name is set per build type (see buildTypes)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
