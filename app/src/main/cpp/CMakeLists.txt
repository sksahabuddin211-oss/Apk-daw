cmake_minimum_required(VERSION 3.22.1)
project("kobir_audio" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(kobir_audio SHARED
    kobir_aaudio_engine.cpp
    kobir_jni.cpp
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

find_library(log-lib log)
find_library(dl-lib dl)

target_link_libraries(kobir_audio
    ${log-lib}
    ${dl-lib}
)
