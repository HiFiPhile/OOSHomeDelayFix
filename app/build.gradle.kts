plugins { id("com.android.application") }
android {
    namespace = "dev.hifiphile.ooshomedelayfix"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.hifiphile.ooshomedelayfix"
        minSdk = 35
        targetSdk = 35
        versionCode = 21
        versionName = "0.10.6-coloros17"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}
dependencies { compileOnly("de.robv.android.xposed:api:82") }
