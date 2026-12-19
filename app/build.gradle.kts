import com.android.build.api.variant.FilterConfiguration.FilterType.ABI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// arm64 is the highest, so a 64-bit phone prefers it over the 32-bit APK.
val abiCodes = mapOf("x86_64" to 1, "armeabi-v7a" to 2, "arm64-v8a" to 3)

// -PabiSplits=arm64-v8a,armeabi-v7a builds one APK per ABI, for GitHub and F-Droid.
// Off by default: Play splits the App Bundle itself.
val abiSplits = providers.gradleProperty("abiSplits").orNull?.split(",").orEmpty()

android {
    namespace = "dev.smoreg.raa"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.smoreg.raa"
        minSdk = 26
        targetSdk = 36
        // Bump both by hand for every release. versionCode grows in tens: the last digit is the ABI
        // of a split APK (see abiCodes), 0 is the App Bundle.
        versionCode = 10
        versionName = "0.1.0"
    }

    // The signing key lives outside the repo; tools/release.sh fills these from the keystore file and Keychain.
    val storeFilePath = System.getenv("RAA_STORE_FILE")
    signingConfigs {
        if (storeFilePath != null) {
            create("upload") {
                storeFile = file(storeFilePath)
                storePassword = System.getenv("RAA_STORE_PASSWORD")
                keyAlias = "upload"
                keyPassword = System.getenv("RAA_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    splits {
        abi {
            isEnable = abiSplits.isNotEmpty()
            reset()
            include(*abiSplits.toTypedArray())
            isUniversalApk = false
        }
    }

    // AGP's dependency list is encrypted for Google; F-Droid rejects APKs that carry it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        generateLocaleConfig = true
        // MediaPipe maps the model straight from the APK.
        noCompress += "tflite"
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == ABI }?.identifier ?: return@forEach
            output.versionCode.set(output.versionCode.get() + abiCodes.getValue(abi))
        }
    }
}

// The baseline profile comes out different on every build, and F-Droid keeps our signature only if
// its own build matches the APK byte for byte.
if (abiSplits.isNotEmpty()) {
    tasks.configureEach { if ("ArtProfile" in name) enabled = false }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.print)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
