cmake_minimum_required(VERSION 3.22.1)
project("kobir_audio" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(kobir_audio SHARED
    kobir_aaudio_engine.cpp
    kobir_jni.cpp
    kobir_proq_dsp.cpp
    kobir_proq_jni.cpp
    kobir_v2_dsp.cpp
    kobir_v2_jni.cpp
    kobir_pro_rack_dsp.cpp
    kobir_pro_rack_jni.cpp
)

target_compile_options(kobir_audio PRIVATE
    -O3
    -DNDEBUG
    -ffast-math
    -fvisibility=hidden
    -Wall
    -Wextra
    -Wno-unused-parameter
)

# Android 15+ 16 KB page-size alignment for Google Play compatibility
target_link_options(kobir_audio PRIVATE
    -Wl,-z,max-page-size=16384
)

find_package(oboe REQUIRED CONFIG)
find_library(log-lib log)
find_library(dl-lib dl)

target_link_libraries(kobir_audio
    oboe::oboe
    ${log-lib}
    ${dl-lib}
)
