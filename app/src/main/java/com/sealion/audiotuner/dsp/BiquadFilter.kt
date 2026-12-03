package com.sealion.audiotuner.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 64位双精度浮点 Biquad IIR 滤波器（Direct Form II Transposed）
 * 采用 Robert Bristow-Johnson Audio EQ Cookbook 标准公式，
 * 相比 Android 内置 16-bit 均衡器具有更低的量化噪声与更平滑的相位响应。
 */
class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // Direct Form II Transposed 状态变量
    private var z1 = 0.0
    private var z2 = 0.0

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    fun setBypass() {
        b0 = 1.0
        b1 = 0.0
        b2 = 0.0
        a1 = 0.0
        a2 = 0.0
    }

    fun configurePeakingEq(sampleRate: Double, frequencyHz: Double, q: Double, gainDb: Double) {
        if (kotlin.math.abs(gainDb) < 0.01) {
            setBypass()
            return
        }
        val safeFreq = frequencyHz.coerceIn(15.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val rawB0 = 1.0 + alpha * a
        val rawB1 = -2.0 * cosW0
        val rawB2 = 1.0 - alpha * a
        val rawA0 = 1.0 + alpha / a
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha / a

        applyNormalized(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    fun configureHighShelf(sampleRate: Double, frequencyHz: Double, slope: Double, gainDb: Double) {
        if (kotlin.math.abs(gainDb) < 0.01) {
            setBypass()
            return
        }
        val safeFreq = frequencyHz.coerceIn(100.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
        val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
        val rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

        applyNormalized(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    fun configureLowPass(sampleRate: Double, frequencyHz: Double, q: Double) {
        val safeFreq = frequencyHz.coerceIn(20.0, sampleRate * 0.45)
        val w0 = 2.0 * PI * safeFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val rawB0 = (1.0 - cosW0) / 2.0
        val rawB1 = 1.0 - cosW0
        val rawB2 = (1.0 - cosW0) / 2.0
        val rawA0 = 1.0 + alpha
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha

        applyNormalized(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    fun configureHighPass(sampleRate: Double, frequencyHz: Double, q: Double) {
        val safeFreq = frequencyHz.coerceIn(20.0, sampleRate * 0.45)
        val w0 = 2.0 * PI * safeFreq / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        val rawB0 = (1.0 + cosW0) / 2.0
        val rawB1 = -(1.0 + cosW0)
        val rawB2 = (1.0 + cosW0) / 2.0
        val rawA0 = 1.0 + alpha
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha

        applyNormalized(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    private fun applyNormalized(
        rawB0: Double,
        rawB1: Double,
        rawB2: Double,
        rawA0: Double,
        rawA1: Double,
        rawA2: Double
    ) {
        val invA0 = 1.0 / rawA0
        b0 = rawB0 * invA0
        b1 = rawB1 * invA0
        b2 = rawB2 * invA0
        a1 = rawA1 * invA0
        a2 = rawA2 * invA0
    }

    fun process(input: Double): Double {
        val output = b0 * input + z1
        z1 = b1 * input - a1 * output + z2
        z2 = b2 * input - a2 * output
        // 防止极小非正规浮点数引起 CPU 降速
        if (kotlin.math.abs(z1) < 1e-24) z1 = 0.0
        if (kotlin.math.abs(z2) < 1e-24) z2 = 0.0
        return output
    }
}
