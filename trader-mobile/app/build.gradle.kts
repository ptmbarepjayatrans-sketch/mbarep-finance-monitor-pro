plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "id.biz.mitraabadi.trader"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.biz.mitraabadi.trader"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "1.6.0"
    }
    buildTypes {
        getByName("release") {
            // Direct-install signing for this owner-distributed APK; not a Play Store signing identity.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.all { it.useJUnit() } }
}
dependencies {
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
