import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm("desktop")

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(project(":core:core-model"))
                implementation(project(":core:core-text"))
                implementation(project(":core:core-database"))
                implementation(project(":core:core-alignment"))
                implementation(project(":core:core-audio"))
                implementation(project(":designsystem"))
                implementation(project(":feature:feature-mushaf"))
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.quranmushaf.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "QuranAudioMushaf"
            packageVersion = "1.0.0"
            description = "Smart Quran Audio Player with Live Tajweed Mushaf Sync"
            windows {
                menuGroup = "Quran Audio Mushaf"
                perUserInstall = true
            }
        }
    }
}
