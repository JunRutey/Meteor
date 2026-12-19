plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/**
 * The build's version name, optionally overridden by `-Pmeteor.versionName`.
 *
 * CI is the only caller (ADR-079): a pull request builds
 * `1.8.3-rc.90.xxxxxxxx`, a stable tag builds `1.8.2`, and both keep the
 * committed [versionCode] so a prerelease stays installable-over and upgradable
 * to the stable build it derives from. A local build passes nothing and gets
 * the committed value, which is also what the `docs/releases` flow keeps
 * maintaining.
 *
 * `providers.gradleProperty` rather than `findProperty` so the value is tracked
 * as a build input: the configuration cache stays valid and a change to the
 * property invalidates it, exactly like any other input.
 */
val presetVersionName = providers.gradleProperty("meteor.versionName").orNull

/**
 * The version committed in this file — the stable version the next release will
 * carry, bumped by its own commit (§18.1).
 *
 * Kept as a standalone `val` on one line so CI can read it with a single `sed`
 * (ADR-079). Parsing `versionName = presetVersionName ?: "…"` would mean parsing
 * Kotlin, and a silently empty read there would tag a prerelease with a stable
 * version number. Renaming this val means updating `.github/workflows/ci.yml`.
 */
val COMMITTED_VERSION_NAME = "1.9.3"

/**
 * Shapes a version name may take (ADR-079): a plain semantic version, optionally
 * with a prerelease suffix. Deliberately the same grammar as `ReleaseVersion` in
 * `update/ReleaseMetadata.kt` — that parser runs `requireNotNull` over
 * `BuildConfig.VERSION_NAME` at startup, so a value this build accepts but that
 * parser rejects would crash every launch of the resulting APK.
 *
 * No leading zeros in the numeric parts, exactly like semver 2.0.0: `01.8.1`
 * would be accepted here and then rejected by `ReleaseVersion.parse`.
 */
private val VERSION_NAME_PATTERN = Regex(
    "^(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)" +
        "(?:-[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$",
)

if (presetVersionName != null && !VERSION_NAME_PATTERN.matches(presetVersionName)) {
    throw GradleException(
        "meteor.versionName 必须是 1.8.2 或 1.8.2-rc.82.ec8c49e 这样的形式，实际为：$presetVersionName",
    )
}

android {
    namespace = "com.meteor.memory"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.meteor.memory"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 52
        versionName = presetVersionName ?: COMMITTED_VERSION_NAME
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            // R8 shrinks code (and, with shrinkResources, unused resources) for
            // the signed release only. CI assembles this variant so a shrinking
            // rule that breaks the app fails long before a tag is pushed.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed only when CI provides a keystore (see .github/workflows/release.yml).
            // Secret names are shared across all of my apps — see the private
            // repository JunRutey/android-signing-keys.
            System.getenv("SIGNING_KEYSTORE_PATH")?.let { path ->
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(path)
                    storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                    keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                    keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
                }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    // --- Meteor modules (dependency direction is enforced by tools/check-module-graph.sh)
    implementation(project(":feature-settings"))
    implementation(project(":feature-calendar"))
    implementation(project(":feature-editor"))
    implementation(project(":feature-people"))
    implementation(project(":feature-gallery"))
    implementation(project(":feature-media"))
    implementation(project(":feature-question"))
    implementation(project(":feature-ai"))
    implementation(project(":core-backup"))
    implementation(project(":core-storage"))
    implementation(project(":core-crypto"))
    implementation(project(":core-time"))
    implementation(project(":core-notify"))
    implementation(project(":core-log"))
    implementation(project(":core-index"))
    implementation(project(":core-ui"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.animation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
