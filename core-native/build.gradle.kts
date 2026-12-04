import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

fun hasInstalledNdkAndCmake(): Boolean {
    val forceNative = project.findProperty("enableNative")?.toString()?.toBoolean()
    if (forceNative != null) return forceNative

    val localProps = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use(::load)
    }
    val sdkPath = localProps.getProperty("sdk.dir") ?: System.getenv("ANDROID_HOME") ?: return false
    val ndkDir = File(sdkPath, "ndk")
    val cmakeDir = File(sdkPath, "cmake")
    val hasNdk = ndkDir.exists() && (ndkDir.listFiles()?.any { it.isDirectory } == true)
    val hasCmake = cmakeDir.exists() && (cmakeDir.listFiles()?.any { it.isDirectory } == true)
    return hasNdk && hasCmake
}

val nativeBuildEnabled = hasInstalledNdkAndCmake()

android {
    namespace = "com.localkey.nativebridge"
    compileSdk = 36

    defaultConfig {
        minSdk = 29
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        buildConfigField("boolean", "NATIVE_BUILD_ENABLED", nativeBuildEnabled.toString())
    }

    buildFeatures {
        buildConfig = true
    }

    if (nativeBuildEnabled) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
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
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
