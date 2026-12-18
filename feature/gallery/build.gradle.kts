plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.meteor.memory.feature.gallery"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // 共享的阴影 / 层级 token（ADR-085）。
    implementation(project(":core-ui"))
    // MediaThumb / VideoPlayerCard / AudioPlayerCard cross the grid and viewer.
    implementation(project(":feature-media"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)

    // GalleryCounts.available decides which filter chips exist (ADR-078); the
    // rule is pure Kotlin so it is pinned by a JVM test (archive §19.5 listed
    // this module as a coverage gap).
    testImplementation(libs.junit)
}
