package com.altomedia.altomax.model

class Preset(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val slots: List<SlotConfig>,
    val factory: Boolean,
    val trimDb: Float = 0f,
)

object FactoryPresets {

    private fun slot(type: EffectType, enabled: Boolean, vararg values: Pair<String, Float>): SlotConfig {
        val params = type.defaultParams.copyOf()
        for ((label, value) in values) {
            val index = type.params.indexOfFirst { it.label == label }
            if (index >= 0) params[index] = type.params[index].toNorm(value)
        }
        return SlotConfig(type, enabled, params)
    }

    private fun preset(
        id: String,
        name: String,
        tag: String,
        description: String,
        gate: SlotConfig,
        comp: SlotConfig,
        wah: SlotConfig,
        drive: SlotConfig,
        mod: SlotConfig,
        eq: SlotConfig,
        delay: SlotConfig,
        reverb: SlotConfig,
        cab: SlotConfig,
        trimDb: Float = 0f,
    ) = Preset(
        id, name, tag, description,
        listOf(gate, comp, wah, drive, mod, eq, delay, reverb, cab),
        true,
        trimDb,
    )

    private val gateOff = slot(EffectType.GATE, false, "THRESH" to -60f)
    private val compOff = slot(EffectType.COMP, false)
    private val wahOff = slot(EffectType.WAH, false)
    private val eqFlat = slot(EffectType.EQ, true)
    private val cabOn = slot(EffectType.CAB, true)
    private val delayOff = slot(EffectType.DELAY, false)
    private val reverbOff = slot(EffectType.REVERB, false)

    val all: List<Preset> = listOf(
        preset(
            "factory-clean", "CLEAN ROOM", "CLEAN",
            "Bersih, transparan, sedikit chorus dan reverb ruangan.",
            slot(EffectType.GATE, true, "THRESH" to -56f, "DECAY" to 900f, "HOLD" to 240f, "RANGE" to -60f),
            slot(EffectType.COMP, true, "SUSTAIN" to -28f, "RATIO" to 2.5f, "ATTACK" to 12f, "LEVEL" to 3f),
            wahOff,
            slot(EffectType.DRIVE, false, "DRIVE" to 15f, "TONE" to 60f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.CHORUS, true, "RATE" to 0.5f, "DEPTH" to 25f, "MIX" to 25f, "WIDTH" to 75f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 0f, "TREBLE" to 1.5f, "LEVEL" to 0f),
            slot(EffectType.DELAY, false, "TIME" to 320f, "FEEDBACK" to 18f, "MIX" to 16f, "TONE" to 60f),
            slot(EffectType.REVERB, true, "SIZE" to 35f, "DAMP" to 55f, "MIX" to 18f, "WIDTH" to 80f),
            cabOn,
            trimDb = 12f
        ),
        preset(
            "factory-blues", "BLUES BREAKER", "BLUES",
            "Overdrive hangat ala tube amp, respons dinamis.",
            slot(EffectType.GATE, true, "THRESH" to -55f, "DECAY" to 800f, "HOLD" to 220f, "RANGE" to -60f),
            slot(EffectType.COMP, true, "SUSTAIN" to -26f, "RATIO" to 3f, "ATTACK" to 15f, "LEVEL" to 4f),
            wahOff,
            slot(EffectType.DRIVE, true, "DRIVE" to 38f, "TONE" to 55f, "LEVEL" to 55f, "BIAS" to 30f),
            slot(EffectType.CHORUS, false, "RATE" to 0.6f, "DEPTH" to 20f, "MIX" to 20f, "WIDTH" to 70f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 2.5f, "TREBLE" to 0.5f, "LEVEL" to 0f),
            slot(EffectType.DELAY, true, "TIME" to 300f, "FEEDBACK" to 22f, "MIX" to 20f, "TONE" to 55f),
            slot(EffectType.REVERB, true, "SIZE" to 30f, "DAMP" to 45f, "MIX" to 16f, "WIDTH" to 80f),
            cabOn,
            trimDb = 1f
        ),
        preset(
            "factory-crunch", "CRUNCH 80s", "ROCK",
            "Distorsi British, chorus lebar, delay tape.",
            slot(EffectType.GATE, true, "THRESH" to -53f, "DECAY" to 650f, "HOLD" to 160f, "RANGE" to -60f),
            slot(EffectType.COMP, true, "SUSTAIN" to -24f, "RATIO" to 3.5f, "ATTACK" to 8f, "LEVEL" to 3f),
            wahOff,
            slot(EffectType.DRIVE, true, "DRIVE" to 55f, "TONE" to 60f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.CHORUS, true, "RATE" to 0.7f, "DEPTH" to 30f, "MIX" to 25f, "WIDTH" to 85f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 0f, "TREBLE" to 2f, "LEVEL" to 0f),
            slot(EffectType.DELAY, true, "TIME" to 380f, "FEEDBACK" to 28f, "MIX" to 22f, "TONE" to 50f),
            slot(EffectType.REVERB, true, "SIZE" to 40f, "DAMP" to 40f, "MIX" to 15f, "WIDTH" to 80f),
            cabOn,
            trimDb = 2f
        ),
        preset(
            "factory-metal", "METAL CORE", "METAL",
            "Hi-gain rapat, mid scooped, gate agresif anti noise.",
            slot(EffectType.GATE, true, "THRESH" to -50f, "DECAY" to 500f, "HOLD" to 120f, "RANGE" to -70f),
            compOff,
            wahOff,
            slot(EffectType.DIST, true, "GAIN" to 68f, "TONE" to 55f, "LEVEL" to 45f, "PRESENCE" to 50f),
            slot(EffectType.CHORUS, false, "RATE" to 0.4f, "DEPTH" to 20f, "MIX" to 20f, "WIDTH" to 60f),
            slot(EffectType.EQ, true, "BASS" to 3f, "MID" to -4f, "TREBLE" to 3f, "LEVEL" to 0f),
            delayOff,
            slot(EffectType.REVERB, true, "SIZE" to 25f, "DAMP" to 60f, "MIX" to 10f, "WIDTH" to 60f),
            cabOn,
            trimDb = -3f
        ),
        preset(
            "factory-fuzz", "FUZZ STONER", "FUZZ",
            "Fuzz gempal, sustain panjang, sedikit delay.",
            slot(EffectType.GATE, true, "THRESH" to -52f, "DECAY" to 600f, "HOLD" to 150f, "RANGE" to -65f),
            slot(EffectType.COMP, true, "SUSTAIN" to -30f, "RATIO" to 4f, "ATTACK" to 6f, "LEVEL" to 0f),
            wahOff,
            slot(EffectType.FUZZ, true, "FUZZ" to 62f, "TONE" to 52f, "LEVEL" to 40f, "GATE" to 55f),
            slot(EffectType.CHORUS, false, "RATE" to 0.3f, "DEPTH" to 25f, "MIX" to 25f, "WIDTH" to 70f),
            slot(EffectType.EQ, true, "BASS" to 2f, "MID" to -2f, "TREBLE" to 1f, "LEVEL" to 0f),
            slot(EffectType.DELAY, true, "TIME" to 420f, "FEEDBACK" to 35f, "MIX" to 22f, "TONE" to 42f),
            slot(EffectType.REVERB, true, "SIZE" to 45f, "DAMP" to 50f, "MIX" to 20f, "WIDTH" to 80f),
            cabOn,
            trimDb = -2f
        ),
        preset(
            "factory-ambient", "AMBIENT SKY", "AMBIENT",
            "Delay panjang dan reverb luas untuk tekstur atmosferik.",
            slot(EffectType.GATE, true, "THRESH" to -56f, "DECAY" to 1000f, "HOLD" to 300f, "RANGE" to -55f),
            slot(EffectType.COMP, true, "SUSTAIN" to -30f, "RATIO" to 2f, "ATTACK" to 25f, "LEVEL" to 4f),
            wahOff,
            slot(EffectType.DRIVE, false, "DRIVE" to 10f, "TONE" to 65f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.CHORUS, true, "RATE" to 0.35f, "DEPTH" to 40f, "MIX" to 35f, "WIDTH" to 95f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 0f, "TREBLE" to 2f, "LEVEL" to 0f),
            slot(EffectType.DELAY, true, "TIME" to 520f, "FEEDBACK" to 45f, "MIX" to 32f, "TONE" to 45f),
            slot(EffectType.REVERB, true, "SIZE" to 80f, "DAMP" to 35f, "MIX" to 45f, "WIDTH" to 100f),
            cabOn,
            trimDb = 10f
        ),
        preset(
            "factory-funk", "FUNK WAH", "FUNK",
            "Auto-wah sensitif, kompresi rapat, ritmis.",
            slot(EffectType.GATE, true, "THRESH" to -54f, "DECAY" to 550f, "HOLD" to 140f, "RANGE" to -60f),
            slot(EffectType.COMP, true, "SUSTAIN" to -30f, "RATIO" to 3.5f, "ATTACK" to 5f, "LEVEL" to 5f),
            slot(EffectType.WAH, true, "SENS" to 62f, "RANGE" to 65f, "Q" to 3.2f, "MIX" to 100f),
            slot(EffectType.DRIVE, false, "DRIVE" to 20f, "TONE" to 60f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.CHORUS, false, "RATE" to 0.8f, "DEPTH" to 20f, "MIX" to 20f, "WIDTH" to 60f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 2f, "TREBLE" to 1f, "LEVEL" to 0f),
            delayOff,
            slot(EffectType.REVERB, true, "SIZE" to 20f, "DAMP" to 60f, "MIX" to 10f, "WIDTH" to 60f),
            cabOn,
            trimDb = 4f
        ),
        preset(
            "factory-lead", "LEAD SOLO", "LEAD",
            "Distorsi tebal dengan delay dan reverb untuk solo.",
            slot(EffectType.GATE, true, "THRESH" to -50f, "DECAY" to 700f, "HOLD" to 180f, "RANGE" to -65f),
            slot(EffectType.COMP, true, "SUSTAIN" to -26f, "RATIO" to 3f, "ATTACK" to 8f, "LEVEL" to 2f),
            wahOff,
            slot(EffectType.DIST, true, "GAIN" to 60f, "TONE" to 55f, "LEVEL" to 45f, "PRESENCE" to 45f),
            slot(EffectType.CHORUS, false, "RATE" to 0.4f, "DEPTH" to 20f, "MIX" to 20f, "WIDTH" to 60f),
            slot(EffectType.EQ, true, "BASS" to 0f, "MID" to 3f, "TREBLE" to 1.5f, "LEVEL" to 0f),
            slot(EffectType.DELAY, true, "TIME" to 450f, "FEEDBACK" to 38f, "MIX" to 28f, "TONE" to 55f),
            slot(EffectType.REVERB, true, "SIZE" to 45f, "DAMP" to 40f, "MIX" to 25f, "WIDTH" to 85f),
            cabOn,
            trimDb = -3f
        ),
        preset(
            "factory-acoustic", "ACOUSTIC", "AKUSTIK",
            "Untuk gitar akustik: kompresi lembut, tanpa cab sim.",
            slot(EffectType.GATE, true, "THRESH" to -56f, "DECAY" to 1000f, "HOLD" to 300f, "RANGE" to -55f),
            slot(EffectType.COMP, true, "SUSTAIN" to -30f, "RATIO" to 2.5f, "ATTACK" to 20f, "LEVEL" to 4f),
            wahOff,
            slot(EffectType.DRIVE, false, "DRIVE" to 10f, "TONE" to 60f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.CHORUS, false, "RATE" to 0.5f, "DEPTH" to 20f, "MIX" to 20f, "WIDTH" to 70f),
            slot(EffectType.EQ, true, "BASS" to 2f, "MID" to -0.5f, "TREBLE" to 2f, "LEVEL" to 0f),
            delayOff,
            slot(EffectType.REVERB, true, "SIZE" to 35f, "DAMP" to 50f, "MIX" to 20f, "WIDTH" to 80f),
            slot(EffectType.CAB, false),
            trimDb = 3f
        ),
        preset(
            "factory-surf", "SURF ROCK", "SURF",
            "Tremolo klasik dan spring reverb yang basah.",
            slot(EffectType.GATE, true, "THRESH" to -55f, "DECAY" to 850f, "HOLD" to 240f, "RANGE" to -60f),
            slot(EffectType.COMP, true, "SUSTAIN" to -30f, "RATIO" to 2.5f, "ATTACK" to 15f, "LEVEL" to 3f),
            wahOff,
            slot(EffectType.DRIVE, false, "DRIVE" to 25f, "TONE" to 62f, "LEVEL" to 50f, "BIAS" to 20f),
            slot(EffectType.TREMOLO, true, "RATE" to 4.8f, "DEPTH" to 55f, "SHAPE" to 20f, "MIX" to 100f),
            slot(EffectType.EQ, true, "BASS" to 1f, "MID" to 0f, "TREBLE" to 2.5f, "LEVEL" to 0f),
            delayOff,
            slot(EffectType.REVERB, true, "SIZE" to 65f, "DAMP" to 30f, "MIX" to 35f, "WIDTH" to 90f),
            cabOn,
            trimDb = 12f
        ),
    )

    val gateOffSlot: SlotConfig get() = gateOff
    val eqFlatSlot: SlotConfig get() = eqFlat
    val reverbOffSlot: SlotConfig get() = reverbOff
}
