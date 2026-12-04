plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.localkey.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.localkey.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-phase0"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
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
    implementation(project(":ime"))
    implementation(project(":ai-service"))
    implementation(project(":core-native"))
    implementation(project(":core-storage"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
}

tasks.register("verifyNoInternetPermission") {
    group = "verification"
    description = "Fails if merged AndroidManifest.xml requests android.permission.INTERNET"
    dependsOn("processDebugMainManifest")
    doLast {
        val manifestFile = layout.buildDirectory
            .file("intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml")
            .get().asFile
        if (!manifestFile.exists()) {
            throw GradleException("Merged manifest not found at: ${manifestFile.absolutePath}")
        }
        val text = manifestFile.readText()
        if (text.contains("android.permission.INTERNET")) {
            throw GradleException("Privacy violation: android.permission.INTERNET found in merged manifest!")
        }
        println("Verified: Zero INTERNET permission in ${manifestFile.name}")
    }
}
