package com.example.ui.audio

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AudioTrack
import com.example.ui.components.Formatters
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingPlayerSheet(
    track: AudioTrack,
    isPlaying: Boolean,
    isFavourite: Boolean,
    positionMs: Long,
    durationMs: Long,
    volume: Float,
    speed: Float,
    pitch: Float,
    shuffleEnabled: Boolean,
    repeatMode: RepeatModeState,
    sleepMinutesLeft: Int,
    customization: AudioPlayerCustomization,
    hasPrev: Boolean,
    hasNext: Boolean,
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onScrubStart: () -> Unit,
    onScrubPreview: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSpeedPitchChange: (Float, Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onUpdateCustomization: (AudioPlayerCustomization) -> Unit,
    onShare: () -> Unit
) {
    BackHandler(onBack = onCollapse)

    var showCustomizeSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surfaceBg = MaterialTheme.colorScheme.background

    val isDarkBg = customization.bgStyle == PlayerBgStyle.DARK
    val fgColor = if (isDarkBg) Color(0xFFF5F3FA) else MaterialTheme.colorScheme.onBackground
    val mutedColor = if (isDarkBg) Color(0xFFB8B2C8) else MaterialTheme.colorScheme.onSurfaceVariant
    val pillBg = if (isDarkBg) Color.White.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)

    val bgModifier = when (customization.bgStyle) {
        PlayerBgStyle.GRADIENT -> Modifier.background(
            Brush.verticalGradient(
                listOf(primaryContainer.copy(alpha = 0.92f), surfaceBg, surfaceBg)
            )
        )
        PlayerBgStyle.DARK -> Modifier.background(
            Brush.verticalGradient(
                listOf(Color(0xFF171321), Color(0xFF0E0C14), Color(0xFF0A090F))
            )
        )
        PlayerBgStyle.CLEAN -> Modifier.background(surfaceBg)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .then(bgModifier)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Top Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.testTag("audio_player_collapse")
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimize player", tint = fgColor, modifier = Modifier.size(30.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
                Text(
                    text = track.folder,
                    style = MaterialTheme.typography.labelMedium,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { showCustomizeSheet = true },
                modifier = Modifier.testTag("audio_player_customize_button")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Customize player", tint = fgColor)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Customizable Center Artwork / Visualizer
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
        ) {
            when (customization.visualStyle) {
                PlayerVisualStyle.VINYL -> VinylDiscArtwork(isPlaying = isPlaying, accent = primary, isDark = isDarkBg)
                PlayerVisualStyle.BARS -> EqualizerBarsArtwork(isPlaying = isPlaying, accent = primary)
                PlayerVisualStyle.PULSE -> PulseRingArtwork(isPlaying = isPlaying, accent = primary)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Title + Artist + Favourite + Share
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${track.artist} · ${Formatters.formatFileSize(track.size)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavourite) {
                Icon(
                    imageVector = if (isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favourite",
                    tint = if (isFavourite) Color(0xFFE91E63) else fgColor
                )
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share), tint = fgColor)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Customizable Seek Bar
        val fraction = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        CustomizableSeekBar(
            style = customization.seekBarStyle,
            fraction = fraction,
            accent = primary,
            trackColor = mutedColor.copy(alpha = 0.28f),
            onScrub = { frac ->
                onScrubStart()
                onScrubPreview((frac * durationMs).toLong())
            },
            onScrubFinished = { frac ->
                onSeekTo((frac * durationMs).toLong())
            }
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .clickable {
                    onUpdateCustomization(customization.copy(showRemainingTime = !customization.showRemainingTime))
                }
        ) {
            Text(Formatters.formatDuration(positionMs), style = MaterialTheme.typography.labelMedium, color = mutedColor)
            val rightLabel = if (customization.showRemainingTime) {
                "-${Formatters.formatDuration((durationMs - positionMs).coerceAtLeast(0L))}"
            } else {
                Formatters.formatDuration(durationMs)
            }
            Text(rightLabel, style = MaterialTheme.typography.labelMedium, color = mutedColor)
        }

        Spacer(Modifier.height(10.dp))

        // Main Transport Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shuffleEnabled) primary else mutedColor
                )
            }
            IconButton(enabled = hasPrev, onClick = onPrev) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = if (hasPrev) fgColor else mutedColor.copy(alpha = 0.4f), modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = { onSeekBy(-(customization.skipSeconds * 1000L)) }) {
                Icon(Icons.Rounded.Replay10, contentDescription = "Rewind", tint = fgColor, modifier = Modifier.size(28.dp))
            }
            Surface(
                shape = CircleShape,
                color = primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlay)
                    .testTag("audio_player_play_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = { onSeekBy(customization.skipSeconds * 1000L) }) {
                Icon(Icons.Rounded.Forward10, contentDescription = "Forward", tint = fgColor, modifier = Modifier.size(28.dp))
            }
            IconButton(enabled = hasNext, onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = if (hasNext) fgColor else mutedColor.copy(alpha = 0.4f), modifier = Modifier.size(32.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                val repIcon = if (repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                Icon(
                    imageVector = repIcon,
                    contentDescription = "Repeat",
                    tint = if (repeatMode != RepeatModeState.OFF) primary else mutedColor
                )
            }
        }

        // Optional Live Volume Slider
        if (customization.showVolumeSlider) {
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = { onVolumeChange(if (volume > 0f) 0f else 1f) }) {
                    Icon(
                        imageVector = if (volume <= 0.01f) Icons.AutoMirrored.Rounded.VolumeMute else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Volume",
                        tint = fgColor
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = primary,
                        activeTrackColor = primary,
                        inactiveTrackColor = mutedColor.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(volume * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                    modifier = Modifier.width(38.dp),
                    textAlign = TextAlign.End
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Quick Action Pills (Equalizer, Speed/Pitch, Sleep Timer, Customize)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            PlayerActionPill(
                icon = Icons.Rounded.Equalizer,
                label = if (customization.eqPreset == EqPreset.FLAT && customization.bassBoost == 0f) "Equalizer" else "EQ: ${customization.eqPreset.label}",
                bg = pillBg,
                fg = fgColor,
                accent = if (customization.eqPreset != EqPreset.FLAT || customization.bassBoost > 0f) primary else fgColor,
                onClick = { showEqSheet = true },
                tag = "audio_eq_pill"
            )
            if (customization.showSpeedPitch) {
                PlayerActionPill(
                    icon = Icons.Rounded.Speed,
                    label = "${formatSpeed(speed)}× · P${formatSpeed(pitch)}",
                    bg = pillBg,
                    fg = fgColor,
                    accent = if (speed != 1f || pitch != 1f) primary else fgColor,
                    onClick = { showSpeedDialog = true },
                    tag = "audio_speed_pill"
                )
            }
            PlayerActionPill(
                icon = Icons.Rounded.Timer,
                label = if (sleepMinutesLeft > 0) "${sleepMinutesLeft}m left" else "Sleep",
                bg = pillBg,
                fg = fgColor,
                accent = if (sleepMinutesLeft > 0) primary else fgColor,
                onClick = { showSleepDialog = true },
                tag = "audio_sleep_pill"
            )
            PlayerActionPill(
                icon = Icons.Rounded.Tune,
                label = "Customize",
                bg = pillBg,
                fg = fgColor,
                accent = primary,
                onClick = { showCustomizeSheet = true },
                tag = "audio_customize_pill"
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    // Player Customization Bottom Sheet
    if (showCustomizeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Customize Audio Player", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))

                Text("Visual style", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerVisualStyle.entries.forEach { st ->
                        FilterChip(
                            selected = customization.visualStyle == st,
                            onClick = { onUpdateCustomization(customization.copy(visualStyle = st)) },
                            label = { Text(st.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Background theme", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerBgStyle.entries.forEach { bg ->
                        FilterChip(
                            selected = customization.bgStyle == bg,
                            onClick = { onUpdateCustomization(customization.copy(bgStyle = bg)) },
                            label = { Text(bg.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Progress bar style", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeekBarStyle.entries.forEach { sb ->
                        FilterChip(
                            selected = customization.seekBarStyle == sb,
                            onClick = { onUpdateCustomization(customization.copy(seekBarStyle = sb)) },
                            label = { Text(sb.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Skip interval", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = customization.skipSeconds == sec,
                            onClick = { onUpdateCustomization(customization.copy(skipSeconds = sec)) },
                            label = { Text("${sec}s") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                TogglePrefRow("Show volume slider", customization.showVolumeSlider) {
                    onUpdateCustomization(customization.copy(showVolumeSlider = it))
                }
                TogglePrefRow("Show remaining time", customization.showRemainingTime) {
                    onUpdateCustomization(customization.copy(showRemainingTime = it))
                }
                TogglePrefRow("Show speed & pitch pill", customization.showSpeedPitch) {
                    onUpdateCustomization(customization.copy(showSpeedPitch = it))
                }
                TogglePrefRow("Auto-play next track", customization.autoPlayNext) {
                    onUpdateCustomization(customization.copy(autoPlayNext = it))
                }
            }
        }
    }

    // Equalizer & Bass Boost Sheet
    if (showEqSheet) {
        val bandLabels = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
        ModalBottomSheet(
            onDismissRequest = { showEqSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text("Equalizer & Bass Boost", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { p ->
                        FilterChip(
                            selected = customization.eqPreset == p,
                            onClick = {
                                onUpdateCustomization(customization.copy(eqPreset = p, eqBands = p.bandLevels))
                            },
                            label = { Text(p.label) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                customization.eqBands.forEachIndexed { idx, value ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(bandLabels.getOrElse(idx) { "B${idx + 1}" }, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(54.dp))
                        Slider(
                            value = value,
                            onValueChange = { v ->
                                val updated = customization.eqBands.toMutableList().apply { set(idx, v) }
                                onUpdateCustomization(customization.copy(eqPreset = EqPreset.CUSTOM, eqBands = updated))
                            },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${if (value >= 0) "+" else ""}${(value * 12).roundToInt()}dB",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(44.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bass Boost", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(96.dp))
                    Slider(
                        value = customization.bassBoost,
                        onValueChange = { onUpdateCustomization(customization.copy(bassBoost = it)) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(customization.bassBoost * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(40.dp), textAlign = TextAlign.End)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        onUpdateCustomization(
                            customization.copy(
                                eqPreset = EqPreset.FLAT,
                                eqBands = listOf(0f, 0f, 0f, 0f, 0f),
                                bassBoost = 0f
                            )
                        )
                    }
                ) { Text("Reset to Flat") }
            }
        }
    }

    // Speed & Pitch Dialog
    if (showSpeedDialog) {
        var draftSpeed by remember { mutableFloatStateOf(speed) }
        var draftPitch by remember { mutableFloatStateOf(pitch) }
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Speed & Pitch") },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Playback speed", style = MaterialTheme.typography.labelLarge)
                        Text("${formatSpeed(draftSpeed)}×", fontWeight = FontWeight.Bold, color = primary)
                    }
                    Slider(
                        value = draftSpeed,
                        onValueChange = { draftSpeed = it; onSpeedPitchChange(draftSpeed, draftPitch) },
                        valueRange = 0.5f..2f
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pitch / tone", style = MaterialTheme.typography.labelLarge)
                        Text("${formatSpeed(draftPitch)}×", fontWeight = FontWeight.Bold, color = primary)
                    }
                    Slider(
                        value = draftPitch,
                        onValueChange = { draftPitch = it; onSpeedPitchChange(draftSpeed, draftPitch) },
                        valueRange = 0.75f..1.35f
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    draftSpeed = 1f; draftPitch = 1f
                    onSpeedPitchChange(1f, 1f)
                }) { Text("Reset") }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text(stringResource(R.string.action_done)) }
            }
        )
    }

    // Sleep Timer Dialog
    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep timer") },
            text = {
                Column {
                    listOf(0 to "Off", 5 to "5 minutes", 10 to "10 minutes", 15 to "15 minutes", 30 to "30 minutes", 60 to "60 minutes").forEach { (mins, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSetSleepTimer(mins)
                                    showSleepDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (sleepMinutesLeft == mins && mins > 0) {
                                Text("Active", style = MaterialTheme.typography.labelMedium, color = primary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
}

@Composable
private fun VinylDiscArtwork(isPlaying: Boolean, accent: Color, isDark: Boolean) {
    val infinite = rememberInfiniteTransition(label = "vinylSpin")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle"
    )
    val rotation = if (isPlaying) angle else 0f

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(224.dp)
            .rotate(rotation)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF1F1C2A) else Color(0xFF23202A))
            .border(6.dp, accent.copy(alpha = 0.28f), CircleShape)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            listOf(0.44f, 0.38f, 0.32f, 0.26f).forEach { r ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.minDimension * r,
                    center = c,
                    style = Stroke(width = 2f)
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0.55f))))
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF0E0C14) else Color.White)
        )
    }
}

@Composable
private fun EqualizerBarsArtwork(isPlaying: Boolean, accent: Color) {
    val infinite = rememberInfiniteTransition(label = "eqBars")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "eqPhase"
    )
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = accent.copy(alpha = 0.12f),
        modifier = Modifier
            .fillMaxWidth(0.86f)
            .height(210.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 28.dp)) {
            val barCount = 14
            val gap = size.width / (barCount * 2f - 1f)
            for (i in 0 until barCount) {
                val hFrac = if (isPlaying) {
                    (0.25f + 0.72f * abs(sin((phase + i * 0.6f).toDouble())).toFloat()).coerceIn(0.15f, 1f)
                } else {
                    0.18f + 0.14f * abs(sin((i * 0.8f).toDouble())).toFloat()
                }
                val barH = size.height * hFrac
                val left = i * gap * 2f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.45f))),
                    topLeft = Offset(left, size.height - barH),
                    size = Size(gap * 1.15f, barH),
                    cornerRadius = CornerRadius(gap, gap)
                )
            }
        }
    }
}

@Composable
private fun PulseRingArtwork(isPlaying: Boolean, accent: Color) {
    val infinite = rememberInfiniteTransition(label = "pulseRing")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val scale = if (isPlaying) pulse else 0.94f
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(230.dp)) {
        Box(
            modifier = Modifier
                .size((196 * scale).dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f))
        )
        Box(
            modifier = Modifier
                .size((152 * (0.95f + (scale - 0.9f) * 0.5f)).dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f))
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.72f))))
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(50.dp))
        }
    }
}

@Composable
private fun CustomizableSeekBar(
    style: SeekBarStyle,
    fraction: Float,
    accent: Color,
    trackColor: Color,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit
) {
    when (style) {
        SeekBarStyle.SLIDER -> {
            Slider(
                value = fraction,
                onValueChange = onScrub,
                onValueChangeFinished = { onScrubFinished(fraction) },
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = trackColor
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        SeekBarStyle.THICK, SeekBarStyle.MINIMAL -> {
            val barHeight = if (style == SeekBarStyle.THICK) 12.dp else 5.dp
            var dragFrac by remember(fraction) { mutableFloatStateOf(fraction) }
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onScrubFinished(f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = { onScrubFinished(dragFrac) },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragFrac = f
                                onScrub(f)
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(trackColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(dragFrac.coerceIn(0.01f, 1f))
                        .height(barHeight)
                        .clip(RoundedCornerShape(999.dp))
                        .background(accent)
                )
            }
        }
    }
}

@Composable
private fun PlayerActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    accent: Color,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun TogglePrefRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun formatSpeed(v: Float): String {
    val r = (v * 100).roundToInt() / 100f
    return if (r == r.toInt().toFloat()) "${r.toInt()}" else "$r"
}
