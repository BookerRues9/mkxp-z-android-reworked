#!/usr/bin/env bash
# Builds the Ubuntu Touch package (.click) from build/linux/root.
# Run inside an Ubuntu container matching the device (CI does this):
#   platforms/linux/build.sh --prefix /usr && platforms/ubuntu-touch/build-click.sh
# Install: copy the .click to the phone, open it with the file manager or
#   pkcon install-local --allow-untrusted mkxpz.booker_*.click
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HERE="$ROOT/platforms/ubuntu-touch"
VERSION=$(sed -n "s/.*versionName *= *'\([^']*\)'.*/\1/p" "$ROOT/app/build.gradle" | head -1)
ARCH=$(dpkg --print-architecture)
C="$ROOT/build/click"
rm -rf "$C"; mkdir -p "$C"
cp -a "$ROOT/build/linux/root/usr/." "$C/"
bash "$ROOT/platforms/linux/bundle-libs.sh" "$C" >/dev/null
cp "$HERE/mkxpz.apparmor" "$HERE/mkxpz.desktop" "$HERE/mkxp-z.sh" "$C/"
chmod 755 "$C/mkxp-z.sh" "$C/bin/mkxp-z"
sed -e "s/@ARCH@/$ARCH/" -e "s/@VERSION@/$VERSION/" "$HERE/manifest.json.in" > "$C/manifest.json"
mkdir -p "$ROOT/dist"
python3 "$HERE/make_click.py" "$C" "$ROOT/dist"
