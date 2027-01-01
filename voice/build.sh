#!/bin/zsh
# Builds the speech engine for both kinds of ARM display into lib/. Needed only after a change in voice/. Needs Rust and the Android NDK.
set -e; cd "${0:A:h}"
NDK=("${ANDROID_HOME:-$HOME/Library/Android/sdk}"/ndk/*(On)); BIN=("$NDK[1]"/toolchains/llvm/prebuilt/*/bin)
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$BIN[1]/aarch64-linux-android26-clang" CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$BIN[1]/armv7a-linux-androideabi26-clang"
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 --remap-path-prefix=$HOME=~"
cargo build --release --lib --target aarch64-linux-android
RUSTFLAGS="$RUSTFLAGS -C target-feature=+neon" cargo build --release --lib --target armv7-linux-androideabi
cp target/aarch64-linux-android/release/libears.so ../lib/arm64-v8a/; cp target/armv7-linux-androideabi/release/libears.so ../lib/armeabi-v7a/
ls -l ../lib/*
