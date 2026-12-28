plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.gyg.ventas"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.gyg.ventas"
        minSdk = 24
        targetSdk = 36
        versionCode = 25
        versionName = "1.20.2"
    }
    compileOptions { isCoreLibraryDesugaringEnabled = true }
    buildFeatures { compose = true; buildConfig = true }
    val signingPassword = System.getenv("GYG_SIGN")
    if (signingPassword != null) {
        signingConfigs.create("production") {
            storeFile = file(System.getProperty("user.home") + "/.android/gyg-production/ventas.p12")
            storePassword = signingPassword
            keyAlias = "ventas"
            keyPassword = signingPassword
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("production")
    }
}


dependencies {
    testImplementation("junit:junit:4.13.2")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore" )
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
