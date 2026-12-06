package com.curio.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * PREFERENCES AS PORTABLE TEXT (v522).
 *
 * The Cabinet, quests, passport, pet and settings are not tables: they are
 * typed values in SharedPreferences. A cloud backup needs them as text, and it
 * needs them back with their ORIGINAL TYPE, because a long written with
 * `putLong` and read with `getInt` throws on Android.
 *
 * So a snapshot records each value with its type tag and a restore writes the
 * same type. The serializer deliberately skips device identity and the backup
 * controls themselves: a restore must never clone a device id or turn a backup
 * destination into somebody else's.
 */
internal object BackupPrefs {

    private const val APP_PREFS = "curio_app_prefs"

    private const val TYPE_BOOLEAN = "b"
    private const val TYPE_INT = "i"
    private const val TYPE_LONG = "l"
    private const val TYPE_FLOAT = "f"
    private const val TYPE_STRING = "s"
    private const val TYPE_STRING_SET = "ss"

    /** Keys that must never travel between devices. */
    private val NEVER_RESTORE = setOf(
        "curio_owner_device_id",
        "owner_device_id",
        "username",
        "profile_avatar_path",
        "profile_avatar_uri",
        "translation_target_language"
    )

    private val NEVER_PREFIXES = listOf(
        "account_backup_",
        "auto_backup_",
        "drive_backup_",
        "cloud_backup_",
        "feedback_"
    )

    fun appPrefs(context: Context, filter: (String) -> Boolean): String =
        snapshotFiles(context, listOf(APP_PREFS), filter)

    /**
     * A JSON object keyed by prefs FILE, each holding the typed values that
     * [filter] accepts. Empty files are left out.
     */
    fun snapshotFiles(
        context: Context,
        files: List<String>,
        filter: (String) -> Boolean = { true }
    ): String {
        val root = JSONObject()
        files.forEach { file ->
            val values = context.getSharedPreferences(file, Context.MODE_PRIVATE).all
            val entries = JSONObject()
            values.forEach { (key, value) ->
                if (!filter(key)) return@forEach
                typed(value)?.let { entries.put(key, it) }
            }
            if (entries.length() > 0) root.put(file, entries)
        }
        return root.toString()
    }

    /**
     * Writes every value in [json] back with its recorded type. Existing keys
     * not present in the backup are left alone, so a restore adds what was
     * missing instead of wiping the phone's current preferences.
     */
    fun restore(context: Context, json: String): Int {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return 0
        var restored = 0
        val names = root.keys()
        while (names.hasNext()) {
            val file = names.next()
            val entries = root.optJSONObject(file) ?: continue
            val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
            val keys = entries.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key in NEVER_RESTORE) continue
                val entry = entries.optJSONObject(key) ?: continue
                val value = entry.opt("v")
                when (entry.optString("t")) {
                    TYPE_BOOLEAN -> editor.putBoolean(key, value as? Boolean ?: false)
                    TYPE_INT -> editor.putInt(key, (value as? Number)?.toInt() ?: 0)
                    TYPE_LONG -> editor.putLong(key, (value as? Number)?.toLong() ?: 0L)
                    TYPE_FLOAT -> editor.putFloat(key, (value as? Number)?.toFloat() ?: 0f)
                    TYPE_STRING -> editor.putString(key, value as? String ?: "")
                    TYPE_STRING_SET -> {
                        val array = value as? JSONArray ?: JSONArray()
                        editor.putStringSet(
                            key,
                            (0 until array.length())
                                .mapNotNull { array.optString(it).takeIf { text -> text.isNotBlank() } }
                                .toSet()
                        )
                    }
                }
            }
            editor.apply()
            restored++
        }
        return restored
    }

    /** Settings do not carry the Cabinet, account flags or device identity. */
    fun isSettingKey(key: String): Boolean {
        if (key in NEVER_RESTORE) return false
        if (NEVER_PREFIXES.any { key.startsWith(it) }) return false
        if (key.startsWith("cabinet_")) return false
        if (key.contains("avatar", ignoreCase = true)) return false
        if (key.contains("online_mode", ignoreCase = true)) return false
        return true
    }

    private fun typed(value: Any?): JSONObject? = when (value) {
        is Boolean -> JSONObject().put("t", TYPE_BOOLEAN).put("v", value)
        is Int -> JSONObject().put("t", TYPE_INT).put("v", value)
        is Long -> JSONObject().put("t", TYPE_LONG).put("v", value)
        is Float -> JSONObject().put("t", TYPE_FLOAT).put("v", value)
        is String -> JSONObject().put("t", TYPE_STRING).put("v", value)
        is Set<*> -> JSONObject().put("t", TYPE_STRING_SET).put(
            "v",
            JSONArray(value.mapNotNull { it as? String })
        )
        else -> null
    }
}
