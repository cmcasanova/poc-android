package com.pathofcrafting.android

/**
 * Thin JNI wrapper around the embedded LuaJIT engine running
 * PathOfBuilding-PoE2's HeadlessWrapper.lua.
 */
class LuaEngine {
    companion object {
        init {
            System.loadLibrary("pocengine")
        }
    }

    /** basePath must be a real filesystem directory (not an APK asset path)
     *  containing the vendored pob2-engine src/ and runtime/ folders. */
    external fun nativeInit(basePath: String): Boolean

    /** Evaluate a snippet of Lua in the running engine's global state and
     *  return a pcall-wrapped "ok|result" string. */
    external fun nativeEval(code: String): String
}
