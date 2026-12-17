# PoB2 Headless Engine — Linux Proof of Concept (2026-12-17)

Confirmed the PathOfBuilding-PoE2 calculation engine (`HeadlessWrapper.lua`) runs
fully headless outside Windows for the first time, which is the key feasibility
gate for an Android port. This directory documents exactly how.

## What it took

1. **LuaJIT must be recent.** PoB2's source uses `+=` compound assignment
   (`Modules/Main.lua`). Older LuaJIT builds (including Ubuntu's packaged
   `luajit`) can't parse it. Upstream LuaJIT added support for it; building
   straight from `https://github.com/LuaJIT/LuaJIT.git` HEAD works.

2. **Strip the `#@` header line.** PoB's launcher files start with `#@` as an
   internal convention. Recent LuaJIT changed shebang-line handling and chokes
   on it (`unexpected symbol near '#'`). Fix: override `loadfile`/`dofile` to
   strip a leading `#...` line (unless it's an actual `#!` shebang) before
   loading. See `bootstrap.lua` in this folder.

3. **Vendor Lua path setup.** PoB2 ships pure-Lua helper modules under
   `runtime/lua/` (`xml.lua`, `dkjson.lua`, `sha1/`) that aren't on the default
   Lua path. Add `runtime/lua/?.lua` and `runtime/lua/?/init.lua` to
   `LUA_PATH`.

4. **Recompile `lua-utf8` for your platform.** PoB2's Windows build bundles
   `lua-utf8.dll` (a small C extension, https://github.com/starwing/luautf8).
   It's one `.c` file; compiles cleanly against the Lua 5.1 C API (LuaJIT is
   ABI-compatible) with:
   `gcc -O2 -fPIC -shared -I/usr/include/lua5.1 -o lua-utf8.so lutf8lib.c`

With those four things in place, `luajit bootstrap.lua` fully initializes the
engine: loads the passive tree, uniques, rares, everything — same engine that
powers the Windows app, no GUI required.

## Android path (next step)

- LuaJIT has long-standing, well-trodden Android/ARM NDK cross-compile support
  (used by multiple commercial game engines already).
- `lua-utf8.c` is one trivial file to cross-compile with the Android NDK the
  same way as above, just with an ARM toolchain instead of host gcc.
- `sha1/` is pure Lua, no native build needed at all.
- Once those three pieces are cross-compiled/bundled for `arm64-v8a`, the same
  `bootstrap.lua` approach runs the identical engine inside a JNI bridge from
  Kotlin, with a native Android UI calling into it instead of PoB's own
  SimpleGraphic renderer (which is stubbed out entirely in headless mode
  already, via `_SimpleGraphic.def.lua`'s dummy function bodies).

This removes the single biggest unknown in the whole project: the actual PoE2
calculation logic (tree, items, DPS, crafting) is now proven to run outside
Windows.
