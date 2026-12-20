cmake_minimum_required(VERSION 3.16)
project(PrettaDS CXX)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(IMGUI_DIR ${CMAKE_SOURCE_DIR}/external/imgui)
set(IMGUI_SOURCES
    ${IMGUI_DIR}/imgui.cpp
    ${IMGUI_DIR}/imgui_draw.cpp
    ${IMGUI_DIR}/imgui_tables.cpp
    ${IMGUI_DIR}/imgui_widgets.cpp
    ${IMGUI_DIR}/backends/imgui_impl_sdl2.cpp
    ${IMGUI_DIR}/backends/imgui_impl_opengl2.cpp
)

if(ANDROID AND NOT DEFINED ENV{TERMUX_VERSION})
    find_library(GLES_LIB GLESv1_CM)
    find_library(LOG_LIB log)
    add_library(main SHARED src/main.cpp ${IMGUI_SOURCES})
    target_include_directories(main PRIVATE src ${IMGUI_DIR} ${IMGUI_DIR}/backends android/app/src/main/cpp/SDL2/include)
    target_link_libraries(main SDL2 ${GLES_LIB} ${LOG_LIB} dl)
else()
    find_package(SDL2 REQUIRED)
    find_package(OpenGL REQUIRED)
    add_executable(PrettaDS src/main.cpp ${IMGUI_SOURCES})
    target_include_directories(PrettaDS PRIVATE src ${IMGUI_DIR} ${IMGUI_DIR}/backends)
    if(WIN32)
        target_link_libraries(PrettaDS PRIVATE SDL2::SDL2main SDL2::SDL2 OpenGL::GL ws2_32)
    else()
        if(TARGET SDL2::SDL2)
            target_link_libraries(PrettaDS PRIVATE SDL2::SDL2 OpenGL::GL dl pthread)
        else()
            target_include_directories(PrettaDS PRIVATE ${SDL2_INCLUDE_DIRS})
            target_link_libraries(PrettaDS PRIVATE ${SDL2_LIBRARIES} OpenGL::GL dl pthread)
        endif()
    endif()
    file(COPY ${CMAKE_SOURCE_DIR}/assets DESTINATION ${CMAKE_BINARY_DIR})
endif()
