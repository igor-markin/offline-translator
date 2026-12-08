#!/usr/bin/env bash
# Fetches Firefox's translator engine source (not committed): mozilla/translations inference/, v0.6.0, the same
# commit as Hebrew Live (igor-markin/hebrew-live-mobile). The models are not here: the app downloads them.
set -euo pipefail
cd "$(dirname "$0")/.."
TRANSLATIONS_COMMIT=69c16b73f5e907466799d79e14b8df2241479c41
TR=third_party/translations
if [ "$(git -C $TR rev-parse HEAD 2>/dev/null || true)" != "$TRANSLATIONS_COMMIT" ]; then
    rm -rf $TR
    mkdir -p third_party
    git init -q $TR
    git -C $TR remote add origin https://github.com/mozilla/translations
    git -C $TR sparse-checkout set inference
    git -C $TR fetch -q --depth 1 --filter=blob:none origin "$TRANSLATIONS_COMMIT"
    git -C $TR checkout -q FETCH_HEAD
    for m in inference/3rd_party/ssplit-cpp inference/marian-fork/src/3rd_party/sentencepiece \
             inference/marian-fork/src/3rd_party/ruy inference/marian-fork/src/3rd_party/simd_utils \
             inference/marian-fork/src/3rd_party/intgemm inference/marian-fork/src/3rd_party/onnxjs \
             inference/marian-fork/src/3rd_party/fbgemm; do
        git -C $TR submodule update -q --init --recursive --depth 1 "$m"
    done
fi
# Tirgum's patches over the engine: applied once, skipped when already there.
for p in scripts/patches/*.patch; do
    if git -C $TR apply --reverse --check "$PWD/$p" 2>/dev/null; then continue; fi
    git -C $TR apply "$PWD/$p"
    echo "patched: $p"
done
echo "engine: $TR @ $TRANSLATIONS_COMMIT"
