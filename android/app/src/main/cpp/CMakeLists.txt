cmake_minimum_required(VERSION 3.22.1)
project("prettads_core")

add_library(prettads_core SHARED pretta_jni_bridge.cpp)

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(prettads_core ${log-lib} ${android-lib} dl)
