#!/usr/bin/env bash
# Build on a Linux Android SDK host. This never fetches a speech model.
set -euo pipefail
project=$(cd "$(dirname "$0")/.." && pwd)
out="$project/app/build/tinyasr"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [ -z "$ndk" ] || [ ! -f "$ndk/build/cmake/android.toolchain.cmake" ]; then
    ndk=$(find "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/ndk" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
fi
test -f "$ndk/build/cmake/android.toolchain.cmake"
if [ "${GITHUB_ACTIONS:-}" = true ]; then
    rustup toolchain install 1.96.0 --profile minimal --target aarch64-linux-android --no-self-update
    export RUSTUP_TOOLCHAIN=1.96.0
fi
cmake -S "$project/app/src/main/cpp" -B "$out/native" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release
cmake --build "$out/native" --target tinyasr_jni
mkdir -p "$out/jniLibs/arm64-v8a"
cp "$out/native/libtinyasr_jni.so" "$out/jniLibs/arm64-v8a/"
