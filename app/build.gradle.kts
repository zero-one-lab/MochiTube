plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// Khóa ký không nằm trong repo: CI giải mã từ GitHub Secrets rồi truyền qua biến môi trường.
val releaseKeystorePassword: String? = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeystore: File? = System.getenv("KEYSTORE_FILE")
    ?.takeIf { it.isNotBlank() && releaseKeystorePassword != null }
    ?.let { File(it) }
    ?.takeIf { it.isFile }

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
        create("release") {
            if (releaseKeystore != null) {
                storeFile = releaseKeystore
                storePassword = releaseKeystorePassword
                keyAlias = "mochitube"
                keyPassword = releaseKeystorePassword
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
            // Thiếu khóa (build ở máy cá nhân) thì APK release sẽ không được ký
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release") else null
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
