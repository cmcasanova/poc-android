# POC Android (Path of Exile 2 build/crafting companion)

Clean-room Android companion app for Path of Exile 2, built around the
open-source, MIT-licensed Path of Building 2 Community calculation engine
(https://github.com/PathOfBuildingCommunity/PathOfBuilding-PoE2).

This is **not** a port or decompile of any closed-source Windows app. It's a
new Android frontend wired to the same publicly available, MIT-licensed Lua
calculation engine that powers community PoE2 build planners.

## Status
Scaffolding in progress. `pob2-engine/` is a vendored read-only clone of the
upstream PoB2 Community repo (MIT) used as the calculation backend reference.

## Plan
- [ ] Embed a Lua runtime on Android (LuaJ or LuaJIT-via-JNI) to run PoB2's
      calc modules headlessly
- [ ] Kotlin + Jetpack Compose UI: item paste/compare, passive tree view,
      craft optimizer
- [ ] Character import (Path of Building character export format)
- [ ] Package as a real installable APK

## License
App code: MIT (to match upstream). See `pob2-engine/LICENSE.md` for the
vendored engine's license.
