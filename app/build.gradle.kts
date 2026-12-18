plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing credentials are intentionally NOT in this file (or anywhere in the
// repo). They come from Gradle properties — normally ~/.gradle/gradle.properties on the
// build box — or environment variables of the same name. See BUILDING.md,
// "Release signing setup". A missing password fails at signing time, not configuration
// time, so debug builds and unit tests work without any of these set.
fun signingSecret(name: String): String? =
    (project.findProperty(name) as String?) ?: System.getenv(name)

android {
    signingConfigs {
        create("release") {
            storeFile = file(signingSecret("DRIFTKEY_RELEASE_STORE_FILE") ?: "../driftkey-release.jks")
            storePassword = signingSecret("DRIFTKEY_RELEASE_STORE_PASSWORD")
            keyAlias = signingSecret("DRIFTKEY_RELEASE_KEY_ALIAS") ?: "driftkey"
            keyPassword = signingSecret("DRIFTKEY_RELEASE_KEY_PASSWORD")
                ?: signingSecret("DRIFTKEY_RELEASE_STORE_PASSWORD")
        }
    }

    namespace = "com.tmwrath.evokb"
    testOptions.unitTests.isIncludeAndroidResources = true // Exercise the IME's real bundled lexicons.
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tmwrath.evokb"
        minSdk = 24
        targetSdk = 35
        versionCode = 10102
        versionName = "1.0.102-beta.1"
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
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
    implementation(project(":proofread-core"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    // Exercise the key grid on Android's native raster canvas without a device.
    testImplementation("org.robolectric:robolectric:4.18")
    // Real org.json for JVM unit tests (the android.jar test stubs throw); lets
    // NotesStore's serialization logic be tested without a device.
    testImplementation("org.json:json:20240303")
}
