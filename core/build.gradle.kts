plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
}

// Java API of TDLib (Client + TdApi). Downloaded by scripts/fetch-tdlib.sh from the GitHub Release.
val tdlibJar = rootProject.file("core/libs/tdlib-java.jar")

kotlin {
    jvmToolchain(17)
    androidTarget()
    jvm("desktop")

    // Source set shared by Android and Desktop (both are JVM): holds the TDLib-specific code.
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withAndroidTarget()
                withJvm()
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(libs.kotlinx.coroutines.core)
        }
        val jvmSharedMain by getting {
            dependencies {
                compileOnly(files(tdlibJar))
            }
        }
        androidMain.dependencies { compileOnly(files(tdlibJar)) }
        val desktopMain by getting {
            dependencies { compileOnly(files(tdlibJar)) }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopTest by getting {
            dependencies { implementation(files(tdlibJar)) }
        }
    }
}

android {
    namespace = "app.kitsugram.core"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
}

tasks.configureEach {
    if (name.startsWith("compile") && name.contains("Kotlin")) {
        doFirst {
            if (!tdlibJar.exists()) {
                throw GradleException(
                    "TDLib jar not found: $tdlibJar. Run scripts/fetch-tdlib.sh jar (CI does it automatically)."
                )
            }
        }
    }
}
