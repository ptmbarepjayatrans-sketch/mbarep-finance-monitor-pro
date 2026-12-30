plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "id.biz.mitraabadi.trader"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.biz.mitraabadi.trader"
        minSdk = 26
        targetSdk = 35
        versionCode = 31
        versionName = "1.22.0"
    }
    val stableStoreFile = System.getenv("MAB_RELEASE_STORE_FILE")
    val stableStorePassword = System.getenv("MAB_RELEASE_STORE_PASSWORD")
    val stableKeyAlias = System.getenv("MAB_RELEASE_KEY_ALIAS")
    val stableKeyPassword = System.getenv("MAB_RELEASE_KEY_PASSWORD")
    val hasStableSigning = listOf(stableStoreFile, stableStorePassword, stableKeyAlias, stableKeyPassword)
        .all { !it.isNullOrBlank() }

    if (hasStableSigning) {
        signingConfigs.create("stableRelease") {
            storeFile = file(stableStoreFile!!)
            storePassword = stableStorePassword
            keyAlias = stableKeyAlias
            keyPassword = stableKeyPassword
        }
    }
    buildTypes {
        getByName("release") {
            // Use the persistent owner key when the secure build host supplies it.
            // CI without the protected key remains debug-signed and is verification-only.
            signingConfig = if (hasStableSigning) signingConfigs.getByName("stableRelease")
                else signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests.all { it.useJUnit() } }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    implementation("com.airbnb.android:lottie-compose:6.7.1")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
