#!/bin/sh
# Builds the postmarketOS/Alpine .apk inside an alpine container:
#   docker run --rm -v "$PWD":/src -w /src alpine:edge sh platforms/postmarketos/build-apk.sh
set -e
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
VERSION=$(sed -n "s/.*versionName *= *'\([^']*\)'.*/\1/p" "$ROOT/app/build.gradle" | head -1)
apk add --no-cache alpine-sdk sudo $(sed -n '/^makedepends="/,/"$/p' "$ROOT/platforms/postmarketos/APKBUILD" | tr -d '"' | sed 's/makedepends=//')
adduser -D builder 2>/dev/null || true
addgroup builder abuild
echo 'builder ALL=(ALL) NOPASSWD: ALL' > /etc/sudoers.d/builder
chown -R builder "$ROOT"
cd "$ROOT/platforms/postmarketos"
sed -i "s/^pkgver=.*/pkgver=$VERSION/" APKBUILD
su builder -c "abuild-keygen -a -i -n -q && abuild -r -P '$ROOT/build/apk'"
mkdir -p "$ROOT/dist"
# one name per architecture (the release holds both, next to the Android APKs)
for f in $(find "$ROOT/build/apk" -name 'mkxp-z-*.apk'); do
  cp "$f" "$ROOT/dist/mkxp-z-$VERSION-postmarketos-$(apk --print-arch).apk"
done
ls -la "$ROOT/dist"
