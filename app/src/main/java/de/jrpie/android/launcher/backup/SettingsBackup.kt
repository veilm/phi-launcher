package de.jrpie.android.launcher.backup

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import de.jrpie.android.launcher.preferences.LauncherPreferences
import de.jrpie.android.launcher.preferences.PREFERENCE_VERSION
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/*
 * All settings as one JSON file. Android keeps an app's own settings file out of reach of
 * everything else, ADB included, so a copy is also kept in the app's external folder:
 *   adb pull /sdcard/Android/data/net.crease.launcher/files/settings.json
 */

private const val VERSION_KEY = "internal.version_code"
private val json = Json { prettyPrint = true }

@Serializable
sealed interface Value {
    @Serializable @SerialName("bool") data class Bool(val v: Boolean) : Value
    @Serializable @SerialName("int") data class Num(val v: Int) : Value
    @Serializable @SerialName("long") data class Big(val v: Long) : Value
    @Serializable @SerialName("float") data class Real(val v: Float) : Value
    @Serializable @SerialName("text") data class Text(val v: String) : Value
    @Serializable @SerialName("set") data class Texts(val v: List<String>) : Value
}

fun encodeSettings(all: Map<String, *>): String {
    val values = all.toSortedMap().mapNotNull { (key, v) ->
        val value = when (v) {
            is Boolean -> Value.Bool(v)
            is Int -> Value.Num(v)
            is Long -> Value.Big(v)
            is Float -> Value.Real(v)
            is String -> Value.Text(v)
            is Set<*> -> Value.Texts(v.map { it.toString() }.sorted())
            else -> null
        }
        value?.let { key to it }
    }.toMap()
    return json.encodeToString(values)
}

/** Throws if the text isn't a settings file. */
fun decodeSettings(text: String): Map<String, Any> {
    return json.decodeFromString<Map<String, Value>>(text).mapValues { (_, value) ->
        when (value) {
            is Value.Bool -> value.v
            is Value.Num -> value.v
            is Value.Big -> value.v
            is Value.Real -> value.v
            is Value.Text -> value.v
            is Value.Texts -> value.v.toSet()
        }
    }
}

fun exportSettings(): String = encodeSettings(LauncherPreferences.getSharedPreferences().all)

/**
 * Replaces all settings. The app must be restarted afterwards.
 * Throws, changing nothing, if the text isn't a settings file of this version.
 */
fun importSettings(text: String) {
    val values = decodeSettings(text)
    val version = values[VERSION_KEY] as? Int
    require(version != null && version == PREFERENCE_VERSION) { "settings version $version" }
    @Suppress("UNCHECKED_CAST")
    val saved = LauncherPreferences.getSharedPreferences().edit().clear().apply {
        values.forEach { (key, v) ->
            when (v) {
                is Boolean -> putBoolean(key, v)
                is Int -> putInt(key, v)
                is Long -> putLong(key, v)
                is Float -> putFloat(key, v)
                is String -> putString(key, v)
                is Set<*> -> putStringSet(key, v as Set<String>)
            }
        }
    }.commit()
    check(saved) { "settings not saved" }
}

/** Keeps the copy for ADB up to date. */
class SettingsCopy(private val context: Context) :
    SharedPreferences.OnSharedPreferenceChangeListener {

    override fun onSharedPreferenceChanged(prefs: SharedPreferences?, key: String?) = write()

    fun write() {
        try {
            val dir = context.getExternalFilesDir(null) ?: return
            val tmp = File(dir, "settings.json.tmp")
            tmp.writeText(exportSettings())
            tmp.renameTo(File(dir, "settings.json"))
        } catch (e: Exception) {
            Log.w("Launcher", "Couldn't copy the settings", e)
        }
    }
}
