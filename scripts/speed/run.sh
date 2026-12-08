#!/bin/bash
# Speed of the big Hebrew model by cores, without the phone. On ARM (a Mac with Apple silicon) the tool is built to
# multiply with ruy, as on the phone; on x86 the engine uses intgemm, which the cores setting does not change.
# Needs cmake 3.22+ (the Android SDK's: ~/Library/Android/sdk/cmake/3.31.6/bin).
#   scripts/speed/run.sh MODEL_DIR TEXT_FILE [CORES...]
set -e
cd "$(dirname "$0")/../.."
scripts/fetch-deps.sh >/dev/null
cmake -S scripts/speed -B build/speed -DCMAKE_BUILD_TYPE=Release -DBERGAMOT_SRC="$PWD/third_party/translations/inference" >/dev/null
cmake --build build/speed --target speed -j"$(getconf _NPROCESSORS_ONLN)" >/dev/null
M=$(cd "$1" && pwd); T=$(cd "$(dirname "$2")" && pwd)/$(basename "$2"); shift 2
build/speed/speed "$M" "$T" "$@"
