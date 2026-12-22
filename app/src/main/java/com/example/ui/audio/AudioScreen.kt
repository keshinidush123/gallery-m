package com.example.ui.audio

import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.R
import com.example.domain.model.AudioTrack
import com.example.ui.components.EmptyStateView
import com.example.ui.components.Formatters
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

private enum class AudioSortOrder(val label: String) {
    DATE_DESC("Newest first"),
    TITLE_ASC("Title (A–Z)"),
    DURATION_DESC("Longest first"),
    SIZE_DESC("Largest first")
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioScreen(
    tracks: List<AudioTrack>,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    var query by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }
    var sortOrder by remember { mutableStateOf(AudioSortOrder.DATE_DESC) }
    var showSortMenu by remember { mutableStateOf(false) }

    var customization by remember { mutableStateOf(AudioPlayerPrefsStore.load(context)) }
    var favouriteIds by remember { mutableStateOf(AudioPlayerPrefsStore.loadFavourites(context)) }

    var currentTrackId by remember { mutableStateOf<Long?>(null) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(1f) }
    var pitch by remember { mutableFloatStateOf(1f) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf(RepeatModeState.OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var sleepSecondsLeft by remember { mutableIntStateOf(0) }

    BackHandler {
        if (isPlayerExpanded) isPlayerExpanded = false else onBack()
    }

    val folders = remember(tracks) {
        listOf("All", "Favourites") + tracks.map { it.folder }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val filtered = remember(tracks, query, selectedFolder, sortOrder, favouriteIds) {
        val q = query.trim().lowercase()
        val base = tracks.filter { t ->
            val folderOk = when (selectedFolder) {
                "All" -> true
                "Favourites" -> favouriteIds.contains(t.id)
                else -> t.folder == selectedFolder
            }
            val queryOk = q.isEmpty() ||
                t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.folder.lowercase().contains(q)
            folderOk && queryOk
        }
        when (sortOrder) {
            AudioSortOrder.DATE_DESC -> base.sortedByDescending { it.dateAdded }
            AudioSortOrder.TITLE_ASC -> base.sortedBy { it.title.lowercase() }
            AudioSortOrder.DURATION_DESC -> base.sortedByDescending { it.durationMs }
            AudioSortOrder.SIZE_DESC -> base.sortedByDescending { it.size }
        }
    }

    val currentIndex = remember(filtered, currentTrackId) {
        filtered.indexOfFirst { it.id == currentTrackId }
    }
    val currentTrack = remember(tracks, currentTrackId) {
        tracks.firstOrNull { it.id == currentTrackId }
    }

    val player = remember { ExoPlayer.Builder(context).build() }
    var equalizer by remember { mutableStateOf<Equalizer?>(null) }
    var bassBoostFx by remember { mutableStateOf<BassBoost?>(null) }

    fun applyAudioEffects(sessionId: Int, c: AudioPlayerCustomization) {
        if (sessionId <= 0) return
        runCatching {
            val eq = equalizer ?: Equalizer(0, sessionId).also {
                it.enabled = true
                equalizer = it
            }
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val bands = eq.numberOfBands.toInt()
            for (b in 0 until bands) {
                val srcIdx = ((b.toFloat() / bands.coerceAtLeast(1)) * c.eqBands.size).toInt().coerceIn(0, c.eqBands.lastIndex)
                val normalized = c.eqBands[srcIdx].coerceIn(-1f, 1f)
                val mb = if (normalized >= 0f) (normalized * maxMb).roundToInt() else (normalized * -minMb).roundToInt()
                eq.setBandLevel(b.toShort(), mb.coerceIn(minMb, maxMb).toShort())
            }
        }
        runCatching {
            val bb = bassBoostFx ?: BassBoost(0, sessionId).also {
                it.enabled = true
                bassBoostFx = it
            }
            if (bb.strengthSupported) {
                bb.setStrength((c.bassBoost * 1000f).roundToInt().coerceIn(0, 1000).toShort())
            }
        }
    }

    fun updateCustomization(next: AudioPlayerCustomization) {
        customization = next
        AudioPlayerPrefsStore.save(context, next)
        applyAudioEffects(player.audioSessionId, next)
    }

    fun toggleFavourite(trackId: Long) {
        val next = if (favouriteIds.contains(trackId)) favouriteIds - trackId else favouriteIds + trackId
        favouriteIds = next
        AudioPlayerPrefsStore.saveFavourites(context, next)
    }

    fun playTrack(track: AudioTrack, expand: Boolean = false) {
        currentTrackId = track.id
        durationMs = track.durationMs.coerceAtLeast(1L)
        positionMs = 0L
        player.setMediaItem(Media3Item.fromUri(track.contentUri))
        player.repeatMode = if (repeatMode == RepeatModeState.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.playbackParameters = PlaybackParameters(speed, pitch)
        player.volume = volume
        player.prepare()
        player.play()
        applyAudioEffects(player.audioSessionId, customization)
        if (expand) isPlayerExpanded = true
    }

    fun playNext() {
        if (filtered.isEmpty()) return
        val nextIdx = if (shuffleEnabled && filtered.size > 1) {
            var r = Random.nextInt(filtered.size)
            if (r == currentIndex) r = (r + 1) % filtered.size
            r
        } else {
            val candidate = currentIndex + 1
            if (candidate < filtered.size) candidate
            else if (repeatMode == RepeatModeState.ALL) 0
            else return
        }
        playTrack(filtered[nextIdx])
    }

    fun playPrev() {
        if (filtered.isEmpty()) return
        if (player.currentPosition > 3500L) {
            player.seekTo(0L)
            positionMs = 0L
            return
        }
        val prevIdx = when {
            currentIndex > 0 -> currentIndex - 1
            repeatMode == RepeatModeState.ALL -> filtered.lastIndex
            else -> 0
        }
        playTrack(filtered[prevIdx])
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyAudioEffects(audioSessionId, customization)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.duration > 0) {
                    durationMs = player.duration
                    applyAudioEffects(player.audioSessionId, customization)
                }
                if (playbackState == Player.STATE_ENDED && repeatMode != RepeatModeState.ONE && customization.autoPlayNext) {
                    playNext()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            runCatching { equalizer?.release() }
            runCatching { bassBoostFx?.release() }
            player.release()
        }
    }

    // Track position polling
    LaunchedEffect(isPlaying, isScrubbing) {
        while (isPlaying && !isScrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0) durationMs = player.duration
            delay(250)
        }
    }

    // Sleep timer countdown
    LaunchedEffect(sleepSecondsLeft > 0) {
        while (sleepSecondsLeft > 0) {
            delay(1000)
            sleepSecondsLeft--
            if (sleepSecondsLeft == 0) {
                player.pause()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("audio_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                title = {
                    Column {
                        Text(stringResource(R.string.album_audio), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${filtered.size} tracks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (currentTrack != null) isPlayerExpanded = true
                            else filtered.firstOrNull()?.let { playTrack(it, expand = true) }
                        },
                        modifier = Modifier.testTag("audio_open_player_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Open customizable player")
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Sort audio")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            AudioSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(if (sortOrder == order) "✓ ${order.label}" else order.label) },
                                    onClick = { sortOrder = order; showSortMenu = false }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh audio")
                    }
                }
            )

            if (!hasAudioPermission) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(28.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Allow audio access", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Grant permission to browse and play audio files stored on your device offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("audio_permission_button")
                    ) {
                        Text(stringResource(R.string.action_grant_permission))
                    }
                }
                return@Column
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search songs, recordings…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(folders) { folder ->
                    FilterChip(
                        selected = selectedFolder == folder,
                        onClick = { selectedFolder = folder },
                        label = { Text(folder) }
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (filtered.isEmpty()) {
                    EmptyStateView(
                        title = if (selectedFolder == "Favourites") "No favourite audio yet" else "No audio files found",
                        subtitle = if (selectedFolder == "Favourites") "Tap the heart on any track to save it here."
                        else "Music and voice recordings on your device will appear here automatically."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().testTag("audio_list")
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { _, track ->
                            val active = track.id == currentTrackId
                            val isFav = favouriteIds.contains(track.id)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                else MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        if (active) {
                                            isPlayerExpanded = true
                                        } else {
                                            playTrack(track, expand = false)
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (active) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                    ) {
                                        Icon(
                                            imageVector = if (active && isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = if (active) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${track.artist} · ${Formatters.formatDuration(track.durationMs)} · ${track.folder}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { toggleFavourite(track.id) },
                                        colors = IconButtonDefaults.iconButtonColors()
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Favourite",
                                            tint = if (isFav) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sleek expandable Mini Player Dock
            if (currentTrack != null) {
                val frac = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 10.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isPlayerExpanded = true }
                        .testTag("audio_mini_player")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentTrack.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${currentTrack.artist} · Tap to expand & customize",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { if (player.isPlaying) player.pause() else player.play() },
                                modifier = Modifier.testTag("audio_mini_play_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play"
                                )
                            }
                            IconButton(onClick = { playNext() }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen Customizable Now Playing Audio Player
        AnimatedVisibility(
            visible = isPlayerExpanded && currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            currentTrack?.let { activeTrack ->
                NowPlayingPlayerSheet(
                    track = activeTrack,
                    isPlaying = isPlaying,
                    isFavourite = favouriteIds.contains(activeTrack.id),
                    positionMs = positionMs,
                    durationMs = durationMs,
                    volume = volume,
                    speed = speed,
                    pitch = pitch,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    sleepMinutesLeft = if (sleepSecondsLeft > 0) ((sleepSecondsLeft + 59) / 60) else 0,
                    customization = customization,
                    hasPrev = filtered.isNotEmpty(),
                    hasNext = filtered.size > 1 || repeatMode == RepeatModeState.ALL,
                    onCollapse = { isPlayerExpanded = false },
                    onTogglePlay = { if (player.isPlaying) player.pause() else player.play() },
                    onPrev = { playPrev() },
                    onNext = { playNext() },
                    onSeekBy = { deltaMs ->
                        val target = (player.currentPosition + deltaMs).coerceIn(0L, durationMs)
                        player.seekTo(target)
                        positionMs = target
                    },
                    onSeekTo = { target ->
                        player.seekTo(target.coerceIn(0L, durationMs))
                        positionMs = target.coerceIn(0L, durationMs)
                        isScrubbing = false
                    },
                    onScrubStart = { isScrubbing = true },
                    onScrubPreview = { positionMs = it },
                    onVolumeChange = { v ->
                        volume = v.coerceIn(0f, 1f)
                        player.volume = volume
                    },
                    onSpeedPitchChange = { sp, pt ->
                        speed = sp.coerceIn(0.5f, 2f)
                        pitch = pt.coerceIn(0.75f, 1.35f)
                        player.playbackParameters = PlaybackParameters(speed, pitch)
                    },
                    onToggleShuffle = { shuffleEnabled = !shuffleEnabled },
                    onCycleRepeat = {
                        repeatMode = when (repeatMode) {
                            RepeatModeState.OFF -> RepeatModeState.ALL
                            RepeatModeState.ALL -> RepeatModeState.ONE
                            RepeatModeState.ONE -> RepeatModeState.OFF
                        }
                        player.repeatMode = if (repeatMode == RepeatModeState.ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    },
                    onToggleFavourite = { toggleFavourite(activeTrack.id) },
                    onSetSleepTimer = { mins -> sleepSecondsLeft = mins * 60 },
                    onUpdateCustomization = { updateCustomization(it) },
                    onShare = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = activeTrack.mimeType
                            putExtra(Intent.EXTRA_STREAM, activeTrack.contentUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Share audio")) }
                    }
                )
            }
        }
    }
}
