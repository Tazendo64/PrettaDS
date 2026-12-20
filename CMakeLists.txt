cmake_minimum_required(VERSION 3.16)
project(PrettaDS LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(SDL2 REQUIRED)
find_package(OpenGL REQUIRED)

set(IMGUI_DIR external/imgui)
set(IMGUI_SOURCES
    ${IMGUI_DIR}/imgui.cpp
    ${IMGUI_DIR}/imgui_draw.cpp
    ${IMGUI_DIR}/imgui_tables.cpp
    ${IMGUI_DIR}/imgui_widgets.cpp
    ${IMGUI_DIR}/backends/imgui_impl_sdl2.cpp
    ${IMGUI_DIR}/backends/imgui_impl_opengl2.cpp
)

add_executable(PrettaDS src/main.cpp ${IMGUI_SOURCES})
target_include_directories(PrettaDS PRIVATE 
    ${SDL2_INCLUDE_DIRS} 
    ${OPENGL_INCLUDE_DIRS} 
    ${IMGUI_DIR} 
    ${IMGUI_DIR}/backends
)
target_link_libraries(PrettaDS PRIVATE ${SDL2_LIBRARIES} OpenGL::GL dl)
file(COPY ${CMAKE_SOURCE_DIR}/assets DESTINATION ${CMAKE_BINARY_DIR})
