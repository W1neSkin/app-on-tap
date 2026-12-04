import java.io.InputStreamReader
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The build script writes this file for one order, then runs Gradle.
// The label never arrives as a shell argument.
val orderFile = rootProject.file("order.properties")
if (!orderFile.isFile) {
    error("order.properties is missing. Run scripts/build-app.ps1.")
}

val order = Properties().apply {
    // UTF-8 so a Russian label survives. Properties.load(InputStream) is Latin-1.
    orderFile.inputStream().use { input ->
        InputStreamReader(input, Charsets.UTF_8).use { reader -> load(reader) }
    }
}

fun required(key: String): String {
    val value = order.getProperty(key)?.trim().orEmpty()
    if (value.isEmpty()) {
        error("order.properties is missing $key")
    }
    return value
}

val appId = required("applicationId")
val appLabel = required("label")
val appVersion = required("versionCode").toInt()
val pageDir = file(required("pageDir"))
val housePassword = System.getenv("HOUSE_KEY_PASSWORD")
    ?: error("HOUSE_KEY_PASSWORD is not set")

if (!appId.matches(Regex("tap\\.home\\.[a-z][a-z0-9]{0,20}"))) {
    error("applicationId must look like tap.home.list")
}
if (!pageDir.isDirectory) {
    error("page directory does not exist: $pageDir")
}

android {
    namespace = "tap.home.shell"
    compileSdk = 34
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = appId
        // Phone versions are not written down yet. 24 still installs on Android 7.
        // Lower this before the first install if a phone in the house is older.
        minSdk = 24
        targetSdk = 34
        versionCode = appVersion
        versionName = appVersion.toString()
        resValue("string", "app_name", appLabel)
    }

    signingConfigs {
        create("house") {
            storeFile = rootProject.file("../data/house.keystore")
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

    val wantsPhotos = order.getProperty("photos") == "1"

    sourceSets.getByName("main") {
        // The page directory is the asset root. Gradle does not copy the whole shell.
        assets.srcDir(pageDir)
        res.srcDir(rootProject.file("generated/res"))
        // Gallery orders merge the photo permission. Other orders stay with none.
        if (wantsPhotos) {
            manifest.srcFile("src/main/AndroidManifest.photos.xml")
        }
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}
