cmake_minimum_required(VERSION 3.22.1)
project("pocengine")

# Pre-built LuaJIT static lib + headers, cross-compiled per-ABI into
# app/app/src/main/cpp/luajit/<ABI>/{include,lib}. Built by
# scripts/build_luajit_android.sh (run once per ABI after NDK setup).
set(LUAJIT_DIR ${CMAKE_SOURCE_DIR}/luajit/${ANDROID_ABI})

add_library(pocengine SHARED
    jni_bridge.cpp
    lutf8lib.c
)

target_include_directories(pocengine PRIVATE
    ${LUAJIT_DIR}/include
)

find_library(log-lib log)
find_library(z-lib z)

target_link_libraries(pocengine
    ${LUAJIT_DIR}/lib/libluajit-5.1.a
    ${log-lib}
    ${z-lib}
    android
)
