#!/usr/bin/env bash
# Builds mkxp-z for Linux (PC, Mobian, postmarketOS, Droidian, Ubuntu Touch...)
#
#   platforms/linux/build.sh [--prefix DIR] [--package deb|tar] [--jobs N]
#
# Needs the distro's development packages (see platforms/linux/README.md for
# the one-line install on Debian/Ubuntu, Alpine/postmarketOS and Fedora);
# builds mkxp-z's Ruby fork and SDL_sound itself (no distro ships them in
# the needed versions). Versions come from deps.json like the Android build.
#
# Output: build/linux/root (a relocatable tree: bin/ lib/ share/)
#         dist/mkxp-z-<version>-linux-<arch>.tar.gz  (and .deb with --package deb)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

PREFIX=/usr
PACKAGE=tar
JOBS=$(nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo 4)
while [ $# -gt 0 ]; do
  case "$1" in
    --prefix) PREFIX="$2"; shift ;;
    --package) PACKAGE="$2"; shift ;;
    --jobs) JOBS="$2"; shift ;;
    *) echo "unknown option $1"; exit 1 ;;
  esac
  shift
done

eval "$(python3 tools/deps.py env)"
VERSION=$(sed -n "s/.*versionName *= *'\([^']*\)'.*/\1/p" app/build.gradle | head -1)
ARCH=$(uname -m)
B="$ROOT/build/linux"
DEPS="$B/deps"          # Ruby + SDL_sound install here
SRC="$B/src"
mkdir -p "$SRC" "$DEPS"

fetch() { # name repo ref
  if [ ! -d "$SRC/$1" ]; then
    git clone --depth 1 -b "$3" "$2" "$SRC/$1"
  fi
}

# ---------------------------------------------------------------- SDL_sound
if [ ! -f "$DEPS/lib/pkgconfig/SDL2_sound.pc" ]; then
  echo "== SDL_sound $SDL2_SOUND_VERSION"
  fetch SDL_sound https://github.com/icculus/SDL_sound "$SDL2_SOUND_VERSION"
  cmake -S "$SRC/SDL_sound" -B "$SRC/SDL_sound/build" -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_INSTALL_PREFIX="$DEPS" -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
    -DSDLSOUND_BUILD_SHARED=OFF -DSDLSOUND_BUILD_STATIC=ON -DSDLSOUND_BUILD_TEST=OFF \
    -DSDLSOUND_BUILD_DOCS=OFF
  cmake --build "$SRC/SDL_sound/build" -j"$JOBS"
  cmake --install "$SRC/SDL_sound/build"
fi

# --------------------------------------------------------------------- Ruby
# Static libruby with every extension inside; --enable-load-relative so the
# standard library is found next to the binary wherever it is installed.
if [ ! -f "$DEPS/lib/libruby-static.a" ]; then
  echo "== Ruby ($RUBY_VERSION_BRANCH)"
  fetch ruby https://github.com/mkxp-z/ruby "$RUBY_VERSION_BRANCH"
  (
    cd "$SRC/ruby"
    [ -f configure ] || autoreconf -i
    : > gems/bundled_gems   # no bundled gems (minitest, rake...): not used by games
    ./configure --prefix="$PREFIX" --enable-load-relative \
      --disable-shared --enable-static --enable-install-static-library \
      --disable-install-doc --disable-rubygems --with-static-linked-ext \
      --with-out-ext=readline,dbm,gdbm,win32,win32ole,fiddle --without-gmp \
      CFLAGS="-O2 -fPIC -std=gnu17 -Wno-error=incompatible-pointer-types -Wno-error=int-conversion -Wno-error=implicit-function-declaration"
    make -j"$JOBS"
    # install into a staging dir; the stdlib is copied into the package later
    make install DESTDIR="$B/ruby-stage"
  )
  mkdir -p "$DEPS/lib/pkgconfig" "$DEPS/include"
  cp -a "$B/ruby-stage$PREFIX/include/." "$DEPS/include/"
  cp "$B/ruby-stage$PREFIX/lib/libruby-static.a" "$DEPS/lib/" 2>/dev/null || \
    cp "$B/ruby-stage$PREFIX"/lib/libruby*-static.a "$DEPS/lib/libruby-static.a"
  sed -e "s|^prefix=.*|prefix=$B/ruby-stage$PREFIX|" "$B/ruby-stage$PREFIX"/lib/pkgconfig/ruby-3.1.pc \
    > "$DEPS/lib/pkgconfig/ruby-3.1.pc"
  cp "$DEPS/lib/pkgconfig/ruby-3.1.pc" "$DEPS/lib/pkgconfig/ruby-3.1-static.pc"
  python3 "$ROOT/platforms/ruby-ext.py" "$SRC/ruby" "$DEPS/lib"
fi
[ -f "$DEPS/lib/libruby-exts.a" ] || python3 "$ROOT/platforms/ruby-ext.py" "$SRC/ruby" "$DEPS/lib"


# ------------------------------------------------------------------- engine
echo "== mkxp-z"
cmake -S platforms -B "$B/engine" -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_INSTALL_PREFIX="$PREFIX" -DMKXPZ_DEPS_PREFIX="$DEPS"
cmake --build "$B/engine" -j"$JOBS"

rm -rf "$B/root"
DESTDIR="$B/root" cmake --install "$B/engine"
# Ruby's standard library (pure Ruby part), next to the binary
mkdir -p "$B/root$PREFIX/lib"
cp -a "$B/ruby-stage$PREFIX/lib/ruby" "$B/root$PREFIX/lib/"
rm -rf "$B/root$PREFIX"/lib/ruby/*/pkgconfig
strip "$B/root$PREFIX/bin/mkxp-z" || true

echo "== Packages"
mkdir -p dist
NAME="mkxp-z-$VERSION-linux-$ARCH"
tar -C "$B/root$PREFIX" -czf "dist/$NAME.tar.gz" .
echo "dist/$NAME.tar.gz"

if [ "$PACKAGE" = deb ]; then
  DEBARCH=$(dpkg --print-architecture)
  P="$B/deb"
  rm -rf "$P"
  mkdir -p "$P/DEBIAN"
  cp -a "$B/root/." "$P/"
  # runtime libraries: whatever the binary links against
  mkdir -p "$P/debian" && touch "$P/debian/control"   # dpkg-shlibdeps wants it
  DEPENDS=$(cd "$P" && dpkg-shlibdeps -O --ignore-missing-info -e"./${PREFIX#/}/bin/mkxp-z" 2>/dev/null \
    | sed -n 's/^shlibs:Depends=//p')
  rm -rf "$P/debian"
  cat > "$P/DEBIAN/control" <<CTL
Package: mkxp-z
Version: $VERSION
Architecture: $DEBARCH
Maintainer: BookerRues9
Section: games
Priority: optional
Depends: $DEPENDS
Description: RPG Maker XP/VX/VX Ace player (mkxp-z)
 Plays RPG Maker XP, VX and VX Ace games with touch controls, a game list
 and the OneShot desktop features. Works on PCs and Linux phones
 (Mobian, Droidian, Ubuntu).
CTL
  dpkg-deb --root-owner-group --build "$P" "dist/mkxp-z_${VERSION}_${DEBARCH}.deb"
  echo "dist/mkxp-z_${VERSION}_${DEBARCH}.deb"
fi
