package com.example.ui.files

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DeviceFileCategory
import com.example.domain.model.DeviceFileItem
import com.example.ui.components.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

private enum class FileManagerTab { FILES, FOLDERS }
private enum class FileSortMode(val label: String) {
    DATE_DESC("Newest first"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest first")
}

private data class FolderBucket(
    val path: String,
    val displayName: String,
    val files: List<DeviceFileItem>,
    val totalBytes: Long
)

private data class SafNavFrame(
    val docId: String,
    val title: String
)

@Composable
fun FileManagerScreen(
    files: List<DeviceFileItem>,
    onRefresh: () -> Unit,
    onLoadSafChildren: suspend (Uri, String) -> List<DeviceFileItem>,
    onViewFileInApp: (DeviceFileItem) -> Unit,
    onOpenFile: (Uri, String) -> Boolean,
    onShareFile: (Uri, String, String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(FileManagerTab.FILES) }
    var selectedCategory by remember { mutableStateOf(DeviceFileCategory.ALL) }
    var sortMode by remember { mutableStateOf(FileSortMode.DATE_DESC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // MediaStore folder drilldown
    var activeBucketPath by remember { mutableStateOf<String?>(null) }

    // SAF full device folder tree navigation
    var safTreeUri by remember { mutableStateOf<Uri?>(null) }
    var safNavStack by remember { mutableStateOf<List<SafNavFrame>>(emptyList()) }
    var safChildren by remember { mutableStateOf<List<DeviceFileItem>>(emptyList()) }

    // Dialogs
    var detailFile by remember { mutableStateOf<DeviceFileItem?>(null) }
    var zipPreviewTitle by remember { mutableStateOf<String?>(null) }
    var zipEntries by remember { mutableStateOf<List<String>>(emptyList()) }
    var noAppToast by remember { mutableStateOf<String?>(null) }

    // Handle back cleanly inside nested folders before popping screen
    BackHandler {
        when {
            safTreeUri != null && safNavStack.size > 1 -> {
                safNavStack = safNavStack.dropLast(1)
            }
            safTreeUri != null -> {
                safTreeUri = null
                safNavStack = emptyList()
                safChildren = emptyList()
            }
            activeBucketPath != null -> {
                activeBucketPath = null
            }
            showSearch -> {
                showSearch = false
                searchQuery = ""
            }
            else -> onBack()
        }
    }

    LaunchedEffect(safTreeUri, safNavStack) {
        val tree = safTreeUri ?: return@LaunchedEffect
        val top = safNavStack.lastOrNull() ?: return@LaunchedEffect
        safChildren = onLoadSafChildren(tree, top.docId)
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val title = rootDocId.substringAfterLast(':', rootDocId).ifBlank { "Folder" }
            safTreeUri = treeUri
            safNavStack = listOf(SafNavFrame(rootDocId, title))
            activeTab = FileManagerTab.FOLDERS
        }
    }

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "*/*"
            val name = try {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0).orEmpty() else ""
                }.orEmpty()
            } catch (_: Exception) { "" }.ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "file" }
            val size = try {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                } ?: 0L
            } catch (_: Exception) { 0L }
            val ext = name.substringAfterLast('.', "").uppercase(Locale.getDefault()).ifBlank { "FILE" }
            onViewFileInApp(
                DeviceFileItem(
                    id = "picked:${uri.hashCode()}",
                    uri = uri.toString(),
                    displayName = name,
                    mimeType = mime,
                    size = size,
                    dateModified = System.currentTimeMillis(),
                    relativePath = "Picked file",
                    category = DeviceFileCategory.OTHER,
                    extension = ext
                )
            )
        }
    }

    val categoryCounts = remember(files) {
        val map = mutableMapOf<DeviceFileCategory, Int>()
        map[DeviceFileCategory.ALL] = files.size
        DeviceFileCategory.entries.filter { it != DeviceFileCategory.ALL }.forEach { cat ->
            map[cat] = files.count { it.category == cat }
        }
        map
    }

    val filteredFiles = remember(files, selectedCategory, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        val base = files.filter { f ->
            (selectedCategory == DeviceFileCategory.ALL || f.category == selectedCategory) &&
                (q.isEmpty() || f.displayName.lowercase(Locale.getDefault()).contains(q) || f.relativePath.lowercase(Locale.getDefault()).contains(q))
        }
        when (sortMode) {
            FileSortMode.DATE_DESC -> base.sortedByDescending { it.dateModified }
            FileSortMode.NAME_ASC -> base.sortedBy { it.displayName.lowercase(Locale.getDefault()) }
            FileSortMode.SIZE_DESC -> base.sortedByDescending { it.size }
        }
    }

    val folderBuckets = remember(files, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        files
            .filter { q.isEmpty() || it.displayName.lowercase(Locale.getDefault()).contains(q) || it.relativePath.lowercase(Locale.getDefault()).contains(q) }
            .groupBy { it.relativePath.trimEnd('/').ifBlank { "Device storage" } }
            .map { (path, list) ->
                val name = path.substringAfterLast('/').ifBlank { "Device storage" }
                FolderBucket(
                    path = path,
                    displayName = name,
                    files = list.sortedByDescending { it.dateModified },
                    totalBytes = list.sumOf { it.size }
                )
            }
            .sortedByDescending { it.files.size }
    }

    fun inspectZip(item: DeviceFileItem) {
        scope.launch {
            val entries = withContext(Dispatchers.IO) {
                val names = mutableListOf<String>()
                try {
                    context.contentResolver.openInputStream(item.contentUri)?.use { inp ->
                        ZipInputStream(inp).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null && names.size < 120) {
                                names.add(if (entry.isDirectory) "📁 ${entry.name}" else "${entry.name} (${Formatters.formatFileSize(entry.size.coerceAtLeast(0L))})")
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    }
                } catch (_: Exception) {
                    names.add("Could not read archive contents.")
                }
                names
            }
            zipEntries = entries.ifEmpty { listOf("Archive is empty.") }
            zipPreviewTitle = item.displayName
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
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(
                onClick = {
                    when {
                        safTreeUri != null && safNavStack.size > 1 -> safNavStack = safNavStack.dropLast(1)
                        safTreeUri != null -> {
                            safTreeUri = null
                            safNavStack = emptyList()
                            safChildren = emptyList()
                        }
                        activeBucketPath != null -> activeBucketPath = null
                        else -> onBack()
                    }
                },
                modifier = Modifier.testTag("file_manager_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        safTreeUri != null -> safNavStack.lastOrNull()?.title ?: "Folder"
                        activeBucketPath != null -> activeBucketPath?.substringAfterLast('/') ?: "Folder"
                        else -> stringResource(R.string.album_file_manager)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (safTreeUri != null) {
                        safNavStack.joinToString(" › ") { it.title }
                    } else {
                        "${files.size} files · ${Formatters.formatFileSize(files.sumOf { it.size })}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { showSearch = !showSearch }) {
                Icon(if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = stringResource(R.string.action_search))
            }
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                }
                DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    FileSortMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(if (sortMode == mode) "✓ ${mode.label}" else mode.label) },
                            onClick = {
                                sortMode = mode
                                showSortMenu = false
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
            }
        }

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search PDF, DOCX, ZIP, folders…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Quick actions row: Browse any folder (SAF) + Pick any file
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            FilledTonalButton(
                onClick = { openFolderLauncher.launch(null) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("fm_browse_folder_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Browse folders", maxLines = 1)
            }
            FilledTonalButton(
                onClick = { pickFileLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("fm_open_file_button")
            ) {
                Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open file", maxLines = 1)
            }
        }

        // Files / Folders switcher when not drilled inside a SAF folder
        if (safTreeUri == null && activeBucketPath == null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    FileManagerTab.entries.forEach { tab ->
                        val active = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { activeTab = tab }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = if (tab == FileManagerTab.FILES) Icons.Rounded.Description else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (tab == FileManagerTab.FILES) "Files (${files.size})" else "Folders (${folderBuckets.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category chips for Files tab
        if (activeTab == FileManagerTab.FILES && safTreeUri == null && activeBucketPath == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DeviceFileCategory.entries) { cat ->
                    val count = categoryCounts[cat] ?: 0
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text("${cat.label} ($count)") }
                    )
                }
            }
        }

        // Content area
        when {
            safTreeUri != null -> {
                if (safChildren.isEmpty()) {
                    EmptyFilesCard(
                        title = "This folder is empty",
                        subtitle = "Choose another folder or tap Open file to inspect documents.",
                        actionLabel = "Browse another folder",
                        onAction = { openFolderLauncher.launch(null) }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(safChildren, key = { it.id }) { item ->
                            FileItemRow(
                                item = item,
                                onClick = {
                                    if (item.isDirectory) {
                                        safNavStack = safNavStack + SafNavFrame(item.id, item.displayName)
                                    } else {
                                        onViewFileInApp(item)
                                    }
                                },
                                onOpenExternal = {
                                    val ok = onOpenFile(item.contentUri, item.mimeType)
                                    if (!ok) noAppToast = "No installed app can open ${item.extension} files."
                                },
                                onShare = { onShareFile(item.contentUri, item.mimeType, "Share file") },
                                onDetails = { detailFile = item },
                                onInspectZip = if (item.extension.equals("ZIP", true)) ({ inspectZip(item) }) else null
                            )
                        }
                    }
                }
            }

            activeBucketPath != null -> {
                val bucketFiles = folderBuckets.firstOrNull { it.path == activeBucketPath }?.files.orEmpty()
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(bucketFiles, key = { it.id }) { item ->
                        FileItemRow(
                            item = item,
                            onClick = { onViewFileInApp(item) },
                            onOpenExternal = {
                                val ok = onOpenFile(item.contentUri, item.mimeType)
                                if (!ok) noAppToast = "No installed app can open ${item.extension} files."
                            },
                            onShare = { onShareFile(item.contentUri, item.mimeType, "Share file") },
                            onDetails = { detailFile = item },
                            onInspectZip = if (item.extension.equals("ZIP", true)) ({ inspectZip(item) }) else null
                        )
                    }
                }
            }

            activeTab == FileManagerTab.FOLDERS -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { openFolderLauncher.launch(null) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Explore internal storage folder",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Pick Downloads, Documents, or any subfolder safely",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }

                    if (folderBuckets.isEmpty()) {
                        item {
                            EmptyFilesCard(
                                title = "No document folders detected",
                                subtitle = "Tap Explore internal storage folder above to browse PDF, DOCX, ZIP, and other files.",
                                actionLabel = "Browse folders",
                                onAction = { openFolderLauncher.launch(null) }
                            )
                        }
                    } else {
                        items(folderBuckets, key = { it.path }) { bucket ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { activeBucketPath = bucket.path }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bucket.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${bucket.files.size} files · ${Formatters.formatFileSize(bucket.totalBytes)} · ${bucket.path}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            filteredFiles.isEmpty() -> {
                EmptyFilesCard(
                    title = if (selectedCategory == DeviceFileCategory.ALL) "No documents found yet" else "No ${selectedCategory.label} files found",
                    subtitle = "Tap Browse folders to view PDF, DOCX, ZIP and other files stored in Downloads or any folder on your phone.",
                    actionLabel = "Browse folders",
                    onAction = { openFolderLauncher.launch(null) }
                )
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredFiles, key = { it.id }) { item ->
                        FileItemRow(
                            item = item,
                            onClick = { onViewFileInApp(item) },
                            onOpenExternal = {
                                val ok = onOpenFile(item.contentUri, item.mimeType)
                                if (!ok) noAppToast = "No installed app can open ${item.extension} files."
                            },
                            onShare = { onShareFile(item.contentUri, item.mimeType, "Share file") },
                            onDetails = { detailFile = item },
                            onInspectZip = if (item.extension.equals("ZIP", true)) ({ inspectZip(item) }) else null
                        )
                    }
                }
            }
        }
    }

    // Details dialog
    detailFile?.let { file ->
        val dateStr = remember(file.dateModified) {
            if (file.dateModified > 0L) SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(file.dateModified))
            else "Unknown"
        }
        AlertDialog(
            onDismissRequest = { detailFile = null },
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
                TextButton(onClick = { detailFile = null }) { Text(stringResource(R.string.action_done)) }
            }
        )
    }

    // ZIP preview dialog
    zipPreviewTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { zipPreviewTitle = null },
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(zipEntries) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { zipPreviewTitle = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    noAppToast?.let { msg ->
        AlertDialog(
            onDismissRequest = { noAppToast = null },
            title = { Text("Cannot open file") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { noAppToast = null }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun EmptyFilesCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun FileItemRow(
    item: DeviceFileItem,
    onClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onInspectZip: (() -> Unit)?
) {
    var menuOpen by remember { mutableStateOf(false) }
    val (icon, tint, badgeBg) = fileVisualStyle(item)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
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
                    .background(badgeBg)
            ) {
                Icon(icon, contentDescription = item.extension, tint = tint, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val meta = if (item.isDirectory) {
                    "Folder"
                } else {
                    "${item.extension} · ${Formatters.formatFileSize(item.size)} · ${item.relativePath.trimEnd('/').substringAfterLast('/')}"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!item.isDirectory) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Open in app") },
                            onClick = { menuOpen = false; onClick() }
                        )
                        DropdownMenuItem(
                            text = { Text("Open in another app") },
                            onClick = { menuOpen = false; onOpenExternal() }
                        )
                        if (onInspectZip != null) {
                            DropdownMenuItem(
                                text = { Text("Quick ZIP list") },
                                onClick = { menuOpen = false; onInspectZip() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Share") },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onShare() }
                        )
                        DropdownMenuItem(
                            text = { Text("Details") },
                            onClick = { menuOpen = false; onDetails() }
                        )
                    }
                }
            } else {
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
        }
    }
}

private fun fileVisualStyle(item: DeviceFileItem): Triple<ImageVector, Color, Color> {
    if (item.isDirectory) {
        return Triple(Icons.Rounded.Folder, Color(0xFF5C6BC0), Color(0xFFE8EAF6))
    }
    return when (item.category) {
        DeviceFileCategory.PDF -> Triple(Icons.Rounded.PictureAsPdf, Color(0xFFC62828), Color(0xFFFFEBEE))
        DeviceFileCategory.WORD -> Triple(Icons.Rounded.Description, Color(0xFF1565C0), Color(0xFFE3F2FD))
        DeviceFileCategory.EXCEL -> Triple(Icons.Rounded.GridOn, Color(0xFF2E7D32), Color(0xFFE8F5E9))
        DeviceFileCategory.PPT -> Triple(Icons.Rounded.Slideshow, Color(0xFFEF6C00), Color(0xFFFFF3E0))
        DeviceFileCategory.ARCHIVE -> Triple(Icons.Rounded.FolderZip, Color(0xFF8E24AA), Color(0xFFF3E5F5))
        DeviceFileCategory.TEXT -> Triple(Icons.Rounded.TextSnippet, Color(0xFF455A64), Color(0xFFECEFF1))
        DeviceFileCategory.APK -> Triple(Icons.Rounded.Android, Color(0xFF00796B), Color(0xFFE0F2F1))
        DeviceFileCategory.OTHER, DeviceFileCategory.ALL -> Triple(Icons.Rounded.InsertDriveFile, Color(0xFF546E7A), Color(0xFFECEFF1))
    }
}
