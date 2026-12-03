plugins { id("com.android.application") }
android {
    namespace = "dev.glance"
    compileSdk = 34
    defaultConfig {
        applicationId = "dev.glance"
        minSdk = 19
        targetSdk = 19      // the frame runs Android 4.4 (API 19)
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildTypes {
        debug { isMinifyEnabled = false }
        release { isMinifyEnabled = true; isShrinkResources = true; signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
