package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.Song
import com.example.themes.AppThemeConfig
import com.example.themes.FontOption
import com.example.themes.TextRole
import com.example.ui.components.ArtworkImage
import com.example.ui.components.SkinButton
import com.example.ui.components.SkinSearchField
import com.example.ui.components.SkinSlider
import com.example.ui.components.SkinSwitch
import com.example.ui.components.SongRowItem
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.PersonalMusicTheme
import com.example.ui.theme.toFontFamily

private val SAMPLE_PREVIEW_SONG = Song(
    id = -99L,
    audioUri = "",
    fileName = "midnight_city.flac",
    title = "Afterhours Velvet",
    artist = "Nora & The Echoes",
    albumArtist = "Nora & The Echoes",
    album = "Late Reception",
    trackNumber = 3,
    durationMs = 248_000L,
    year = 2024,
    artworkPath = null,
    fileSizeBytes = 18_400_000L,
    dateAdded = 0L,
    lastModified = 0L,
    audioFormat = "FLAC",
    contentHash = null,
    isAvailable = true,
    sourceType = "PREVIEW",
    tags = listOf(TagEntity(id = 1L, name = "nightdrive", colorHex = 0xFF8E6BFF)),
    genres = listOf(
        GenreEntity(
            id = 1L,
            name = "Neo-Soul",
            normalizedName = "neo-soul",
            category = "POPULAR",
            colorHex = 0xFFFF8C32,
            isCustom = false
        )
    )
)

@Composable
fun ThemeLiveInteractivePreview(
    draftTheme: AppThemeConfig,
    modifier: Modifier = Modifier
) {
    var previewTab by remember { mutableIntStateOf(0) }
    var previewPlaying by remember { mutableStateOf(true) }
    var previewSwitch by remember { mutableStateOf(true) }
    var previewSlider by remember { mutableFloatStateOf(0.64f) }
    var previewQuery by remember { mutableStateOf("") }

    PersonalMusicTheme(themeConfig = draftTheme) {
        val tokens = LocalPersonalThemeTokens.current
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("theme_studio_live_preview"),
            shape = tokens.cardShape,
            color = tokens.background,
            border = BorderStroke(1.5.dp, tokens.primary.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE PREVIEW · ${draftTheme.skinId.displayName}",
                            style = tokens.metadataTextStyle,
                            color = tokens.primary
                        )
                        Text(
                            text = draftTheme.name,
                            style = tokens.sectionHeaderTextStyle,
                            color = tokens.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Track", "Controls", "Card").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = previewTab == idx,
                                onClick = { previewTab = idx },
                                label = { Text(label, style = tokens.metadataTextStyle) }
                            )
                        }
                    }
                }

                when (previewTab) {
                    0 -> {
                        SongRowItem(
                            song = SAMPLE_PREVIEW_SONG,
                            isCurrent = true,
                            isPlaying = previewPlaying,
                            onPlayClick = { previewPlaying = !previewPlaying },
                            onMoreClick = {}
                        )
                        // Compact Mini-Player Preview
                        Surface(
                            shape = tokens.buttonShape,
                            color = tokens.surfaceVariant,
                            border = BorderStroke(1.dp, tokens.primary.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(
                                    artworkPath = null,
                                    title = SAMPLE_PREVIEW_SONG.title,
                                    size = 34.dp,
                                    spinWhenPlaying = true,
                                    isPlaying = previewPlaying
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "02:39 / 04:08",
                                        style = tokens.numericTextStyle.copy(
                                            fontSize = MaterialTheme.typography.labelSmall.fontSize
                                        ),
                                        color = tokens.primary
                                    )
                                    Text(
                                        text = SAMPLE_PREVIEW_SONG.title,
                                        style = tokens.songTitleTextStyle,
                                        color = tokens.onSurface,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(tokens.pillShape)
                                        .clickable { previewPlaying = !previewPlaying }
                                        .padding(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (previewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Preview play pause",
                                        tint = tokens.primary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Preview next",
                                    tint = tokens.onSurface
                                )
                            }
                        }
                    }

                    1 -> {
                        SkinSearchField(
                            query = previewQuery,
                            onQueryChange = { previewQuery = it },
                            placeholder = "Search tracks, #tags, genres..."
                        )
                        SkinSlider(
                            value = previewSlider,
                            onValueChange = { previewSlider = it }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SkinButton(onClick = { previewPlaying = !previewPlaying }) {
                                Text(if (previewPlaying) "Playing" else "Paused")
                            }
                            SkinSwitch(
                                checked = previewSwitch,
                                onCheckedChange = { previewSwitch = it }
                            )
                        }
                    }

                    else -> {
                        ThemedCard {
                            Text(
                                text = draftTheme.skinId.badge,
                                style = tokens.metadataTextStyle,
                                color = tokens.accent
                            )
                            Text(
                                text = "Late Night Mixtape · 14 Tracks",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "47m · High-contrast card trim, ${draftTheme.cornerRadiusDp.toInt()}dp radius & ${draftTheme.displayFont.displayName} headings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SkinSignatureCard(
    skinPreset: AppThemeConfig,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val bg = Color(skinPreset.backgroundHex.toInt())
    val surf = Color(skinPreset.surfaceHex.toInt())
    val primary = Color(skinPreset.primaryHex.toInt())
    val secondary = Color(skinPreset.secondaryHex.toInt())
    val accent = Color(skinPreset.accentHex.toInt())
    val onBg = Color(skinPreset.onBackgroundHex.toInt())

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("skin_card_${skinPreset.skinId.name.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) primary else onBg.copy(alpha = 0.22f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = surf,
                    border = BorderStroke(1.dp, primary.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = skinPreset.skinId.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = primary,
                        fontFamily = skinPreset.displayFont.toFontFamily(),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(primary))
                    Box(Modifier.size(14.dp).clip(CircleShape).background(secondary))
                    Box(Modifier.size(14.dp).clip(CircleShape).background(accent))
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected skin",
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = skinPreset.skinId.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = skinPreset.displayFont.toFontFamily(),
                color = onBg
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = skinPreset.skinId.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = onBg.copy(alpha = 0.74f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${skinPreset.componentStyle.cardVariant.label} · ${skinPreset.componentStyle.sliderStyle.label} · ${skinPreset.nowPlayingStyle.label}",
                style = MaterialTheme.typography.labelSmall,
                color = secondary
            )
        }
    }
}

@Composable
fun ThemeSwatchSelectorRow(
    label: String,
    swatches: List<Long>,
    selected: Long,
    onSelect: (Long) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            swatches.forEach { hex ->
                val active = hex == selected
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex.toInt()))
                        .border(
                            width = if (active) 3.dp else 1.dp,
                            color = if (active) tokens.onSurface else tokens.onSurface.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
fun FontSamplePill(
    font: FontOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Surface(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("font_option_${font.name.lowercase()}"),
        shape = tokens.pillShape,
        color = if (selected) tokens.primary.copy(alpha = 0.18f) else tokens.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.75.dp,
            color = if (selected) tokens.primary else tokens.cardBorderColor.copy(alpha = 0.4f)
        )
    ) {
        Text(
            text = font.displayName,
            fontFamily = font.toFontFamily(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) tokens.primary else tokens.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun ThemePaletteCardCompact(
    config: AppThemeConfig,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onSelect)
            .testTag("theme_preset_${config.id}"),
        shape = MaterialTheme.shapes.medium,
        color = Color(config.backgroundHex.toInt()),
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) Color(config.primaryHex.toInt()) else Color(config.onBackgroundHex.toInt()).copy(alpha = 0.2f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.primaryHex.toInt())))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.secondaryHex.toInt())))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.accentHex.toInt())))
                }
                if (isSelected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color(config.primaryHex.toInt()),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = config.name,
                style = MaterialTheme.typography.titleSmall,
                color = Color(config.onBackgroundHex.toInt()),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = config.nowPlayingStyle.label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(config.onBackgroundHex.toInt()).copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
