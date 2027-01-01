cmake_minimum_required(VERSION 3.22.1)
project("kobir_audio" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

# Official Xiph.Org RNNoise (BSD-3-Clause) real-time neural voice denoiser
add_library(rnnoise STATIC
    rnnoise/denoise.c
    rnnoise/rnn.c
    rnnoise/rnn_data.c
    rnnoise/pitch.c
    rnnoise/kiss_fft.c
    rnnoise/celt_lpc.c
)
target_include_directories(rnnoise PUBLIC rnnoise)
target_compile_options(rnnoise PRIVATE
    -O3
    -DNDEBUG
    -fvisibility=hidden
    -Wno-unused-function
    -Wno-unused-variable
    -Wno-sign-compare
    -Wno-maybe-uninitialized
)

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
    rnnoise
    oboe::oboe
    ${log-lib}
    ${dl-lib}
)
