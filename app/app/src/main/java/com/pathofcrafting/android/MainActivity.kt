package com.pathofcrafting.android

import android.content.res.AssetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private val engine = LuaEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                var status by remember { mutableStateOf("Not started") }
                val scope = rememberCoroutineScope()

                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("POC Android — engine bring-up", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        Text(status)
                        Spacer(Modifier.height(16.dp))
                        var initialized by remember { mutableStateOf(false) }
                        Button(onClick = {
                            scope.launch {
                                status = "Copying engine assets..."
                                val basePath = withContext(Dispatchers.IO) {
                                    copyAssetsIfNeeded()
                                }
                                status = "Initializing Lua engine..."
                                val ok = withContext(Dispatchers.Default) {
                                    engine.nativeInit(basePath)
                                }
                                initialized = ok
                                status = if (ok) "Engine initialized OK at $basePath"
                                         else "Engine init FAILED (check logcat tag PocEngine)"
                            }
                        }) {
                            Text("Initialize Engine")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(enabled = initialized, onClick = {
                            scope.launch {
                                status = "Creating build and checking calc module..."
                                val result = withContext(Dispatchers.Default) {
                                    engine.nativeEval(
                                        "newBuild(); " +
                                        "local t = {} " +
                                        "table.insert(t, 'mode=' .. tostring(__mainObject__.mode)) " +
                                        "table.insert(t, 'calcsTab=' .. tostring(build.calcsTab ~= nil)) " +
                                        "table.insert(t, 'skillsTab=' .. tostring(build.skillsTab ~= nil)) " +
                                        "table.insert(t, 'treeTab=' .. tostring(build.treeTab ~= nil)) " +
                                        "table.insert(t, 'output=' .. tostring(build.calcsTab and build.calcsTab.calcsOutput ~= nil)) " +
                                        "return table.concat(t, ', ')"
                                    )
                                }
                                status = "Build/calc test: $result"
                            }
                        }) {
                            Text("Test Build/Calc Module")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(enabled = initialized, onClick = {
                            scope.launch {
                                status = "Pasting a skill gem and reading real calc output..."
                                val result = withContext(Dispatchers.Default) {
                                    engine.nativeEval(
                                        "newBuild(); " +
                                        "build.skillsTab:PasteSocketGroup('Fireball 20/0  1'); " +
                                        "runCallback('OnFrame'); " +
                                        "local o = build.calcsTab.mainOutput " +
                                        "local t = {} " +
                                        "table.insert(t, 'Life=' .. tostring(o.Life)) " +
                                        "table.insert(t, 'Mana=' .. tostring(o.Mana)) " +
                                        "table.insert(t, 'Str=' .. tostring(o.Str)) " +
                                        "table.insert(t, 'Dex=' .. tostring(o.Dex)) " +
                                        "table.insert(t, 'Int=' .. tostring(o.Int)) " +
                                        "table.insert(t, 'TotalDPS=' .. tostring(o.TotalDPS)) " +
                                        "table.insert(t, 'CombinedDPS=' .. tostring(o.CombinedDPS)) " +
                                        "table.insert(t, 'AverageDamage=' .. tostring(o.AverageDamage)) " +
                                        "return table.concat(t, ', ')"
                                    )
                                }
                                status = "Skill+calc test: $result"
                            }
                        }) {
                            Text("Test Skill Gem + Calc Output")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(enabled = initialized, onClick = {
                            scope.launch {
                                status = "Testing export/import round-trip (pobb.in code format)..."
                                val result = withContext(Dispatchers.Default) {
                                    engine.nativeEval(
                                        "newBuild(); " +
                                        "build.skillsTab:PasteSocketGroup('Fireball 20/0  1'); " +
                                        "runCallback('OnFrame'); " +
                                        "local o1 = build.calcsTab.mainOutput " +
                                        "local dps1 = o1.TotalDPS " +
                                        "local life1 = o1.Life " +
                                        "local code = common.base64.encode(Deflate(build:SaveDB('code'))):gsub('+','-'):gsub('/','_') " +
                                        "local xmlText = Inflate(common.base64.decode(code:gsub('-','+'):gsub('_','/'))) " +
                                        "loadBuildFromXML(xmlText, 'reimported') " +
                                        "runCallback('OnFrame') " +
                                        "local o2 = build.calcsTab.mainOutput " +
                                        "local dps2 = o2.TotalDPS " +
                                        "local life2 = o2.Life " +
                                        "local t = {} " +
                                        "table.insert(t, 'codeLen=' .. #code) " +
                                        "table.insert(t, 'xmlLen=' .. #xmlText) " +
                                        "table.insert(t, 'life ' .. life1 .. '->' .. life2) " +
                                        "table.insert(t, 'dps ' .. dps1 .. '->' .. dps2) " +
                                        "table.insert(t, 'match=' .. tostring(life1 == life2 and dps1 == dps2)) " +
                                        "return table.concat(t, ', ')"
                                    )
                                }
                                status = "Import/export test: $result"
                            }
                        }) {
                            Text("Test Export/Import Round-trip")
                        }
                    }
                }
            }
        }
    }

    /** Copies the vendored pob2-engine (src/ + runtime/) from APK assets into
     *  app-private filesDir on first run, since Lua's io/dofile need real
     *  file paths, not asset streams. */
    private fun copyAssetsIfNeeded(): String {
        val dest = File(filesDir, "pob2-engine")
        val marker = File(dest, ".copied")
        if (!marker.exists()) {
            dest.deleteRecursively()
            dest.mkdirs()
            copyAssetDir(assets, "pob2", dest)
            marker.writeText("ok")
        }
        return dest.absolutePath
    }

    private fun copyAssetDir(am: AssetManager, assetPath: String, outDir: File) {
        val entries = am.list(assetPath) ?: emptyArray()
        if (entries.isEmpty()) {
            // leaf file
            outDir.parentFile?.mkdirs()
            am.open(assetPath).use { input ->
                outDir.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }
        outDir.mkdirs()
        for (entry in entries) {
            copyAssetDir(am, "$assetPath/$entry", File(outDir, entry))
        }
    }
}
