#!/usr/bin/env bash
# Copies the shared libraries mkxp-z needs into <tree>/lib, so the tree runs
# on systems that don't have SDL2 & co. installed (Ubuntu Touch clicks, the
# portable tarball). The system/graphics/audio stack is left out on purpose
# (it must come from the device), like AppImage's excludelist.
#   bundle-libs.sh <tree with bin/mkxp-z>
set -euo pipefail
T="$1"
mkdir -p "$T/lib"
EXCLUDE='^(ld-linux|ld-musl|libc\.|libm\.|libdl\.|libpthread\.|librt\.|libresolv\.|libutil\.|libcrypt\.|libgcc_s\.|libstdc\+\+\.|libGL|libEGL|libGLES|libGLX|libOpenGL|libgbm|libdrm|libwayland-|libX|libxcb|libxkbcommon|libasound|libpulse|libjack|libpipewire|libdbus-1|libudev|libsystemd|libz\.|libfontconfig|libfreetype|libexpat|libharfbuzz|libglib|libgio|libgobject|libffi|libselinux|libmount|libblkid|libpcre|libcap|libgcrypt|liblzma|libzstd|liblz4|libbz2)'
ldd "$T/bin/mkxp-z" | awk '/=> \//{print $3}' | while read -r lib; do
  base=$(basename "$lib")
  if echo "$base" | grep -Eq "$EXCLUDE"; then continue; fi
  cp -L "$lib" "$T/lib/$base"
  echo "bundled $base"
done
