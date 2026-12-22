package com.example.ui.privatealbum

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.R
import com.example.data.vault.PrivateVaultManager
import com.example.domain.model.MediaItem
import com.example.domain.model.PrivateMediaItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PinMode {
    UNLOCK,
    SETUP_NEW,
    SETUP_CONFIRM,
    CHANGE_VERIFY_OLD
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateAlbumScreen(
    hasPin: Boolean,
    isUnlocked: Boolean,
    forcePinReset: Boolean = false,
    vaultItems: List<PrivateMediaItem>,
    availableGalleryItems: List<MediaItem> = emptyList(),
    onSetupPin: suspend (String) -> Boolean,
    onVerifyPin: suspend (String) -> Boolean,
    onResetPin: () -> Unit,
    onBiometricUnlocked: () -> Unit,
    onLock: () -> Unit,
    onAddItemsToVault: (List<MediaItem>) -> Unit = {},
    onDecryptThumb: suspend (PrivateMediaItem) -> Bitmap?,
    onDecryptFull: suspend (PrivateMediaItem) -> Bitmap?,
    onRestore: (PrivateMediaItem) -> Unit,
    onDeletePermanently: (PrivateMediaItem) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val activity = context as? Activity

    // Ensure FLAG_SECURE is not set so Secured Folder remains visible on screen previews & phones
    LaunchedEffect(activity) {
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    var previewItem by remember { mutableStateOf<PrivateMediaItem?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showOverflow by remember { mutableStateOf(false) }
    var showAddPicker by remember { mutableStateOf(false) }
    var internalPinMode by remember(hasPin, forcePinReset) {
        mutableStateOf<PinMode?>(
            when {
                !hasPin || forcePinReset -> PinMode.SETUP_NEW
                else -> null
            }
        )
    }

    LaunchedEffect(previewItem) {
        previewBitmap = previewItem?.let { onDecryptFull(it) }
    }

    val activePinMode = when {
        internalPinMode != null -> internalPinMode!!
        !hasPin -> PinMode.SETUP_NEW
        !isUnlocked -> PinMode.UNLOCK
        else -> null
    }

    if (activePinMode != null) {
        PinLockView(
            initialMode = activePinMode,
            canUseBiometric = hasPin && activePinMode == PinMode.UNLOCK && canAuthenticateBiometric(context),
            onTriggerBiometric = { onSuccess ->
                val fragActivity = context as? FragmentActivity ?: return@PinLockView
                showBiometricPrompt(fragActivity, onSuccess)
            },
            onBiometricUnlocked = {
                internalPinMode = null
                onBiometricUnlocked()
            },
            onSubmitSetupPin = { pin ->
                val ok = onSetupPin(pin)
                if (ok) internalPinMode = null
                ok
            },
            onVerifyPin = { pin ->
                val ok = onVerifyPin(pin)
                if (ok && activePinMode == PinMode.UNLOCK) {
                    internalPinMode = null
                }
                ok
            },
            onPerformReset = {
                onResetPin()
                internalPinMode = PinMode.SETUP_NEW
            },
            onBack = {
                if (internalPinMode == PinMode.CHANGE_VERIFY_OLD || (internalPinMode == PinMode.SETUP_NEW && isUnlocked)) {
                    internalPinMode = null
                } else {
                    onBack()
                }
            }
        )
        return
    }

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
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            title = {
                Column {
                    Text(stringResource(R.string.private_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${vaultItems.size} encrypted · AES-256 protected",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { showAddPicker = true },
                    modifier = Modifier.testTag("vault_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add photos to vault")
                }
                IconButton(
                    onClick = {
                        internalPinMode = PinMode.UNLOCK
                        onLock()
                    },
                    modifier = Modifier.testTag("vault_lock_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.private_lock_now))
                }
                Box {
                    IconButton(onClick = { showOverflow = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Change 6-digit PIN") },
                            leadingIcon = { Icon(Icons.Rounded.LockReset, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                internalPinMode = PinMode.CHANGE_VERIFY_OLD
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Reset password") },
                            leadingIcon = { Icon(Icons.Rounded.LockOpen, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                internalPinMode = PinMode.SETUP_NEW
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.private_lock_now)) },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                internalPinMode = PinMode.UNLOCK
                                onLock()
                            }
                        )
                    }
                }
            }
        )

        if (vaultItems.isEmpty()) {
            EmptyStateView(
                title = stringResource(R.string.private_empty_title),
                subtitle = stringResource(R.string.private_empty_subtitle),
                actionLabel = "Add photos & videos",
                onAction = { showAddPicker = true }
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(vaultItems, key = { it.id }) { item ->
                    VaultTile(
                        item = item,
                        onDecryptThumb = onDecryptThumb,
                        onClick = { previewItem = item }
                    )
                }
            }
        }
    }

    if (showAddPicker) {
        AddToVaultPickerSheet(
            items = availableGalleryItems,
            onDismiss = { showAddPicker = false },
            onConfirmAdd = { selected ->
                showAddPicker = false
                onAddItemsToVault(selected)
            }
        )
    }

    previewItem?.let { selected ->
        AlertDialog(
            onDismissRequest = { previewItem = null },
            title = { Text(selected.originalName, maxLines = 1) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = selected.originalName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Icon(
                                imageVector = if (selected.isVideo) Icons.Rounded.Videocam else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "AES-256 Encrypted · ${Formatters.formatFileSize(selected.sizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRestore(selected)
                        previewItem = null
                    }
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.private_export_restore))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onDeletePermanently(selected)
                        previewItem = null
                    }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_delete_forever), color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToVaultPickerSheet(
    items: List<MediaItem>,
    onDismiss: () -> Unit,
    onConfirmAdd: (List<MediaItem>) -> Unit
) {
    val selectedIds = remember { mutableStateListOf<Long>() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Text("Select items to lock", style = MaterialTheme.typography.titleLarge)
                Button(
                    enabled = selectedIds.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    onClick = {
                        val chosen = items.filter { selectedIds.contains(it.id) }
                        onConfirmAdd(chosen)
                    }
                ) {
                    Text("Lock (${selectedIds.size})")
                }
            }
            if (items.isEmpty()) {
                Text(
                    "No unlocked photos or videos found in your gallery.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().height(320.dp)
                ) {
                    items(items, key = { it.id }) { media ->
                        val picked = selectedIds.contains(media.id)
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (picked) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                    else Modifier
                                )
                                .clickable {
                                    if (picked) selectedIds.remove(media.id)
                                    else selectedIds.add(media.id)
                                }
                        ) {
                            AsyncImage(
                                model = media.contentUri,
                                contentDescription = media.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (media.isVideo) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Video",
                                    tint = Color.White,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp)
                                )
                            }
                            if (picked) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultTile(
    item: PrivateMediaItem,
    onDecryptThumb: suspend (PrivateMediaItem) -> Bitmap?,
    onClick: () -> Unit
) {
    var thumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id) {
        thumb = onDecryptThumb(item)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        val b = thumb
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = item.originalName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.isVideo) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Video", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            Icon(
                imageVector = if (item.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Lock,
                contentDescription = item.originalName,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinLockView(
    initialMode: PinMode,
    canUseBiometric: Boolean,
    onTriggerBiometric: (() -> Unit) -> Unit,
    onBiometricUnlocked: () -> Unit,
    onSubmitSetupPin: suspend (String) -> Boolean,
    onVerifyPin: suspend (String) -> Boolean,
    onPerformReset: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pinLen = PrivateVaultManager.PIN_LENGTH // strict 6 digits

    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var entered by remember { mutableStateOf("") }
    var firstNewPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(canUseBiometric, mode) {
        if (canUseBiometric && mode == PinMode.UNLOCK) {
            onTriggerBiometric(onBiometricUnlocked)
        }
    }

    fun triggerShakeError(message: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        errorMsg = message
        entered = ""
        scope.launch {
            repeat(3) {
                shakeOffset.animateTo(18f, spring(stiffness = 2000f))
                shakeOffset.animateTo(-18f, spring(stiffness = 2000f))
            }
            shakeOffset.animateTo(0f, spring(stiffness = 1500f))
        }
    }

    fun handleDigit(digit: String) {
        if (entered.length >= pinLen) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        errorMsg = null
        entered += digit

        if (entered.length == pinLen) {
            val completed = entered
            scope.launch {
                delay(90) // brief visual beat showing all 6 dots filled
                when (mode) {
                    PinMode.UNLOCK -> {
                        val ok = onVerifyPin(completed)
                        if (!ok) triggerShakeError("Incorrect 6-digit PIN. Try again.")
                    }
                    PinMode.CHANGE_VERIFY_OLD -> {
                        val ok = onVerifyPin(completed)
                        if (ok) {
                            entered = ""
                            mode = PinMode.SETUP_NEW
                        } else {
                            triggerShakeError("Current PIN did not match.")
                        }
                    }
                    PinMode.SETUP_NEW -> {
                        firstNewPin = completed
                        entered = ""
                        mode = PinMode.SETUP_CONFIRM
                    }
                    PinMode.SETUP_CONFIRM -> {
                        if (completed == firstNewPin) {
                            val saved = onSubmitSetupPin(completed)
                            if (!saved) triggerShakeError("Could not save PIN. Try again.")
                        } else {
                            firstNewPin = ""
                            mode = PinMode.SETUP_NEW
                            triggerShakeError("PINs did not match. Start again.")
                        }
                    }
                }
            }
        }
    }

    val titleText = when (mode) {
        PinMode.UNLOCK -> "Enter 6-digit PIN"
        PinMode.CHANGE_VERIFY_OLD -> "Verify current PIN"
        PinMode.SETUP_NEW -> "Set 6-digit password"
        PinMode.SETUP_CONFIRM -> "Confirm 6-digit password"
    }

    val subtitleText = when (mode) {
        PinMode.UNLOCK -> "Unlock Secured folder to view encrypted items"
        PinMode.CHANGE_VERIFY_OLD -> "Enter your current 6-digit PIN to set a new one"
        PinMode.SETUP_NEW -> "Choose a 6-digit password to lock & encrypt private media"
        PinMode.SETUP_CONFIRM -> "Re-enter the same 6-digit password to confirm"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            },
            title = {}
        )

        Spacer(Modifier.weight(0.5f))

        Image(
            painter = painterResource(R.drawable.img_private_vault_1797788754109),
            contentDescription = stringResource(R.string.private_title),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(116.dp)
                .clip(RoundedCornerShape(26.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )

        Spacer(Modifier.height(24.dp))

        // Always 6 dots with smooth shake animation on error
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
        ) {
            repeat(pinLen) { i ->
                val filled = i < entered.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .border(
                            width = 2.dp,
                            color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.height(34.dp).padding(top = 8.dp)
        ) {
            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // Numeric keypad
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BIO", "0", "DEL")
        )
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                row.forEach { key ->
                    when (key) {
                        "BIO" -> {
                            Surface(
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = canUseBiometric && mode == PinMode.UNLOCK) {
                                        onTriggerBiometric(onBiometricUnlocked)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (canUseBiometric && mode == PinMode.UNLOCK) {
                                        Icon(
                                            Icons.Rounded.Fingerprint,
                                            contentDescription = "Biometric unlock",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                            }
                        }
                        "DEL" -> {
                            Surface(
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }
                        else -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .clickable { handleDigit(key) }
                                    .testTag("pin_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Reset PIN button visible on Unlock & Change screens
        if (mode == PinMode.UNLOCK || mode == PinMode.CHANGE_VERIFY_OLD) {
            TextButton(
                onClick = {
                    if (canUseBiometric) {
                        onTriggerBiometric {
                            entered = ""
                            firstNewPin = ""
                            mode = PinMode.SETUP_NEW
                        }
                    } else {
                        showResetConfirm = true
                    }
                },
                modifier = Modifier.testTag("reset_pin_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockReset,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Reset 6-digit password",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(Modifier.weight(1f))
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset 6-digit password?") },
            text = {
                Text("This clears your current 6-digit PIN so you can create a new one immediately. Your encrypted photos and videos stay safe inside the vault.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        entered = ""
                        firstNewPin = ""
                        onPerformReset()
                    }
                ) { Text("Reset PIN", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

private fun canAuthenticateBiometric(context: android.content.Context): Boolean {
    return runCatching {
        BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)
}

private fun showBiometricPrompt(activity: FragmentActivity, onSuccess: () -> Unit) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Verify identity")
        .setSubtitle("Use your fingerprint or face for Secured folder")
        .setNegativeButtonText("Use PIN")
        .build()
    runCatching { prompt.authenticate(info) }
}
