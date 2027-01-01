import org.jetbrains.kotlin.gradle.dsl.JvmTarget

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Release signing is supplied through the environment so CI can sign without committing a
 * keystore. Required variables:
 *   WUWA_KEYSTORE_FILE, WUWA_KEYSTORE_PASSWORD, WUWA_KEY_ALIAS, WUWA_KEY_PASSWORD
 * When they are absent the release APK stays unsigned, matching a plain local assembleRelease.
 */
val releaseKeystore = System.getenv("WUWA_KEYSTORE_FILE")
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?.takeIf { it.exists() }
val releaseKeystorePassword = System.getenv("WUWA_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("WUWA_KEY_ALIAS")
val releaseKeyPassword = System.getenv("WUWA_KEY_PASSWORD")
val hasReleaseSigning = releaseKeystore != null &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()
val releaseVersionName = System.getenv("RELEASE_VERSION")
    ?.removePrefix("v")
    ?.takeIf { it.matches(Regex("""\d+\.\d+\.\d+([.-][0-9A-Za-z.-]+)?""")) }
    ?: "1.0.7.2"

version = releaseVersionName

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

android {
    namespace = "com.rainccup.wuwatappo"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.rainccup.wuwatappo"
        minSdk = 26
        targetSdk = 37
        versionCode = 10702
        versionName = releaseVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

androidComponents {
    val gitHash = providers.exec {
        commandLine("git", "rev-parse", "--short", "HEAD")
    }.standardOutput.asText.getOrElse("nogit").trim()
    val format = LocalDateTime.now(ZoneId.of("Asia/Shanghai"))
        .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("${rootProject.name}_${variant.name}_v${version}_${format}_${gitHash}.apk")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.retrofit.kotlinx.serialization)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.icons.symbol)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit.junit)
}
