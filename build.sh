#!/usr/bin/env bash
# Build the Android APKs on Linux or macOS using Docker (nothing else to install).
#   ./build.sh                 all ABIs
#   ./build.sh arm64-v8a       just one (faster)
set -euo pipefail
cd "$(dirname "$0")"
JDK=$(python3 -c "import json;print(json.load(open('deps.json'))['android']['jdk'])" 2>/dev/null || echo 21)
CLT=$(python3 -c "import json;print(json.load(open('deps.json'))['tools']['androidCmdlineTools'])" 2>/dev/null || echo 13114758)
docker build --platform linux/amd64 --build-arg JDK_VERSION="$JDK" --build-arg CMDLINE_TOOLS="$CLT" -t mkxpz-android-builder tools/docker
docker run --rm --platform linux/amd64 \
  -v "$PWD":/src \
  -v mkxpz-android-sdk:/opt/android-sdk \
  -v mkxpz-gradle:/opt/gradle-home \
  mkxpz-android-builder bash /src/tools/build-android.sh "${1:-}"
echo "APKs in dist/"
