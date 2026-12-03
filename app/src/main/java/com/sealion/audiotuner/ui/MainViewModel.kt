package com.sealion.audiotuner.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.sealion.audiotuner.dsp.DspRuntime
import com.sealion.audiotuner.dsp.DspSettings
import com.sealion.audiotuner.dsp.DspTelemetry
import com.sealion.audiotuner.dsp.EqPreset
import com.sealion.audiotuner.dsp.GlobalEqStatus
import com.sealion.audiotuner.dsp.SealionPresets
import com.sealion.audiotuner.dsp.SystemGlobalEqController
import com.sealion.audiotuner.player.SealionPlaybackService
import com.sealion.audiotuner.storage.DspPreferences
import com.sealion.audiotuner.storage.TrackItem
import com.sealion.audiotuner.storage.UsbMusicScanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val tracks: List<TrackItem> = emptyList(),
    val selectedFolder: String = ALL_FOLDERS,
    val isScanning: Boolean = false,
    val scanSummary: String = "点击「自动扫 U 盘」或「选 U 盘文件夹」加载无损音乐",
    val currentTrack: TrackItem? = null,
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val controllerConnected: Boolean = false
) {
    companion object {
        const val ALL_FOLDERS = "全部目录"
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = DspPreferences(application)
    private var mediaController: MediaController? = null

    val dspSettings: StateFlow<DspSettings> = DspRuntime.settings
    val globalEqStatus: StateFlow<GlobalEqStatus> = SystemGlobalEqController.status

    private val _playback = MutableStateFlow(PlaybackUiState())
    val playback: StateFlow<PlaybackUiState> = _playback.asStateFlow()

    private val _telemetry = MutableStateFlow(DspTelemetry())
    val telemetry: StateFlow<DspTelemetry> = _telemetry.asStateFlow()

    private val _globalAutoBoot = MutableStateFlow(prefs.loadGlobalEqAutoBoot())
    val globalAutoBoot: StateFlow<Boolean> = _globalAutoBoot.asStateFlow()

    private val _globalSessionZero = MutableStateFlow(prefs.loadGlobalSessionZero())
    val globalSessionZero: StateFlow<Boolean> = _globalSessionZero.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playback.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentTrackFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncCurrentTrackFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playback.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playback.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }
    }

    init {
        val saved = prefs.loadSettings()
        DspRuntime.updateSettings(saved)

        connectMediaController()
        startTelemetryAndProgressLoop()

        // 优先加载上次授权过的 U 盘目录，否则尝试自动扫描
        val savedTree = prefs.loadTreeUri()
        if (!savedTree.isNullOrBlank()) {
            scanDocumentTree(Uri.parse(savedTree), persist = false)
        } else {
            scanUsbAutomatically()
        }
    }

    private fun connectMediaController() {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val sessionToken = SessionToken(
                    context,
                    ComponentName(context, SealionPlaybackService::class.java)
                )
                val controller = MediaController.Builder(context, sessionToken).buildAsync().await()
                mediaController = controller
                controller.addListener(playerListener)
                controller.repeatMode = Player.REPEAT_MODE_ALL
                _playback.update {
                    it.copy(
                        controllerConnected = true,
                        isPlaying = controller.isPlaying,
                        repeatMode = controller.repeatMode,
                        shuffleEnabled = controller.shuffleModeEnabled
                    )
                }
                syncCurrentTrackFromController()
            } catch (_: Throwable) {
                _playback.update { it.copy(controllerConnected = false) }
            }
        }
    }

    private fun startTelemetryAndProgressLoop() {
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = DspRuntime.engine.telemetry
                mediaController?.let { c ->
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration.coerceAtLeast(0L)
                    if (pos != _playback.value.positionMs || dur != _playback.value.durationMs) {
                        _playback.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                }
                delay(120L)
            }
        }
    }

    fun scanUsbAutomatically() {
        viewModelScope.launch {
            _playback.update { it.copy(isScanning = true, scanSummary = "正在扫描车机 U 盘与本地无损曲库...") }
            val result = UsbMusicScanner.scanAutomatic(getApplication())
            _playback.update {
                it.copy(
                    tracks = result.tracks,
                    selectedFolder = PlaybackUiState.ALL_FOLDERS,
                    isScanning = false,
                    scanSummary = if (result.tracks.isEmpty()) {
                        "未自动发现歌曲：如 U 盘被车机分区隔离，请点右侧「选 U 盘文件夹」手动授权"
                    } else {
                        result.sourceSummary
                    }
                )
            }
        }
    }

    fun scanDocumentTree(treeUri: Uri, persist: Boolean = true) {
        viewModelScope.launch {
            if (persist) {
                prefs.saveTreeUri(treeUri.toString())
            }
            _playback.update { it.copy(isScanning = true, scanSummary = "正在读取 U 盘无损文件夹...") }
            val result = UsbMusicScanner.scanDocumentTree(getApplication(), treeUri)
            _playback.update {
                it.copy(
                    tracks = result.tracks,
                    selectedFolder = PlaybackUiState.ALL_FOLDERS,
                    isScanning = false,
                    scanSummary = result.sourceSummary
                )
            }
        }
    }

    fun selectFolder(folder: String) {
        _playback.update { it.copy(selectedFolder = folder) }
    }

    fun playTrack(track: TrackItem, displayedList: List<TrackItem>) {
        val controller = mediaController ?: return
        val targetIndex = displayedList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val mediaItems = displayedList.map { item ->
            MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(item.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(item.title)
                        .setArtist("${item.artist} · ${item.formatTag}")
                        .setAlbumTitle(item.folderName)
                        .build()
                )
                .build()
        }
        controller.setMediaItems(mediaItems, targetIndex, 0L)
        controller.prepare()
        controller.play()
        _playback.update {
            it.copy(
                currentTrack = track,
                currentIndex = targetIndex,
                isPlaying = true
            )
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0 && _playback.value.tracks.isNotEmpty()) {
            val filtered = filteredTracks()
            if (filtered.isNotEmpty()) {
                playTrack(filtered.first(), filtered)
            }
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    fun skipNext() {
        mediaController?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        mediaController?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _playback.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
    }

    fun filteredTracks(): List<TrackItem> {
        val state = _playback.value
        return if (state.selectedFolder == PlaybackUiState.ALL_FOLDERS) {
            state.tracks
        } else {
            state.tracks.filter { it.folderName == state.selectedFolder }
        }
    }

    private fun syncCurrentTrackFromController() {
        val controller = mediaController ?: return
        val mediaId = controller.currentMediaItem?.mediaId
        val matched = _playback.value.tracks.firstOrNull { it.id == mediaId }
        _playback.update {
            it.copy(
                currentTrack = matched ?: it.currentTrack,
                currentIndex = controller.currentMediaItemIndex,
                durationMs = controller.duration.coerceAtLeast(0L),
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                isPlaying = controller.isPlaying
            )
        }
    }

    // ==================== DSP 参数调节 ====================

    private fun applyDsp(transform: (DspSettings) -> DspSettings) {
        val updated = transform(dspSettings.value)
        DspRuntime.updateSettings(updated)
        prefs.saveSettings(updated)
    }

    fun toggleDspBypass() {
        applyDsp { it.copy(enabled = !it.enabled) }
    }

    fun selectPreset(preset: EqPreset) {
        applyDsp {
            it.copy(
                enabled = true,
                presetId = preset.id,
                bandGainsDb = preset.bandGainsDb,
                stereoWidth = preset.stereoWidth,
                spatialDepth = preset.spatialDepth,
                clarityAirDb = preset.clarityAirDb,
                preampDb = preset.preampDb
            )
        }
    }

    fun updateBandGain(bandIndex: Int, gainDb: Float) {
        applyDsp { current ->
            val mutable = current.bandGainsDb.toMutableList()
            if (bandIndex in mutable.indices) {
                mutable[bandIndex] = (kotlin.math.round(gainDb * 2f) / 2f).coerceIn(-12f, 12f)
            }
            current.copy(
                presetId = SealionPresets.CUSTOM_ID,
                bandGainsDb = mutable
            )
        }
    }

    fun updateStereoWidth(width: Float) {
        applyDsp {
            it.copy(
                presetId = SealionPresets.CUSTOM_ID,
                stereoWidth = width.coerceIn(0.5f, 1.8f)
            )
        }
    }

    fun updateSpatialDepth(depth: Float) {
        applyDsp {
            it.copy(
                presetId = SealionPresets.CUSTOM_ID,
                spatialDepth = depth.coerceIn(0f, 1f)
            )
        }
    }

    fun updateClarityAir(airDb: Float) {
        applyDsp {
            it.copy(
                presetId = SealionPresets.CUSTOM_ID,
                clarityAirDb = airDb.coerceIn(0f, 6f)
            )
        }
    }

    fun updatePreamp(preampDb: Float) {
        applyDsp {
            it.copy(
                presetId = SealionPresets.CUSTOM_ID,
                preampDb = preampDb.coerceIn(-6f, 6f)
            )
        }
    }

    fun toggleLimiter(enabled: Boolean) {
        applyDsp { it.copy(limiterEnabled = enabled) }
    }

    fun updateBalance(balance: Float) {
        applyDsp { it.copy(balance = balance.coerceIn(-1f, 1f)) }
    }

    // ==================== 全局系统挂载（辅助其他车机 App） ====================

    fun setGlobalEqEnabled(enabled: Boolean) {
        SystemGlobalEqController.setEnabled(
            enabled = enabled,
            useSessionZero = _globalSessionZero.value,
            settings = dspSettings.value
        )
    }

    fun setGlobalSessionZero(useSessionZero: Boolean) {
        _globalSessionZero.value = useSessionZero
        prefs.saveGlobalSessionZero(useSessionZero)
        if (globalEqStatus.value.enabled) {
            SystemGlobalEqController.setEnabled(
                enabled = true,
                useSessionZero = useSessionZero,
                settings = dspSettings.value
            )
        }
    }

    fun setGlobalAutoBoot(enabled: Boolean) {
        _globalAutoBoot.value = enabled
        prefs.saveGlobalEqAutoBoot(enabled)
    }

    override fun onCleared() {
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
        super.onCleared()
    }
}
