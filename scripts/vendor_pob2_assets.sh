#!/usr/bin/env bash
# Copies the PoB2 engine's Lua source + pure-Lua runtime helpers into the
# Android app's assets, where MainActivity copies them to app-private storage
# on first launch (Lua's dofile/io need real file paths, not APK asset
# streams). Not committed to git — regenerate from the pob2-engine submodule.
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENGINE="$REPO_ROOT/pob2-engine"
ASSETS="$REPO_ROOT/app/app/src/main/assets/pob2"

if [ ! -d "$ENGINE/src" ]; then
    echo "pob2-engine submodule not checked out. Run: git submodule update --init" >&2
    exit 1
fi

rm -rf "$ASSETS"
mkdir -p "$ASSETS/src" "$ASSETS/runtime/lua"
cp -r "$ENGINE/src/." "$ASSETS/src/"
cp -r "$ENGINE/runtime/lua/." "$ASSETS/runtime/lua/"

# lua-utf8 is statically linked into the native lib (see lutf8lib.c), not
# loaded as a dynamic module, so the bundled Windows .so has no use here.
rm -f "$ASSETS/runtime/lua/lua-utf8.so"

echo "Vendored $(du -sh "$ASSETS" | cut -f1) into $ASSETS"
