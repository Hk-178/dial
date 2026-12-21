import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hk.dial"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.hk.dial"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file("/data/data/ai.antigem/files/home/projects/dial-signing/release.jks")
            storePassword = "dialrelease"
            keyAlias = "dial"
            keyPassword = "dialrelease"
        }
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

    buildFeatures {
        compose = true
        buildConfig = false
    }

    androidResources {
        ignoreAssetsPattern = null
    }

    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "kotlin/**",
                "META-INF/*.version",
                "META-INF/**/LICENSE",
                "META-INF/**/LICENSE.txt",
                "META-INF/**/NOTICE",
                "META-INF/**/NOTICE.txt",
                "META-INF/**/*.kotlin_module"
            )
        }
        dex {
            useLegacyPackaging = true
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    // Glasmio: https://github.com/NEORUAA/Glasmio (Apache-2.0)
    implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.7")
    implementation("io.github.neoruaa.glasmio:glasmio-scaffold:0.1.7")
    implementation("io.github.neoruaa.glasmio:glasmio-icons:0.1.7")
}

/**
 * Trims the SF Symbols catalog to the symbols this app (and the Glasmio controls it uses)
 * can actually render.
 *
 * glasmio-icons packages the complete public SFCompose catalog (~80 MB). The asset index at
 * glasmio/sfcompose/index.sfc maps every symbol document to a slice of a numbered shard.
 * This task keeps the documents for:
 *  - every lowercase string literal in the app sources (SF symbol names are passed as strings),
 *  - the checked-in library list of symbols referenced inside Glasmio components,
 * resolves the alias table in names.sfc, keeps locale variants of kept symbols, and repacks
 * the kept documents into fresh shards.
 */
