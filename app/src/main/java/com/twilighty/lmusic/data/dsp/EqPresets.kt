package com.twilighty.lmusic.data.dsp

/** The presets that ship with the app. Gains are for the 10-band layout: 31, 63, 125, 250, 500, 1k, 2k, 4k, 8k, 16k. */
object EqPresets {
    val builtIn: List<EqPreset> = listOf(
        preset(EqLimits.PRESET_FLAT, "Flat", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        preset("bass_boost", "Bass boost", 5f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
        preset("bass_reducer", "Bass reducer", -5f, -5f, -4f, -2f, 0f, 0f, 0f, 0f, 0f, 0f),
        preset("treble_boost", "Treble boost", 0f, 0f, 0f, 0f, 0f, 0f, 1f, 3f, 4f, 5f),
        preset("treble_reducer", "Treble reducer", 0f, 0f, 0f, 0f, 0f, 0f, -1f, -3f, -4f, -5f),
        preset("vocal", "Vocal", -2f, -2f, -1f, 0f, 2f, 3f, 3f, 2f, 1f, 0f),
        preset("rock", "Rock", 4f, 3f, 2f, 0f, -1f, -1f, 1f, 2f, 3f, 4f),
        preset("pop", "Pop", -1f, 0f, 1f, 2f, 3f, 3f, 2f, 1f, 0f, -1f),
        preset("jazz", "Jazz", 3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
        preset("classical", "Classical", 3f, 2f, 1f, 0f, 0f, 0f, 0f, 1f, 2f, 3f),
        preset("electronic", "Electronic", 4f, 4f, 2f, 0f, -2f, 1f, 0f, 1f, 3f, 4f),
        preset("hip_hop", "Hip-hop", 5f, 4f, 2f, 2f, -1f, -1f, 1f, 0f, 1f, 2f),
        preset("acoustic", "Acoustic", 3f, 3f, 2f, 1f, 1f, 1f, 2f, 2f, 2f, 1f),
        preset("rnb", "R&B", 3f, 5f, 4f, 1f, -2f, -1f, 1f, 1f, 2f, 3f),
        preset("dance", "Dance", 4f, 5f, 3f, 0f, 0f, -1f, 1f, 2f, 3f, 2f),
        preset("metal", "Metal", 4f, 3f, 0f, -2f, -3f, 0f, 2f, 4f, 4f, 3f),
        preset("loudness", "Loudness", 5f, 4f, 2f, 0f, -1f, -1f, 0f, 1f, 3f, 4f),
        preset("small_speakers", "Small speakers", -6f, -2f, 2f, 3f, 1f, 0f, 0f, 1f, 2f, 1f),
        preset("late_night", "Late night", -3f, -2f, 0f, 1f, 2f, 2f, 2f, 1f, 0f, -1f),
        preset("podcast", "Spoken word", -6f, -4f, -2f, 0f, 1f, 2f, 3f, 3f, 1f, -2f),
    )

    /** Built-in presets are looked up first, so a user preset can never hide one. */
    fun find(id: String?, userPresets: List<EqPreset> = emptyList()): EqPreset? {
        if (id == null) return null
        return builtIn.firstOrNull { it.id == id } ?: userPresets.firstOrNull { it.id == id }
    }

    private fun preset(id: String, name: String, vararg gains: Float) = EqPreset(
        id = id,
        name = name,
        builtIn = true,
        graphicLayout = GraphicLayout.BANDS_10,
        graphicGains = gains.toList(),
    )
}
