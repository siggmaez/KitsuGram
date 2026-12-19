plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(17) }

android {
    namespace = "app.kitsugram.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.kitsugram"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":core"))
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    // Runtime only: the TDLib Java API (Client/TdApi) is not referenced directly by app code.
    runtimeOnly(files(rootProject.file("core/libs/tdlib-java.jar")))
}
