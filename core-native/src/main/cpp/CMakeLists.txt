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

add_library(
    localkey_native
    SHARED
    localkey_jni.cpp
    llama_bridge.cpp
)

target_compile_options(localkey_native PRIVATE -O3 -fvisibility=hidden)

if(HAS_LLAMA_CPP)
    target_compile_definitions(localkey_native PRIVATE LOCALKEY_HAS_LLAMA_CPP=1)
    target_link_libraries(localkey_native llama ggml)
endif()

find_library(log-lib log)

target_link_libraries(
    localkey_native
    ${log-lib}
)
