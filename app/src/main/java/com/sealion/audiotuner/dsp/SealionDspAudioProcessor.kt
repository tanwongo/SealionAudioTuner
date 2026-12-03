package com.sealion.audiotuner.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max

/**
 * Media3 ExoPlayer 自定义音频处理器
 * 直接在 PCM 解码层接入 64位浮点 SealionDspEngine，
 * 支持 16-bit / 24-bit / 32-bit / Float 无损音频（FLAC、WAV、ALAC 等），
 * 100% 绕过比亚迪 DiLink 1.8.1 对第三方 AudioEffect HAL 的限制。
 */
@OptIn(UnstableApi::class)
class SealionDspAudioProcessor(
    private val engine: SealionDspEngine
) : BaseAudioProcessor() {

    private val stereoScratch = DoubleArray(2)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supportedEncoding = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> true
            else -> false
        }

        if (!supportedEncoding || inputAudioFormat.channelCount !in 1..2) {
            return AudioFormat.NOT_SET
        }

        val encName = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> "16-bit PCM"
            C.ENCODING_PCM_24BIT -> "24-bit Hi-Res PCM"
            C.ENCODING_PCM_32BIT -> "32-bit PCM"
            C.ENCODING_PCM_FLOAT -> "32-bit Float PCM"
            else -> "PCM"
        }

        engine.configure(
            sampleRateHz = inputAudioFormat.sampleRate,
            channelCount = inputAudioFormat.channelCount,
            encodingLabel = encName
        )
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        engine.syncIfNeeded()
        val outputBuffer = replaceOutputBuffer(remaining)

        val channels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding

        var peakL = 0.0
        var peakR = 0.0
        var limiterTriggered = false

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = channels * 2
                val frames = remaining / frameBytes
                for (i in 0 until frames) {
                    if (channels == 2) {
                        val l = inputBuffer.short.toDouble() / 32768.0
                        val r = inputBuffer.short.toDouble() / 32768.0
                        if (engine.processStereoSample(l, r, stereoScratch)) {
                            limiterTriggered = true
                        }
                        val outL = stereoScratch[0]
                        val outR = stereoScratch[1]
                        peakL = max(peakL, abs(outL))
                        peakR = max(peakR, abs(outR))
                        outputBuffer.putShort(doubleToPcm16(outL))
                        outputBuffer.putShort(doubleToPcm16(outR))
                    } else {
                        val m = inputBuffer.short.toDouble() / 32768.0
                        val outM = engine.processMonoSample(m)
                        peakL = max(peakL, abs(outM))
                        peakR = peakL
                        outputBuffer.putShort(doubleToPcm16(outM))
                    }
                }
            }

            C.ENCODING_PCM_24BIT -> {
                val frameBytes = channels * 3
                val frames = remaining / frameBytes
                for (i in 0 until frames) {
                    if (channels == 2) {
                        val l = readPcm24(inputBuffer)
                        val r = readPcm24(inputBuffer)
                        if (engine.processStereoSample(l, r, stereoScratch)) {
                            limiterTriggered = true
                        }
                        val outL = stereoScratch[0]
                        val outR = stereoScratch[1]
                        peakL = max(peakL, abs(outL))
                        peakR = max(peakR, abs(outR))
                        writePcm24(outputBuffer, outL)
                        writePcm24(outputBuffer, outR)
                    } else {
                        val m = readPcm24(inputBuffer)
                        val outM = engine.processMonoSample(m)
                        peakL = max(peakL, abs(outM))
                        peakR = peakL
                        writePcm24(outputBuffer, outM)
                    }
                }
            }

            C.ENCODING_PCM_32BIT -> {
                val frameBytes = channels * 4
                val frames = remaining / frameBytes
                for (i in 0 until frames) {
                    if (channels == 2) {
                        val l = inputBuffer.int.toDouble() / 2147483648.0
                        val r = inputBuffer.int.toDouble() / 2147483648.0
                        if (engine.processStereoSample(l, r, stereoScratch)) {
                            limiterTriggered = true
                        }
                        val outL = stereoScratch[0]
                        val outR = stereoScratch[1]
                        peakL = max(peakL, abs(outL))
                        peakR = max(peakR, abs(outR))
                        outputBuffer.putInt(doubleToPcm32(outL))
                        outputBuffer.putInt(doubleToPcm32(outR))
                    } else {
                        val m = inputBuffer.int.toDouble() / 2147483648.0
                        val outM = engine.processMonoSample(m)
                        peakL = max(peakL, abs(outM))
                        peakR = peakL
                        outputBuffer.putInt(doubleToPcm32(outM))
                    }
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = channels * 4
                val frames = remaining / frameBytes
                for (i in 0 until frames) {
                    if (channels == 2) {
                        val l = inputBuffer.float.toDouble()
                        val r = inputBuffer.float.toDouble()
                        if (engine.processStereoSample(l, r, stereoScratch)) {
                            limiterTriggered = true
                        }
                        val outL = stereoScratch[0]
                        val outR = stereoScratch[1]
                        peakL = max(peakL, abs(outL))
                        peakR = max(peakR, abs(outR))
                        outputBuffer.putFloat(outL.toFloat())
                        outputBuffer.putFloat(outR.toFloat())
                    } else {
                        val m = inputBuffer.float.toDouble()
                        val outM = engine.processMonoSample(m)
                        peakL = max(peakL, abs(outM))
                        peakR = peakL
                        outputBuffer.putFloat(outM.toFloat())
                    }
                }
            }
        }

        // 若存在不足一帧的尾部字节直接透传
        if (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer)
        }

        engine.updateTelemetry(peakL, peakR, limiterTriggered)
        outputBuffer.flip()
    }

    override fun onFlush() {
        engine.resetStates()
    }

    override fun onReset() {
        engine.resetStates()
    }

    private fun doubleToPcm16(value: Double): Short {
        val scaled = (value.coerceIn(-1.0, 1.0) * 32767.0).toInt()
        return scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    private fun doubleToPcm32(value: Double): Int {
        val scaled = (value.coerceIn(-1.0, 1.0) * 2147483647.0).toLong()
        return scaled.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    private fun readPcm24(buf: ByteBuffer): Double {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() // 最高字节带符号位
        val sample = b0 or (b1 shl 8) or (b2 shl 16)
        return sample.toDouble() / 8388608.0
    }

    private fun writePcm24(buf: ByteBuffer, value: Double) {
        val clamped = (value.coerceIn(-1.0, 1.0) * 8388607.0).toInt().coerceIn(-8388608, 8388607)
        buf.put((clamped and 0xFF).toByte())
        buf.put(((clamped shr 8) and 0xFF).toByte())
        buf.put(((clamped shr 16) and 0xFF).toByte())
    }
}
