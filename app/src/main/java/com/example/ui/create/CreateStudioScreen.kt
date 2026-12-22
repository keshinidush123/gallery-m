package com.example.ui.create

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.CollageLayoutType
import com.example.domain.model.MediaItem
import com.example.domain.model.PdfPageSize
import com.example.ui.components.CreateToolOption
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStudioScreen(
    availablePhotos: List<MediaItem>,
    initialSelectedIds: List<Long>,
    initialTool: CreateToolOption,
    onExportCollage: suspend (List<MediaItem>, CollageLayoutType, Float, Float, Int) -> android.net.Uri?,
    onExportGif: suspend (List<MediaItem>, Int) -> android.net.Uri?,
    onExportMovie: suspend (List<MediaItem>, Int) -> android.net.Uri?,
    onExportPdf: suspend (List<MediaItem>, PdfPageSize) -> android.net.Uri?,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val photosOnly = remember(availablePhotos) { availablePhotos.filter { !it.isVideo } }

    var activeTool by remember { mutableStateOf(initialTool) }
    val selectedIds = remember {
        mutableStateListOf<Long>().apply {
            val seed = initialSelectedIds.filter { id -> photosOnly.any { it.id == id } }
            if (seed.isNotEmpty()) addAll(seed)
            else addAll(photosOnly.take(4).map { it.id })
        }
    }

    var collageLayout by remember { mutableStateOf(CollageLayoutType.FOUR_GRID) }
    var collageSpacing by remember { mutableFloatStateOf(18f) }
    var collageRadius by remember { mutableFloatStateOf(24f) }
    var collageBg by remember { mutableIntStateOf(AndroidColor.parseColor("#F7F5FB")) }
    var gifFps by remember { mutableIntStateOf(2) }
    var movieSeconds by remember { mutableIntStateOf(2) }
    var pdfPageSize by remember { mutableStateOf(PdfPageSize.A4_PORTRAIT) }
    var isExporting by remember { mutableStateOf(false) }

    val selectedItems = selectedIds.mapNotNull { id -> photosOnly.firstOrNull { it.id == id } }
    val minRequired = if (activeTool == CreateToolOption.PDF) 1 else 2

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            title = { Text(stringResource(R.string.album_studio), style = MaterialTheme.typography.titleLarge) },
            actions = {
                Text(
                    text = "${selectedItems.size} selected",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 16.dp)
                )
            }
        )

        // Tool switcher chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = activeTool == CreateToolOption.COLLAGE,
                    onClick = { activeTool = CreateToolOption.COLLAGE },
                    leadingIcon = { Icon(Icons.Rounded.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.create_collage)) }
                )
            }
            item {
                FilterChip(
                    selected = activeTool == CreateToolOption.GIF,
                    onClick = { activeTool = CreateToolOption.GIF },
                    leadingIcon = { Icon(Icons.Rounded.GifBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.create_gif)) }
                )
            }
            item {
                FilterChip(
                    selected = activeTool == CreateToolOption.MOVIE,
                    onClick = { activeTool = CreateToolOption.MOVIE },
                    leadingIcon = { Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.create_movie)) }
                )
            }
            item {
                FilterChip(
                    selected = activeTool == CreateToolOption.PDF,
                    onClick = { activeTool = CreateToolOption.PDF },
                    leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.create_pdf)) }
                )
            }
        }

        // Photo Picker Grid
        Text(
            text = "Pick photos (tap to toggle)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(photosOnly, key = { it.id }) { photo ->
                val idx = selectedIds.indexOf(photo.id)
                val selected = idx >= 0
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                            else Modifier
                        )
                        .clickable {
                            if (selected) selectedIds.remove(photo.id)
                            else if (selectedIds.size < 12) selectedIds.add(photo.id)
                        }
                ) {
                    AsyncImage(
                        model = photo.contentUri,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (selected) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Text(
                                text = (idx + 1).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Options & Export Panel
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                when (activeTool) {
                    CreateToolOption.COLLAGE -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CollageLayoutType.entries) { layout ->
                                FilterChip(
                                    selected = collageLayout == layout,
                                    onClick = { collageLayout = layout },
                                    label = { Text(layout.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Spacing", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
                            Slider(value = collageSpacing, onValueChange = { collageSpacing = it }, valueRange = 0f..48f, modifier = Modifier.weight(1f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Corners", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
                            Slider(value = collageRadius, onValueChange = { collageRadius = it }, valueRange = 0f..64f, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            listOf("#F7F5FB", "#FFFFFF", "#1A1A1F", "#EDE8FD", "#FFE5EA").forEach { hex ->
                                val c = AndroidColor.parseColor(hex)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(c))
                                        .border(
                                            if (collageBg == c) 2.5.dp else 1.dp,
                                            if (collageBg == c) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            CircleShape
                                        )
                                        .clickable { collageBg = c }
                                )
                            }
                        }
                    }
                    CreateToolOption.GIF -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Frame rate: $gifFps fps", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(12.dp))
                            Slider(
                                value = gifFps.toFloat(),
                                onValueChange = { gifFps = it.toInt() },
                                valueRange = 1f..6f,
                                steps = 4,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    CreateToolOption.MOVIE -> {
                        Text(
                            "Exports an H.264 MP4 slideshow with smooth Ken-Burns motion.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${movieSeconds}s / photo", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(12.dp))
                            Slider(
                                value = movieSeconds.toFloat(),
                                onValueChange = { movieSeconds = it.toInt() },
                                valueRange = 1f..4f,
                                steps = 2,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    CreateToolOption.PDF -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PdfPageSize.entries) { sz ->
                                FilterChip(
                                    selected = pdfPageSize == sz,
                                    onClick = { pdfPageSize = sz },
                                    label = { Text(sz.label) }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    enabled = selectedItems.size >= minRequired && !isExporting,
                    onClick = {
                        scope.launch {
                            isExporting = true
                            val uri = when (activeTool) {
                                CreateToolOption.COLLAGE -> onExportCollage(selectedItems, collageLayout, collageSpacing, collageRadius, collageBg)
                                CreateToolOption.GIF -> onExportGif(selectedItems, gifFps)
                                CreateToolOption.MOVIE -> onExportMovie(selectedItems, movieSeconds)
                                CreateToolOption.PDF -> onExportPdf(selectedItems, pdfPageSize)
                            }
                            isExporting = false
                            if (uri != null) onBack()
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Exporting…")
                    } else {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when (activeTool) {
                                CreateToolOption.COLLAGE -> "Save Collage"
                                CreateToolOption.GIF -> "Export GIF"
                                CreateToolOption.MOVIE -> "Export Movie (MP4)"
                                CreateToolOption.PDF -> "Save PDF"
                            }
                        )
                    }
                }
            }
        }
    }
}
