plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            api(project(":core:core-model"))
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
