cmake_minimum_required(VERSION 3.22.1)
project("kobir_dsp_suite" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_FLAGS "${CMAKE_CXX_FLAGS} -O3 -ffast-math -fno-exceptions -fno-rtti")

add_library(kobir_proq SHARED
    kobir_proq_dsp.cpp
    kobir_proq_jni.cpp
    kobir_v2_dsp.cpp
    kobir_v2_jni.cpp
)

find_library(log-lib log)
target_link_libraries(kobir_proq ${log-lib})
