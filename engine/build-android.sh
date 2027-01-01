#!/usr/bin/env bash
# SPDX-License-Identifier: EUPL-1.2
# Cross-compiles the engine: engine/build-android.sh OUT_DIR PROFILE ABI...
# Writes OUT_DIR/<abi>/libgrand_skat_engine.so. Needs ANDROID_NDK_HOME and the
# Rust targets; called by Gradle (app/build.gradle.kts).
set -euo pipefail

API=26
out=$1 profile=$2
shift 2
cd "$(dirname "$0")"
bin=$(echo "${ANDROID_NDK_HOME:?path of the NDK}"/toolchains/llvm/prebuilt/*/bin)
export AR_aarch64_linux_android=$bin/llvm-ar AR_armv7_linux_androideabi=$bin/llvm-ar AR_x86_64_linux_android=$bin/llvm-ar
# 16 KB pages: required by current devices, harmless on old ones.
export RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
# No paths of the building machine in the library.
home=${CARGO_HOME:-$HOME/.cargo}
RUSTFLAGS+=" --remap-path-prefix=$home=/cargo --remap-path-prefix=$PWD=/engine"

triple() {
    case $1 in
    arm64-v8a) echo aarch64-linux-android ;;
    armeabi-v7a) echo armv7-linux-androideabi ;;
    x86_64) echo x86_64-linux-android ;;
    *) echo "unknown ABI $1" >&2 && return 1 ;;
    esac
}

targets=()
for abi in "$@"; do
    target=$(triple "$abi")
    name=${target//-/_}
    clang=$bin/${target/armv7/armv7a}$API-clang
    export "CC_$name=$clang" "CARGO_TARGET_$(echo "$name" | tr a-z A-Z)_LINKER=$clang"
    targets+=(--target "$target")
done
cargo build --locked --lib --profile "$profile" "${targets[@]}"

rm -rf "${out:?}"
for abi in "$@"; do
    mkdir -p "$out/$abi"
    "$bin/llvm-strip" --strip-unneeded -o "$out/$abi/libgrand_skat_engine.so" \
        "target/$(triple "$abi")/$profile/libgrand_skat_engine.so"
done
