package com.sealion.audiotuner.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sealion.audiotuner.dsp.DspRuntime
import com.sealion.audiotuner.dsp.SealionDspAudioProcessor
import com.sealion.audiotuner.storage.DspPreferences

/**
 * 自定义 RenderersFactory：将 64位浮点 SealionDspAudioProcessor 直接注入 ExoPlayer 音频管线
 */
@OptIn(UnstableApi::class)
class SealionRenderersFactory(context: Context) : DefaultRenderersFactory(context) {

    private val dspProcessor = SealionDspAudioProcessor(DspRuntime.engine)

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean
    ): AudioSink {
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf<AudioProcessor>(dspProcessor))
            .build()
    }
}

/**
 * Media3 后台无损播放服务：
 * - 自动接管比亚迪海狮 07EV 方向盘「上一首 / 下一首 / 播放暂停」物理按键
 * - 切到导航界面时后台持续稳定输出高解析无损调音音频
 */
class SealionPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // 恢复车机上次保存的调音参数
        val saved = DspPreferences(this).loadSettings()
        DspRuntime.updateSettings(saved)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = SealionRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
