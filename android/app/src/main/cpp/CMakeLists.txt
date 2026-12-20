cmake_minimum_required(VERSION 3.16)
project(PrettaDSAndroid CXX C)
set(CMAKE_CXX_STANDARD 20)

add_subdirectory(SDL2)

set(IMGUI_DIR ${CMAKE_SOURCE_DIR}/../../../../../external/imgui)
add_library(main SHARED
    android_main.cpp
    ${IMGUI_DIR}/imgui.cpp
    ${IMGUI_DIR}/imgui_draw.cpp
    ${IMGUI_DIR}/imgui_tables.cpp
    ${IMGUI_DIR}/imgui_widgets.cpp
    ${IMGUI_DIR}/backends/imgui_impl_sdl2.cpp
    ${IMGUI_DIR}/backends/imgui_impl_opengl3.cpp
)

target_include_directories(main PRIVATE SDL2/include ${IMGUI_DIR} ${IMGUI_DIR}/backends)
target_link_libraries(main SDL2main SDL2 GLESv3 log android)
