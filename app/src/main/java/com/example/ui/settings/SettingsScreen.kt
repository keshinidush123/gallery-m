package com.example.ui.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AccentPalette
import com.example.domain.model.GallerySettings
import com.example.domain.model.SortOrder
import com.example.domain.model.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: GallerySettings,
    onChangeColumns: (Int) -> Unit,
    onChangeSortOrder: (SortOrder) -> Unit,
    onChangeThemeMode: (ThemeMode) -> Unit,
    onChangeDynamicColor: (Boolean) -> Unit,
    onChangeAccentPalette: (AccentPalette) -> Unit = {},
    onChangeCustomAccentHue: (Float) -> Unit = {},
    onChangeAutoPlay: (Boolean) -> Unit,
    onChangeShowHidden: (Boolean) -> Unit,
    onChangeRetentionDays: (Int) -> Unit,
    onChangeVaultPin: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val rainbowBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.hsl(0f, 0.78f, 0.50f),
            Color.hsl(60f, 0.80f, 0.48f),
            Color.hsl(120f, 0.70f, 0.44f),
            Color.hsl(180f, 0.72f, 0.44f),
            Color.hsl(240f, 0.78f, 0.55f),
            Color.hsl(300f, 0.76f, 0.52f),
            Color.hsl(360f, 0.78f, 0.50f)
        )
    )

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
            },
            title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge) }
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Color Customization Card (Palettes + Custom Hue Picker)
            item {
                SettingsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Color customization", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (settings.dynamicColor) "Using wallpaper colors · tap any swatch to customize"
                        else "Active theme: ${settings.accentPalette.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(AccentPalette.entries) { palette ->
                            val selected = !settings.dynamicColor && settings.accentPalette == palette
                            val swatchColor = if (palette == AccentPalette.CUSTOM) {
                                Color.hsl(((settings.customAccentHue % 360f) + 360f) % 360f, 0.76f, 0.48f)
                            } else {
                                Color(palette.previewHex)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onChangeAccentPalette(palette) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("palette_${palette.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (palette == AccentPalette.CUSTOM) Modifier.background(rainbowBrush)
                                            else Modifier.background(swatchColor)
                                        )
                                        .then(
                                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                ) {
                                    if (selected) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.28f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = palette.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = !settings.dynamicColor && settings.accentPalette == AccentPalette.CUSTOM) {
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            val customColor = Color.hsl(
                                ((settings.customAccentHue % 360f) + 360f) % 360f,
                                0.76f,
                                0.46f
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Custom hue (${settings.customAccentHue.roundToInt()}°)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(customColor)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(rainbowBrush)
                            )
                            Slider(
                                value = settings.customAccentHue,
                                onValueChange = onChangeCustomAccentHue,
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = customColor,
                                    activeTrackColor = Color.Transparent,
                                    inactiveTrackColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("custom_hue_slider")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    // Live mini-preview strip
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "ૐ Preview accent",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsCard {
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onChangeThemeMode(mode) },
                                label = { Text(mode.label.substringBefore(" ")) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = "Match system wallpaper palette on Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = onChangeDynamicColor
                    )
                }
            }

            item {
                SettingsCard {
                    Text(stringResource(R.string.settings_default_columns), style = MaterialTheme.typography.titleMedium)
                    Text("${settings.defaultColumns} columns per row", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(
                        value = settings.defaultColumns.toFloat(),
                        onValueChange = { onChangeColumns(it.toInt()) },
                        valueRange = 2f..6f,
                        steps = 3
                    )
                }
            }

            item {
                SettingsCard {
                    Text(stringResource(R.string.settings_sort_order), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(SortOrder.DATE_DESC, SortOrder.DATE_ASC).forEach { order ->
                            FilterChip(
                                selected = settings.sortOrder == order,
                                onClick = { onChangeSortOrder(order) },
                                label = { Text(order.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(SortOrder.NAME_ASC, SortOrder.SIZE_DESC).forEach { order ->
                            FilterChip(
                                selected = settings.sortOrder == order,
                                onClick = { onChangeSortOrder(order) },
                                label = { Text(order.label) }
                            )
                        }
                    }
                }
            }

            item {
                SettingsCard {
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_autoplay_videos),
                        subtitle = "Start playing videos automatically in the viewer",
                        checked = settings.autoPlayVideos,
                        onCheckedChange = onChangeAutoPlay
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_show_hidden),
                        subtitle = "Display hidden albums and items",
                        checked = settings.showHiddenAlbums,
                        onCheckedChange = onChangeShowHidden
                    )
                }
            }

            item {
                SettingsCard {
                    Text(stringResource(R.string.settings_trash_retention), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 14, 30, 60).forEach { days ->
                            FilterChip(
                                selected = settings.trashRetentionDays == days,
                                onClick = { onChangeRetentionDays(days) },
                                label = { Text("${days}d") }
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onChangeVaultPin)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(stringResource(R.string.settings_change_pin), style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Change or reset the 6-digit password protecting Private album",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.settings_about_version),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
