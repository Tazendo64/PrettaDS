cmake_minimum_required(VERSION 3.22.1)
project("prettads_core")

add_library(prettads_core SHARED pretta_jni_bridge.cpp)

find_library(log-lib log)
find_library(android-lib android)
find_library(opensles-lib OpenSLES)
find_library(glesv3-lib GLESv3)
find_library(egl-lib EGL)

target_link_libraries(prettads_core ${log-lib} ${android-lib} ${opensles-lib} ${glesv3-lib} ${egl-lib} dl)

target_compile_options(prettads_core PRIVATE -O3 -ffast-math -fomit-frame-pointer)

# Aporta std::__ndk1::__hash_memory a los nucleos compilados con un libc++ mas nuevo
add_library(pretta_shim SHARED hash_shim.cpp)
