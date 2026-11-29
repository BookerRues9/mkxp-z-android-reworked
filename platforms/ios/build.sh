#!/usr/bin/env bash
# Builds mkxp-z for iOS / iPadOS (arm64, iOS 14+) on macOS with Xcode.
#
#   platforms/ios/build.sh
#
# Every library is built from source as a static library (versions from
# deps.json, the same sources as the Android build: app/jni/get_deps.sh).
# Output: dist/mkxp-z-<version>-ios.ipa, ad-hoc signed. Install it with
# AltStore / SideStore / Sideloadly (they sign it with your Apple ID) or
# TrollStore.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

MIN_IOS=14.0
JOBS=$(sysctl -n hw.ncpu)
B="$ROOT/build/ios"
P="$B/deps"                     # install prefix of every library
mkdir -p "$B" "$P/lib/pkgconfig"

eval "$(python3 tools/deps.py env)"
VERSION=$(sed -n "s/.*versionName *= *'\([^']*\)'.*/\1/p" app/build.gradle | head -1)

SDK=$(xcrun --sdk iphoneos --show-sdk-path)
CC_IOS="$(xcrun --sdk iphoneos -f clang)"
CXX_IOS="$(xcrun --sdk iphoneos -f clang++)"
IOSFLAGS="-arch arm64 -isysroot $SDK -miphoneos-version-min=$MIN_IOS"
HOST=aarch64-apple-darwin

export PKG_CONFIG_PATH="$P/lib/pkgconfig"
export PKG_CONFIG_LIBDIR="$P/lib/pkgconfig"

CMAKE_IOS=(-DCMAKE_SYSTEM_NAME=iOS -DCMAKE_OSX_ARCHITECTURES=arm64
  -DCMAKE_OSX_DEPLOYMENT_TARGET=$MIN_IOS -DCMAKE_OSX_SYSROOT=iphoneos
  -DCMAKE_INSTALL_PREFIX="$P" -DCMAKE_PREFIX_PATH="$P" -DCMAKE_FIND_ROOT_PATH_MODE_LIBRARY=BOTH
  -DCMAKE_FIND_ROOT_PATH_MODE_INCLUDE=BOTH -DCMAKE_FIND_ROOT_PATH_MODE_PACKAGE=BOTH
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_POLICY_VERSION_MINIMUM=3.5
  -DCMAKE_XCODE_ATTRIBUTE_CODE_SIGNING_ALLOWED=NO)

cm() { # name srcdir [cmake args...]
  local name="$1" src="$2"; shift 2
  [ -f "$B/.done-$name" ] && return
  echo "== $name"
  cmake -S "$src" -B "$B/build-$name" "${CMAKE_IOS[@]}" "$@"
  cmake --build "$B/build-$name" -j"$JOBS"
  cmake --install "$B/build-$name"
  touch "$B/.done-$name"
}

at() { # name srcdir [configure args...]   (autotools, built in a copy)
  local name="$1" src="$2"; shift 2
  [ -f "$B/.done-$name" ] && return
  echo "== $name"
  rm -rf "$B/build-$name"; cp -R "$src" "$B/build-$name"
  (
    cd "$B/build-$name"
    [ -f configure ] || autoreconf -fi
    CC="$CC_IOS $IOSFLAGS" CXX="$CXX_IOS $IOSFLAGS" CFLAGS="-O2" \
      ./configure --host=$HOST --prefix="$P" --disable-shared --enable-static "$@"
    make -j"$JOBS"
    make install
  )
  touch "$B/.done-$name"
}

# --------------------------------------------------------------- sources
(cd app/jni && bash get_deps.sh)
J="$ROOT/app/jni"

# --------------------------------------------------------------- libraries
cm SDL2 "$J/SDL2" -DSDL_SHARED=OFF -DSDL_STATIC=ON -DSDL_TEST=OFF
cm ogg "$J/libogg" -DINSTALL_DOCS=OFF
cm vorbis "$J/libvorbis"
cm theora "$ROOT/platforms/ios/theora" -DTHEORA_SRC="$J/libtheora"
cm physfs "$J/physfs" -DPHYSFS_BUILD_SHARED=OFF -DPHYSFS_BUILD_TEST=OFF -DPHYSFS_BUILD_DOCS=OFF
cm uchardet "$J/uchardet" -DBUILD_BINARY=OFF -DBUILD_STATIC=ON
cm openal "$J/openal" -DLIBTYPE=STATIC -DALSOFT_UTILS=OFF -DALSOFT_EXAMPLES=OFF \
  -DALSOFT_TESTS=OFF -DALSOFT_INSTALL_CONFIG=OFF -DALSOFT_INSTALL_HRTF_DATA=OFF \
  -DALSOFT_INSTALL_AMBDEC_PRESETS=OFF -DALSOFT_BACKEND_COREAUDIO=ON -DALSOFT_REQUIRE_COREAUDIO=ON
cm SDL2_image "$J/SDL2_image" -DSDL2IMAGE_SAMPLES=OFF -DSDL2IMAGE_TESTS=OFF \
  -DSDL2IMAGE_VENDORED=OFF -DSDL2IMAGE_BACKEND_STB=ON -DSDL2IMAGE_BACKEND_IMAGEIO=OFF \
  -DSDL2IMAGE_AVIF=OFF -DSDL2IMAGE_WEBP=OFF -DSDL2IMAGE_TIF=OFF -DSDL2IMAGE_JXL=OFF
cm SDL2_ttf "$J/SDL2_ttf" -DSDL2TTF_SAMPLES=OFF -DSDL2TTF_VENDORED=ON -DSDL2TTF_HARFBUZZ=ON
cm SDL2_sound "$J/SDL2_sound" -DSDLSOUND_BUILD_SHARED=OFF -DSDLSOUND_BUILD_STATIC=ON \
  -DSDLSOUND_BUILD_TEST=OFF -DSDLSOUND_BUILD_DOCS=OFF

at pixman "$J/pixman" --disable-arm-neon --disable-arm-simd --disable-arm-iwmmxt \
  --disable-arm-iwmmxt2 --disable-arm-a64-neon --disable-gtk --disable-libpng \
  --disable-openmp --disable-timers

if [ ! -f "$B/.done-openssl" ]; then
  echo "== OpenSSL"
  rm -rf "$B/build-openssl"; cp -R "$J/openssl" "$B/build-openssl"
  (cd "$B/build-openssl" && ./Configure ios64-xcrun no-shared no-tests no-apps no-docs \
     -miphoneos-version-min=$MIN_IOS --prefix="$P" --libdir=lib && \
   make -j"$JOBS" build_libs && make install_dev)
  touch "$B/.done-openssl"
fi

# zlib and iconv come with the iOS SDK
cat > "$P/lib/pkgconfig/zlib.pc" <<EOF
Name: zlib
Description: zlib (iOS SDK)
Version: 1.2
Libs: -lz
Cflags:
EOF

# Ruby: mkxp-z's fork, cross compiled, every extension linked in statically
if [ ! -f "$B/.done-ruby" ]; then
  echo "== Ruby"
  rm -rf "$B/build-ruby"; cp -R "$J/ruby" "$B/build-ruby"
  (
    cd "$B/build-ruby"
    : > gems/bundled_gems
    sh "$ROOT/platforms/ios/patch-ruby.sh"
    [ -f configure ] || autoreconf -fi
    CC="$CC_IOS $IOSFLAGS" CXX="$CXX_IOS $IOSFLAGS" CFLAGS="-O2 -std=gnu17 -fdeclspec -Wno-error=incompatible-function-pointer-types -Wno-error=implicit-function-declaration" \
    LDFLAGS="-framework CoreFoundation" \
    ac_cv_func_daemon=no \
    ac_cv_func_getentropy=no \
      ./configure --host=$HOST --target=$HOST --prefix="$P" \
        --disable-shared --enable-static --enable-install-static-library \
        --disable-install-doc --disable-rubygems --disable-jit-support --disable-dtrace \
        --with-static-linked-ext --with-openssl-dir="$P" \
        --with-out-ext=readline,dbm,gdbm,win32,win32ole,fiddle,pty,syslog,etc --without-gmp \
        --with-baseruby="$(command -v ruby)"
    make -j"$JOBS"
    make install
  )
  cp "$P"/lib/pkgconfig/ruby-3.1.pc "$P/lib/pkgconfig/ruby-3.1-static.pc"
  python3 "$ROOT/platforms/ruby-ext.py" "$B/build-ruby" "$P/lib"
  touch "$B/.done-ruby"
fi

# ------------------------------------------------------------------ engine
echo "== mkxp-z"
cmake -S platforms -B "$B/engine" "${CMAKE_IOS[@]}" -DMKXPZ_DEPS_PREFIX="$P" -DMKXPZ_MINIFFI=OFF \
  -DMACOSX_BUNDLE_INFO_PLIST="$ROOT/platforms/ios/Info.plist.in" \
  -DMACOSX_BUNDLE_GUI_IDENTIFIER=com.bookerrues9.mkxpz \
  -DMACOSX_BUNDLE_BUNDLE_VERSION="$VERSION" \
  -DMACOSX_BUNDLE_SHORT_VERSION_STRING="$VERSION"
cmake --build "$B/engine" -j"$JOBS"

APP=$(find "$B/engine" -maxdepth 3 -name 'mkxp-z.app' -type d | head -1)
[ -n "$APP" ] || { echo "no .app built"; exit 1; }

# engine data (OneShot layer, patches) and the icon
# (not "mkxp-z/": that is the executable)
mkdir -p "$APP/mkxpz-data"
cp -R app/src/main/assets/oneshot app/src/main/assets/patches "$APP/mkxpz-data/"
cp app/jni/mkxp-z/COPYING "$APP/mkxpz-data/COPYING.txt"
# Ruby's standard library (require 'json', 'set'...)
mkdir -p "$APP/mkxpz-data/ruby"
cp -R "$P"/lib/ruby/3.1.0 "$APP/mkxpz-data/ruby/"
find "$APP/mkxpz-data/ruby" \( -name '*.a' -o -name '*.h' -o -name 'pkgconfig' \) -prune -exec rm -rf {} +
for s in 60 76 83.5; do
  for k in 2 3; do
    px=$(python3 -c "print(int($s*$k))")
    sips -z $px $px app/jni/mkxp-z/assets/icon.png --out "$APP/AppIcon${s}x${s}@${k}x.png" >/dev/null
  done
done

codesign --force --sign - --timestamp=none "$APP"

rm -rf "$B/Payload"; mkdir -p "$B/Payload" dist
cp -R "$APP" "$B/Payload/"
(cd "$B" && rm -f app.ipa && zip -qry app.ipa Payload)
mv "$B/app.ipa" "dist/mkxp-z-$VERSION-ios.ipa"
ls -la dist/*.ipa
