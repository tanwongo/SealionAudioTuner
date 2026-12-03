package com.sealion.audiotuner.storage

import android.content.Context
import com.sealion.audiotuner.dsp.DspSettings
import com.sealion.audiotuner.dsp.EqBands
import com.sealion.audiotuner.dsp.SealionPresets

/**
 * 车机本地配置持久化（断电重启后自动记住上次调音参数与 U 盘目录）
 */
class DspPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "sealion_audio_tuner_prefs",
        Context.MODE_PRIVATE
    )

    fun loadSettings(): DspSettings {
        val defaultPreset = SealionPresets.PRESET_181_CLARITY
        val enabled = prefs.getBoolean(KEY_ENABLED, true)
        val presetId = prefs.getString(KEY_PRESET_ID, defaultPreset.id) ?: defaultPreset.id
        val gains = List(EqBands.FREQUENCIES.size) { index ->
            prefs.getFloat("${KEY_BAND_PREFIX}$index", defaultPreset.bandGainsDb[index])
        }
        val stereoWidth = prefs.getFloat(KEY_STEREO_WIDTH, defaultPreset.stereoWidth)
        val spatialDepth = prefs.getFloat(KEY_SPATIAL_DEPTH, defaultPreset.spatialDepth)
        val clarityAir = prefs.getFloat(KEY_CLARITY_AIR, defaultPreset.clarityAirDb)
        val preampDb = prefs.getFloat(KEY_PREAMP, defaultPreset.preampDb)
        val bassMono = prefs.getFloat(KEY_BASS_MONO, 120f)
        val limiter = prefs.getBoolean(KEY_LIMITER, true)
        val balance = prefs.getFloat(KEY_BALANCE, 0f)

        return DspSettings(
            enabled = enabled,
            presetId = presetId,
            bandGainsDb = gains,
            stereoWidth = stereoWidth,
            spatialDepth = spatialDepth,
            clarityAirDb = clarityAir,
            preampDb = preampDb,
            bassMonoFreqHz = bassMono,
            limiterEnabled = limiter,
            balance = balance
        )
    }

    fun saveSettings(settings: DspSettings) {
        prefs.edit().apply {
            putBoolean(KEY_ENABLED, settings.enabled)
            putString(KEY_PRESET_ID, settings.presetId)
            settings.bandGainsDb.forEachIndexed { index, gain ->
                putFloat("${KEY_BAND_PREFIX}$index", gain)
            }
            putFloat(KEY_STEREO_WIDTH, settings.stereoWidth)
            putFloat(KEY_SPATIAL_DEPTH, settings.spatialDepth)
            putFloat(KEY_CLARITY_AIR, settings.clarityAirDb)
            putFloat(KEY_PREAMP, settings.preampDb)
            putFloat(KEY_BASS_MONO, settings.bassMonoFreqHz)
            putBoolean(KEY_LIMITER, settings.limiterEnabled)
            putFloat(KEY_BALANCE, settings.balance)
            apply()
        }
    }

    fun loadTreeUri(): String? = prefs.getString(KEY_USB_TREE_URI, null)

    fun saveTreeUri(uriString: String?) {
        prefs.edit().putString(KEY_USB_TREE_URI, uriString).apply()
    }

    fun loadGlobalEqAutoBoot(): Boolean = prefs.getBoolean(KEY_GLOBAL_AUTO_BOOT, false)

    fun saveGlobalEqAutoBoot(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLOBAL_AUTO_BOOT, enabled).apply()
    }

    fun loadGlobalSessionZero(): Boolean = prefs.getBoolean(KEY_GLOBAL_SESSION_ZERO, true)

    fun saveGlobalSessionZero(useSessionZero: Boolean) {
        prefs.edit().putBoolean(KEY_GLOBAL_SESSION_ZERO, useSessionZero).apply()
    }

    companion object {
        private const val KEY_ENABLED = "dsp_enabled"
        private const val KEY_PRESET_ID = "dsp_preset_id"
        private const val KEY_BAND_PREFIX = "dsp_band_"
        private const val KEY_STEREO_WIDTH = "dsp_stereo_width"
        private const val KEY_SPATIAL_DEPTH = "dsp_spatial_depth"
        private const val KEY_CLARITY_AIR = "dsp_clarity_air"
        private const val KEY_PREAMP = "dsp_preamp"
        private const val KEY_BASS_MONO = "dsp_bass_mono"
        private const val KEY_LIMITER = "dsp_limiter"
        private const val KEY_BALANCE = "dsp_balance"
        private const val KEY_USB_TREE_URI = "usb_tree_uri"
        private const val KEY_GLOBAL_AUTO_BOOT = "global_eq_auto_boot"
        private const val KEY_GLOBAL_SESSION_ZERO = "global_eq_session_zero"
    }
}
