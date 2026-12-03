package com.sealion.audiotuner.dsp

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GlobalEqStatus(
    val enabled: Boolean = false,
    val useSessionZero: Boolean = true,
    val activeSessionId: Int = 0,
    val attachedPackage: String = "全局混音总线 (Session 0)",
    val dynamicsReady: Boolean = false,
    val virtualizerReady: Boolean = false,
    val loudnessReady: Boolean = false,
    val diagnosticLog: List<String> = listOf("尚未启动全局车机挂载（无损播放器模式无需开启此项）")
)

/**
 * 全局系统级音效控制器（用于辅助控制车机上其他音乐软件，如 QQ音乐 / 网易云 / 酷狗）
 * 注意：在使用本软件内置的「U盘无损播放器」时，64位软件 DSP 已 100% 生效，
 * 建议保持全局挂载关闭，避免双重均衡叠加。
 */
object SystemGlobalEqController {

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var lastSettings: DspSettings = DspSettings()
    private val logs = ArrayDeque<String>(24)

    private val _status = MutableStateFlow(GlobalEqStatus())
    val status: StateFlow<GlobalEqStatus> = _status.asStateFlow()

    @Synchronized
    fun setEnabled(enabled: Boolean, useSessionZero: Boolean, settings: DspSettings) {
        lastSettings = settings
        if (!enabled) {
            releaseAll()
            appendLog("已关闭全局车机挂载并释放系统 AudioEffect")
            _status.value = _status.value.copy(
                enabled = false,
                useSessionZero = useSessionZero,
                dynamicsReady = false,
                virtualizerReady = false,
                loudnessReady = false,
                diagnosticLog = logs.toList()
            )
            return
        }

        val targetSession = if (useSessionZero) 0 else _status.value.activeSessionId
        attachToSession(
            sessionId = targetSession,
            packageName = if (useSessionZero) "全局混音总线 (Session 0)" else _status.value.attachedPackage,
            useSessionZero = useSessionZero
        )
    }

    @Synchronized
    fun onExternalSessionOpened(sessionId: Int, packageName: String) {
        if (sessionId <= 0) return
        appendLog("检测到外部音乐会话: $packageName (Session=$sessionId)")
        val current = _status.value
        _status.value = current.copy(
            activeSessionId = sessionId,
            attachedPackage = packageName,
            diagnosticLog = logs.toList()
        )
        if (current.enabled && !current.useSessionZero) {
            attachToSession(sessionId, packageName, useSessionZero = false)
        }
    }

    @Synchronized
    fun onExternalSessionClosed(sessionId: Int, packageName: String) {
        if (sessionId <= 0) return
        appendLog("外部音乐会话已结束: $packageName (Session=$sessionId)")
        val current = _status.value
        if (current.activeSessionId == sessionId && !current.useSessionZero) {
            releaseAll()
            _status.value = current.copy(
                dynamicsReady = false,
                virtualizerReady = false,
                loudnessReady = false,
                diagnosticLog = logs.toList()
            )
        } else {
            _status.value = current.copy(diagnosticLog = logs.toList())
        }
    }

    @Synchronized
    fun applySettings(settings: DspSettings) {
        lastSettings = settings
        if (!_status.value.enabled) return

        try {
            dynamicsProcessing?.let { dp ->
                dp.setInputGainAllChannelsTo(settings.preampDb)
                val eq = DynamicsProcessing.Eq(true, true, EqBands.FREQUENCIES.size)
                for (i in EqBands.FREQUENCIES.indices) {
                    val baseGain = settings.bandGainsDb.getOrElse(i) { 0f }
                    val airBonus = if (EqBands.FREQUENCIES[i] >= 8000f) settings.clarityAirDb * 0.5f else 0f
                    val finalGain = (baseGain + airBonus).coerceIn(-12f, 12f)
                    val band = DynamicsProcessing.EqBand(true, EqBands.FREQUENCIES[i], finalGain)
                    eq.setBand(i, band)
                }
                dp.setPreEqAllChannelsTo(eq)

                val limiter = DynamicsProcessing.Limiter(
                    true,
                    settings.limiterEnabled,
                    0,
                    2.0f,
                    60.0f,
                    10.0f,
                    -1.5f,
                    0.0f
                )
                dp.setLimiterAllChannelsTo(limiter)
                dp.enabled = settings.enabled
            }
        } catch (e: Throwable) {
            appendLog("更新 DynamicsProcessing 失败: ${e.message}")
        }

        try {
            virtualizer?.let { v ->
                if (v.strengthSupported) {
                    // stereoWidth 1.0~1.8 映射到 0~1000
                    val strength = (((settings.stereoWidth - 1.0f).coerceIn(0f, 0.8f) / 0.8f) * 1000f)
                        .toInt()
                        .coerceIn(0, 1000)
                    v.setStrength(strength.toShort())
                }
                v.enabled = settings.enabled && settings.stereoWidth > 1.02f
            }
        } catch (e: Throwable) {
            appendLog("更新 Virtualizer 失败: ${e.message}")
        }

        try {
            loudnessEnhancer?.let { l ->
                val gainMb = (settings.clarityAirDb * 60f).toInt().coerceIn(0, 400)
                l.setTargetGain(gainMb)
                l.enabled = settings.enabled && gainMb > 0
            }
        } catch (e: Throwable) {
            appendLog("更新 LoudnessEnhancer 失败: ${e.message}")
        }

        _status.value = _status.value.copy(diagnosticLog = logs.toList())
    }

    private fun attachToSession(sessionId: Int, packageName: String, useSessionZero: Boolean) {
        releaseAll()

        var dpOk = false
        var virtOk = false
        var loudOk = false

        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true,
                EqBands.FREQUENCIES.size,
                false,
                0,
                false,
                0,
                true
            ).build()
            dynamicsProcessing = DynamicsProcessing(0, sessionId, config)
            dpOk = true
            appendLog("✓ DynamicsProcessing 10段均衡器已挂载 (Session=$sessionId)")
        } catch (e: Throwable) {
            appendLog("✗ DiLink 拦截了 DynamicsProcessing (Session=$sessionId): ${e.message}")
        }

        try {
            virtualizer = Virtualizer(0, sessionId)
            virtOk = true
            appendLog("✓ Virtualizer 空间宽展已挂载 (支持调节=${virtualizer?.strengthSupported})")
        } catch (e: Throwable) {
            appendLog("✗ DiLink 不支持系统 Virtualizer: ${e.message}")
        }

        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
            loudOk = true
            appendLog("✓ LoudnessEnhancer 动态补偿已挂载")
        } catch (e: Throwable) {
            appendLog("✗ LoudnessEnhancer 不可用: ${e.message}")
        }

        _status.value = GlobalEqStatus(
            enabled = dpOk || virtOk || loudOk,
            useSessionZero = useSessionZero,
            activeSessionId = sessionId,
            attachedPackage = packageName,
            dynamicsReady = dpOk,
            virtualizerReady = virtOk,
            loudnessReady = loudOk,
            diagnosticLog = logs.toList()
        )

        if (dpOk || virtOk || loudOk) {
            applySettings(lastSettings)
        }
    }

    private fun releaseAll() {
        runCatching { dynamicsProcessing?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        dynamicsProcessing = null
        virtualizer = null
        loudnessEnhancer = null
    }

    private fun appendLog(msg: String) {
        if (logs.size >= 20) logs.removeFirst()
        logs.addLast(msg)
    }
}
