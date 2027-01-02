cmake_minimum_required(VERSION 3.18)
project(tinyasr_jni LANGUAGES CXX)
if(NOT ANDROID_ABI STREQUAL "arm64-v8a")
    return()
endif()
set(TINY "${CMAKE_CURRENT_SOURCE_DIR}/tinyasr")
set(RUST_TARGET "${CMAKE_CURRENT_BINARY_DIR}/cargo")
set(ARCHIVE "${RUST_TARGET}/aarch64-linux-android/release/libtinyasr.a")
file(GLOB_RECURSE RUST_SOURCES CONFIGURE_DEPENDS "${TINY}/src/*.rs")
add_custom_command(OUTPUT "${ARCHIVE}"
    COMMAND cargo build --offline --locked --release --lib --features c-api
            --target aarch64-linux-android --target-dir "${RUST_TARGET}"
    WORKING_DIRECTORY "${TINY}"
    DEPENDS ${RUST_SOURCES} "${TINY}/Cargo.toml" "${TINY}/Cargo.lock"
    VERBATIM)
add_custom_target(tinyasr_rust DEPENDS "${ARCHIVE}")
add_library(tinyasr_jni SHARED tinyasr_jni.cpp)
add_dependencies(tinyasr_jni tinyasr_rust)
target_include_directories(tinyasr_jni PRIVATE "${TINY}/include")
target_link_libraries(tinyasr_jni PRIVATE "${ARCHIVE}" android log dl m)
target_compile_features(tinyasr_jni PRIVATE cxx_std_17)
target_link_options(tinyasr_jni PRIVATE "-Wl,-z,max-page-size=16384" "-Wl,--exclude-libs,ALL" "-Wl,--gc-sections")
