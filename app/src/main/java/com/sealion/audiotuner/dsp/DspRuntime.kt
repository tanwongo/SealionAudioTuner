package com.sealion.audiotuner.dsp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 进程内共享的 DSP 运行时单例：
 * 让车机 UI 滑块拖动时能以毫秒级零延迟直接刷新 ExoPlayer 音频管线中的 64 位 DSP 系数。
 */
object DspRuntime {
    val engine = SealionDspEngine()

    private val _settings = MutableStateFlow(DspSettings())
    val settings: StateFlow<DspSettings> = _settings.asStateFlow()

    fun updateSettings(newSettings: DspSettings) {
        _settings.value = newSettings
        engine.updateSettings(newSettings)
        SystemGlobalEqController.applySettings(newSettings)
    }
}
