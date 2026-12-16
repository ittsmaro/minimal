plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.paparazzi")
}

android {
    namespace = "maro.minimal"
    compileSdk = 34

    defaultConfig {
        applicationId = "maro.minimal"
        minSdk = 29
        targetSdk = 34
        versionCode = 14
        versionName = "1.8.0"
        resourceConfigurations += listOf("ar", "en")
    }

    buildTypes {
        release {
            // R8 is off for this build: it needs more than two minutes of wall clock in the
            // build environment here and the process is killed before it finishes, so the
            // APK that ships is one that was actually produced and inspected. The size work
            // in 1.0.4 is the font trim (four unused weights) instead.
            isMinifyEnabled = false
            isShrinkResources = false
            // First version ships debug-signed so it installs without a private key.
            // Swap this for a real release keystore kept outside the repo before publishing.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ""
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
        // Compress the dex. Without this AGP stores it uncompressed and the APK doubles,
        // which is most of the difference between a 10 MB and a 22 MB download.
        dex.useLegacyPackaging = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.webkit:webkit:1.11.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The baseline-profile compile is a long step with no effect on this build, and it is what
// pushes the release build past the time the build process survives here.
tasks.matching { it.name.contains("ArtProfile") }.configureEach { enabled = false }
