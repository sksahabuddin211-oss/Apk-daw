cmake_minimum_required(VERSION 3.22.1)
project(kobir_proq LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(kobir_proq SHARED
    kobir_proq_dsp.cpp
    kobir_proq_jni.cpp
)

target_compile_options(kobir_proq PRIVATE
    -O3
    -ffast-math
    -fno-exceptions
    -fno-rtti
    -Wall
    -Wextra
)

find_library(log-lib log)
target_link_libraries(kobir_proq ${log-lib})
