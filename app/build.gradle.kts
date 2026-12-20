plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.mochitube.player"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mochitube.player"
        minSdk = 24
        targetSdk = 34
        versionCode = buildRunNumber
        versionName = "1.0.$buildRunNumber"
    }

    signingConfigs {
        getByName("debug") {
            val ks = file("mochitube.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = "mochitube_pass"
                keyAlias = "mochitube"
                keyPassword = "mochitube_pass"
            }
        }
        create("release") {
            val ks = file("mochitube.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = "mochitube_pass"
                keyAlias = "mochitube"
                keyPassword = "mochitube_pass"
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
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
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
}
