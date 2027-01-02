cmake_minimum_required(VERSION 3.22.1)
project(localkey_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/llama.cpp")
set(HAS_LLAMA_CPP FALSE)
if(EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    set(HAS_LLAMA_CPP TRUE)
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
    set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
    add_subdirectory("${LLAMA_CPP_DIR}" llama_cpp_build)
endif()

set(SHERPA_ONNX_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/sherpa-onnx")
set(HAS_SHERPA_ONNX FALSE)
if(EXISTS "${SHERPA_ONNX_DIR}/include/sherpa-onnx/c-api/c-api.h"
   AND EXISTS "${SHERPA_ONNX_DIR}/jniLibs/${ANDROID_ABI}/libsherpa-onnx-c-api.so")
    set(HAS_SHERPA_ONNX TRUE)
endif()

set(TINYASR_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/tinyasr")
set(TINYASR_LIB "${TINYASR_DIR}/target/aarch64-linux-android/release/libtinyasr.a")
set(HAS_TINYASR FALSE)
if(ANDROID_ABI STREQUAL "arm64-v8a"
   AND EXISTS "${TINYASR_DIR}/include/tinyasr.h"
   AND EXISTS "${TINYASR_LIB}")
    set(HAS_TINYASR TRUE)
endif()

add_library(
    localkey_native
    SHARED
    localkey_jni.cpp
    llama_bridge.cpp
    sherpa_stt_bridge.cpp
    sherpa_tts_bridge.cpp
    tinyasr_bridge.cpp
)

target_compile_options(localkey_native PRIVATE -O3 -fvisibility=hidden)

if(HAS_LLAMA_CPP)
    target_compile_definitions(localkey_native PRIVATE LOCALKEY_HAS_LLAMA_CPP=1)
    target_link_libraries(localkey_native llama ggml)
endif()

if(HAS_SHERPA_ONNX)
    target_include_directories(localkey_native PRIVATE "${SHERPA_ONNX_DIR}/include")
    target_compile_definitions(localkey_native PRIVATE LOCALKEY_HAS_SHERPA_ONNX=1)
    add_library(sherpa_onnx_c_api SHARED IMPORTED)
    set_target_properties(
        sherpa_onnx_c_api
        PROPERTIES IMPORTED_LOCATION "${SHERPA_ONNX_DIR}/jniLibs/${ANDROID_ABI}/libsherpa-onnx-c-api.so"
    )
    target_link_libraries(localkey_native sherpa_onnx_c_api)
endif()

if(HAS_TINYASR)
    target_include_directories(localkey_native PRIVATE "${TINYASR_DIR}/include")
    target_compile_definitions(localkey_native PRIVATE LOCALKEY_HAS_TINYASR=1)
    add_library(tinyasr_static STATIC IMPORTED)
    set_target_properties(
        tinyasr_static
        PROPERTIES IMPORTED_LOCATION "${TINYASR_LIB}"
    )
    target_link_libraries(localkey_native tinyasr_static)
endif()

find_library(log-lib log)

target_link_libraries(
    localkey_native
    ${log-lib}
)
