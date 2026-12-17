// JNI bridge between Kotlin and the embedded LuaJIT engine running
// PathOfBuilding-PoE2's HeadlessWrapper.lua (vendored in app assets,
// copied to app-private storage on first launch — Lua's dofile() needs
// real filesystem paths, not APK asset streams).
#include <jni.h>
#include <android/log.h>
#include <string>
#include <unistd.h>

extern "C" {
#include "lua.h"
#include "lauxlib.h"
#include "lualib.h"
int luaopen_utf8(lua_State *L); // vendored lutf8lib.c (MIT, starwing/luautf8)
}

#define LOG_TAG "PocEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static lua_State *g_L = nullptr;

// Mirrors the Linux proof-of-concept bootstrap.lua: PoB's launcher files
// start with a "#@" line that current LuaJIT misparses as a shebang
// line-number directive. Strip it the same way before loading.
static int l_stripped_loadfile(lua_State *L) {
    const char *path = luaL_checkstring(L, 1);
    FILE *f = fopen(path, "rb");
    if (!f) {
        lua_pushnil(L);
        lua_pushfstring(L, "cannot open %s", path);
        return 2;
    }
    fseek(f, 0, SEEK_END);
    long size = ftell(f);
    fseek(f, 0, SEEK_SET);
    std::string content(size, '\0');
    fread(&content[0], 1, size, f);
    fclose(f);

    if (content.size() > 1 && content[0] == '#' && content[1] != '!') {
        auto nl = content.find('\n');
        if (nl != std::string::npos) content = content.substr(nl + 1);
    }

    std::string chunkname = "@" + std::string(path);
    if (luaL_loadbuffer(L, content.data(), content.size(), chunkname.c_str()) != 0) {
        return lua_error(L);
    }
    return 1;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_pathofcrafting_android_LuaEngine_nativeInit(JNIEnv *env, jobject, jstring jBasePath) {
    const char *basePath = env->GetStringUTFChars(jBasePath, nullptr);
    LOGI("Initializing Lua engine at base path: %s", basePath);

    g_L = luaL_newstate();
    luaL_openlibs(g_L);

    // Register the vendored lua-utf8 module so PoB2's require("lua-utf8")
    // resolves without needing a loadable .so on Android.
    lua_getglobal(g_L, "package");
    lua_getfield(g_L, -1, "preload");
    lua_pushcfunction(g_L, luaopen_utf8);
    lua_setfield(g_L, -2, "lua-utf8");
    lua_pop(g_L, 2);

    // Override loadfile/dofile globally with the shebang-stripping version.
    lua_pushcfunction(g_L, l_stripped_loadfile);
    lua_setglobal(g_L, "loadfile");

    luaL_dostring(g_L,
        "local l = loadfile\n"
        "function dofile(path)\n"
        "  local chunk, err = l(path)\n"
        "  if not chunk then error(err, 2) end\n"
        "  return chunk()\n"
        "end\n"
        "arg = {}\n"
    );

    std::string setupLua =
        "package.path = '" + std::string(basePath) + "/src/?.lua;"
        + std::string(basePath) + "/runtime/lua/?.lua;"
        + std::string(basePath) + "/runtime/lua/?/init.lua;;'\n";
    luaL_dostring(g_L, setupLua.c_str());

    // PoB2's launcher files use relative dofile() paths (e.g.
    // dofile("_SimpleGraphic.def.lua")) that assume the process's working
    // directory is src/ itself. True on desktop where PoB is launched from
    // its own install folder; not true for an Android app process. chdir
    // there instead of trying to catch every relative dofile call.
    std::string srcDir = std::string(basePath) + std::string("/src");
    if (chdir(srcDir.c_str()) != 0) {
        LOGE("chdir to %s failed", srcDir.c_str());
        env->ReleaseStringUTFChars(jBasePath, basePath);
        return JNI_FALSE;
    }

    env->ReleaseStringUTFChars(jBasePath, basePath);

    // Load the entry point through our own stripped-load function directly
    // (not luaL_dofile) — luaL_dofile calls the raw C API, which bypasses
    // the Lua-level loadfile/dofile override above entirely, so the very
    // first file (this one) would hit the same "#@" shebang parse error
    // we're working around for every file loaded after it.
    std::string entry = std::string(basePath) + "/src/HeadlessWrapper.lua";
    lua_pushcfunction(g_L, l_stripped_loadfile);
    lua_pushstring(g_L, entry.c_str());
    // l_stripped_loadfile returns either (chunk) or (nil, errmsg).
    lua_call(g_L, 1, 2);
    if (lua_isnil(g_L, -2)) {
        const char *err = lua_tostring(g_L, -1);
        LOGE("Engine entry load failed: %s", err ? err : "unknown error");
        return JNI_FALSE;
    }
    lua_pop(g_L, 1); // drop the trailing nil from the 2-result call
    if (lua_pcall(g_L, 0, 0, 0) != 0) {
        const char *err = lua_tostring(g_L, -1);
        LOGE("Engine init failed: %s", err ? err : "unknown error");
        return JNI_FALSE;
    }

    LOGI("Engine initialized successfully.");
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_pathofcrafting_android_LuaEngine_nativeEval(JNIEnv *env, jobject, jstring jCode) {
    if (!g_L) return env->NewStringUTF("{\"error\":\"engine not initialized\"}");
    const char *code = env->GetStringUTFChars(jCode, nullptr);

    std::string wrapped = "local __ok, __res = pcall(function() " + std::string(code) + " end); "
                          "return tostring(__ok) .. '|' .. tostring(__res)";
    luaL_loadstring(g_L, wrapped.c_str());
    std::string result;
    if (lua_pcall(g_L, 0, 1, 0) != 0) {
        result = std::string("error: ") + lua_tostring(g_L, -1);
    } else {
        result = lua_tostring(g_L, -1) ? lua_tostring(g_L, -1) : "nil";
    }
    lua_pop(g_L, 1);
    env->ReleaseStringUTFChars(jCode, code);
    return env->NewStringUTF(result.c_str());
}
