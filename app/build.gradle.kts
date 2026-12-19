import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Release signing is optional and comes only from the environment, so no key
// material ever lives in the repository. Without these variables the release
// build is produced unsigned (see docs/BUILDING.md).
val releaseKeystore: String? = System.getenv("UR_KEYSTORE_PATH")

// The app version comes from the release tag: the release workflow passes
// -PappVersion=1.2.3 for tag v1.2.3. versionCode is derived from it
// (major * 1_000_000 + minor * 1_000 + patch) so every release installs as an
// update over the previous one. Local builds without the property are 0.0.0-dev.
val appVersion: String = (findProperty("appVersion") as String?)?.removePrefix("v") ?: "0.0.0-dev"
val appVersionCode: Int = run {
    val match = Regex("""^(\d+)\.(\d+)\.(\d+)(?:[-+].*)?$""").matchEntire(appVersion)
        ?: throw GradleException("appVersion '$appVersion' must look like 1.2.3 or 1.2.3-beta1")
    val (major, minor, patch) = match.destructured.toList().map { it.toInt() }
    require(minor < 1000 && patch < 1000) { "minor and patch must be below 1000" }
    // 0.0.0-dev still needs a positive versionCode.
    maxOf(1, major * 1_000_000 + minor * 1_000 + patch)
}

android {
    namespace = "io.github.rakiir.universalremote"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.rakiir.universalremote"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("UR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("UR_KEY_ALIAS")
                keyPassword = System.getenv("UR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            // Do not embed VCS metadata: keeps the APK identical regardless of checkout path.
            vcsInfo.include = false
        }
    }

    // F-Droid and reproducible builds: do not embed the Google-signed
    // dependency metadata blob in the APK or bundle.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/**/LICENSE*", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        // These are reported by the privacy verification script with project-specific rules.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":core"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)

    testImplementation(libs.junit)
    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
