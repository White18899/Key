cmake_minimum_required(VERSION 3.22.1)
project(localkey_native LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    localkey_native
    SHARED
    localkey_jni.cpp
)

target_compile_options(localkey_native PRIVATE -O3 -fvisibility=hidden)

find_library(log-lib log)

target_link_libraries(
    localkey_native
    ${log-lib}
)
