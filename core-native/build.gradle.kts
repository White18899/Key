import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

fun resolveSdkPath(): String? {
    val localProps = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use(::load)
    }
    return localProps.getProperty("sdk.dir") ?: System.getenv("ANDROID_HOME")
}

fun findInstalledSubdir(subpath: String): String? {
    val sdkPath = resolveSdkPath() ?: return null
    val dir = File(sdkPath, subpath)
    if (!dir.exists()) return null
    return dir.listFiles()?.filter { it.isDirectory }?.maxOfOrNull { it.name }
}

val installedNdkVersion = findInstalledSubdir("ndk")
val installedCmakeVersion = findInstalledSubdir("cmake")
val forceNative = project.findProperty("enableNative")?.toString()?.toBoolean()
val nativeBuildEnabled = forceNative ?: (installedNdkVersion != null && installedCmakeVersion != null)

android {
    namespace = "com.localkey.nativebridge"
    compileSdk = 36
    if (installedNdkVersion != null) {
        ndkVersion = installedNdkVersion
    }

    defaultConfig {
        minSdk = 29
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        if (nativeBuildEnabled) {
            externalNativeBuild {
                cmake {
                    arguments += listOf(
                        "-DANDROID_STL=c++_shared",
                        "-DCMAKE_C_FLAGS_DEBUG=-O3 -DNDEBUG",
                        "-DCMAKE_CXX_FLAGS_DEBUG=-O3 -DNDEBUG",
                        "-DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16"
                    )
                }
            }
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
                if (installedCmakeVersion != null) {
                    version = installedCmakeVersion
                }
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
