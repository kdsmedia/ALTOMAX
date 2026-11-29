package com.altomedia.altomax.model

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.altomedia.altomax.audio.AudioEngine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for the pedalboard and audio preferences.
 * UI screens mutate this object; the audio engine receives immutable snapshots.
 */
object AppState {
    private const val PREFS = "altomax_state"
    private const val KEY = "state_v1"
    private const val KEY_ROUTE_MIGRATED = "route_auto_v2"
    private const val KEY_GAIN_MIGRATED = "gain_v2"
    private const val KEY_TRIM_MIGRATED = "trim_v2"

    private lateinit var prefs: SharedPreferences
    private lateinit var store: PresetStore
    private val handler = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<() -> Unit>()
    private val persistTask = Runnable { persistNow() }

    val slots = ArrayList<SlotConfig>(ChainLayout.COUNT)
    var presets: List<Preset> = emptyList()
        private set

    var masterVolume = 0.85f
    var inputGainDb = 10f
    var humMode = ChainConfig.HUM_50
    var humDepth = 1f
    var highPassOn = true
    var limiterOn = true
    var gateMasterOn = true
    var presetTrimDb = 0f

    var sampleRate = 48000
    var bufferMode = 0
    var inputSource = 0
    var outputRoute = 0

    var selectedSlot = 1
    var currentPresetId = "factory-clean"
    var currentPresetName = "CLEAN ROOM"

    var initialized = false
        private set

    fun init(context: Context) {
        if (initialized) return
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        store = PresetStore(context)
        presets = store.all()
        loadState()
        initialized = true
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        listeners.toList().forEach { it() }
    }

    fun snapshot(): ChainConfig = ChainConfig(
        slots = slots.toList(),
        masterVolume = masterVolume,
        inputGainDb = inputGainDb,
        humMode = humMode,
        humDepth = humDepth,
        highPassOn = highPassOn,
        limiterOn = limiterOn,
        gateMasterOn = gateMasterOn,
        presetTrimDb = presetTrimDb,
    )

    fun commit() {
        AudioEngine.updateConfig(snapshot())
        schedulePersist()
        notifyChanged()
    }

    fun setParam(slotIndex: Int, paramIndex: Int, value: Float) {
        val slot = slots.getOrNull(slotIndex) ?: return
        val params = slot.params.copyOf()
        if (paramIndex !in params.indices) return
        params[paramIndex] = value.coerceIn(0f, 1f)
        slots[slotIndex] = SlotConfig(slot.type, slot.enabled, params)
        markEdited()
        commit()
    }

    private fun markEdited() {
        if (currentPresetId != "custom") {
            currentPresetId = "custom"
            currentPresetName = "CUSTOM"
        }
    }

    fun resetParam(slotIndex: Int, paramIndex: Int) {
        val slot = slots.getOrNull(slotIndex) ?: return
        val def = slot.type.params.getOrNull(paramIndex) ?: return
        setParam(slotIndex, paramIndex, def.toNorm(def.default))
    }

    fun toggleSlot(slotIndex: Int) {
        val slot = slots.getOrNull(slotIndex) ?: return
        slots[slotIndex] = SlotConfig(slot.type, !slot.enabled, slot.params)
        markEdited()
        commit()
    }

    fun setSlotEnabled(slotIndex: Int, enabled: Boolean) {
        val slot = slots.getOrNull(slotIndex) ?: return
        if (slot.enabled == enabled) return
        slots[slotIndex] = SlotConfig(slot.type, enabled, slot.params)
        markEdited()
        commit()
    }

    fun setSlotType(slotIndex: Int, type: EffectType) {
        val slot = slots.getOrNull(slotIndex) ?: return
        if (slot.type == type) return
        slots[slotIndex] = SlotConfig(type, true, type.defaultParams)
        markEdited()
        commit()
    }

    fun selectSlot(index: Int) {
        val i = index.coerceIn(0, ChainLayout.COUNT - 1)
        if (selectedSlot == i) return
        selectedSlot = i
        schedulePersist()
        notifyChanged()
    }

    fun setMaster(value: Float) {
        masterVolume = value.coerceIn(0f, 1f)
        commit()
    }

    fun applyPreset(preset: Preset) {
        slots.clear()
        for (slot in preset.slots) {
            slots.add(SlotConfig(slot.type, slot.enabled, slot.params.copyOf()))
        }
        presetTrimDb = preset.trimDb
        currentPresetId = preset.id
        currentPresetName = preset.name
        commit()
    }

    fun saveCurrentAsPreset(name: String, tag: String, description: String): Preset {
        val preset = Preset(
            id = "user-" + System.currentTimeMillis(),
            name = name.trim().ifEmpty { "MY PRESET" }.uppercase(),
            tag = tag.trim().ifEmpty { "USER" }.uppercase(),
            description = description.trim(),
            slots = slots.map { SlotConfig(it.type, it.enabled, it.params.copyOf()) },
            factory = false,
            trimDb = presetTrimDb,
        )
        presets = store.add(preset)
        currentPresetId = preset.id
        currentPresetName = preset.name
        persistNow()
        notifyChanged()
        return preset
    }

    fun deletePreset(id: String) {
        if (presets.firstOrNull { it.id == id }?.factory == true) return
        presets = store.delete(id)
        if (currentPresetId == id) {
            currentPresetId = "custom"
            currentPresetName = "CUSTOM"
        }
        persistNow()
        notifyChanged()
    }

    fun resetFactoryPresets() {
        store.clearUser()
        presets = store.all()
        if (presets.none { it.id == currentPresetId }) {
            currentPresetId = "custom"
            currentPresetName = "CUSTOM"
        }
        persistNow()
        notifyChanged()
    }

    fun refreshPresets() {
        presets = store.all()
        notifyChanged()
    }

    fun setMasterFromSettings(value: Float) {
        masterVolume = value
        commit()
    }

    fun updateAudioSettings(
        sampleRate: Int? = null,
        bufferMode: Int? = null,
        inputSource: Int? = null,
        outputRoute: Int? = null,
        inputGainDb: Float? = null,
        humMode: Int? = null,
        humDepth: Float? = null,
        highPassOn: Boolean? = null,
        limiterOn: Boolean? = null,
        gateMasterOn: Boolean? = null,
    ) {
        sampleRate?.let { this.sampleRate = it }
        bufferMode?.let { this.bufferMode = it }
        inputSource?.let { this.inputSource = it }
        outputRoute?.let { this.outputRoute = it }
        inputGainDb?.let { this.inputGainDb = it.coerceIn(0f, 36f) }
        humMode?.let { this.humMode = it }
        humDepth?.let { this.humDepth = it.coerceIn(0f, 1f) }
        highPassOn?.let { this.highPassOn = it }
        limiterOn?.let { this.limiterOn = it }
        gateMasterOn?.let { this.gateMasterOn = it }
        commit()
    }

    fun flush() {
        handler.removeCallbacks(persistTask)
        persistNow()
    }

    private fun schedulePersist() {
        handler.removeCallbacks(persistTask)
        handler.postDelayed(persistTask, 500)
    }

    private fun persistNow() {
        if (!initialized) return
        val o = JSONObject()
        o.put("slots", SlotJson.encodeSlots(slots))
        o.put("master", masterVolume.toDouble())
        o.put("inGain", inputGainDb.toDouble())
        o.put("hum", humMode)
        o.put("humDepth", humDepth.toDouble())
        o.put("hp", highPassOn)
        o.put("lim", limiterOn)
        o.put("gate", gateMasterOn)
        o.put("trim", presetTrimDb.toDouble())
        o.put("sr", sampleRate)
        o.put("buf", bufferMode)
        o.put("in", inputSource)
        o.put("out", outputRoute)
        o.put("sel", selectedSlot)
        o.put("presetId", currentPresetId)
        o.put("presetName", currentPresetName)
        prefs.edit().putString(KEY, o.toString()).apply()
    }

    private fun loadState() {
        val raw = prefs.getString(KEY, null)
        if (raw != null) {
            val ok = runCatching {
                val o = JSONObject(raw)
                val loaded = SlotJson.decodeSlots(o.optJSONArray("slots"))
                slots.clear()
                slots.addAll(loaded)
                masterVolume = o.optDouble("master", 0.85).toFloat().coerceIn(0f, 1f)
                inputGainDb = o.optDouble("inGain", 10.0).toFloat().coerceIn(0f, 36f)
                if (!prefs.getBoolean(KEY_GAIN_MIGRATED, false)) {
                    if (inputGainDb <= 6f) inputGainDb = 10f
                    if (masterVolume <= 0.71f) masterVolume = 0.85f
                    prefs.edit().putBoolean(KEY_GAIN_MIGRATED, true).apply()
                }
                humMode = o.optInt("hum", ChainConfig.HUM_50).coerceIn(0, 3)
                humDepth = o.optDouble("humDepth", 1.0).toFloat().coerceIn(0f, 1f)
                highPassOn = o.optBoolean("hp", true)
                limiterOn = o.optBoolean("lim", true)
                gateMasterOn = o.optBoolean("gate", true)
                sampleRate = if (o.optInt("sr", 48000) == 44100) 44100 else 48000
                bufferMode = o.optInt("buf", 0).coerceIn(0, 2)
                inputSource = o.optInt("in", 0).coerceIn(0, 2)
                outputRoute = o.optInt("out", 0).coerceIn(0, 2)
                selectedSlot = o.optInt("sel", 1).coerceIn(0, ChainLayout.COUNT - 1)
                currentPresetId = o.optString("presetId", "factory-clean")
                currentPresetName = o.optString("presetName", "CLEAN ROOM")
                presetTrimDb = if (o.has("trim")) {
                    o.optDouble("trim", 0.0).toFloat().coerceIn(-24f, 24f)
                } else {
                    FactoryPresets.all.firstOrNull { it.id == currentPresetId }?.trimDb ?: 0f
                }
                if (!prefs.getBoolean(KEY_TRIM_MIGRATED, false)) {
                    val factory = FactoryPresets.all.firstOrNull { it.id == currentPresetId }
                    if (factory != null) {
                        presetTrimDb = factory.trimDb
                    } else if (presetTrimDb == 0f) {
                        val hasDrive = slots.any { it.enabled && it.type in EffectType.driveTypes }
                        presetTrimDb = if (hasDrive) 0f else 8f
                    }
                    prefs.edit().putBoolean(KEY_TRIM_MIGRATED, true).apply()
                }
                // Migrate the old fixed HEADSET/HEADSET default to automatic routing once.
                if (!prefs.getBoolean(KEY_ROUTE_MIGRATED, false)) {
                    if (inputSource == 1 && outputRoute == 1) {
                        inputSource = 0
                        outputRoute = 0
                    }
                    prefs.edit().putBoolean(KEY_ROUTE_MIGRATED, true).apply()
                }
                true
            }.getOrDefault(false)
            if (ok && slots.size == ChainLayout.COUNT) return
        }
        slots.clear()
        slots.addAll(FactoryPresets.all.first().slots.map { SlotConfig(it.type, it.enabled, it.params.copyOf()) })
        currentPresetId = FactoryPresets.all.first().id
        currentPresetName = FactoryPresets.all.first().name
        presetTrimDb = FactoryPresets.all.first().trimDb
    }

    fun stateJson(): JSONObject = JSONObject().apply {
        put("slots", SlotJson.encodeSlots(slots))
        put("master", masterVolume.toDouble())
        put("inGain", inputGainDb.toDouble())
        put("hum", humMode)
        put("humDepth", humDepth.toDouble())
        put("hp", highPassOn)
        put("lim", limiterOn)
        put("gate", gateMasterOn)
        put("trim", presetTrimDb.toDouble())
        put("sr", sampleRate)
        put("buf", bufferMode)
        put("in", inputSource)
        put("out", outputRoute)
        put("sel", selectedSlot)
        put("presetId", currentPresetId)
        put("presetName", currentPresetName)
    }

    fun stateFromJson(o: JSONObject) {
        slots.clear()
        slots.addAll(SlotJson.decodeSlots(o.optJSONArray("slots")))
        masterVolume = o.optDouble("master", 0.85).toFloat().coerceIn(0f, 1f)
        inputGainDb = o.optDouble("inGain", 10.0).toFloat().coerceIn(0f, 36f)
        humMode = o.optInt("hum", ChainConfig.HUM_50).coerceIn(0, 3)
        humDepth = o.optDouble("humDepth", 1.0).toFloat().coerceIn(0f, 1f)
        highPassOn = o.optBoolean("hp", true)
        limiterOn = o.optBoolean("lim", true)
        gateMasterOn = o.optBoolean("gate", true)
        sampleRate = if (o.optInt("sr", 48000) == 44100) 44100 else 48000
        bufferMode = o.optInt("buf", 0).coerceIn(0, 2)
        inputSource = o.optInt("in", 0).coerceIn(0, 2)
        outputRoute = o.optInt("out", 0).coerceIn(0, 2)
        selectedSlot = o.optInt("sel", 1).coerceIn(0, ChainLayout.COUNT - 1)
        currentPresetId = o.optString("presetId", "factory-clean")
        currentPresetName = o.optString("presetName", "CLEAN ROOM")
        presetTrimDb = if (o.has("trim")) {
            o.optDouble("trim", 0.0).toFloat().coerceIn(-24f, 24f)
        } else {
            FactoryPresets.all.firstOrNull { it.id == currentPresetId }?.trimDb ?: 0f
        }
        commit()
    }

    fun exportState(): String = stateJson().toString()

    fun importState(json: String): Boolean = runCatching {
        stateFromJson(JSONObject(json))
        true
    }.getOrDefault(false)

    fun presetsJson(): JSONArray {
        val arr = JSONArray()
        for (p in presets) arr.put(SlotJson.encodePreset(p))
        return arr
    }
}
