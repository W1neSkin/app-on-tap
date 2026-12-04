// JDK on this PC is Android Studio JBR 21.0.9.
// AGP 8.7 runs on JDK 17 or newer and can compile SDK 34.
// The wrapper is Gradle 8.10.2, which is newer than AGP 8.7's minimum of 8.9
// and is able to run on JDK 21.
plugins {
    id("com.android.application") version "8.7.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
}
