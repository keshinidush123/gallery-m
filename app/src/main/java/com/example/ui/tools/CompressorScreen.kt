package com.example.ui.tools

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.example.R
import com.example.domain.model.CompressionPreset
import com.example.domain.model.MediaItem
import com.example.domain.model.ToolResult
import com.example.ui.components.Formatters
import kotlinx.coroutines.launch

private enum class CompressorTab { PHOTOS, VIDEOS }

private data class PickedTarget(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val isVideo: Boolean
)

@Composable
fun CompressorScreen(
    allMedia: List<MediaItem>,
    onCompressImage: suspend (Uri, String, Int, Int, Boolean) -> Result<ToolResult>,
    onCompressVideo: suspend (Uri, String, Int, Int, (Float) -> Unit) -> Result<ToolResult>,
    onQueryName: (Uri) -> String,
    onQuerySize: (Uri) -> Long,
    onShareFile: (Uri, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val photos = remember(allMedia) { allMedia.filter { !it.isVideo } }
    val videos = remember(allMedia) { allMedia.filter { it.isVideo } }

    var activeTab by remember { mutableStateOf(CompressorTab.PHOTOS) }
    var preset by remember { mutableStateOf(CompressionPreset.BALANCED) }
    var customQuality by remember { mutableFloatStateOf(preset.jpegQuality.toFloat()) }
    var useWebp by remember { mutableStateOf(false) }

    var selectedPhotos by remember { mutableStateOf<List<PickedTarget>>(emptyList()) }
    var selectedVideo by remember { mutableStateOf<PickedTarget?>(null) }

    var isWorking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var results by remember { mutableStateOf<List<ToolResult>>(emptyList()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            results = emptyList()
            errorMsg = null
            selectedPhotos = uris.map { u ->
                PickedTarget(u, onQueryName(u), onQuerySize(u), false)
            }
        }
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            results = emptyList()
            errorMsg = null
            selectedVideo = PickedTarget(uri, onQueryName(uri), onQuerySize(uri), true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("compressor_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.album_compressor),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Shrink photo & video file sizes offline",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = {
                    if (activeTab == CompressorTab.PHOTOS) {
                        pickPhotoLauncher.launch(arrayOf("image/*"))
                    } else {
                        pickVideoLauncher.launch(arrayOf("video/*"))
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick")
            }
        }

        // Mode switcher pill
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                CompressorTab.entries.forEach { tab ->
                    val isActive = activeTab == tab
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = !isWorking) {
                                activeTab = tab
                                results = emptyList()
                                errorMsg = null
                            }
                            .testTag("compressor_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (tab == CompressorTab.PHOTOS) Icons.Rounded.Image else Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (tab == CompressorTab.PHOTOS) "Photos (${photos.size})" else "Videos (${videos.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // Controls card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Compression level",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CompressionPreset.entries.forEach { p ->
                            val selected = preset == p
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(
                                        width = if (selected) 1.dp else 0.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isWorking) {
                                        preset = p
                                        customQuality = p.jpegQuality.toFloat()
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = p.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (activeTab == CompressorTab.PHOTOS) "${p.jpegQuality}% · ${p.maxImageSide}px" else "${p.videoMaxHeight}p",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (activeTab == CompressorTab.PHOTOS) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Image quality", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${customQuality.toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = customQuality,
                            onValueChange = { customQuality = it },
                            valueRange = 20f..95f,
                            enabled = !isWorking
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !useWebp,
                                onClick = { useWebp = false },
                                label = { Text("JPEG") }
                            )
                            FilterChip(
                                selected = useWebp,
                                onClick = { useWebp = true },
                                label = { Text("WebP (Smaller)") }
                            )
                        }
                    } else {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Target: ${preset.videoMaxHeight}p H.264 · ${(preset.videoBitrateBps / 1_000_000f)} Mbps · Audio preserved",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    val selectionCount = if (activeTab == CompressorTab.PHOTOS) selectedPhotos.size else if (selectedVideo != null) 1 else 0
                    val originalTotal = if (activeTab == CompressorTab.PHOTOS) {
                        selectedPhotos.sumOf { it.sizeBytes }
                    } else {
                        selectedVideo?.sizeBytes ?: 0L
                    }

                    if (isWorking) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Compressing… ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Button(
                            onClick = {
                                errorMsg = null
                                results = emptyList()
                                progress = 0f
                                isWorking = true
                                scope.launch {
                                    if (activeTab == CompressorTab.PHOTOS) {
                                        val collected = mutableListOf<ToolResult>()
                                        val total = selectedPhotos.size.coerceAtLeast(1)
                                        var failed: String? = null
                                        selectedPhotos.forEachIndexed { idx, target ->
                                            val res = onCompressImage(
                                                target.uri,
                                                target.name,
                                                customQuality.toInt(),
                                                preset.maxImageSide,
                                                useWebp
                                            )
                                            res.onSuccess { collected.add(it) }
                                                .onFailure { failed = it.message }
                                            progress = (idx + 1).toFloat() / total.toFloat()
                                        }
                                        results = collected
                                        if (collected.isEmpty()) {
                                            errorMsg = failed ?: "Compression failed."
                                        }
                                    } else {
                                        val target = selectedVideo
                                        if (target != null) {
                                            val res = onCompressVideo(
                                                target.uri,
                                                target.name,
                                                preset.videoMaxHeight,
                                                preset.videoBitrateBps
                                            ) { p -> progress = p }
                                            res.onSuccess { results = listOf(it) }
                                                .onFailure { errorMsg = it.message ?: "Video compression failed on this device." }
                                        }
                                    }
                                    isWorking = false
                                }
                            },
                            enabled = selectionCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("compressor_start_button")
                        ) {
                            Icon(Icons.Rounded.Compress, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (selectionCount == 0) {
                                    if (activeTab == CompressorTab.PHOTOS) "Select photos below" else "Select a video below"
                                } else {
                                    "Compress $selectionCount (${Formatters.formatFileSize(originalTotal)})"
                                }
                            )
                        }
                    }

                    AnimatedVisibility(visible = errorMsg != null) {
                        errorMsg?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = results.isNotEmpty()) {
                        val orig = results.sumOf { it.originalBytes }
                        val out = results.sumOf { it.outputBytes }
                        val savedBytes = (orig - out).coerceAtLeast(0L)
                        val pct = if (orig > 0L) ((savedBytes * 100f) / orig).toInt() else 0
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Saved ${Formatters.formatFileSize(savedBytes)} ($pct% smaller)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${Formatters.formatFileSize(orig)} → ${Formatters.formatFileSize(out)} · ${results.size} file(s)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Saved to: ${if (activeTab == CompressorTab.PHOTOS) "Pictures/OmGalleryCompressed" else "Movies/OmGalleryCompressed"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                results.firstOrNull()?.let { first ->
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = { onShareFile(first.outputUri, first.mimeType, "Share Compressed") },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (results.size == 1) "Share compressed file" else "Share first file")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            val list = if (activeTab == CompressorTab.PHOTOS) photos else videos
            Text(
                text = if (activeTab == CompressorTab.PHOTOS) "Tap photos to select (${selectedPhotos.size} selected)" else "Tap a video to compress",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
            )

            if (list.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No items available here. Tap Pick in the top-right to choose files from your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                val rows = (list.size + 2) / 3
                val gridHeight = (rows * 124).dp.coerceAtMost(560.dp)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gridHeight)
                ) {
                    items(list, key = { it.id }) { item ->
                        val isSelected = if (activeTab == CompressorTab.PHOTOS) {
                            selectedPhotos.any { it.uri == item.contentUri }
                        } else {
                            selectedVideo?.uri == item.contentUri
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = !isWorking) {
                                    results = emptyList()
                                    errorMsg = null
                                    if (activeTab == CompressorTab.PHOTOS) {
                                        selectedPhotos = if (isSelected) {
                                            selectedPhotos.filterNot { it.uri == item.contentUri }
                                        } else {
                                            selectedPhotos + PickedTarget(item.contentUri, item.displayName, item.size, false)
                                        }
                                    } else {
                                        selectedVideo = PickedTarget(item.contentUri, item.displayName, item.size, true)
                                    }
                                }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(item.contentUri)
                                    .apply { if (item.isVideo) videoFrameMillis(500) }
                                    .crossfade(true)
                                    .build(),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                        )
                                    )
                            )
                            Text(
                                text = Formatters.formatFileSize(item.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                )
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
