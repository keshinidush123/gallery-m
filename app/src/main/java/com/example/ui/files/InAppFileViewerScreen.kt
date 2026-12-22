package com.example.ui.files

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.files.OfflineDocumentParser
import com.example.domain.model.DeviceFileItem
import com.example.ui.components.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ViewerKind {
    PDF, DOCX, ODT, RTF, DOC_LEGACY, XLSX, CSV, PPTX, ZIP, HTML, TEXT, IMAGE, AUDIO_VIDEO, UNKNOWN
}

@Composable
fun InAppFileViewerScreen(
    file: DeviceFileItem,
    onOpenExternal: (Uri, String) -> Boolean,
    onShare: (Uri, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val viewerKind = remember(file) { detectViewerKind(file) }
    var menuOpen by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var textScaleSp by remember { mutableFloatStateOf(15f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Unified Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("in_app_viewer_back")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${file.extension} · ${Formatters.formatFileSize(file.size)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (viewerKind in setOf(ViewerKind.DOCX, ViewerKind.ODT, ViewerKind.RTF, ViewerKind.DOC_LEGACY, ViewerKind.TEXT)) {
                    IconButton(onClick = { textScaleSp = (textScaleSp - 1.5f).coerceAtLeast(11f) }) {
                        Icon(Icons.Rounded.TextDecrease, contentDescription = "Smaller text")
                    }
                    IconButton(onClick = { textScaleSp = (textScaleSp + 1.5f).coerceAtMost(26f) }) {
                        Icon(Icons.Rounded.TextIncrease, contentDescription = "Larger text")
                    }
                }
                IconButton(onClick = { onShare(file.contentUri, file.mimeType, "Share file") }) {
                    Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Open in another app") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuOpen = false
                                onOpenExternal(file.contentUri, file.mimeType)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Details") },
                            onClick = {
                                menuOpen = false
                                showDetails = true
                            }
                        )
                    }
                }
            }
        }

        // In-app Renderer Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (viewerKind) {
                ViewerKind.PDF -> PdfInAppViewer(uri = file.contentUri)
                ViewerKind.DOCX -> DocumentBlocksViewer(
                    uri = file.contentUri,
                    fontSizeSp = textScaleSp,
                    loader = { OfflineDocumentParser.parseDocx(context, it) },
                    emptyHint = "No readable text found inside this Word document.",
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.ODT -> DocumentBlocksViewer(
                    uri = file.contentUri,
                    fontSizeSp = textScaleSp,
                    loader = { OfflineDocumentParser.parseOdt(context, it) },
                    emptyHint = "No readable text found inside this ODT document.",
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.RTF -> DocumentBlocksViewer(
                    uri = file.contentUri,
                    fontSizeSp = textScaleSp,
                    loader = { OfflineDocumentParser.parseRtfAsBlocks(context, it) },
                    emptyHint = "Could not extract text from this RTF document.",
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.DOC_LEGACY -> DocumentBlocksViewer(
                    uri = file.contentUri,
                    fontSizeSp = textScaleSp,
                    loader = { OfflineDocumentParser.parseLegacyDocText(context, it) },
                    emptyHint = "Legacy binary .doc formatting may be limited in offline preview.",
                    bannerNote = "Extracted text from legacy .doc format",
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.XLSX -> SpreadsheetViewer(
                    uri = file.contentUri,
                    loader = { OfflineDocumentParser.parseXlsx(context, it) },
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.CSV -> SpreadsheetViewer(
                    uri = file.contentUri,
                    loader = {
                        val delim = if (file.extension.equals("TSV", true)) '\t' else ','
                        OfflineDocumentParser.parseCsv(context, it, delim)
                    },
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.PPTX -> SlidesViewer(
                    uri = file.contentUri,
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) }
                )
                ViewerKind.ZIP -> ZipArchiveViewer(uri = file.contentUri)
                ViewerKind.HTML -> HtmlInAppViewer(uri = file.contentUri, fontSizeSp = textScaleSp)
                ViewerKind.TEXT -> PlainTextViewer(uri = file.contentUri, fontSizeSp = textScaleSp)
                ViewerKind.IMAGE -> ZoomableImageViewer(uri = file.contentUri, contentDesc = file.displayName)
                ViewerKind.AUDIO_VIDEO -> InlineMediaPlayerViewer(uri = file.contentUri)
                ViewerKind.UNKNOWN -> UnknownFileInspector(
                    file = file,
                    onOpenExternal = { onOpenExternal(file.contentUri, file.mimeType) },
                    onShare = { onShare(file.contentUri, file.mimeType, "Share file") }
                )
            }
        }
    }

    if (showDetails) {
        val dateStr = remember(file.dateModified) {
            if (file.dateModified > 0L) SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(file.dateModified))
            else "Unknown"
        }
        AlertDialog(
            onDismissRequest = { showDetails = false },
            title = { Text("File details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Name: ${file.displayName}", style = MaterialTheme.typography.bodyMedium)
                    Text("Type: ${file.extension} (${file.mimeType})", style = MaterialTheme.typography.bodyMedium)
                    Text("Size: ${Formatters.formatFileSize(file.size)}", style = MaterialTheme.typography.bodyMedium)
                    Text("Folder: ${file.relativePath}", style = MaterialTheme.typography.bodyMedium)
                    Text("Modified: $dateStr", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) { Text(stringResource(R.string.action_done)) }
            }
        )
    }
}

private fun detectViewerKind(file: DeviceFileItem): ViewerKind {
    val ext = file.extension.lowercase(Locale.getDefault())
    val mime = file.mimeType.lowercase(Locale.getDefault())
    return when {
        ext == "pdf" || mime == "application/pdf" -> ViewerKind.PDF
        ext == "docx" || mime.contains("wordprocessingml") -> ViewerKind.DOCX
        ext == "odt" -> ViewerKind.ODT
        ext == "rtf" -> ViewerKind.RTF
        ext == "doc" || mime == "application/msword" -> ViewerKind.DOC_LEGACY
        ext == "xlsx" || mime.contains("spreadsheetml") -> ViewerKind.XLSX
        ext == "csv" || ext == "tsv" || mime == "text/csv" -> ViewerKind.CSV
        ext == "pptx" || mime.contains("presentationml") -> ViewerKind.PPTX
        ext in setOf("zip", "jar", "apk") || mime == "application/zip" -> ViewerKind.ZIP
        ext == "html" || ext == "htm" || mime == "text/html" -> ViewerKind.HTML
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> ViewerKind.IMAGE
        mime.startsWith("audio/") || mime.startsWith("video/") || ext in setOf("mp3", "m4a", "wav", "ogg", "mp4", "mkv", "mov", "3gp", "webm") -> ViewerKind.AUDIO_VIDEO
        mime.startsWith("text/") || ext in setOf(
            "txt", "md", "json", "xml", "log", "ini", "cfg", "yaml", "yml",
            "kt", "java", "py", "js", "ts", "css", "sql", "sh", "c", "cpp", "h", "gradle", "properties"
        ) -> ViewerKind.TEXT
        else -> ViewerKind.UNKNOWN
    }
}

@Composable
private fun PdfInAppViewer(uri: Uri) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var pageCount by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var rendererHolder by remember { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }

    DisposableEffect(uri) {
        val opened = try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            if (pfd != null) {
                val renderer = PdfRenderer(pfd)
                pageCount = renderer.pageCount
                rendererHolder = pfd to renderer
                pfd to renderer
            } else {
                loadError = "Could not open this PDF file."
                null
            }
        } catch (e: Exception) {
            loadError = e.message ?: "PDF is protected or unsupported."
            null
        }
        onDispose {
            opened?.let { (pfd, renderer) ->
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
            rendererHolder = null
        }
    }

    val currentPage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, maxOf(1, pageCount)) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1.1f) {
                        scale = 1f
                        panX = 0f
                    } else {
                        scale = 2.1f
                    }
                })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (scale > 1f || zoom > 1.01f) {
                        scale = (scale * zoom).coerceIn(1f, 3.5f)
                        panX = if (scale > 1.02f) (panX + pan.x).coerceIn(-600f, 600f) else 0f
                    }
                }
            }
    ) {
        when {
            loadError != null -> {
                CenterMessage(loadError ?: "Could not render PDF.")
            }
            pageCount == 0 -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = panX
                        }
                ) {
                    items(pageCount) { pageIndex ->
                        PdfPageBitmapCard(
                            renderer = rendererHolder?.second,
                            pageIndex = pageIndex
                        )
                    }
                }

                // Floating page counter pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = "Page $currentPage / $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageBitmapCard(
    renderer: PdfRenderer?,
    pageIndex: Int
) {
    var pageBitmap by remember(renderer, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var aspectRatio by remember(renderer, pageIndex) { mutableFloatStateOf(0.707f) }

    LaunchedEffect(renderer, pageIndex) {
        if (renderer == null) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                try {
                    renderer.openPage(pageIndex).use { page ->
                        val targetW = 1280
                        val ratio = page.width.toFloat() / maxOf(1, page.height).toFloat()
                        val targetH = (targetW / ratio).toInt().coerceIn(300, 2200)
                        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp to ratio
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }
        if (rendered != null) {
            pageBitmap = rendered.first
            aspectRatio = rendered.second
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
    ) {
        val bmp = pageBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "PDF page ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun DocumentBlocksViewer(
    uri: Uri,
    fontSizeSp: Float,
    loader: suspend (Uri) -> List<OfflineDocumentParser.DocBlock>,
    emptyHint: String,
    bannerNote: String? = null,
    onOpenExternal: () -> Unit
) {
    var blocks by remember(uri) { mutableStateOf<List<OfflineDocumentParser.DocBlock>?>(null) }
    LaunchedEffect(uri) {
        blocks = loader(uri)
    }

    val loaded = blocks
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (loaded.isEmpty()) {
        CenterActionFallback(emptyHint, "Open in another app", onOpenExternal)
    } else {
        SelectionContainer {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                bannerNote?.let { note ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                items(loaded) { block ->
                    when {
                        block.isHeading -> Text(
                            text = block.text,
                            fontSize = (fontSizeSp + 5f).sp,
                            lineHeight = (fontSizeSp + 11f).sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        block.isListItem -> Row {
                            Text(
                                text = "•  ",
                                fontSize = fontSizeSp.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = block.text,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp + 7f).sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        else -> Text(
                            text = block.text,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp + 7f).sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpreadsheetViewer(
    uri: Uri,
    loader: suspend (Uri) -> List<OfflineDocumentParser.SpreadsheetSheet>,
    onOpenExternal: () -> Unit
) {
    var sheets by remember(uri) { mutableStateOf<List<OfflineDocumentParser.SpreadsheetSheet>?>(null) }
    var activeSheetIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(uri) {
        sheets = loader(uri)
        activeSheetIdx = 0
    }

    val loaded = sheets
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (loaded.isEmpty()) {
        CenterActionFallback("No table rows found in this spreadsheet.", "Open in another app", onOpenExternal)
    } else {
        val currentSheet = loaded.getOrElse(activeSheetIdx) { loaded.first() }
        val colCount = remember(currentSheet) { currentSheet.rows.maxOfOrNull { it.size } ?: 0 }

        Column(modifier = Modifier.fillMaxSize()) {
            if (loaded.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(loaded) { idx, sheet ->
                        FilterChip(
                            selected = idx == activeSheetIdx,
                            onClick = { activeSheetIdx = idx },
                            label = { Text(sheet.name) }
                        )
                    }
                }
            }
            val hScroll = rememberScrollState()
            val vScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .verticalScroll(vScroll)
                    .padding(10.dp)
            ) {
                // Header row A, B, C...
                Row {
                    TableCell("#", widthDp = 42, isHeader = true)
                    for (c in 0 until colCount) {
                        val label = ('A' + (c % 26)).toString()
                        TableCell(label, widthDp = 124, isHeader = true)
                    }
                }
                currentSheet.rows.forEachIndexed { rIdx, row ->
                    Row {
                        TableCell("${rIdx + 1}", widthDp = 42, isHeader = true)
                        for (c in 0 until colCount) {
                            TableCell(
                                text = row.getOrElse(c) { "" },
                                widthDp = 124,
                                isHeader = rIdx == 0
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableCell(text: String, widthDp: Int, isHeader: Boolean) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(widthDp.dp)
            .background(
                if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surface
            )
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SlidesViewer(
    uri: Uri,
    onOpenExternal: () -> Unit
) {
    val context = LocalContext.current
    var slides by remember(uri) { mutableStateOf<List<OfflineDocumentParser.SlideData>?>(null) }

    LaunchedEffect(uri) {
        slides = OfflineDocumentParser.parsePptx(context, uri)
    }

    val loaded = slides
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (loaded.isEmpty()) {
        CenterActionFallback("No slide text found in this presentation.", "Open in another app", onOpenExternal)
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(loaded, key = { it.number }) { slide ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "SLIDE ${slide.number}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = slide.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (slide.lines.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            slide.lines.forEach { line ->
                                Text(
                                    text = "• $line",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZipArchiveViewer(uri: Uri) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember(uri) { mutableStateOf<List<OfflineDocumentParser.ZipEntryInfo>?>(null) }
    var search by remember { mutableStateOf("") }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        entries = OfflineDocumentParser.listZipEntries(context, uri)
    }

    val loaded = entries
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        val filtered = remember(loaded, search) {
            val q = search.trim().lowercase(Locale.getDefault())
            if (q.isEmpty()) loaded else loaded.filter { it.name.lowercase(Locale.getDefault()).contains(q) }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter ${loaded.size} entries inside archive…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered) { entry ->
                    val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                    val isTextPreviewable = !entry.isDirectory && ext in setOf(
                        "txt", "md", "json", "xml", "csv", "log", "html", "htm", "kt", "java", "py", "js", "css", "yml", "yaml", "properties", "mf"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = isTextPreviewable) {
                                scope.launch {
                                    previewTitle = entry.name.substringAfterLast('/')
                                    previewText = OfflineDocumentParser.readZipEntryText(context, uri, entry.name)
                                        ?: "Could not preview entry."
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.FolderZip,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (entry.isDirectory) append("Folder")
                                        else {
                                            append(Formatters.formatFileSize(entry.uncompressedSize))
                                            if (isTextPreviewable) append(" · Tap to preview")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    previewTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { previewTitle = null },
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                SelectionContainer {
                    Text(
                        text = previewText.orEmpty().take(8000),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .height(340.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { previewTitle = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
}

@Composable
private fun HtmlInAppViewer(uri: Uri, fontSizeSp: Float) {
    val context = LocalContext.current
    var html by remember(uri) { mutableStateOf<String?>(null) }
    var showSource by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        html = OfflineDocumentParser.readPlainText(context, uri).first
    }

    val content = html
    if (content == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                FilterChip(
                    selected = !showSource,
                    onClick = { showSource = false },
                    leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Preview") }
                )
                FilterChip(
                    selected = showSource,
                    onClick = { showSource = true },
                    leadingIcon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Source") }
                )
            }
            if (showSource) {
                SelectionContainer {
                    Text(
                        text = content,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSizeSp.sp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(16.dp)
                    )
                }
            } else {
                // Safe offline HTML preview: JavaScript & network loads strictly disabled
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.blockNetworkLoads = true
                            loadDataWithBaseURL(null, content, "text/html", "UTF-8", null)
                        }
                    },
                    update = { web ->
                        web.loadDataWithBaseURL(null, content, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PlainTextViewer(uri: Uri, fontSizeSp: Float) {
    val context = LocalContext.current
    var textData by remember(uri) { mutableStateOf<Pair<String, Boolean>?>(null) }
    var search by remember { mutableStateOf("") }
    var wrapText by remember { mutableStateOf(true) }
    var monospace by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        textData = OfflineDocumentParser.readPlainText(context, uri)
    }

    val loaded = textData
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        val (fullText, truncated) = loaded
        val matchCount = remember(fullText, search) {
            val q = search.trim()
            if (q.isEmpty()) 0 else Regex(Regex.escape(q), RegexOption.IGNORE_CASE).findAll(fullText).count()
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search inside file…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { wrapText = !wrapText }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.WrapText,
                        contentDescription = "Wrap text",
                        tint = if (wrapText) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { monospace = !monospace }) {
                    Icon(
                        Icons.Rounded.Code,
                        contentDescription = "Monospace",
                        tint = if (monospace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (search.isNotBlank() || truncated) {
                Text(
                    text = buildString {
                        if (search.isNotBlank()) append("$matchCount match(es) found")
                        if (truncated) {
                            if (isNotEmpty()) append(" · ")
                            append("Showing first 2 MB")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            SelectionContainer {
                Text(
                    text = fullText,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 6f).sp,
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(vScroll)
                        .then(if (!wrapText) Modifier.horizontalScroll(hScroll) else Modifier)
                        .padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ZoomableImageViewer(uri: Uri, contentDesc: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1.1f) {
                        scale = 1f; offX = 0f; offY = 0f
                    } else {
                        scale = 2.5f
                    }
                })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    if (scale > 1f) {
                        offX += pan.x
                        offY += pan.y
                    } else {
                        offX = 0f; offY = 0f
                    }
                }
            }
    ) {
        AsyncImage(
            model = uri,
            contentDescription = contentDesc,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offX
                    translationY = offY
                }
        )
    }
}

@Composable
private fun InlineMediaPlayerViewer(uri: Uri) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(Media3Item.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun UnknownFileInspector(
    file: DeviceFileItem,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${file.extension} · ${Formatters.formatFileSize(file.size)} · ${file.mimeType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Binary file preview isn't built-in for this format, so you can share it or open it in another app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onShare) { Text("Share") }
                    Button(onClick = onOpenExternal) { Text("Open with app") }
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(msg: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CenterActionFallback(message: String, actionLabel: String, onAction: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAction) { Text(actionLabel) }
    }
}
