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
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(libs.kotlinx.coroutines.swing)
                // Pure-Java MP3 decoding SPI for javax.sound.sampled (supports local & online MP3 on Windows)
                implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.quranmushaf.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "MushafLive"
            packageVersion = "2.3.0"
            description = "المصحف الحي — مشغّل قرآن ذكي بواجهة ويندوز حديثة ومزامنة فورية للآيات والكلمات"
            vendor = "Mok3com"
            includeAllModules = true
            windows {
                menuGroup = "Mushaf Live"
                perUserInstall = true
                shortcut = true
                dirChooser = true
                upgradeUuid = "9c3f1e40-8b12-4a2b-a8e5-7d2f9e10c5a1"
            }
        }
    }
}
