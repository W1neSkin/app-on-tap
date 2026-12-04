import java.io.InputStreamReader
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Written by scripts/build-order-app.ps1. Git ignores it. It holds the PC address and token.
val secretsFile = rootProject.file("secrets.properties")
if (!secretsFile.isFile) {
    error("secrets.properties is missing. Run scripts/build-order-app.ps1.")
}
val secrets = Properties().apply {
    secretsFile.inputStream().use { input ->
        InputStreamReader(input, Charsets.UTF_8).use { reader -> load(reader) }
    }
}

fun secret(key: String): String {
    val value = secrets.getProperty(key)?.trim().orEmpty()
    if (value.isEmpty()) error("secrets.properties is missing $key")
    return value
}

android {
    namespace = "tap.home.order"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "tap.home.order"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1"
        // This app talks to the home PC. Generated apps do not get these values.
        buildConfigField("String", "PC_HOST", "\"${secret("pcHost")}\"")
        buildConfigField("String", "ORDER_TOKEN", "\"${secret("orderToken")}\"")
        buildConfigField("int", "PC_PORT", secret("pcPort"))
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        create("house") {
            storeFile = rootProject.file("../data/house.keystore")
            val housePassword = System.getenv("HOUSE_KEY_PASSWORD")
                ?: error("HOUSE_KEY_PASSWORD is not set")
            storePassword = housePassword
            keyAlias = "house"
            keyPassword = housePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("house")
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
}
