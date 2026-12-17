#!/usr/bin/env bash
# Cross-compiles upstream LuaJIT for Android arm64-v8a + armeabi-v7a and
# stages the static libs + headers into app/app/src/main/cpp/luajit/<ABI>/.
#
# Requires: ANDROID_NDK env var set to an installed NDK (tested with NDK 26),
# gcc-multilib/g++-multilib (for the 32-bit host minilua/buildvm build step).
#
# Why from source at all: PoB2's Lua sources use "+=" compound assignment,
# which older/distro-packaged LuaJIT builds can't parse. Upstream LuaJIT
# added native support for it; building HEAD gets you a compatible build.
set -euo pipefail

: "${ANDROID_NDK:?Set ANDROID_NDK to your NDK install path}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK=/tmp/luajit-android-build
LUAJIT_SRC="$WORK/LuaJIT"

mkdir -p "$WORK"
if [ ! -d "$LUAJIT_SRC" ]; then
    git clone --depth 50 https://github.com/LuaJIT/LuaJIT.git "$LUAJIT_SRC"
fi

TOOLCHAIN="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64"
API=24

build_abi() {
    # cross_prefix: the CROSS= value passed to LuaJIT's Makefile (also the
    # wrapper script filename prefix). clang_triple: the actual NDK clang
    # binary name prefix (differs for 32-bit ARM: armv7a-*, not arm-*).
    local abi="$1" cross_prefix="$2" clang_triple="$3" host_cc="$4"
    local binroot="$WORK/ndk-bin-$abi"
    mkdir -p "$binroot"

    cat > "$binroot/${cross_prefix}gcc" <<EOF
#!/bin/sh
exec "$TOOLCHAIN/bin/${clang_triple}${API}-clang" "\$@"
EOF
    cat > "$binroot/${cross_prefix}g++" <<EOF
#!/bin/sh
exec "$TOOLCHAIN/bin/${clang_triple}${API}-clang++" "\$@"
EOF
    for t in ar ranlib strip; do
        cat > "$binroot/${cross_prefix}$t" <<EOF
#!/bin/sh
exec "$TOOLCHAIN/bin/llvm-$t" "\$@"
EOF
    done
    chmod +x "$binroot"/*

    (
        cd "$LUAJIT_SRC"
        make clean >/dev/null
        PATH="$binroot:$PATH" make -j"$(nproc)" \
            HOST_CC="$host_cc" \
            CROSS="${cross_prefix}" \
            TARGET_SYS=Linux
    )

    local out="$REPO_ROOT/app/app/src/main/cpp/luajit/$abi"
    mkdir -p "$out/lib" "$out/include"
    cp "$LUAJIT_SRC/src/libluajit.a" "$out/lib/libluajit-5.1.a"
    cp "$LUAJIT_SRC/src/"{lua.h,lauxlib.h,lualib.h,luaconf.h,lua.hpp} "$out/include/"
    echo "== $abi done: $(file "$out/lib/libluajit-5.1.a") =="
}

# Note the arm64 CROSS prefix (aarch64-linux-android-) matches the real NDK
# clang binary names, but 32-bit ARM's clang binaries are named
# armv7a-linux-androideabi<API>-clang while the conventional cross-prefix is
# arm-linux-androideabi-; hence the separate cross_prefix/clang_triple args.
build_abi "arm64-v8a"   "aarch64-linux-android-"  "aarch64-linux-android"    "gcc -m64"
build_abi "armeabi-v7a" "arm-linux-androideabi-"  "armv7a-linux-androideabi" "gcc -m32"

echo "Done. Run scripts/build_lua_utf8.sh next if you haven't already."
