# Native Build Guide (`llama.cpp` + `sherpa-onnx` + NDK)

The Kotlin/Android multi-module build works out of the box on JDK 21 without NDK/CMake.
To compile the full native C++ `arm64-v8a` runtime (`liblocalkey_native.so`):

## 1. Install Android NDK & CMake
In Android Studio **SDK Manager → SDK Tools**, install:
- **NDK (Side by side)** (e.g., `27.x` or `28.x`)
- **CMake** (`3.22.1`+)

`core-native/build.gradle.kts` automatically detects `ndk` and `cmake` in `sdk.dir` and enables `externalNativeBuild`.

## 2. Stage `third_party/` Dependencies

```powershell
mkdir third_party
git clone --depth 1 https://github.com/ggml-org/llama.cpp third_party/llama.cpp
```

For `sherpa-onnx`, place the Android `arm64-v8a` headers and shared library from a `sherpa-onnx` release under:
```text
third_party/sherpa-onnx/
├── include/
│   └── sherpa-onnx/c-api/c-api.h
└── jniLibs/
    └── arm64-v8a/
        ├── libsherpa-onnx-c-api.so
        └── libonnxruntime.so
```

And copy `libsherpa-onnx-c-api.so` + `libonnxruntime.so` into `core-native/src/main/jniLibs/arm64-v8a/` so Gradle packages them into `app-debug.apk` / `app-release.apk`.

## 3. Build & Verify

```powershell
$env:JAVA_HOME = "C:\Users\white\.jdks\jbr-21.0.11"
gradle testDebugUnitTest assembleDebug verifyNoInternetPermission
```
