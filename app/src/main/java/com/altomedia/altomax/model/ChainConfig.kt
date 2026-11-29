package com.altomedia.altomax.model

/** One pedal in the chain. [params] are normalised 0..1 values. */
class SlotConfig(
    val type: EffectType,
    val enabled: Boolean,
    val params: FloatArray,
) {
    fun copy(enabled: Boolean = this.enabled, params: FloatArray = this.params, type: EffectType = this.type) =
        SlotConfig(type, enabled, params)

    fun value(index: Int): Float = params.getOrElse(index) { 0.5f }
}

/** Immutable snapshot handed to the audio thread once per block. */
class ChainConfig(
    val slots: List<SlotConfig>,
    val masterVolume: Float,
    val inputGainDb: Float,
    val humMode: Int,
    val humDepth: Float,
    val highPassOn: Boolean,
    val limiterOn: Boolean,
    val gateMasterOn: Boolean,
    val presetTrimDb: Float = 0f,
) {
    companion object {
        const val HUM_OFF = 0
        const val HUM_50 = 1
        const val HUM_60 = 2
        const val HUM_AUTO = 3

        fun default(): ChainConfig = ChainConfig(
            slots = ChainLayout.slots.map { def ->
                val type = def.types.first()
                SlotConfig(type, type == EffectType.GATE, type.defaultParams)
            },
            masterVolume = 0.85f,
            inputGainDb = 10f,
            humMode = HUM_50,
            humDepth = 1f,
            highPassOn = true,
            limiterOn = true,
            gateMasterOn = true,
            presetTrimDb = 0f,
        )
    }
}
