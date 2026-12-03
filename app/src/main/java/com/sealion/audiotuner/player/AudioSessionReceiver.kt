package com.sealion.audiotuner.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import com.sealion.audiotuner.dsp.SystemGlobalEqController

/**
 * 监听车机其他音乐软件（如 QQ音乐、酷狗、网易云）打开/关闭音频会话的广播，
 * 用于「全局车机挂载模式」自动跟随挂载。
 */
class AudioSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "未知车机应用"

        // 忽略自身无损播放器会话，防止与 64 位软件 DSP 双重叠加
        if (pkg == context.packageName) return

        when (action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                SystemGlobalEqController.onExternalSessionOpened(sessionId, pkg)
            }

            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                SystemGlobalEqController.onExternalSessionClosed(sessionId, pkg)
            }
        }
    }
}
