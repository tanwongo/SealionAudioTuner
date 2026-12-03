package com.sealion.audiotuner.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sealion.audiotuner.dsp.DspRuntime
import com.sealion.audiotuner.dsp.SystemGlobalEqController
import com.sealion.audiotuner.storage.DspPreferences

/**
 * 车机重启后自动恢复上次保存的调音参数（如开启了全局自启则同步挂载）
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = DspPreferences(context)
        val saved = prefs.loadSettings()
        DspRuntime.updateSettings(saved)
        if (prefs.loadGlobalEqAutoBoot()) {
            SystemGlobalEqController.setEnabled(
                enabled = true,
                useSessionZero = prefs.loadGlobalSessionZero(),
                settings = saved
            )
        }
    }
}
