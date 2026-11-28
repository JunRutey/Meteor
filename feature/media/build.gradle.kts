plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.meteor.memory.feature.media"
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
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // MediaKind / StoredMedia / MediaStore cross this module's public surface,
    // so the dependency is api, not implementation.
    api(project(":core-storage"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)

    implementation(libs.androidx.core.ktx)
    // Runtime media permissions are requested from the picker itself (ADR-052 §4).
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Playback stack: ExoPlayer + its bundled PlayerView. No FFmpeg (ADR-053).
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.exifinterface)

    // media3 1.9.4 pulls guava 33.3.1-android transitively, and that line carries
    // a deserialization resource-exhaustion advisory (CompactHashMap and friends).
    // Meteor never deserializes untrusted data into those types and R8 strips what
    // is unused, but lifting the transitive to the patched line costs nothing and
    // clears the Dependabot alert. media3 itself stays on 1.9.x (see
    // libs.versions.toml: 1.10.0 needs compileSdk 36). The constraint lives here,
    // next to the media3 declaration that pulls guava in; it propagates to every
    // consumer's runtime classpath and to the dependency graph submitted by
    // .github/workflows/dependency-submission.yml. The version stays in
    // libs.versions.toml per AGENTS.md §5 — only the module coordinate is spelled
    // out. `add("implementation", ...)` rather than the `implementation(...)`
    // shortcut: the latter is not generated for the constraint handler here.
    constraints {
        add("implementation", "com.google.guava:guava:${libs.versions.guava.get()}")
    }

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
