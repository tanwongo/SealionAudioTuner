package com.sealion.audiotuner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.sealion.audiotuner.dsp.DspSettings
import com.sealion.audiotuner.dsp.DspTelemetry
import com.sealion.audiotuner.dsp.EqBands
import com.sealion.audiotuner.dsp.GlobalEqStatus
import com.sealion.audiotuner.dsp.SealionPresets
import com.sealion.audiotuner.storage.TrackItem
import java.util.Locale

private enum class MainTab(val title: String) {
    PLAYER_DSP("无损播放 & 调音台"),
    GLOBAL_EQ("全局挂载（其他App）"),
    CAR_GUIDE("1.8.1 原车配合指南")
}

@Composable
fun SealionAudioApp(
    viewModel: MainViewModel,
    onPickUsbFolder: () -> Unit
) {
    val dsp by viewModel.dspSettings.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val globalStatus by viewModel.globalEqStatus.collectAsState()
    val globalAutoBoot by viewModel.globalAutoBoot.collectAsState()
    val globalSessionZero by viewModel.globalSessionZero.collectAsState()

    var activeTab by remember { mutableStateOf(MainTab.PLAYER_DSP) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SealionColors.BgDeep)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        TopCockpitBar(
            activeTab = activeTab,
            onTabSelected = { activeTab = it },
            dsp = dsp,
            telemetry = telemetry,
            onToggleBypass = viewModel::toggleDspBypass
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                MainTab.PLAYER_DSP -> PlayerAndDspWorkspace(
                    viewModel = viewModel,
                    playback = playback,
                    dsp = dsp,
                    onPickUsbFolder = onPickUsbFolder
                )

                MainTab.GLOBAL_EQ -> GlobalEqPane(
                    status = globalStatus,
                    autoBoot = globalAutoBoot,
                    useSessionZero = globalSessionZero,
                    onToggleGlobal = viewModel::setGlobalEqEnabled,
                    onToggleSessionZero = viewModel::setGlobalSessionZero,
                    onToggleAutoBoot = viewModel::setGlobalAutoBoot
                )

                MainTab.CAR_GUIDE -> CarGuidePane()
            }
        }
    }
}

@Composable
private fun TopCockpitBar(
    activeTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    dsp: DspSettings,
    telemetry: DspTelemetry,
    onToggleBypass: () -> Unit
) {
    Surface(
        color = SealionColors.SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 左侧标题与采样率状态
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SealionColors.CyanSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = SealionColors.CyanPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "海狮 07EV 丹拿调音台",
                        color = SealionColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val formatLine = if (telemetry.sampleRateHz > 0) {
                        "${String.format(Locale.US, "%.1f", telemetry.sampleRateHz / 1000f)}kHz · ${telemetry.encodingLabel} · 64-bit DSP"
                    } else {
                        "DiLink 1.8.1 破闷 & 空间感专属引擎"
                    }
                    Text(
                        text = formatLine,
                        color = SealionColors.CyanPrimary,
                        fontSize = 12.sp
                    )
                }
            }

            // 中间导航 Tab
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Surface(
                        color = if (selected) SealionColors.CyanSoft else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) SealionColors.CyanPrimary else SealionColors.CardBorder
                        ),
                        modifier = Modifier.clickable { onTabSelected(tab) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    MainTab.PLAYER_DSP -> Icons.Rounded.Equalizer
                                    MainTab.GLOBAL_EQ -> Icons.Rounded.Tune
                                    MainTab.CAR_GUIDE -> Icons.Rounded.Info
                                },
                                contentDescription = null,
                                tint = if (selected) SealionColors.CyanPrimary else SealionColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.title,
                                color = if (selected) SealionColors.TextPrimary else SealionColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // 右侧电平表 + 一键 A/B 对比开关
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StereoLevelMeter(telemetry = telemetry)

                Button(
                    onClick = onToggleBypass,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dsp.enabled) SealionColors.CyanPrimary else SealionColors.AmberAccent,
                        contentColor = Color(0xFF051019)
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (dsp.enabled) "DSP 生效中 · 点此原音对比" else "原音直通 · 点此开启调音",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StereoLevelMeter(telemetry: DspTelemetry) {
    Column(
        modifier = Modifier.width(104.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("L/R 电平", color = SealionColors.TextMuted, fontSize = 10.sp)
            Text(
                text = if (telemetry.limiterEngaged) "LIMIT" else "SAFE",
                color = if (telemetry.limiterEngaged) SealionColors.RoseAlert else SealionColors.EmeraldLossless,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        MeterBar(db = telemetry.peakLeftDb)
        MeterBar(db = telemetry.peakRightDb)
    }
}

@Composable
private fun MeterBar(db: Float) {
    val norm = ((db + 54f) / 54f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF1D293D))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(norm)
                .fillMaxHeight()
                .background(
                    when {
                        norm > 0.92f -> SealionColors.RoseAlert
                        norm > 0.78f -> SealionColors.AmberAccent
                        else -> SealionColors.CyanPrimary
                    }
                )
        )
    }
}

@Composable
private fun PlayerAndDspWorkspace(
    viewModel: MainViewModel,
    playback: PlaybackUiState,
    dsp: DspSettings,
    onPickUsbFolder: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左侧 38%：U 盘无损曲库 & 播放控制
        UsbPlayerPanel(
            viewModel = viewModel,
            playback = playback,
            onPickUsbFolder = onPickUsbFolder,
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight()
        )

        // 右侧 62%：海狮 07EV 丹拿 64位 DSP 调音台
        DspConsolePanel(
            viewModel = viewModel,
            dsp = dsp,
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun UsbPlayerPanel(
    viewModel: MainViewModel,
    playback: PlaybackUiState,
    onPickUsbFolder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folders = remember(playback.tracks) {
        listOf(PlaybackUiState.ALL_FOLDERS) + playback.tracks.map { it.folderName }.distinct()
    }
    val displayedTracks = remember(playback.tracks, playback.selectedFolder) {
        if (playback.selectedFolder == PlaybackUiState.ALL_FOLDERS) {
            playback.tracks
        } else {
            playback.tracks.filter { it.folderName == playback.selectedFolder }
        }
    }

    Surface(
        color = SealionColors.SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            // 扫描与文件夹按钮栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = viewModel::scanUsbAutomatically,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SealionColors.CyanSoft,
                        contentColor = SealionColors.CyanPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (playback.isScanning) "扫描中..." else "自动扫 U 盘", fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onPickUsbFolder,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SealionColors.CyanPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = SealionColors.CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("选 U 盘文件夹", color = SealionColors.TextPrimary, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = playback.scanSummary,
                color = SealionColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // 目录筛选胶囊
            if (folders.size > 1) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    folders.forEach { folder ->
                        val selected = folder == playback.selectedFolder
                        Surface(
                            color = if (selected) SealionColors.CyanPrimary else SealionColors.CardDark,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { viewModel.selectFolder(folder) }
                        ) {
                            Text(
                                text = folder,
                                color = if (selected) Color(0xFF04131D) else SealionColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 歌曲列表
            if (displayedTracks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SealionColors.CardDark),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = SealionColors.TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "插上 U 盘后，点击上方「选 U 盘文件夹」授权您的无损音乐目录即可直接播放（支持 FLAC / WAV / MP3 / M4A / ALAC）",
                            color = SealionColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(displayedTracks, key = { it.id }) { track ->
                        val isCurrent = playback.currentTrack?.id == track.id
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            onClick = { viewModel.playTrack(track, displayedTracks) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SealionColors.CardBorder)
            Spacer(modifier = Modifier.height(8.dp))

            // 底部大触控播放控制台
            NowPlayingDock(
                playback = playback,
                onPlayPause = viewModel::togglePlayPause,
                onPrev = viewModel::skipPrevious,
                onNext = viewModel::skipNext,
                onSeek = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode
            )
        }
    }
}

@Composable
private fun TrackRow(
    track: TrackItem,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (isCurrent) SealionColors.CyanSoft else SealionColors.CardDark,
        shape = RoundedCornerShape(10.dp),
        border = if (isCurrent) BorderStroke(1.dp, SealionColors.CyanPrimary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isCurrent) Icons.Rounded.GraphicEq else Icons.Rounded.Album,
                contentDescription = null,
                tint = if (isCurrent) SealionColors.CyanPrimary else SealionColors.TextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = if (isCurrent) SealionColors.CyanPrimary else SealionColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} · ${track.folderName}",
                    color = SealionColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = if (track.isLossless) Color(0xFF0F352A) else Color(0xFF222E40),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = if (track.isLossless) "${track.formatTag} 无损" else track.formatTag,
                    color = if (track.isLossless) SealionColors.EmeraldLossless else SealionColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun NowPlayingDock(
    playback: PlaybackUiState,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playback.currentTrack?.title ?: "等待选择 U 盘无损歌曲",
                    color = SealionColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = playback.currentTrack?.let { "${it.artist} · ${it.formatTag}" }
                        ?: "方向盘上一首/下一首按键已自动接管",
                    color = SealionColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${formatTime(playback.positionMs)} / ${formatTime(playback.durationMs)}",
                color = SealionColors.CyanPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        val durationFloat = playback.durationMs.coerceAtLeast(1L).toFloat()
        val posFloat = playback.positionMs.coerceIn(0L, playback.durationMs.coerceAtLeast(1L)).toFloat()

        Slider(
            value = posFloat,
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..durationFloat,
            colors = SliderDefaults.colors(
                thumbColor = SealionColors.CyanPrimary,
                activeTrackColor = SealionColors.CyanPrimary,
                inactiveTrackColor = SealionColors.CardBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "随机播放",
                    tint = if (playback.shuffleEnabled) SealionColors.CyanPrimary else SealionColors.TextMuted
                )
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "上一首",
                    tint = SealionColors.TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(SealionColors.CyanPrimary)
                    .clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = Color(0xFF04131D),
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "下一首",
                    tint = SealionColors.TextPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "循环模式",
                    tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) {
                        SealionColors.CyanPrimary
                    } else {
                        SealionColors.TextMuted
                    }
                )
            }
        }
    }
}

@Composable
private fun DspConsolePanel(
    viewModel: MainViewModel,
    dsp: DspSettings,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SealionColors.SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 专属预设选择栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SealionPresets.ALL.forEach { preset ->
                    val selected = dsp.presetId == preset.id
                    Surface(
                        color = if (selected) SealionColors.CyanSoft else SealionColors.CardDark,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (selected) SealionColors.CyanPrimary else SealionColors.CardBorder
                        ),
                        modifier = Modifier.clickable { viewModel.selectPreset(preset) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                            Text(
                                text = preset.name,
                                color = if (selected) SealionColors.CyanPrimary else SealionColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = preset.subtitle,
                                color = SealionColors.TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. 核心「破闷 + 空间感」四维主控卡片
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MacroControlCard(
                    title = "空间声场宽度 (替代原车环绕)",
                    valueLabel = "${(dsp.stereoWidth * 100).toInt()}%",
                    accent = SealionColors.CyanPrimary,
                    value = dsp.stereoWidth,
                    range = 0.5f..1.8f,
                    onChange = viewModel::updateStereoWidth,
                    modifier = Modifier.weight(1f)
                )
                MacroControlCard(
                    title = "座舱空间纵深 (立体声场)",
                    valueLabel = "${(dsp.spatialDepth * 100).toInt()}%",
                    accent = SealionColors.EmeraldLossless,
                    value = dsp.spatialDepth,
                    range = 0f..1f,
                    onChange = viewModel::updateSpatialDepth,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MacroControlCard(
                    title = "破闷高频空气感 (释放丹拿高音)",
                    valueLabel = "+${String.format(Locale.US, "%.1f", dsp.clarityAirDb)} dB",
                    accent = SealionColors.AmberAccent,
                    value = dsp.clarityAirDb,
                    range = 0f..6f,
                    onChange = viewModel::updateClarityAir,
                    modifier = Modifier.weight(1f)
                )
                PreampAndLimiterCard(
                    preampDb = dsp.preampDb,
                    limiterEnabled = dsp.limiterEnabled,
                    onPreampChange = viewModel::updatePreamp,
                    onLimiterToggle = viewModel::toggleLimiter,
                    modifier = Modifier.weight(1f)
                )
            }

            // 3. 10 段专业垂直均衡器
            Surface(
                color = SealionColors.CardDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SealionColors.CardBorder),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "10 段 64-bit 参数均衡器（上下滑动微调 · ±12 dB）",
                            color = SealionColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ZoneLegend("250-500 闷糊削减区", SealionColors.AmberAccent)
                            ZoneLegend("4K-16K 丹拿通透区", SealionColors.CyanPrimary)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        EqBands.LABELS.forEachIndexed { index, label ->
                            val gain = dsp.bandGainsDb.getOrElse(index) { 0f }
                            val isMuffleZone = index == 3 || index == 4 // 250Hz, 500Hz
                            val isAirZone = index >= 7                  // 4K, 8K, 16K
                            VerticalEqFader(
                                label = label,
                                gainDb = gain,
                                highlightColor = when {
                                    isMuffleZone -> SealionColors.AmberAccent
                                    isAirZone -> SealionColors.CyanPrimary
                                    else -> SealionColors.EmeraldLossless
                                },
                                enabled = dsp.enabled,
                                onGainChanged = { newGain -> viewModel.updateBandGain(index, newGain) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneLegend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, color = SealionColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun MacroControlCard(
    title: String,
    valueLabel: String,
    accent: Color,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SealionColors.CardDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = SealionColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = valueLabel,
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = SealionColors.CardBorder
                ),
                modifier = Modifier.height(28.dp)
            )
        }
    }
}

@Composable
private fun PreampAndLimiterCard(
    preampDb: Float,
    limiterEnabled: Boolean,
    onPreampChange: (Float) -> Unit,
    onLimiterToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SealionColors.CardDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "前置余量 ${String.format(Locale.US, "%+.1f", preampDb)}dB",
                    color = SealionColors.TextSecondary,
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "防爆音限幅",
                        color = if (limiterEnabled) SealionColors.EmeraldLossless else SealionColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = limiterEnabled,
                        onCheckedChange = onLimiterToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF04131D),
                            checkedTrackColor = SealionColors.EmeraldLossless
                        ),
                        modifier = Modifier.height(22.dp)
                    )
                }
            }
            Slider(
                value = preampDb,
                onValueChange = onPreampChange,
                valueRange = -6f..6f,
                colors = SliderDefaults.colors(
                    thumbColor = SealionColors.TextPrimary,
                    activeTrackColor = SealionColors.TextSecondary,
                    inactiveTrackColor = SealionColors.CardBorder
                ),
                modifier = Modifier.height(28.dp)
            )
        }
    }
}

/**
 * 专业调音台风格垂直推子（支持点击定位与顺滑上下拖拽，专为大屏触控优化）
 */
@Composable
private fun VerticalEqFader(
    label: String,
    gainDb: Float,
    highlightColor: Color,
    enabled: Boolean,
    onGainChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var trackHeightPx by remember { mutableIntStateOf(1) }
    val latestOnGainChanged by rememberUpdatedState(onGainChanged)

    fun yToDb(y: Float): Float {
        val ratio = (1f - (y / trackHeightPx.coerceAtLeast(1))).coerceIn(0f, 1f)
        return EqBands.MIN_DB + ratio * (EqBands.MAX_DB - EqBands.MIN_DB)
    }

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = String.format(Locale.US, "%+.1f", gainDb),
            color = if (!enabled) {
                SealionColors.TextMuted
            } else if (kotlin.math.abs(gainDb) > 0.2f) {
                highlightColor
            } else {
                SealionColors.TextSecondary
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { trackHeightPx = it.height }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        latestOnGainChanged(yToDb(offset.y))
                    }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        latestOnGainChanged(yToDb(change.position.y))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val trackW = 8.dp.toPx()
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val zeroY = topPad + usableH / 2f

                // 0dB 基准线
                drawLine(
                    color = SealionColors.CardBorder,
                    start = Offset(4.dp.toPx(), zeroY),
                    end = Offset(size.width - 4.dp.toPx(), zeroY),
                    strokeWidth = 1.dp.toPx()
                )

                // 轨道背景
                drawRoundRect(
                    color = Color(0xFF0C1422),
                    topLeft = Offset(centerX - trackW / 2f, topPad),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                val norm = ((gainDb - EqBands.MIN_DB) / (EqBands.MAX_DB - EqBands.MIN_DB)).coerceIn(0f, 1f)
                val thumbY = topPad + (1f - norm) * usableH
                val activeColor = if (enabled) highlightColor else SealionColors.TextMuted

                // 从 0dB 到当前值的彩色增益条
                val barTop = minOf(zeroY, thumbY)
                val barHeight = kotlin.math.abs(thumbY - zeroY)
                if (barHeight > 1f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(centerX - trackW / 2f, barTop),
                        size = Size(trackW, barHeight),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }

                // 推子大圆钮
                drawCircle(
                    color = Color(0xFF070C14),
                    radius = 11.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = activeColor,
                    radius = 8.5.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = SealionColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun GlobalEqPane(
    status: GlobalEqStatus,
    autoBoot: Boolean,
    useSessionZero: Boolean,
    onToggleGlobal: (Boolean) -> Unit,
    onToggleSessionZero: (Boolean) -> Unit,
    onToggleAutoBoot: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = SealionColors.SurfaceDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SealionColors.CardBorder),
            modifier = Modifier
                .weight(0.5f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "全局系统级挂载（辅助 QQ音乐 / 网易云 / 酷狗）",
                    color = SealionColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = SealionColors.AmberSoft,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SealionColors.AmberAccent)
                ) {
                    Text(
                        text = "提示：当您使用本软件「无损播放 & 调音台」听 U 盘音乐时，内置 64 位软件 DSP 已经 100% 绕过 DiLink 限制生效，此时请保持下方全局挂载【关闭】，避免双重均衡叠加失真。",
                        color = SealionColors.AmberAccent,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                SettingToggleRow(
                    title = "开启全局车机音效挂载",
                    subtitle = "尝试通过 Android DynamicsProcessing + Virtualizer 接管其他车机音乐 App",
                    checked = status.enabled,
                    onCheckedChange = onToggleGlobal
                )

                SettingToggleRow(
                    title = "强力全局混音模式 (Session 0)",
                    subtitle = "开启=接管全局媒体总线；关闭=仅自动跟随广播会话的第三方音乐 App",
                    checked = useSessionZero,
                    onCheckedChange = onToggleSessionZero
                )

                SettingToggleRow(
                    title = "车机重启后自动恢复全局挂载",
                    subtitle = "下次上车启动 DiLink 后在后台自动应用您的调音预设",
                    checked = autoBoot,
                    onCheckedChange = onToggleAutoBoot
                )
            }
        }

        Surface(
            color = SealionColors.SurfaceDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SealionColors.CardBorder),
            modifier = Modifier
                .weight(0.5f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "DiLink 1.8.1 底层音频引擎实时诊断",
                    color = SealionColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "当前目标：${status.attachedPackage} (Session=${status.activeSessionId})",
                    color = SealionColors.CyanPrimary,
                    fontSize = 13.sp
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiagChip("DynamicsProcessing 10段EQ", status.dynamicsReady)
                    DiagChip("Virtualizer 声场", status.virtualizerReady)
                    DiagChip("Loudness 补偿", status.loudnessReady)
                }

                HorizontalDivider(color = SealionColors.CardBorder)
                Text("诊断日志：", color = SealionColors.TextSecondary, fontSize = 12.sp)

                Surface(
                    color = SealionColors.BgDeep,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(status.diagnosticLog) { log ->
                            Text(
                                text = log,
                                color = when {
                                    log.startsWith("✓") -> SealionColors.EmeraldLossless
                                    log.startsWith("✗") -> SealionColors.RoseAlert
                                    else -> SealionColors.TextSecondary
                                },
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = SealionColors.CardDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, color = SealionColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = SealionColors.TextSecondary, fontSize = 12.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF04131D),
                    checkedTrackColor = SealionColors.CyanPrimary
                )
            )
        }
    }
}

@Composable
private fun DiagChip(label: String, ok: Boolean) {
    Surface(
        color = if (ok) Color(0xFF0F352A) else Color(0xFF2B1620),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (ok) SealionColors.EmeraldLossless else SealionColors.RoseAlert)
    ) {
        Text(
            text = if (ok) "✓ $label" else "✗ $label",
            color = if (ok) SealionColors.EmeraldLossless else SealionColors.RoseAlert,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CarGuidePane() {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GuideCard(
            title = "第一步：海狮 07EV 原车声音配合（必做）",
            accent = SealionColors.CyanPrimary,
            items = listOf(
                "1. 关闭原车 1.8.1「环绕声」：1.8.1 环绕算法容易把立体声揉进中置喇叭导致发闷，请务必关闭，改由本软件的「空间声场宽度 + 座舱纵深」接管。",
                "2. 丹拿音效切回「原声」：避免原厂动感/柔和模式与本软件的 64 位参数 EQ 二次叠加造成失真。",
                "3. 原车自带高低音全部归零（0 格）：把频响整形完全交给本软件的 10 段 EQ。",
                "4. 声场焦点设为「全车」或微微靠前 1 格：配合 M/S 声场宽度 130%~145%，主驾位人声会自然浮在中控台上方，左右声场明显拉宽。"
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        GuideCard(
            title = "第二步：1.8.1 升级后功放自检与快速调音法",
            accent = SealionColors.AmberAccent,
            items = listOf(
                "1. A 柱高音喇叭自检：播放一首清脆的音乐，贴近左右 A 柱高音网罩听一下。如果升级后高音哑巴或极小，属于功放固件异常，需去 4S 店重刷功放固件。",
                "2. 功放深度休眠重置：长按车机电源键 10 秒重启只能重置车机，无法断电重启外置丹拿功放；锁车离开 20~30 分钟（不要用 App 唤醒）可让功放彻底下电重启。",
                "3. 一键 A/B 盲听对比：放一首 U 盘里的 FLAC 无损，点右上角「DSP 生效中 / 原音直通」来回切换，立刻能听出 250-500Hz 闷感消失和空间打开的差别。",
                "4. 微调秘诀：还觉得略闷就再拉低 250Hz (-1dB) 或拉高「破闷高频空气感」；觉得空间太散就把「空间声场宽度」往 125% 回调。"
            ),
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun GuideCard(
    title: String,
    accent: Color,
    items: List<String>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SealionColors.SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SealionColors.CardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speaker, contentDescription = null, tint = accent)
                Spacer(Modifier.width(8.dp))
                Text(title, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(color = SealionColors.CardBorder)
            items.forEach { text ->
                Surface(
                    color = SealionColors.CardDark,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = text,
                            color = SealionColors.TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}
