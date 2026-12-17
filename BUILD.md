# Building POC Android from a clean checkout

```
git clone --recurse-submodules https://github.com/cmcasanova/poc-android.git
cd poc-android
```

1. **Android SDK/NDK.** Install Android cmdline-tools, platform 34,
   build-tools 34.0.0, NDK 26.x, and CMake 3.22.1 (`sdkmanager`). Point
   `ANDROID_HOME` at it, and set `app/local.properties`:
   ```
   sdk.dir=/path/to/android-sdk
   ```

2. **Cross-compile LuaJIT** for both ABIs (see that script's header comment
   for *why* this has to build from upstream HEAD, not a packaged release):
   ```
   export ANDROID_NDK=$ANDROID_HOME/ndk/26.3.11579264
   scripts/build_luajit_android.sh
   ```

3. **Vendor the PoB2 engine** into app assets (~450MB, hence not committed):
   ```
   scripts/vendor_pob2_assets.sh
   ```

4. **Build the APK:**
   ```
   cd app
   ../gradlew assembleDebug   # or a local Gradle 8.7+ if no wrapper yet
   ```

APK lands at `app/app/build/outputs/apk/debug/app-debug.apk`.

## Current status (2026-12-17)

First debug build compiles and installs cleanly (`minSdk 26`). The app's UI
is a single bring-up screen: tap "Initialize Engine" and it copies the
vendored Lua source to app-private storage, then calls into the native
LuaJIT engine via JNI and reports whether `HeadlessWrapper.lua` initialized
successfully (same engine proven to work on Linux — see
`pob2-engine-bootstrap/README.md`). No build-planner UI exists yet; that's
the next phase once engine bring-up is confirmed on-device.
