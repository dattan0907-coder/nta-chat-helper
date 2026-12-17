plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVerCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 2
val appVerName = (project.findProperty("appVersionName") as String?) ?: "1.1.0"

android {
    namespace = "com.nta.chattranslator"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.nta.chattranslator"
        minSdk = 26
        targetSdk = 34
        versionCode = appVerCode
        versionName = appVerName
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
