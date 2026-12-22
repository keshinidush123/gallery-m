package com.example.ui.audio

import android.content.Context

enum class PlayerVisualStyle(val label: String) {
    VINYL("Vinyl Disc"),
    BARS("Equalizer Bars"),
    PULSE("Pulse Ring")
}

enum class PlayerBgStyle(val label: String) {
    GRADIENT("Gradient"),
    DARK("Midnight"),
    CLEAN("Clean")
}

enum class SeekBarStyle(val label: String) {
    SLIDER("Classic"),
    THICK("Bold Bar"),
    MINIMAL("Minimal")
}

enum class RepeatModeState {
    OFF, ALL, ONE
}

enum class EqPreset(val label: String, val bandLevels: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    BASS("Bass", listOf(0.75f, 0.55f, 0.05f, -0.1f, 0f)),
    VOCAL("Vocal", listOf(-0.2f, 0.1f, 0.55f, 0.45f, 0.15f)),
    POP("Pop", listOf(0.2f, 0.45f, 0.15f, 0.35f, 0.5f)),
    ROCK("Rock", listOf(0.6f, 0.3f, -0.15f, 0.35f, 0.65f)),
    JAZZ("Jazz", listOf(0.4f, 0.2f, -0.1f, 0.25f, 0.45f)),
    CLASSICAL("Classic", listOf(0.35f, 0.15f, 0f, 0.25f, 0.5f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f))
}

data class AudioPlayerCustomization(
    val visualStyle: PlayerVisualStyle = PlayerVisualStyle.VINYL,
    val bgStyle: PlayerBgStyle = PlayerBgStyle.GRADIENT,
    val seekBarStyle: SeekBarStyle = SeekBarStyle.SLIDER,
    val showVolumeSlider: Boolean = true,
    val showRemainingTime: Boolean = false,
    val showSpeedPitch: Boolean = true,
    val autoPlayNext: Boolean = true,
    val skipSeconds: Int = 10,
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoost: Float = 0f
)

object AudioPlayerPrefsStore {
    private const val PREFS_NAME = "om_audio_player_prefs"

    fun load(context: Context): AudioPlayerCustomization {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val visual = runCatching {
            PlayerVisualStyle.valueOf(sp.getString("visual_style", PlayerVisualStyle.VINYL.name)!!)
        }.getOrDefault(PlayerVisualStyle.VINYL)
        val bg = runCatching {
            PlayerBgStyle.valueOf(sp.getString("bg_style", PlayerBgStyle.GRADIENT.name)!!)
        }.getOrDefault(PlayerBgStyle.GRADIENT)
        val seek = runCatching {
            SeekBarStyle.valueOf(sp.getString("seek_style", SeekBarStyle.SLIDER.name)!!)
        }.getOrDefault(SeekBarStyle.SLIDER)
        val eqPreset = runCatching {
            EqPreset.valueOf(sp.getString("eq_preset", EqPreset.FLAT.name)!!)
        }.getOrDefault(EqPreset.FLAT)
        val bandStr = sp.getString("eq_bands", "0,0,0,0,0").orEmpty()
        val bands = bandStr.split(",").mapNotNull { it.toFloatOrNull() }.let {
            if (it.size == 5) it else listOf(0f, 0f, 0f, 0f, 0f)
        }
        return AudioPlayerCustomization(
            visualStyle = visual,
            bgStyle = bg,
            seekBarStyle = seek,
            showVolumeSlider = sp.getBoolean("show_vol", true),
            showRemainingTime = sp.getBoolean("show_rem", false),
            showSpeedPitch = sp.getBoolean("show_sp", true),
            autoPlayNext = sp.getBoolean("auto_next", true),
            skipSeconds = sp.getInt("skip_sec", 10).coerceIn(5, 30),
            eqPreset = eqPreset,
            eqBands = bands,
            bassBoost = sp.getFloat("bass_boost", 0f).coerceIn(0f, 1f)
        )
    }

    fun save(context: Context, c: AudioPlayerCustomization) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putString("visual_style", c.visualStyle.name)
            .putString("bg_style", c.bgStyle.name)
            .putString("seek_style", c.seekBarStyle.name)
            .putBoolean("show_vol", c.showVolumeSlider)
            .putBoolean("show_rem", c.showRemainingTime)
            .putBoolean("show_sp", c.showSpeedPitch)
            .putBoolean("auto_next", c.autoPlayNext)
            .putInt("skip_sec", c.skipSeconds)
            .putString("eq_preset", c.eqPreset.name)
            .putString("eq_bands", c.eqBands.joinToString(","))
            .putFloat("bass_boost", c.bassBoost)
            .apply()
    }

    fun loadFavourites(context: Context): Set<Long> {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getStringSet("fav_audio_ids", emptySet())
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
    }

    fun saveFavourites(context: Context, ids: Set<Long>) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putStringSet("fav_audio_ids", ids.map { it.toString() }.toSet()).apply()
    }
}
