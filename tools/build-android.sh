#!/usr/bin/env bash
# Builds the Android APKs. Runs inside the Docker image (tools/docker) or
# directly on Linux / macOS with ANDROID_HOME, a JDK and Ruby 3.1 installed.
#
#   tools/build-android.sh [abi,abi,...]     default: all four ABIs
#
# Output: dist/*.apk
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
ABIS="${1:-armeabi-v7a,arm64-v8a,x86,x86_64}"

eval "$(python3 tools/deps.py env)"
: "${ANDROID_HOME:?set ANDROID_HOME to your Android SDK}"

case "$(uname -s)" in
  Darwin) export ARCH=darwin-x86_64 ;;   # the NDK ships x86_64 binaries (Rosetta on Apple silicon)
  *)      export ARCH=linux-x86_64 ;;
esac

SDKMANAGER=$(command -v sdkmanager || ls -d "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager 2>/dev/null | sort -V | tail -1)
yes | "$SDKMANAGER" --sdk_root="$ANDROID_HOME" --licenses > /dev/null 2>&1 || true
PLATFORM=$("$SDKMANAGER" --sdk_root="$ANDROID_HOME" --list 2>/dev/null | grep -o "platforms;${ANDROID_PLATFORM}[^ |]*" | sort -uV | tail -1)
echo "== Installing NDK ${ANDROID_NDK_VERSION}, build-tools ${ANDROID_BUILD_TOOLS}, ${PLATFORM:-platform via Gradle}"
"$SDKMANAGER" --sdk_root="$ANDROID_HOME" --install "ndk;${ANDROID_NDK_VERSION}" "build-tools;${ANDROID_BUILD_TOOLS}" "platform-tools" ${PLATFORM:+"$PLATFORM"} > /dev/null
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/${ANDROID_NDK_VERSION}"
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$ARCH/bin:$PATH"
printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties

echo "== Sources"
(cd app/jni && ./get_deps.sh && cd mkxp-z && chmod +x make_xxd.sh && ./make_xxd.sh)

IFS=',' read -ra LIST <<< "$ABIS"
for abi in "${LIST[@]}"; do
  echo "== Native libraries for $abi"
  (cd app/jni && make ABI="$abi")
done

echo "== APK"
chmod +x gradlew
./gradlew assembleRelease --no-daemon -PmkxpAbis="$ABIS"
mkdir -p dist
find app/build/outputs/apk -name '*.apk' -exec cp {} dist/ \;
ls -la dist
