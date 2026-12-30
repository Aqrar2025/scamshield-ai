#!/usr/bin/env bash
# Puts what each function needs in one folder: out/neon/<name>. mmBERT's runtime is machine code, and Neon's machines are Linux on ARM.
set -euo pipefail
cd "$(dirname "$0")"
to=../out/neon/api/node_modules; rm -rf "$to"; mkdir -p "$to"/onnxruntime-node "$to"/onnxruntime-common
cp -r node_modules/onnxruntime-node/{package.json,LICENSE,dist} "$to"/onnxruntime-node/ 2>/dev/null || cp -r node_modules/onnxruntime-node/{package.json,dist} "$to"/onnxruntime-node/
for f in $(cd node_modules/onnxruntime-node && find bin -path "*linux/arm64*" -type f | grep -vE "providers|cuda|tensorrt"); do mkdir -p "$to/onnxruntime-node/$(dirname "$f")"; cp "node_modules/onnxruntime-node/$f" "$to/onnxruntime-node/$f"; done
cp -r node_modules/onnxruntime-common/{package.json,dist} "$to"/onnxruntime-common/
find "$to" \( -name "*.map" -o -name "*.d.ts" \) -delete
du -sh "$to"
