plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.kazik.toyotadiag"
    compileSdk = 35

    // CI (see .github/workflows/android-build.yml) passes -PappVersionCode / -PappVersionName
    // so every pushed build gets its own incrementing version the in-app updater can compare
    // against GitHub's "latest" release tag. Local builds fall back to a fixed dev version.
    val appVersionCode = (project.findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
    val appVersionName = project.findProperty("appVersionName") as String? ?: "1.0.0-dev"

    defaultConfig {
        applicationId = "com.kazik.toyotadiag"
        minSdk = 24
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        buildConfigField("String", "GITHUB_REPO", "\"jumers11-ai/kazik-toyota-diag\"")
    }

    signingConfigs {
        create("release") {
            // Fixed, committed keystore (see README "Signing & updates"): every release build,
            // whoever builds it, is signed with the SAME key so a newer APK always installs as
            // an update over the old one instead of requiring an uninstall first.
            storeFile = file("$rootDir/release.keystore")
            storePassword = "KazikToyota2026!"
            keyAlias = "kazik-toyota-diag"
            keyPassword = "KazikToyota2026!"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            // Minify/shrink are deliberately OFF. R8 on a Compose app with minimal keep
            // rules was stripping classes needed at startup, so the installed release APK
            // crashed on launch ("won't open"). The APK is ~346 MB because of the embedded
            // factory catalog anyway, so shrinking a few hundred KB of code buys nothing
            // and only risks launch crashes. Keeping them off makes release behave like the
            // (working) debug build.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    aaptOptions {
        noCompress += "sqlite"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
