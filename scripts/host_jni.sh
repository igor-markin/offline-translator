#!/bin/bash
# The JNI translator (app/src/main/cpp/bergamot_jni.cpp) built for this computer, for HostTranslateTest:
#   scripts/host_jni.sh OUT_DIR
# Needs cmake 3.22+ (on a Mac scripts/cmake-bin.sh takes the Android SDK's) and a JDK (JAVA_HOME) for the JNI headers.
# Uses the translator engine checkout of scripts/fetch-deps.sh (third_party/translations/inference).
set -e
cd "$(dirname "$0")/.."
mkdir -p "$1"; OUT=$(cd "$1" && pwd)  # macOS realpath has no -m
STUB=$(mktemp -d); mkdir -p "$STUB/android"
cat > "$STUB/android/log.h" <<'H'
#pragma once
#include <cstdio>
#define ANDROID_LOG_INFO 4
#define ANDROID_LOG_WARN 5
#define ANDROID_LOG_ERROR 6
#define __android_log_print(level, tag, ...) (fprintf(stderr, __VA_ARGS__), fprintf(stderr, "\n"))
H
# x86 Linux has no BLAS here, and Marian aborts in sgemm without one: float products go through ruy, as on the phone.
CMAKE=$(scripts/cmake-bin.sh)
"$CMAKE" -S scripts/host-jni -B build/host-jni -DCMAKE_BUILD_TYPE=Release -DUSE_RUY=ON -DUSE_RUY_SGEMM=ON -DBERGAMOT_SRC="$PWD/third_party/translations/inference" -DSTUB="$STUB" >/dev/null
"$CMAKE" --build build/host-jni --target bergamot_jni -j3 >/dev/null
cp build/host-jni/libbergamot_jni.* "$OUT/"
rm -rf "$STUB"
ls "$OUT"/libbergamot_jni.*
