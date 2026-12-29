plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "id.biz.mitraabadi.trader"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.biz.mitraabadi.trader"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.2.2"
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
}
