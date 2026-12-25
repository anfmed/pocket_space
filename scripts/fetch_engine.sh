#!/usr/bin/env bash
set -euo pipefail

ENGINE_DIR="engine/NewBlackbox"
REPO_URL="https://github.com/ALEX5402/NewBlackbox.git"

mkdir -p engine

if [ -d "$ENGINE_DIR/.git" ]; then
  echo "NewBlackbox already present at $ENGINE_DIR"
else
  echo "Cloning $REPO_URL into $ENGINE_DIR ..."
  git clone --depth 1 "$REPO_URL" "$ENGINE_DIR"
fi

echo "Checking NewBlackbox modules:"
ls -la "$ENGINE_DIR"

if [ -f "$ENGINE_DIR/Bcore/build.gradle" ]; then
  echo "--- Detected NDK/SDK hints in Bcore/build.gradle ---"
  grep -E "ndkVersion|compileSdk|minSdk|targetSdk" "$ENGINE_DIR/Bcore/build.gradle" || true
fi

if [ -f "$ENGINE_DIR/build.gradle" ]; then
  echo "--- Detected root ext hints in NewBlackbox/build.gradle ---"
  grep -E "ndkVersion|compileSdk|minSdk|targetSdk|hiddenApiBypass" "$ENGINE_DIR/build.gradle" || true
fi
