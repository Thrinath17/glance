plugins { id("com.android.application") }
android {
    namespace = "dev.glance.bench"
    compileSdk = 34
    defaultConfig {
        applicationId = "dev.glance.bench"
        minSdk = 19
        targetSdk = 19
        versionCode = 1
        versionName = "1"
        ndk { abiFilters += listOf("armeabi-v7a") }
        multiDexEnabled = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildTypes { debug { isMinifyEnabled = false } }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation("org.mozilla.geckoview:geckoview-armeabi-v7a:68.0.20190711090008")
    implementation("androidx.multidex:multidex:2.0.1")
}
