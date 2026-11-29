package com.altomedia.altomax.model

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** JSON helpers shared by the preset store and the live-state persistence. */
object SlotJson {

    fun encodeSlots(slots: List<SlotConfig>): JSONArray {
        val arr = JSONArray()
        for (slot in slots) {
            val o = JSONObject()
            o.put("t", slot.type.id)
            o.put("on", slot.enabled)
            val p = JSONArray()
            for (v in slot.params) p.put(v.toDouble())
            o.put("p", p)
            arr.put(o)
        }
        return arr
    }

    fun decodeSlots(arr: JSONArray?): List<SlotConfig> {
        val out = ArrayList<SlotConfig>(ChainLayout.COUNT)
        for (i in 0 until ChainLayout.COUNT) {
            val def = ChainLayout.slots[i]
            val o = arr?.optJSONObject(i)
            var type = def.types.first()
            if (o != null) {
                val candidate = EffectType.byId(o.optString("t", type.id))
                if (def.types.contains(candidate)) type = candidate
            }
            val params = type.defaultParams.copyOf()
            val p = o?.optJSONArray("p")
            if (p != null) {
                for (k in params.indices) {
                    if (k < p.length()) params[k] = p.optDouble(k, params[k].toDouble()).toFloat().coerceIn(0f, 1f)
                }
            }
            val enabled = o?.optBoolean("on", type == EffectType.GATE) ?: (type == EffectType.GATE)
            out.add(SlotConfig(type, enabled, params))
        }
        return out
    }

    fun encodePreset(preset: Preset): JSONObject = JSONObject().apply {
        put("id", preset.id)
        put("name", preset.name)
        put("tag", preset.tag)
        put("desc", preset.description)
        put("trim", preset.trimDb.toDouble())
        put("slots", encodeSlots(preset.slots))
    }

    fun decodePreset(o: JSONObject): Preset = Preset(
        id = o.optString("id", "user"),
        name = o.optString("name", "PRESET"),
        tag = o.optString("tag", "USER"),
        description = o.optString("desc", ""),
        slots = decodeSlots(o.optJSONArray("slots")),
        factory = false,
        trimDb = o.optDouble("trim", 0.0).toFloat().coerceIn(-24f, 24f),
    )
}

class PresetStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("altomax_presets", Context.MODE_PRIVATE)

    fun userPresets(): List<Preset> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { SlotJson.decodePreset(it) }
            }
        }.getOrDefault(emptyList())
    }

    fun all(): List<Preset> = FactoryPresets.all + userPresets()

    fun saveUser(presets: List<Preset>) {
        val arr = JSONArray()
        for (p in presets) arr.put(SlotJson.encodePreset(p))
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun add(preset: Preset): List<Preset> {
        val list = userPresets().toMutableList()
        list.add(preset)
        saveUser(list)
        return list
    }

    fun delete(id: String): List<Preset> {
        val list = userPresets().filterNot { it.id == id }
        saveUser(list)
        return list
    }

    fun clearUser() {
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        private const val KEY = "user_presets_v1"
    }
}
