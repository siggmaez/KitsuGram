import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":ui"))
    implementation(project(":core"))
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    runtimeOnly(files(rootProject.file("core/libs/tdlib-java.jar")))
}

compose.desktop {
    application {
        mainClass = "app.kitsugram.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "KitsuGram"
            packageVersion = "1.0.0"
            description = "KitsuGram - unofficial Telegram client"
            vendor = "KitsuGram"
            modules("jdk.unsupported", "java.net.http")
            // tdjni.dll lives in resources/windows-x64 and is available via compose.application.resources.dir
            appResourcesRootDir.set(layout.projectDirectory.dir("resources"))

            windows {
                iconFile.set(project.file("icons/icon.ico"))
                menuGroup = "KitsuGram"
                perUserInstall = true
                dirChooser = true
                shortcut = true
                upgradeUuid = "7c1a2d5e-3b6f-4f8a-9d41-5a0b7e2c9f13"
            }
        }
    }
}
