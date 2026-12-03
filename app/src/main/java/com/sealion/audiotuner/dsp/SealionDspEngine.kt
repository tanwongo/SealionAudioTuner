package com.sealion.audiotuner.dsp

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

/**
 * 海狮 07EV 专属 64位浮点软件 DSP 引擎
 *
 * 完整信号链：
 * 1. 前置增益 (Preamp)
 * 2. 10 段 Biquad 参数均衡器 (31Hz ~ 16kHz)
 * 3. 高频空气感破闷搁架 (6.5kHz High-Shelf)
 * 4. 低频保护型 M/S 声场宽展（Linkwitz-Riley Q=0.5 零幅度纹波分频，120Hz 以下保持居中紧致，中高频展开横向声场）
 * 5. 微妙早期反射空间纵深（仅作用于 >450Hz 侧声道，替代 1.8.1 发糊的原车环绕）
 * 6. 左右平衡 + 软膝母带限幅器（防止削波破音）
 *
 * 线程安全设计：UI 线程只更新不可变 DspSettings 与原子版本号，音频线程无锁检查并刷新系数。
 */
class SealionDspEngine {

    @Volatile
    private var targetSettings: DspSettings = DspSettings()
    private val settingsVersion = AtomicInteger(1)
    private var appliedVersion = 0

    private var sampleRate: Double = 48000.0

    // 左右声道 10 段 EQ
    private val leftEq = Array(EqBands.FREQUENCIES.size) { BiquadFilter() }
    private val rightEq = Array(EqBands.FREQUENCIES.size) { BiquadFilter() }

    // 破闷空气感搁架
    private val leftAirShelf = BiquadFilter()
    private val rightAirShelf = BiquadFilter()

    // 低频保护分频（Q = 0.5 时 LP - HP 为严格全通滤波器，幅度响应 0.000 dB 纹波）
    private val lowPassL = BiquadFilter()
    private val lowPassR = BiquadFilter()
    private val highPassL = BiquadFilter()
    private val highPassR = BiquadFilter()

    // 空间纵深早期反射（高通 >450Hz 侧声道双延迟线，营造自然座舱空间感）
    private val spaceHp = BiquadFilter()
    private var delayBufferA = DoubleArray(2048)
    private var delayBufferB = DoubleArray(2048)
    private var delayIndexA = 0
    private var delayIndexB = 0
    private var delaySamplesA = 540  // ~11.2ms @ 48kHz
    private var delaySamplesB = 820  // ~17.1ms @ 48kHz

    // 缓存的当前音频线程参数
    private var activeEnabled = true
    private var preampLinear = 1.0
    private var stereoWidth = 1.32
    private var spatialDepth = 0.28
    private var limiterEnabled = true
    private var leftBalanceGain = 1.0
    private var rightBalanceGain = 1.0

    // 供 UI 显示的实时电平遥测
    @Volatile
    var telemetry: DspTelemetry = DspTelemetry()
        private set

    fun updateSettings(newSettings: DspSettings) {
        targetSettings = newSettings
        settingsVersion.incrementAndGet()
    }

    fun getCurrentSettings(): DspSettings = targetSettings

    fun configure(sampleRateHz: Int, channelCount: Int, encodingLabel: String) {
        this.sampleRate = sampleRateHz.coerceAtLeast(8000).toDouble()
        delaySamplesA = (this.sampleRate * 0.0113).toInt().coerceIn(64, 4095)
        delaySamplesB = (this.sampleRate * 0.0179).toInt().coerceIn(64, 4095)
        val neededSize = max(delaySamplesA, delaySamplesB) + 64
        if (delayBufferA.size < neededSize) {
            delayBufferA = DoubleArray(neededSize)
            delayBufferB = DoubleArray(neededSize)
        }
        resetStates()
        appliedVersion = -1
        syncIfNeeded()
        telemetry = telemetry.copy(
            sampleRateHz = sampleRateHz,
            channelCount = channelCount,
            encodingLabel = encodingLabel
        )
    }

    fun resetStates() {
        leftEq.forEach { it.reset() }
        rightEq.forEach { it.reset() }
        leftAirShelf.reset()
        rightAirShelf.reset()
        lowPassL.reset()
        lowPassR.reset()
        highPassL.reset()
        highPassR.reset()
        spaceHp.reset()
        delayBufferA.fill(0.0)
        delayBufferB.fill(0.0)
        delayIndexA = 0
        delayIndexB = 0
    }

    fun syncIfNeeded() {
        val currentVersion = settingsVersion.get()
        if (appliedVersion == currentVersion) return
        val s = targetSettings
        appliedVersion = currentVersion

        activeEnabled = s.enabled
        preampLinear = dbToLinear(s.preampDb.toDouble())
        stereoWidth = s.stereoWidth.toDouble().coerceIn(0.5, 1.8)
        spatialDepth = s.spatialDepth.toDouble().coerceIn(0.0, 1.0)
        limiterEnabled = s.limiterEnabled

        val bal = s.balance.toDouble().coerceIn(-1.0, 1.0)
        leftBalanceGain = if (bal > 0.0) 1.0 - bal else 1.0
        rightBalanceGain = if (bal < 0.0) 1.0 + bal else 1.0

        val gains = s.bandGainsDb
        for (i in EqBands.FREQUENCIES.indices) {
            val freq = EqBands.FREQUENCIES[i].toDouble()
            val gain = gains.getOrElse(i) { 0f }.toDouble().coerceIn(-12.0, 12.0)
            leftEq[i].configurePeakingEq(sampleRate, freq, 1.414, gain)
            rightEq[i].configurePeakingEq(sampleRate, freq, 1.414, gain)
        }

        // 6.5kHz 高频空气感破闷搁架
        leftAirShelf.configureHighShelf(sampleRate, 6500.0, 0.72, s.clarityAirDb.toDouble().coerceIn(0.0, 6.0))
        rightAirShelf.configureHighShelf(sampleRate, 6500.0, 0.72, s.clarityAirDb.toDouble().coerceIn(0.0, 6.0))

        // 120Hz 低频保护分频（Q = 0.5 -> LP - HP 为精准全通）
        val crossHz = s.bassMonoFreqHz.toDouble().coerceIn(70.0, 200.0)
        lowPassL.configureLowPass(sampleRate, crossHz, 0.5)
        lowPassR.configureLowPass(sampleRate, crossHz, 0.5)
        highPassL.configureHighPass(sampleRate, crossHz, 0.5)
        highPassR.configureHighPass(sampleRate, crossHz, 0.5)

        // 空间纵深通道高通（仅对 450Hz 以上做微弱空间反射，保证低频与男声绝对干净）
        spaceHp.configureHighPass(sampleRate, 450.0, 0.707)
    }

    /**
     * 处理单个立体声采样帧，结果写入 outPair[0] (左) 和 outPair[1] (右)
     */
    fun processStereoSample(inL: Double, inR: Double, outPair: DoubleArray): Boolean {
        if (!activeEnabled) {
            outPair[0] = inL
            outPair[1] = inR
            return false
        }

        var l = inL * preampLinear
        var r = inR * preampLinear

        // 1. 10 段 Biquad EQ
        for (i in leftEq.indices) {
            l = leftEq[i].process(l)
            r = rightEq[i].process(r)
        }

        // 2. 高频空气感破闷搁架
        l = leftAirShelf.process(l)
        r = rightAirShelf.process(r)

        // 3. 低频保护型 M/S 声场宽展 + 空间纵深
        if (abs(stereoWidth - 1.0) > 0.005 || spatialDepth > 0.005) {
            val lowL = lowPassL.process(l)
            val lowR = lowPassR.process(r)
            // 注意负号：Q=0.5 时 LP - HP 为精准全通滤波器（幅度误差 0dB）
            val highL = -highPassL.process(l)
            val highR = -highPassR.process(r)

            val mid = (highL + highR) * 0.5
            val side = (highL - highR) * 0.5

            // 轻微能量补偿，避免调宽声场时感觉音量突增或中间人声变远
            val midComp = 1.0 / (1.0 + (stereoWidth - 1.0).coerceAtLeast(0.0) * 0.14)
            val wideSide = side * stereoWidth

            var outHighL = mid * midComp + wideSide
            var outHighR = mid * midComp - wideSide

            if (spatialDepth > 0.005) {
                val filteredSide = spaceHp.process(side)
                val tapA = delayBufferA[delayIndexA]
                val tapB = delayBufferB[delayIndexB]

                delayBufferA[delayIndexA] = filteredSide + tapB * 0.18
                delayBufferB[delayIndexB] = (mid * 0.25 - filteredSide * 0.75) + tapA * 0.15

                delayIndexA++
                if (delayIndexA >= delaySamplesA) delayIndexA = 0
                delayIndexB++
                if (delayIndexB >= delaySamplesB) delayIndexB = 0

                // 轻度反相空间反射，营造宽广音乐厅空间感且不糊中置
                val wet = spatialDepth * 0.24
                outHighL += (tapA - tapB * 0.6) * wet
                outHighR += (tapB - tapA * 0.6) * wet
            }

            // 低频轻度收紧居中，确保车门双低音单元扎实有力
            val lowMid = (lowL + lowR) * 0.5
            val lowSide = (lowL - lowR) * 0.5 * 0.75
            l = (lowMid + lowSide) + outHighL
            r = (lowMid - lowSide) + outHighR
        }

        // 4. 左右平衡
        l *= leftBalanceGain
        r *= rightBalanceGain

        // 5. 软膝防破音母带限幅器（阈值 -1.5dBFS，上限 -0.25dBFS）
        var limited = false
        if (limiterEnabled) {
            val limL = softLimit(l)
            val limR = softLimit(r)
            if (abs(limL - l) > 1e-4 || abs(limR - r) > 1e-4) {
                limited = true
            }
            l = limL
            r = limR
        } else {
            l = l.coerceIn(-1.0, 1.0)
            r = r.coerceIn(-1.0, 1.0)
        }

        outPair[0] = l
        outPair[1] = r
        return limited
    }

    /**
     * 处理单声道样本（兜底支持）
     */
    fun processMonoSample(sample: Double): Double {
        if (!activeEnabled) return sample
        var v = sample * preampLinear
        for (i in leftEq.indices) {
            v = leftEq[i].process(v)
        }
        v = leftAirShelf.process(v)
        return if (limiterEnabled) softLimit(v) else v.coerceIn(-1.0, 1.0)
    }

    fun updateTelemetry(maxPeakL: Double, maxPeakR: Double, limiterEngaged: Boolean) {
        val dbL = linearToDb(maxPeakL).toFloat().coerceIn(-60f, 0f)
        val dbR = linearToDb(maxPeakR).toFloat().coerceIn(-60f, 0f)
        telemetry = telemetry.copy(
            peakLeftDb = dbL,
            peakRightDb = dbR,
            limiterEngaged = limiterEngaged
        )
    }

    private fun softLimit(x: Double): Double {
        val threshold = 0.84 // 约 -1.5 dBFS
        val ceiling = 0.97   // 约 -0.26 dBFS
        val absX = abs(x)
        if (absX <= threshold) return x
        val excess = (absX - threshold) / (ceiling - threshold)
        val shaped = threshold + (ceiling - threshold) * tanh(excess)
        return if (x >= 0.0) shaped else -shaped
    }

    companion object {
        private fun dbToLinear(db: Double): Double = 10.0.pow(db / 20.0)

        private fun linearToDb(linear: Double): Double {
            if (linear <= 1e-6) return -60.0
            return 20.0 * ln(linear) / ln(10.0)
        }
    }
}
