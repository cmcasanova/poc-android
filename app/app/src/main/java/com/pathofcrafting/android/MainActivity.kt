package com.pathofcrafting.android

import android.content.res.AssetManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private val engine = LuaEngine()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PathOfCraftingTheme {
                var status by remember { mutableStateOf("Starting engine...") }
                var initialized by remember { mutableStateOf(false) }
                var devToolsOpen by remember { mutableStateOf(false) }
                var importCode by remember { mutableStateOf("") }
                var buildSummary by remember { mutableStateOf<String?>(null) }
                var generatedCode by remember { mutableStateOf<String?>(null) }
                var savedBuilds by remember { mutableStateOf<List<SavedBuild>>(emptyList()) }
                var newBuildName by remember { mutableStateOf("") }
                var currentLevel by remember { mutableStateOf<Int?>(null) }
                val scope = rememberCoroutineScope()

                fun extractLevel(summary: String): Int? =
                    Regex("Level (\\d+)").find(summary)?.groupValues?.get(1)?.toIntOrNull()

                // Shared by "Import Build" and "Load" on a saved build, so
                // both paths get identical sanitization, persistence-as-last,
                // and error handling.
                suspend fun runImport(rawCode: String) {
                    buildSummary = null
                    status = "Importing build..."
                    val code = rawCode.trim().replace("\n", "").replace("\r", "")
                    val result = withContext(Dispatchers.Default) {
                        engine.nativeEval(buildImportEvalCode(code))
                    }
                    if (result.startsWith("true|")) {
                        val summary = result.removePrefix("true|")
                        buildSummary = summary
                        currentLevel = extractLevel(summary)
                        status = "Engine ready"
                        getSharedPreferences("poc", MODE_PRIVATE).edit()
                            .putString("last_build_code", code)
                            .apply()
                    } else {
                        buildSummary = null
                        status = "Import failed: ${result.removePrefix("false|")}"
                    }
                }

                suspend fun changeLevel(delta: Int) {
                    val lvl = currentLevel ?: return
                    val newLevel = (lvl + delta).coerceIn(1, 100)
                    if (newLevel == lvl) return
                    status = "Recalculating at level $newLevel..."
                    val result = withContext(Dispatchers.Default) {
                        engine.nativeEval(setLevelEvalCode(newLevel))
                    }
                    if (result.startsWith("true|")) {
                        val summary = result.removePrefix("true|")
                        buildSummary = summary
                        currentLevel = extractLevel(summary)
                    }
                    status = "Engine ready"
                }

                // Engine bring-up happens automatically on launch; no need for
                // the user to tap anything before importing a build.
                LaunchedEffect(Unit) {
                    status = "Copying engine assets..."
                    val basePath = withContext(Dispatchers.IO) { copyAssetsIfNeeded() }
                    status = "Initializing engine..."
                    val ok = withContext(Dispatchers.Default) { engine.nativeInit(basePath) }
                    initialized = ok
                    if (!ok) {
                        status = "Engine init FAILED (check logcat tag PocEngine)"
                        return@LaunchedEffect
                    }
                    // Remember the last build across app restarts — reload it
                    // automatically instead of making the user re-paste a code
                    // every time they open the app.
                    savedBuilds = SavedBuildsStore.load(this@MainActivity)
                    val savedCode = getSharedPreferences("poc", MODE_PRIVATE).getString("last_build_code", null)
                    if (savedCode.isNullOrBlank()) {
                        status = "Engine ready"
                    } else {
                        importCode = savedCode
                        runImport(savedCode)
                    }
                }

                Surface(modifier = Modifier.fillMaxSize(), color = PocColors.Background) {
                    Column(
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            "PATH OF CRAFTING",
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = PocColors.GoldBright,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp,
                            ),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(status, style = MaterialTheme.typography.bodySmall.copy(color = PocColors.TextMuted))
                        Spacer(Modifier.height(20.dp))
                        HorizontalDivider(color = PocColors.Divider, thickness = 1.dp)
                        Spacer(Modifier.height(16.dp))

                        SectionHeader("Import a build")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Paste a code from pobb.in or Path of Building's \"Generate\" button.",
                            style = MaterialTheme.typography.bodySmall.copy(color = PocColors.TextMuted),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = importCode,
                            onValueChange = { importCode = it },
                            label = { Text("Import code") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PocColors.GoldBright,
                                unfocusedBorderColor = PocColors.Bronze,
                                focusedLabelColor = PocColors.GoldBright,
                                unfocusedLabelColor = PocColors.TextMuted,
                                focusedTextColor = PocColors.TextPrimary,
                                unfocusedTextColor = PocColors.TextPrimary,
                                cursorColor = PocColors.Gold,
                            ),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = initialized && importCode.isNotBlank(),
                            onClick = { scope.launch { runImport(importCode) } },
                        ) {
                            Text("Import Build")
                        }

                        buildSummary?.let { summary ->
                            Spacer(Modifier.height(16.dp))
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(BorderStroke(1.dp, PocColors.Bronze), MaterialTheme.shapes.medium),
                                colors = CardDefaults.cardColors(containerColor = PocColors.Surface),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "BUILD SUMMARY",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = PocColors.GoldBright,
                                                letterSpacing = 1.sp,
                                            ),
                                        )
                                        currentLevel?.let { lvl ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(
                                                    onClick = { scope.launch { changeLevel(-1) } },
                                                    enabled = lvl > 1,
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                ) { Text("−", color = PocColors.Gold) }
                                                Text(
                                                    "Lv $lvl",
                                                    style = MaterialTheme.typography.bodySmall.copy(color = PocColors.TextMuted),
                                                )
                                                TextButton(
                                                    onClick = { scope.launch { changeLevel(1) } },
                                                    enabled = lvl < 100,
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                ) { Text("+", color = PocColors.Gold) }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    var headerLineIndex = 0
                                    summary.split("||").forEach { line ->
                                        when (line) {
                                            "GEAR_SECTION" -> {
                                                Spacer(Modifier.height(10.dp))
                                                Text(
                                                    "GEAR",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        color = PocColors.Bronze,
                                                        letterSpacing = 1.sp,
                                                    ),
                                                )
                                            }
                                            "SKILLS_SECTION" -> {
                                                Spacer(Modifier.height(10.dp))
                                                Text(
                                                    "SKILLS",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        color = PocColors.Bronze,
                                                        letterSpacing = 1.sp,
                                                    ),
                                                )
                                            }
                                            else -> {
                                                val i = headerLineIndex
                                                headerLineIndex++
                                                Text(
                                                    line,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        color = if (i == 0) PocColors.Gold else PocColors.TextPrimary,
                                                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                        HorizontalDivider(color = PocColors.Divider, thickness = 1.dp)
                        Spacer(Modifier.height(16.dp))
                        SectionHeader("Export / share")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Generates a pobb.in-compatible code for the build currently loaded above.",
                            style = MaterialTheme.typography.bodySmall.copy(color = PocColors.TextMuted),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = initialized && buildSummary != null,
                            onClick = {
                                scope.launch {
                                    status = "Generating code..."
                                    val result = withContext(Dispatchers.Default) {
                                        engine.nativeEval(
                                            "return common.base64.encode(Deflate(build:SaveDB('code'))):gsub('+','-'):gsub('/','_')"
                                        )
                                    }
                                    if (result.startsWith("true|")) {
                                        generatedCode = result.removePrefix("true|")
                                    }
                                    status = "Engine ready"
                                }
                            },
                        ) {
                            Text("Generate Code")
                        }
                        generatedCode?.let { code ->
                            Spacer(Modifier.height(8.dp))
                            SelectionContainer {
                                Text(
                                    code,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        color = PocColors.TextPrimary,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(BorderStroke(1.dp, PocColors.Divider), MaterialTheme.shapes.small)
                                        .padding(8.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                        HorizontalDivider(color = PocColors.Divider, thickness = 1.dp)
                        Spacer(Modifier.height(16.dp))
                        SectionHeader("My Builds")
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newBuildName,
                                onValueChange = { newBuildName = it },
                                label = { Text("Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PocColors.GoldBright,
                                    unfocusedBorderColor = PocColors.Bronze,
                                    focusedLabelColor = PocColors.GoldBright,
                                    unfocusedLabelColor = PocColors.TextMuted,
                                    focusedTextColor = PocColors.TextPrimary,
                                    unfocusedTextColor = PocColors.TextPrimary,
                                    cursorColor = PocColors.Gold,
                                ),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                enabled = buildSummary != null && newBuildName.isNotBlank(),
                                onClick = {
                                    SavedBuildsStore.add(this@MainActivity, newBuildName.trim(), importCode.trim().replace("\n", "").replace("\r", ""))
                                    savedBuilds = SavedBuildsStore.load(this@MainActivity)
                                    newBuildName = ""
                                },
                            ) {
                                Text("Save")
                            }
                        }
                        if (savedBuilds.isEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "No saved builds yet. Import one above, then save it with a name.",
                                style = MaterialTheme.typography.bodySmall.copy(color = PocColors.TextMuted),
                            )
                        } else {
                            savedBuilds.forEach { saved ->
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(BorderStroke(1.dp, PocColors.Divider), MaterialTheme.shapes.small)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        saved.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(color = PocColors.TextPrimary),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        importCode = saved.code
                                        scope.launch { runImport(saved.code) }
                                    }) {
                                        Text("Load", color = PocColors.Gold)
                                    }
                                    TextButton(onClick = {
                                        SavedBuildsStore.remove(this@MainActivity, saved.name)
                                        savedBuilds = SavedBuildsStore.load(this@MainActivity)
                                    }) {
                                        Text("Delete", color = PocColors.Danger)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                        HorizontalDivider(color = PocColors.Divider, thickness = 1.dp)
                        TextButton(onClick = { devToolsOpen = !devToolsOpen }) {
                            Text(
                                if (devToolsOpen) "Hide dev tools" else "Show dev tools",
                                color = PocColors.Bronze,
                            )
                        }
                        if (devToolsOpen) {
                            DevTools(engine, initialized, ::buildImportEvalCode, ::readRealTestBuildCode) { status = it }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SectionHeader(text: String) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(
                color = PocColors.Gold,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
            ),
        )
    }

    private fun readRealTestBuildCode(): String =
        assets.open("testdata/real_pob_build_code.txt").bufferedReader().use { it.readText() }

    /** Lua eval string: decode an import code (or accept raw XML directly),
     *  load the build, and return a "||"-delimited human summary. */
    private fun buildImportEvalCode(code: String): String {
        // Must happen before escaping: a raw/unescaped newline inside a
        // single-quoted Lua string literal is a syntax error ("unfinished
        // string"), which silently corrupts the whole eval (see jni_bridge.cpp
        // luaL_loadstring fix — this is defense in depth, not a substitute).
        val sanitized = code.trim().replace("\r\n", "").replace("\n", "").replace("\r", "")
        val escaped = sanitized.replace("\\", "\\\\").replace("'", "\\'")
        return """
            local raw = '$escaped'
            local xmlText
            if raw:match('^%s*<') then
                xmlText = raw
            else
                local ok, decoded = pcall(function()
                    return Inflate(common.base64.decode(raw:gsub('-','+'):gsub('_','/')))
                end)
                if not ok or not decoded or #decoded == 0 then
                    error('Could not decode import code (bad code, or not base64+deflate PoB2 format)')
                end
                xmlText = decoded
            end
            loadBuildFromXML(xmlText, 'imported')
            runCallback('OnFrame')
        """.trimIndent() + "\n" + summaryBodyLua
    }

    /** Lua eval string: change the currently-loaded build's character level
     *  and recompute, without re-importing anything. */
    private fun setLevelEvalCode(newLevel: Int): String {
        // Mirrors the real characterLevel EditControl callback in Build.lua:
        // just setting the field and calling OnFrame does nothing by itself
        // -- BuildModList() plus modFlag/buildFlag are what actually tell the
        // engine a recalculation is needed.
        return """
            build.characterLevel = $newLevel
            build.characterLevelAutoMode = false
            build.configTab:BuildModList()
            build.modFlag = true
            build.buildFlag = true
            runCallback('OnFrame')
        """.trimIndent() + "\n" + summaryBodyLua
    }

    /** Shared by buildImportEvalCode and setLevelEvalCode: rebuilds the
     *  "||"-delimited summary string from whatever build is currently loaded
     *  in the Lua state. Kept as one source of truth for the fields shown. */
    private val summaryBodyLua: String = """
            local o = build.calcsTab.mainOutput
            local spec = build.spec
            local className = (spec and spec.curClassName) or 'Unknown'
            local ascendName = (spec and spec.curAscendClassName and spec.curAscendClassName ~= 'None') and (' (' .. spec.curAscendClassName .. ')') or ''
            local mainSkillName = 'None'
            local okSkill, nameOrErr = pcall(function()
                return build.calcsTab.mainEnv.player.mainSkill.activeEffect.grantedEffect.name
            end)
            if okSkill and nameOrErr then
                mainSkillName = tostring(nameOrErr):gsub('%^x%x%x%x%x%x%x', ''):gsub('%^%d', '')
            end
            local function r2(x) return x and (math.floor(x * 100 + 0.5) / 100) or 0 end
            local t = {}
            table.insert(t, className .. ascendName .. ', Level ' .. tostring(build.characterLevel))
            table.insert(t, 'Life: ' .. tostring(o.Life) .. '   Mana: ' .. tostring(o.Mana) .. '   ES: ' .. tostring(o.EnergyShield or 0))
            table.insert(t, 'Armour: ' .. tostring(o.Armour or 0) .. '   Evasion: ' .. tostring(o.Evasion or 0) .. '   EHP: ' .. tostring(r2(o.TotalEHP)))
            table.insert(t, 'Resist F/C/L/Ch: ' .. tostring(o.FireResist or 0) .. '/' .. tostring(o.ColdResist or 0) .. '/' .. tostring(o.LightningResist or 0) .. '/' .. tostring(o.ChaosResist or 0))
            table.insert(t, 'Block: ' .. tostring(o.BlockChance or 0) .. '%   Suppress: ' .. tostring(o.SpellSuppressionChance or 0) .. '%')
            table.insert(t, 'Main Skill: ' .. mainSkillName)
            table.insert(t, 'Hit Chance: ' .. tostring(o.HitChance or 100) .. '%   Crit: ' .. tostring(o.CritChance or 0) .. '% x' .. tostring(r2(o.CritMultiplier or 1)) .. '   Speed: ' .. tostring(r2(o.Speed or 0)) .. '/s')
            table.insert(t, 'Total DPS: ' .. tostring(r2(o.TotalDPS)) .. '   Combined DPS: ' .. tostring(r2(o.CombinedDPS)))

            -- PoB rich-text color codes (^7, ^8, ^xRRGGBB, etc.) show up raw
            -- in item/base names outside the real UI's text renderer; strip
            -- them for plain display here.
            local function stripColorCodes(s)
                return (s:gsub('%^x%x%x%x%x%x%x', ''):gsub('%^%d', ''))
            end
            local okGear, gearLines = pcall(function()
                local lines = {}
                for _, slot in ipairs(build.itemsTab.orderedSlots) do
                    local slotData = build.itemsTab.activeItemSet[slot.slotName]
                    local item = slotData and slotData.selItemId ~= 0 and build.itemsTab.items[slotData.selItemId]
                    if item and item.name and item.name ~= '' then
                        table.insert(lines, slot.slotName .. ': ' .. stripColorCodes(item.name))
                    end
                end
                return lines
            end)
            if okGear and #gearLines > 0 then
                table.insert(t, 'GEAR_SECTION')
                for _, line in ipairs(gearLines) do table.insert(t, line) end
            end

            local okSkills, skillLines = pcall(function()
                local lines = {}
                for _, group in ipairs(build.skillsTab.socketGroupList) do
                    local gemNames = {}
                    for _, gem in ipairs(group.gemList) do
                        if gem.enabled ~= false then
                            table.insert(gemNames, stripColorCodes(gem.nameSpec or '?') .. ' ' .. tostring(gem.level or '') .. '/' .. tostring(gem.quality or 0))
                        end
                    end
                    if #gemNames > 0 then
                        table.insert(lines, table.concat(gemNames, ', '))
                    end
                end
                return lines
            end)
            if okSkills and #skillLines > 0 then
                table.insert(t, 'SKILLS_SECTION')
                for _, line in ipairs(skillLines) do table.insert(t, line) end
            end

            return table.concat(t, '||')
    """.trimIndent()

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

/** Collapsible panel of the raw engine-proof test buttons used during
 *  bring-up. Kept around for regression-testing the native bridge directly. */
@Composable
private fun DevTools(
    engine: LuaEngine,
    initialized: Boolean,
    buildImportEvalCode: (String) -> String,
    readRealTestBuildCode: () -> String,
    onStatus: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Button(enabled = initialized, onClick = {
            scope.launch {
                onStatus("Creating build and checking calc module...")
                val result = withContext(Dispatchers.Default) {
                    engine.nativeEval(
                        "newBuild(); " +
                        "local t = {} " +
                        "table.insert(t, 'calcsTab=' .. tostring(build.calcsTab ~= nil)) " +
                        "table.insert(t, 'skillsTab=' .. tostring(build.skillsTab ~= nil)) " +
                        "table.insert(t, 'treeTab=' .. tostring(build.treeTab ~= nil)) " +
                        "return table.concat(t, ', ')"
                    )
                }
                onStatus("Build/calc test: $result")
            }
        }) { Text("Test Build/Calc Module") }
        Spacer(Modifier.height(8.dp))
        Button(enabled = initialized, onClick = {
            scope.launch {
                onStatus("Pasting a skill gem and reading real calc output...")
                val result = withContext(Dispatchers.Default) {
                    engine.nativeEval(
                        "newBuild(); " +
                        "build.skillsTab:PasteSocketGroup('Fireball 20/0  1'); " +
                        "runCallback('OnFrame'); " +
                        "local o = build.calcsTab.mainOutput " +
                        "local t = {} " +
                        "table.insert(t, 'Life=' .. tostring(o.Life)) " +
                        "table.insert(t, 'TotalDPS=' .. tostring(o.TotalDPS)) " +
                        "return table.concat(t, ', ')"
                    )
                }
                onStatus("Skill+calc test: $result")
            }
        }) { Text("Test Skill Gem + Calc Output") }
        Spacer(Modifier.height(8.dp))
        Button(enabled = initialized, onClick = {
            scope.launch {
                onStatus("Testing export/import round-trip...")
                val result = withContext(Dispatchers.Default) {
                    engine.nativeEval(
                        "newBuild(); " +
                        "build.skillsTab:PasteSocketGroup('Fireball 20/0  1'); " +
                        "runCallback('OnFrame'); " +
                        "local o1 = build.calcsTab.mainOutput " +
                        "local dps1, life1 = o1.TotalDPS, o1.Life " +
                        "local code = common.base64.encode(Deflate(build:SaveDB('code'))):gsub('+','-'):gsub('/','_') " +
                        "local xmlText = Inflate(common.base64.decode(code:gsub('-','+'):gsub('_','/'))) " +
                        "loadBuildFromXML(xmlText, 'reimported') " +
                        "runCallback('OnFrame') " +
                        "local o2 = build.calcsTab.mainOutput " +
                        "local t = {} " +
                        "table.insert(t, 'codeLen=' .. #code) " +
                        "table.insert(t, 'match=' .. tostring(life1 == o2.Life and dps1 == o2.TotalDPS)) " +
                        "return table.concat(t, ', ')"
                    )
                }
                onStatus("Import/export test: $result")
            }
        }) { Text("Test Export/Import Round-trip") }
        Spacer(Modifier.height(8.dp))
        val ctx = androidx.compose.ui.platform.LocalContext.current
        Button(enabled = initialized, onClick = {
            scope.launch {
                onStatus("Importing a real pobb.in build (full gear/tree/jewels)...")
                val code = withContext(Dispatchers.IO) { readRealTestBuildCode() }
                val result = withContext(Dispatchers.Default) {
                    engine.nativeEval(buildImportEvalCode(code))
                }
                onStatus("Real build import: $result")
                if (result.startsWith("true|")) {
                    // Mirror exactly what the real Import Build button persists,
                    // so this doubles as a persistence test (restart the app
                    // after this and confirm it auto-reloads this build).
                    ctx.getSharedPreferences("poc", android.content.Context.MODE_PRIVATE).edit()
                        .putString("last_build_code", code.trim().replace("\r\n", "").replace("\n", "").replace("\r", ""))
                        .apply()
                }
            }
        }) { Text("Test Real pobb.in Build Import") }
        Spacer(Modifier.height(8.dp))
        Button(enabled = initialized, onClick = {
            scope.launch {
                onStatus("Probing output fields on a real build...")
                val code = withContext(Dispatchers.IO) { readRealTestBuildCode() }
                val importEval = buildImportEvalCode(code)
                // Strip the trailing "return table.concat(...)" from the shared
                // import eval and append a field probe instead, so this reuses
                // the exact same (now-fixed) decode+import logic.
                val probeBody = importEval.substringBeforeLast("local t = {}")
                val probe = probeBody + """
                    local o = build.calcsTab.mainOutput
                    local keys = {}
                    for k, v in pairs(o) do
                        if type(v) ~= 'table' and (k:find('Resist') or k:find('EHP') or k:find('Evasion') or k:find('Armour')) then
                            table.insert(keys, k .. '=' .. tostring(v))
                        end
                    end
                    table.sort(keys)
                    return table.concat(keys, ', ')
                """.trimIndent()
                val result = withContext(Dispatchers.Default) { engine.nativeEval(probe) }
                onStatus("Output field probe: $result")
            }
        }) { Text("Probe Defense Output Fields") }
    }
}
