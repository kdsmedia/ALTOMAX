package com.altomedia.altomax.model

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetTest {

    @Test
    fun paramDefinitionsRoundTrip() {
        for (type in EffectType.entries) {
            for (def in type.params) {
                val norm = def.toNorm(def.default)
                assertTrue("${type.id}/${def.label} norm in range", norm in 0f..1f)
                val real = def.fromNorm(norm)
                assertEquals("${type.id}/${def.label}", def.default, real, 0.02f * kotlin.math.abs(def.default).coerceAtLeast(1f))
                assertTrue("display not empty", def.display(norm).isNotEmpty())
            }
        }
    }

    @Test
    fun slotJsonRoundTrip() {
        val preset = FactoryPresets.all.first { it.id == "factory-crunch" }
        val arr = SlotJson.encodeSlots(preset.slots)
        val decoded = SlotJson.decodeSlots(arr)
        assertEquals(ChainLayout.COUNT, decoded.size)
        for (i in 0 until ChainLayout.COUNT) {
            assertEquals(preset.slots[i].type, decoded[i].type)
            assertEquals(preset.slots[i].enabled, decoded[i].enabled)
            for (k in decoded[i].params.indices) {
                assertEquals(preset.slots[i].params[k], decoded[i].params[k], 1e-5f)
            }
        }
    }

    @Test
    fun presetJsonRoundTrip() {
        for (preset in FactoryPresets.all) {
            val encoded = SlotJson.encodePreset(preset)
            val text = encoded.toString()
            val decoded = SlotJson.decodePreset(JSONObject(text))
            assertEquals(preset.name, decoded.name)
            assertEquals(preset.tag, decoded.tag)
            assertEquals(preset.description, decoded.description)
            assertEquals(ChainLayout.COUNT, decoded.slots.size)
            assertEquals(preset.slots[3].type, decoded.slots[3].type)
        }
    }

    @Test
    fun corruptJsonFallsBackToDefaults() {
        val decoded = SlotJson.decodeSlots(JSONArray("[{\"t\":\"unknown\",\"on\":true,\"p\":[9,9,9,9]}]"))
        assertEquals(ChainLayout.COUNT, decoded.size)
        assertEquals(EffectType.GATE, decoded[0].type)
        assertEquals(EffectType.DRIVE, decoded[3].type)
        for (slot in decoded) {
            for (v in slot.params) assertTrue("param clamped", v in 0f..1f)
        }
    }

    @Test
    fun factoryPresetsAreCompleteAndUnique() {
        val ids = FactoryPresets.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (preset in FactoryPresets.all) {
            assertEquals(ChainLayout.COUNT, preset.slots.size)
            assertTrue("gate present", preset.slots[0].type == EffectType.GATE)
            assertTrue("name", preset.name.isNotBlank())
            assertTrue("tag", preset.tag.isNotBlank())
            assertTrue("desc", preset.description.isNotBlank())
        }
    }
}
