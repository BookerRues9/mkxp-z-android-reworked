#!/bin/bash
# Downloads (git clones) every native dependency of mkxp-z Android.
# Versions live in deps.json at the repo root. Override one with e.g.:
#   SDL2_VERSION=release-2.32.10 ./get_deps.sh
set -e
cd "$(dirname "$0")"

GIT_ARGS="-q -c advice.detachedHead=false --single-branch --depth 1"

# Versions come from deps.json (python3 tools/deps.py env); environment
# variables still override them.
eval "$(python3 ../../tools/deps.py env)"

clone() { # <dir> <tag> <url> [extra args]
  local dir="$1" tag="$2" url="$3"; shift 3
  if [[ ! -d "$dir" ]]; then
    echo "Downloading $dir ($tag)..."
    git clone $GIT_ARGS "$@" -b "$tag" "$url" "$dir"
  fi
}

clone libogg     "$LIBOGG_VERSION"     https://github.com/xiph/ogg
clone libvorbis  "$LIBVORBIS_VERSION"  https://github.com/xiph/vorbis
clone libtheora  "$LIBTHEORA_VERSION"  https://github.com/xiph/theora

# GNU libiconv (release tarball contains the generated configure script)
if [[ ! -d "libiconv" ]]; then
  echo "Downloading libiconv ($LIBICONV_VERSION)..."
  for mirror in https://ftp.gnu.org/pub/gnu/libiconv https://ftpmirror.gnu.org/libiconv; do
    if wget -q "$mirror/libiconv-$LIBICONV_VERSION.tar.gz"; then break; fi
  done
  tar -xzf "libiconv-$LIBICONV_VERSION.tar.gz"
  mv "libiconv-$LIBICONV_VERSION" libiconv
  rm -f "libiconv-$LIBICONV_VERSION.tar.gz"
fi

clone uchardet   "$UCHARDET_VERSION"   https://gitlab.freedesktop.org/uchardet/uchardet.git
clone pixman     "$PIXMAN_VERSION"     https://gitlab.freedesktop.org/pixman/pixman.git
clone physfs     "$PHYSFS_VERSION"     https://github.com/icculus/physfs
clone openal     "$OPENAL_VERSION"     https://github.com/kcat/openal-soft
clone SDL2       "$SDL2_VERSION"       https://github.com/libsdl-org/SDL
# SDL2_image uses its built-in stb_image (PNG/JPG) + SDL's BMP, no submodules needed
clone SDL2_image "$SDL2_IMAGE_VERSION" https://github.com/libsdl-org/SDL_image
# SDL2_ttf needs FreeType and HarfBuzz from its submodules
clone SDL2_ttf   "$SDL2_TTF_VERSION"   https://github.com/libsdl-org/SDL_ttf --recurse-submodules --shallow-submodules
clone SDL2_sound "$SDL2_SOUND_VERSION" https://github.com/icculus/SDL_sound
clone openssl    "$OPENSSL_VERSION"    https://github.com/openssl/openssl
# Ruby 3.1 (patched for mkxp-z)
clone ruby       "$RUBY_VERSION_BRANCH" https://github.com/mkxp-z/ruby

echo "Done!"
