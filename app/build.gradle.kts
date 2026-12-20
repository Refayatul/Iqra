import java.util.Properties
import java.io.FileInputStream
import com.android.build.api.dsl.ApplicationExtension


val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
}
val cfAnalyticsUrl = localProperties.getProperty("CLOUDFLARE_ANALYTICS_URL", "").trim().trim('"')
val cfAnalyticsKey = localProperties.getProperty("CLOUDFLARE_ANALYTICS_KEY", "").trim().trim('"')
val cfDebugTelemetry = localProperties.getProperty("CLOUDFLARE_DEBUG_TELEMETRY", "false").toBoolean()
val debugAnalyticsUrl = if (cfDebugTelemetry && cfAnalyticsUrl.isNotBlank()) cfAnalyticsUrl else "DEBUG_MODE_NO_TELEMETRY"
val releaseAnalyticsUrl = cfAnalyticsUrl.ifBlank { "DEBUG_MODE_NO_TELEMETRY" }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler) // Modern Compose compiler (Kotlin 2.0+)
}

// This replaces the old 'android' block to satisfy AGP 9.0/10.0 requirements
extensions.configure<ApplicationExtension> {
    namespace = "com.refayatul.iqra"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.refayatul.iqra"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.01"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = false
        }
    }


    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            buildConfigField("String", "CLOUDFLARE_ANALYTICS_URL", "\"$debugAnalyticsUrl\"")
            buildConfigField("String", "CLOUDFLARE_ANALYTICS_KEY", "\"${if (cfDebugTelemetry) cfAnalyticsKey else ""}\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "CLOUDFLARE_ANALYTICS_URL", "\"$releaseAnalyticsUrl\"")
            buildConfigField("String", "CLOUDFLARE_ANALYTICS_KEY", "\"$cfAnalyticsKey\"")
        }
    }
    lint {
        checkReleaseBuilds = false
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Top-level Kotlin configuration for JVM target
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Core Android & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose) // Essential for MVVM

    // Jetpack Compose UI & Material 3 (BOM manages all versions automatically)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.material)

    // Offline AI & Data Parsing
    implementation("dev.tilawa:tilawa-android:2.5.1")
    implementation(libs.kotlinx.serialization.json)

    // Coroutines (Crucial: prevents the 131MB model from freezing your UI)
    implementation(libs.kotlinx.coroutines.android)

    // Media3 ExoPlayer
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

tasks.whenTaskAdded {
    if (name.contains("AarMetadata")) {
        enabled = false
    }
}
