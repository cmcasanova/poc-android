package com.pathofcrafting.android

import android.content.Context
import android.util.Base64

/**
 * A user-named saved build (name + its pobb.in-format import code), stored
 * locally so the app can hold more than just "the last build you looked at".
 *
 * Storage format: one SharedPreferences string, records separated by \u0001,
 * each record is base64(name) + \u0002 + code. Both name and code are
 * base64/plain-ASCII safe once encoded, so this avoids pulling in a JSON
 * library for what is a very small, flat data shape.
 */
data class SavedBuild(val name: String, val code: String)

private const val PREFS = "poc"
private const val KEY_SAVED_BUILDS = "saved_builds_v1"
private const val RECORD_SEP = "\u0001"
private const val FIELD_SEP = "\u0002"

object SavedBuildsStore {
    fun load(context: Context): List<SavedBuild> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_BUILDS, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            val parts = record.split(FIELD_SEP, limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val name = runCatching {
                String(Base64.decode(parts[0], Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull() ?: return@mapNotNull null
            SavedBuild(name, parts[1])
        }
    }

    private fun persist(context: Context, builds: List<SavedBuild>) {
        val raw = builds.joinToString(RECORD_SEP) { b ->
            Base64.encodeToString(b.name.toByteArray(Charsets.UTF_8), Base64.NO_WRAP) + FIELD_SEP + b.code
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_SAVED_BUILDS, raw)
            .apply()
    }

    fun add(context: Context, name: String, code: String) {
        val existing = load(context).filter { it.name != name }
        persist(context, existing + SavedBuild(name, code))
    }

    fun remove(context: Context, name: String) {
        persist(context, load(context).filter { it.name != name })
    }
}
