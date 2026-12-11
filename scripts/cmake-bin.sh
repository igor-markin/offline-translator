#!/bin/bash
# Prints the cmake to use: $CMAKE if set; on a Mac the newest one of the Android SDK (3.22+, which the engine needs;
# Homebrew's is usually the wrong version); otherwise the cmake on PATH.
if [ -n "${CMAKE:-}" ]; then echo "$CMAKE"; exit 0; fi
if [ "$(uname)" = Darwin ]; then
    SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
    BEST=$(ls -d "$SDK"/cmake/*/bin/cmake 2>/dev/null | sort -V | tail -1)
    if [ -n "$BEST" ]; then echo "$BEST"; exit 0; fi
fi
command -v cmake || { echo "cmake not found (on a Mac: install CMake in the Android SDK, or set CMAKE=)" >&2; exit 1; }
