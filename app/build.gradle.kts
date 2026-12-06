plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.shimport"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.najuu.healthhistoryimporter"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        // Release key lives outside the repo; values come from ~/.gradle/gradle.properties or env vars.
        val ksPath = (findProperty("HHI_KEYSTORE") as String?) ?: System.getenv("HHI_KEYSTORE")
        if (ksPath != null) {
            create("release") {
                storeFile = file(ksPath)
                storePassword = (findProperty("HHI_KEYSTORE_PASSWORD") as String?) ?: System.getenv("HHI_KEYSTORE_PASSWORD")
                keyAlias = (findProperty("HHI_KEY_ALIAS") as String?) ?: System.getenv("HHI_KEY_ALIAS") ?: "release"
                keyPassword = (findProperty("HHI_KEY_PASSWORD") as String?) ?: System.getenv("HHI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    // Android's org.json is only a stub in local unit tests; use the real one there.
    testImplementation("org.json:json:20240303")
}
