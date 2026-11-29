#!/bin/sh
# Ubuntu Touch launcher: bundled libraries, Wayland (Mir) first.
HERE=$(dirname "$(readlink -f "$0")")
export LD_LIBRARY_PATH="$HERE/lib:$LD_LIBRARY_PATH"
export SDL_VIDEODRIVER="${SDL_VIDEODRIVER:-wayland,x11}"
export MKXPZ_TOUCH="${MKXPZ_TOUCH:-1}"
export MKXPZ_DATA="$HERE/share/mkxp-z"
exec "$HERE/bin/mkxp-z" "$@"
