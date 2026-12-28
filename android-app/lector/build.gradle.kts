plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Only these files are shared with the store. Never include its manifest, resources,
// Google services plugin, repository, credentials, or other business code.
val scannerSources = tasks.register<Sync>("copyScannerSources") {
    from("../app/src/main/java/com/gyg/ventas") {
        include("BarcodeContrast.kt", "BarcodeDecision.kt", "ProductBarcodeReader.kt",
            "BarcodeScannerDialog.kt", "ScanReview.kt", "CartLogic.kt", "CheckoutComponents.kt", "GygTheme.kt",
            "SalesScreen.kt", "SaleDialogs.kt", "data/Models.kt")
    }
    from("../app/src/test/java/com/gyg/ventas") { include("SyntheticLabel.kt") }
    into(layout.buildDirectory.dir("generated/scanner"))
}

android {
    namespace = "com.gyg.lector"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.gyg.lector"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }
    buildFeatures { compose = true }
    sourceSets.getByName("main").kotlin.directories.add("build/generated/scanner")
}

tasks.named("preBuild").configure { dependsOn(scannerSources) }

dependencies {
    // Match ML Kit's transitive utility libraries with the versions cached for Ventas GYG.
    constraints {
        implementation("com.google.guava:guava:33.6.0-android")
        implementation("com.google.errorprone:error_prone_annotations:2.50.0")
        implementation("com.google.android.gms:play-services-tasks:18.4.0")
        implementation("com.google.android.gms:play-services-basement:18.9.0")
        implementation("com.google.firebase:firebase-components:20.0.0")
        implementation("com.google.firebase:firebase-annotations:18.0.0")
        implementation("com.google.firebase:firebase-encoders:18.0.0")
    }
    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
}
