import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.toolkit"
    compileSdk = 37

    defaultConfig {
        // Permanent: Android treats a different applicationId as a different app. The code keeps
        // its old dev.toolkit namespace, which users never see.
        applicationId = "dev.moddeck"
        // Android 11: the first version with wireless debugging. Features that need a
        // newer version declare their own minSdk and are hidden on older phones.
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        // The summary model's native library is ~25 MB per ABI; phones this app is for are all arm64.
        ndk { abiFilters += "arm64-v8a" }
    }

    // The release key lives in signing/ at the repo root, which git ignores: the repo is public,
    // and whoever has the key can ship updates to everyone's phones. Every release must be signed
    // with this same key, or Android refuses to install it over the old one. Back the folder up.
    val signingProps = rootProject.file("signing/keystore.properties")
    signingConfigs {
        if (signingProps.exists()) {
            val p = Properties().apply { signingProps.inputStream().use { load(it) } }
            create("release") {
                storeFile = rootProject.file("signing/" + p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the release key (a fresh clone), fall back to the debug key so it still builds.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    // WhatsApp unread reader: runs the summary model on the phone.
    implementation(libs.litertlm.android)
    // Permission setup: pairs with the phone's own Wireless debugging and grants
    // WRITE_SECURE_SETTINGS over ADB. Conscrypt brings the TLS 1.3 that pairing needs.
    implementation(libs.libadb.android)
    implementation(libs.conscrypt.android)
    // Already pulled in by libadb; listed so Moddeck can build ADB's certificate with it.
    implementation(libs.bouncycastle.bcprov)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
