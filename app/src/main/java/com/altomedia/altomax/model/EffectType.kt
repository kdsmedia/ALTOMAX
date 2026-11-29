package com.altomedia.altomax.model

import kotlin.math.ln
import kotlin.math.pow

/**
 * A pedal parameter. Values are stored normalised (0..1) so presets stay valid
 * even if a range is tuned later. [log] gives musically even travel for time,
 * frequency and rate controls.
 */
class ParamDef(
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val unit: String = "",
    val log: Boolean = false,
    val decimals: Int = 0,
) {
    fun toNorm(value: Float): Float =
        if (log) (ln(value / min) / ln(max / min)).coerceIn(0f, 1f)
        else ((value - min) / (max - min)).coerceIn(0f, 1f)

    fun fromNorm(norm: Float): Float {
        val t = norm.coerceIn(0f, 1f)
        return if (log) min * (max / min).pow(t) else min + t * (max - min)
    }

    fun display(norm: Float): String {
        val v = fromNorm(norm)
        return when (unit) {
            "%" -> "${v.toInt()}%"
            "dB" -> {
                val sign = if (v > 0.049f) "+" else ""
                sign + format(v, decimals) + " dB"
            }
            "Hz" -> if (v >= 1000f) format(v / 1000f, 1) + " kHz" else format(v, decimals) + " Hz"
            "ms" -> if (v >= 1000f) format(v / 1000f, 2) + " s" else format(v, 0) + " ms"
            "x" -> format(v, 1) + ":1"
            else -> format(v, decimals)
        }
    }

    private fun format(v: Float, dec: Int): String =
        if (dec <= 0) v.toInt().toString() else String.format(java.util.Locale.US, "%.${dec}f", v)
}

enum class EffectType(
    val id: String,
    val shortName: String,
    val fullName: String,
    val model: String,
    val color: Int,
    val params: List<ParamDef>,
) {
    GATE(
        "gate", "GATE", "NOISE GATE", "NG-9", 0xFF2E3A46.toInt(),
        listOf(
            ParamDef("THRESH", -80f, -20f, -50f, "dB"),
            ParamDef("DECAY", 20f, 1200f, 180f, "ms", log = true),
            ParamDef("HOLD", 0f, 250f, 40f, "ms"),
            ParamDef("RANGE", -80f, 0f, -60f, "dB"),
        )
    ),
    COMP(
        "comp", "COMP", "COMPRESSOR", "CP-2", 0xFF3A3F4A.toInt(),
        listOf(
            ParamDef("SUSTAIN", -50f, 0f, -22f, "dB"),
            ParamDef("RATIO", 1f, 20f, 4f, "x", decimals = 1),
            ParamDef("ATTACK", 0.1f, 100f, 8f, "ms", log = true, decimals = 1),
            ParamDef("LEVEL", -12f, 24f, 3f, "dB", decimals = 1),
        )
    ),
    WAH(
        "wah", "WAH", "AUTO WAH", "AW-1", 0xFF6B4A2F.toInt(),
        listOf(
            ParamDef("SENS", 0f, 100f, 55f, "%"),
            ParamDef("RANGE", 0f, 100f, 60f, "%"),
            ParamDef("Q", 0.5f, 8f, 2.5f, "", log = true, decimals = 1),
            ParamDef("MIX", 0f, 100f, 100f, "%"),
        )
    ),
    DRIVE(
        "drive", "DRIVE", "TUBE DRIVER", "OD-1", 0xFF1F7A4A.toInt(),
        listOf(
            ParamDef("DRIVE", 0f, 100f, 35f, "%"),
            ParamDef("TONE", 0f, 100f, 55f, "%"),
            ParamDef("LEVEL", 0f, 100f, 55f, "%"),
            ParamDef("BIAS", 0f, 100f, 25f, "%"),
        )
    ),
    DIST(
        "dist", "DIST", "HI-GAIN DIST", "DS-3", 0xFFC05621.toInt(),
        listOf(
            ParamDef("GAIN", 0f, 100f, 60f, "%"),
            ParamDef("TONE", 0f, 100f, 50f, "%"),
            ParamDef("LEVEL", 0f, 100f, 50f, "%"),
            ParamDef("PRESENCE", 0f, 100f, 45f, "%"),
        )
    ),
    FUZZ(
        "fuzz", "FUZZ", "VINTAGE FUZZ", "FZ-4", 0xFFB0123F.toInt(),
        listOf(
            ParamDef("FUZZ", 0f, 100f, 65f, "%"),
            ParamDef("TONE", 0f, 100f, 50f, "%"),
            ParamDef("LEVEL", 0f, 100f, 45f, "%"),
            ParamDef("GATE", 0f, 100f, 35f, "%"),
        )
    ),
    CHORUS(
        "chorus", "CHORUS", "ANALOG CHORUS", "CH-5", 0xFF1E6FA8.toInt(),
        listOf(
            ParamDef("RATE", 0.05f, 8f, 0.8f, "Hz", log = true, decimals = 2),
            ParamDef("DEPTH", 0f, 100f, 35f, "%"),
            ParamDef("MIX", 0f, 100f, 40f, "%"),
            ParamDef("WIDTH", 0f, 100f, 70f, "%"),
        )
    ),
    FLANGER(
        "flanger", "FLANGER", "JET FLANGER", "FL-6", 0xFF6B46C1.toInt(),
        listOf(
            ParamDef("RATE", 0.05f, 8f, 0.35f, "Hz", log = true, decimals = 2),
            ParamDef("DEPTH", 0f, 100f, 55f, "%"),
            ParamDef("FEEDBACK", 0f, 95f, 55f, "%"),
            ParamDef("MIX", 0f, 100f, 50f, "%"),
        )
    ),
    PHASER(
        "phaser", "PHASER", "PHASE SHIFTER", "PH-7", 0xFF0E8AA8.toInt(),
        listOf(
            ParamDef("RATE", 0.05f, 8f, 0.45f, "Hz", log = true, decimals = 2),
            ParamDef("DEPTH", 0f, 100f, 60f, "%"),
            ParamDef("FEEDBACK", 0f, 90f, 40f, "%"),
            ParamDef("MIX", 0f, 100f, 55f, "%"),
        )
    ),
    TREMOLO(
        "tremolo", "TREMOLO", "STEREO TREMOLO", "TR-8", 0xFFA87B1E.toInt(),
        listOf(
            ParamDef("RATE", 0.5f, 12f, 4.5f, "Hz", log = true, decimals = 1),
            ParamDef("DEPTH", 0f, 100f, 60f, "%"),
            ParamDef("SHAPE", 0f, 100f, 30f, "%"),
            ParamDef("MIX", 0f, 100f, 100f, "%"),
        )
    ),
    EQ(
        "eq", "EQ", "3-BAND EQ", "EQ-3", 0xFF4B5563.toInt(),
        listOf(
            ParamDef("BASS", -15f, 15f, 0f, "dB", decimals = 1),
            ParamDef("MID", -15f, 15f, 0f, "dB", decimals = 1),
            ParamDef("TREBLE", -15f, 15f, 0f, "dB", decimals = 1),
            ParamDef("LEVEL", -12f, 12f, 0f, "dB", decimals = 1),
        )
    ),
    DELAY(
        "delay", "DELAY", "ANALOG DELAY", "DL-4", 0xFFD1480C.toInt(),
        listOf(
            ParamDef("TIME", 30f, 1200f, 380f, "ms", log = true),
            ParamDef("FEEDBACK", 0f, 95f, 32f, "%"),
            ParamDef("MIX", 0f, 100f, 30f, "%"),
            ParamDef("TONE", 0f, 100f, 55f, "%"),
        )
    ),
    REVERB(
        "reverb", "REVERB", "HALL REVERB", "RV-7", 0xFF0F8A7E.toInt(),
        listOf(
            ParamDef("SIZE", 0f, 100f, 55f, "%"),
            ParamDef("DAMP", 0f, 100f, 45f, "%"),
            ParamDef("MIX", 0f, 100f, 30f, "%"),
            ParamDef("WIDTH", 0f, 100f, 80f, "%"),
        )
    ),
    CAB(
        "cab", "CAB", "SPEAKER CAB", "CB-1", 0xFF3A4452.toInt(),
        listOf(
            ParamDef("LOW", 40f, 200f, 85f, "Hz", log = true),
            ParamDef("HIGH", 2000f, 9000f, 5200f, "Hz", log = true),
            ParamDef("PRESENCE", -6f, 9f, 2f, "dB", decimals = 1),
            ParamDef("LEVEL", -12f, 12f, 0f, "dB", decimals = 1),
        )
    );

    val defaultParams: FloatArray
        get() = FloatArray(params.size) { params[it].toNorm(params[it].default) }

    companion object {
        val driveTypes = listOf(DRIVE, DIST, FUZZ)
        val modTypes = listOf(CHORUS, FLANGER, PHASER, TREMOLO)

        fun byId(id: String): EffectType = entries.firstOrNull { it.id == id } ?: GATE
    }
}

class SlotDef(val key: String, val label: String, val types: List<EffectType>)

object ChainLayout {
    val slots: List<SlotDef> = listOf(
        SlotDef("gate", "GATE", listOf(EffectType.GATE)),
        SlotDef("comp", "COMP", listOf(EffectType.COMP)),
        SlotDef("wah", "WAH", listOf(EffectType.WAH)),
        SlotDef("drive", "DRIVE", EffectType.driveTypes),
        SlotDef("mod", "MOD", EffectType.modTypes),
        SlotDef("eq", "EQ", listOf(EffectType.EQ)),
        SlotDef("delay", "DELAY", listOf(EffectType.DELAY)),
        SlotDef("reverb", "REVERB", listOf(EffectType.REVERB)),
        SlotDef("cab", "CAB", listOf(EffectType.CAB)),
    )
    const val COUNT = 9
}
