package com.sealion.audiotuner.dsp

/**
 * 10 段标准音频均衡频点（Hz）
 * 特别标注：
 * - 250Hz / 500Hz：海狮 07EV 1.8.1 发闷/浑浊高发区
 * - 4kHz / 8kHz / 16kHz：丹拿 A 柱高音通透度与空气感核心区
 */
object EqBands {
    val FREQUENCIES = floatArrayOf(
        31f, 62f, 125f, 250f, 500f,
        1000f, 2000f, 4000f, 8000f, 16000f
    )

    val LABELS = listOf(
        "31", "62", "125", "250", "500",
        "1K", "2K", "4K", "8K", "16K"
    )

    const val MIN_DB = -12f
    const val MAX_DB = 12f
}

data class DspSettings(
    val enabled: Boolean = true,
    val presetId: String = SealionPresets.PRESET_181_CLARITY.id,
    val bandGainsDb: List<Float> = SealionPresets.PRESET_181_CLARITY.bandGainsDb,
    /**
     * M/S 空间声场宽度：1.0 = 原声，1.25 ~ 1.55 = 宽阔自然声场（用于替代 1.8.1 糟糕的原车环绕）
     */
    val stereoWidth: Float = SealionPresets.PRESET_181_CLARITY.stereoWidth,
    /**
     * 空间空气纵深（高频早期反射微调 0.0 ~ 1.0）：增加车厢空间感且不糊人声
     */
    val spatialDepth: Float = SealionPresets.PRESET_181_CLARITY.spatialDepth,
    /**
     * 破闷空气感（6.5kHz 高频平滑搁架增益，0.0 ~ 6.0 dB）
     */
    val clarityAirDb: Float = SealionPresets.PRESET_181_CLARITY.clarityAirDb,
    /**
     * 前置增益（-6.0 ~ +6.0 dB），建议略微留余量防削波
     */
    val preampDb: Float = SealionPresets.PRESET_181_CLARITY.preampDb,
    /**
     * 低频单声道分频点（Hz）：低于此频率的低音保持居中紧致，不因拉宽声场导致门板低音发散
     */
    val bassMonoFreqHz: Float = 120f,
    /**
     * 软膝防破音限幅器：强烈建议常开
     */
    val limiterEnabled: Boolean = true,
    /**
     * 左右平衡（-1.0 全左 ~ 0.0 居中 ~ +1.0 全右）
     */
    val balance: Float = 0f
)

data class EqPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val bandGainsDb: List<Float>,
    val stereoWidth: Float,
    val spatialDepth: Float,
    val clarityAirDb: Float,
    val preampDb: Float
)

/**
 * 专为 比亚迪海狮 07EV 2024款长续航（12喇叭丹拿）+ DiLink 1.8.1 调校的预设方案
 */
object SealionPresets {

    /**
     * 主打救场预设：专门对治 1.8.1 升级后的「发闷 + 环绕塌陷」
     * 原理：削减 250/500Hz 车门箱体闷糊感，抬升 4k-16kHz 释放丹拿高音，
     * 开启 132% 低频保护型 M/S 声场宽展 + 轻度空间纵深，替代原车环绕。
     */
    val PRESET_181_CLARITY = EqPreset(
        id = "sealion_181_clarity",
        name = "1.8.1 破闷通透",
        subtitle = "推荐 · 去闷糊 + 释放丹拿高音 + 自然空间感",
        bandGainsDb = listOf(1.5f, 2.0f, 0.5f, -3.0f, -1.8f, 0.2f, 1.2f, 2.0f, 3.2f, 3.8f),
        stereoWidth = 1.32f,
        spatialDepth = 0.28f,
        clarityAirDb = 1.5f,
        preampDb = -1.5f
    )

    /**
     * 极宽音乐厅声场：针对觉得“关掉原车环绕后不够宽、开环绕又很糊”的场景
     */
    val PRESET_WIDE_STAGE = EqPreset(
        id = "sealion_wide_stage",
        name = "丹拿宽阔空间",
        subtitle = "强横向声场 + 立体纵深 · 完美替代原车环绕",
        bandGainsDb = listOf(1.0f, 1.5f, 0.0f, -2.5f, -1.5f, 0.5f, 1.5f, 2.2f, 3.0f, 3.5f),
        stereoWidth = 1.48f,
        spatialDepth = 0.45f,
        clarityAirDb = 1.8f,
        preampDb = -2.0f
    )

    /**
     * 清澈人声 Hi-Fi：流行/民谣/女声，人声结像清晰靠前，不发闷
     */
    val PRESET_VOCAL_HIFI = EqPreset(
        id = "sealion_vocal_hifi",
        name = "清澈人声 Hi-Fi",
        subtitle = "突出中高频结像 · 流行民谣人声利器",
        bandGainsDb = listOf(0.5f, 1.0f, -0.5f, -3.2f, -1.0f, 1.2f, 2.2f, 2.5f, 2.6f, 2.5f),
        stereoWidth = 1.22f,
        spatialDepth = 0.18f,
        clarityAirDb = 1.2f,
        preampDb = -1.5f
    )

    /**
     * 扎实低频动感：适合电音/摇滚/说唱，保留 62Hz 弹性同时保持高频通透
     */
    val PRESET_DEEP_BASS = EqPreset(
        id = "sealion_deep_bass",
        name = "深沉弹性低频",
        subtitle = "下潜有力不轰头 · 兼顾高频清晰度",
        bandGainsDb = listOf(3.0f, 3.8f, 1.2f, -2.8f, -1.8f, 0.0f, 1.0f, 1.8f, 2.8f, 3.2f),
        stereoWidth = 1.28f,
        spatialDepth = 0.22f,
        clarityAirDb = 1.0f,
        preampDb = -2.5f
    )

    /**
     * 平直参考：所有 EQ 归零，仅保留轻微声场，方便做基准微调
     */
    val PRESET_FLAT = EqPreset(
        id = "sealion_flat",
        name = "平直归零",
        subtitle = "所有频段 0dB · 基准对比或从零自调",
        bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        stereoWidth = 1.0f,
        spatialDepth = 0.0f,
        clarityAirDb = 0.0f,
        preampDb = 0.0f
    )

    val ALL: List<EqPreset> = listOf(
        PRESET_181_CLARITY,
        PRESET_WIDE_STAGE,
        PRESET_VOCAL_HIFI,
        PRESET_DEEP_BASS,
        PRESET_FLAT
    )

    const val CUSTOM_ID = "custom"

    fun findById(id: String): EqPreset? = ALL.firstOrNull { it.id == id }
}

data class DspTelemetry(
    val peakLeftDb: Float = -60f,
    val peakRightDb: Float = -60f,
    val limiterEngaged: Boolean = false,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val encodingLabel: String = "待机"
)
