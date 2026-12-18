plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.meteor.memory.core.ui"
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
    // `Color`, `Shape`, `Modifier` and `Dp` cross this module's public surface
    // (every modifier signature names them), so the edge is `api`: a consumer
    // that only calls `meteorDepth` still has to compile against those types.
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    // Only the default arguments read `MaterialTheme`, and a Kotlin default is
    // evaluated inside the declaring module, so material3 stays internal.
    implementation(libs.compose.material3)

    testImplementation(libs.junit)
}
