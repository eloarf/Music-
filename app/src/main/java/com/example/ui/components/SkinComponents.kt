package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.themes.ButtonVariant
import com.example.themes.CardVariant
import com.example.themes.SearchFieldStyle
import com.example.themes.SliderStyle
import com.example.themes.SwitchStyle
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlin.math.roundToInt

/**
 * Skin-aware surface container honoring the active theme's [CardVariant]
 * (double concierge borders, brutal offset stamp, Y2K chrome bevel, cassette hardware panel,
 * psychedelic gradient wash, hairline architectural rule, or soft elevated card).
 */
@Composable
fun SkinThemedSurface(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val comp = tokens.componentStyle
    val bg = containerColor ?: tokens.surface
    val padding = contentPadding ?: PaddingValues(tokens.cardPadding)

    when (comp.cardVariant) {
        CardVariant.BRUTAL_BORDER -> {
            Box(modifier = modifier) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 3.dp, y = 3.dp)
                        .clip(tokens.cardShape)
                        .background(tokens.primary.copy(alpha = 0.85f))
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                    shape = tokens.cardShape,
                    color = bg,
                    contentColor = tokens.onSurface,
                    border = BorderStroke(tokens.cardBorderWidth.coerceAtLeast(1.5.dp), tokens.cardBorderColor)
                ) {
                    Column(modifier = Modifier.padding(padding), content = content)
                }
            }
        }

        CardVariant.DOUBLE_FRAME -> {
            Surface(
                modifier = modifier.then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
                shape = tokens.cardShape,
                color = bg,
                contentColor = tokens.onSurface,
                border = BorderStroke(1.25.dp, tokens.cardBorderColor),
                shadowElevation = tokens.cardElevation
            ) {
                Box(
                    modifier = Modifier
                        .padding(3.dp)
                        .border(0.75.dp, tokens.primary.copy(alpha = 0.35f), tokens.cardShape)
                ) {
                    Column(modifier = Modifier.padding(padding), content = content)
                }
            }
        }

        CardVariant.CHROME_BEVEL -> {
            val chromeBrush = Brush.verticalGradient(
                listOf(
                    tokens.surfaceVariant.copy(alpha = 0.92f),
                    bg,
                    tokens.background.copy(alpha = 0.95f)
                )
            )
            Surface(
                modifier = modifier.then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
                shape = tokens.cardShape,
                color = Color.Transparent,
                contentColor = tokens.onSurface,
                border = BorderStroke(1.5.dp, tokens.secondary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .background(chromeBrush)
                        .border(
                            0.75.dp,
                            tokens.primary.copy(alpha = 0.35f),
                            tokens.cardShape
                        )
                        .padding(padding),
                    content = content
                )
            }
        }

        CardVariant.HARDWARE_PANEL -> {
            Surface(
                modifier = modifier.then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
                shape = tokens.cardShape,
                color = bg,
                contentColor = tokens.onSurface,
                border = BorderStroke(1.5.dp, tokens.cardBorderColor),
                shadowElevation = 1.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(4.dp).clip(CircleShape).background(tokens.secondary))
                            Box(Modifier.size(4.dp).clip(CircleShape).background(tokens.primary.copy(alpha = 0.7f)))
                        }
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .background(tokens.mutedText.copy(alpha = 0.4f))
                        )
                    }
                    Column(modifier = Modifier.padding(padding), content = content)
                }
            }
        }

        CardVariant.GRADIENT_GLOW -> {
            val glowBrush = Brush.linearGradient(
                listOf(
                    bg,
                    tokens.gradientStart.copy(alpha = 0.18f),
                    tokens.gradientEnd.copy(alpha = 0.14f)
                )
            )
            Surface(
                modifier = modifier.then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
                shape = tokens.cardShape,
                color = Color.Transparent,
                contentColor = tokens.onSurface,
                border = BorderStroke(1.25.dp, tokens.primary.copy(alpha = 0.42f)),
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .background(glowBrush)
                        .padding(padding),
                    content = content
                )
            }
        }

        CardVariant.SOFT_ELEVATED,
        CardVariant.FLAT_HAIRLINE -> {
            val border = if (tokens.cardBorderWidth > 0.dp) {
                BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor)
            } else null
            Surface(
                modifier = modifier.then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                ),
                shape = tokens.cardShape,
                color = bg,
                contentColor = tokens.onSurface,
                border = border,
                shadowElevation = if (comp.cardVariant == CardVariant.SOFT_ELEVATED) 3.dp else 0.dp
            ) {
                Column(modifier = Modifier.padding(padding), content = content)
            }
        }
    }
}

@Composable
fun SkinButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    when (tokens.componentStyle.buttonVariant) {
        ButtonVariant.OUTLINED -> {
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                modifier = modifier,
                shape = tokens.buttonShape,
                border = BorderStroke(1.25.dp, tokens.primary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.primary),
                content = content
            )
        }
        ButtonVariant.BRUTAL_OFFSET -> {
            Box(modifier = modifier) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(x = 2.dp, y = 2.dp)
                        .clip(tokens.buttonShape)
                        .background(tokens.accent)
                )
                Button(
                    onClick = onClick,
                    enabled = enabled,
                    shape = tokens.buttonShape,
                    border = BorderStroke(1.5.dp, tokens.onBackground),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    ),
                    content = content
                )
            }
        }
        ButtonVariant.BEVEL_CHROME -> {
            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = modifier,
                shape = tokens.buttonShape,
                border = BorderStroke(1.25.dp, tokens.secondary),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.surfaceVariant,
                    contentColor = tokens.primary
                ),
                content = content
            )
        }
        ButtonVariant.FILLED,
        ButtonVariant.PILL_SOFT -> {
            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = modifier,
                shape = if (tokens.componentStyle.buttonVariant == ButtonVariant.PILL_SOFT) {
                    RoundedCornerShape(50)
                } else {
                    tokens.buttonShape
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                content = content
            )
        }
    }
}

@Composable
fun SkinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val tokens = LocalPersonalThemeTokens.current
    val style = tokens.componentStyle.sliderStyle
    val fraction = if (valueRange.endInclusive > valueRange.start) {
        ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    } else 0f

    Column(modifier = modifier) {
        if (style == SliderStyle.SEGMENTED_LED || style == SliderStyle.WAVE_BAR || style == SliderStyle.BRUTAL_TRACK) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (style == SliderStyle.WAVE_BAR) 18.dp else 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    when (style) {
                        SliderStyle.SEGMENTED_LED -> {
                            val segments = 24
                            val gap = 3.dp.toPx()
                            val segW = (size.width - gap * (segments - 1)) / segments
                            val litCount = (fraction * segments).roundToInt()
                            for (i in 0 until segments) {
                                val x = i * (segW + gap)
                                val color = when {
                                    i >= litCount -> tokens.onSurface.copy(alpha = 0.14f)
                                    i > segments * 0.82f -> tokens.secondary
                                    else -> tokens.primary
                                }
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(x, 1.dp.toPx()),
                                    size = Size(segW.coerceAtLeast(1f), size.height - 2.dp.toPx()),
                                    cornerRadius = CornerRadius(1.5.dp.toPx())
                                )
                            }
                        }
                        SliderStyle.WAVE_BAR -> {
                            val dots = 28
                            val step = size.width / dots
                            for (i in 0 until dots) {
                                val x = i * step + step * 0.5f
                                val amp = 0.45f + 0.5f * kotlin.math.sin(i * 0.7f).let { kotlin.math.abs(it) }
                                val barH = size.height * amp
                                val active = i.toFloat() / dots <= fraction
                                drawRoundRect(
                                    color = if (active) tokens.primary else tokens.onSurface.copy(alpha = 0.18f),
                                    topLeft = Offset(x - 2.dp.toPx(), (size.height - barH) / 2f),
                                    size = Size(4.dp.toPx(), barH),
                                    cornerRadius = CornerRadius(2.dp.toPx())
                                )
                            }
                        }
                        SliderStyle.BRUTAL_TRACK -> {
                            drawRect(
                                color = tokens.onSurface.copy(alpha = 0.15f),
                                topLeft = Offset.Zero,
                                size = size
                            )
                            drawRect(
                                color = tokens.primary,
                                topLeft = Offset.Zero,
                                size = Size(size.width * fraction, size.height)
                            )
                        }
                        SliderStyle.CONTINUOUS -> Unit
                    }
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    valueRange = valueRange,
                    colors = SliderDefaults.colors(
                        thumbColor = tokens.accent,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.primary,
                    activeTrackColor = tokens.primary,
                    inactiveTrackColor = tokens.onSurface.copy(alpha = 0.18f)
                )
            )
        }
    }
}

@Composable
fun SkinSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    when (tokens.componentStyle.switchStyle) {
        SwitchStyle.MECHANICAL_SWITCH -> {
            Row(
                modifier = modifier
                    .clip(tokens.buttonShape)
                    .background(if (checked) tokens.primary.copy(alpha = 0.22f) else tokens.surfaceVariant)
                    .border(
                        1.25.dp,
                        if (checked) tokens.primary else tokens.cardBorderColor,
                        tokens.buttonShape
                    )
                    .clickable { onCheckedChange(!checked) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (checked) tokens.primary else tokens.mutedText.copy(alpha = 0.35f))
                )
                Text(
                    text = if (checked) "ON" else "OFF",
                    style = tokens.metadataTextStyle,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) tokens.primary else tokens.mutedText
                )
            }
        }
        SwitchStyle.PILL_GLOW -> {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = tokens.onPrimary,
                    checkedTrackColor = tokens.primary,
                    checkedBorderColor = tokens.accent,
                    uncheckedThumbColor = tokens.mutedText,
                    uncheckedTrackColor = tokens.surfaceVariant,
                    uncheckedBorderColor = tokens.cardBorderColor
                )
            )
        }
        SwitchStyle.MATERIAL -> {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier
            )
        }
    }
}

@Composable
fun SkinSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    val style = tokens.componentStyle.searchFieldStyle
    val shape = when (style) {
        SearchFieldStyle.PILL_SOFT -> RoundedCornerShape(50)
        SearchFieldStyle.BOXED_OUTLINE,
        SearchFieldStyle.HARDWARE_RECESS,
        SearchFieldStyle.DOUBLE_RULE -> tokens.cardShape
    }
    val bg = when (style) {
        SearchFieldStyle.HARDWARE_RECESS -> tokens.background
        SearchFieldStyle.PILL_SOFT -> tokens.surfaceVariant
        else -> tokens.surface
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = bg,
        border = BorderStroke(
            width = if (style == SearchFieldStyle.DOUBLE_RULE) 1.5.dp else 1.dp,
            color = tokens.cardBorderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = tokens.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.mutedText
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.onSurface),
                    cursorBrush = SolidColor(tokens.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = tokens.mutedText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
