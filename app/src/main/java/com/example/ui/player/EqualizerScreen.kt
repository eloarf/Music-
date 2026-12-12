package com.example.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.playback.AudioEffectsManager
import com.example.playback.AudioEffectsState
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun EqualizerScreen(
    effectsManager: AudioEffectsManager,
    onBack: () -> Unit
) {
    val state by effectsManager.state.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("eq_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.onBackground
                )
            }
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = tokens.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Equalizer & Effects", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = when {
                        state.attachedAudioSessionId == 0 -> "Start playback to attach live audio session"
                        !state.isSupported -> "Device hardware equalizer unavailable — settings saved"
                        state.isHardwareActive -> "Hardware DSP active · ${state.bandCount} bands"
                        else -> "Hardware DSP ready · ${state.bandCount} bands (off)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            Switch(
                checked = state.enabled,
                onCheckedChange = effectsManager::setEnabled,
                modifier = Modifier.testTag("eq_master_switch")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 6.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
        ) {
            // Presets
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Presets", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                        OutlinedButton(
                            onClick = effectsManager::resetToFlat,
                            shape = tokens.pillShape,
                            modifier = Modifier.testTag("eq_reset_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioEffectsState.BUILT_IN_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = state.presetName == preset,
                                onClick = { effectsManager.selectPreset(preset) },
                                label = { Text(preset) },
                                modifier = Modifier.testTag("eq_preset_${preset.lowercase().replace(" ", "_")}")
                            )
                        }
                        if (state.presetName == AudioEffectsState.PRESET_CUSTOM) {
                            FilterChip(
                                selected = true,
                                onClick = {},
                                label = { Text("Custom") }
                            )
                        }
                    }
                }
            }

            // Frequency Bands
            item {
                ThemedCard {
                    Text("Frequency Bands", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    state.bandLevelsMb.forEachIndexed { idx, levelMb ->
                        val freqHz = state.centerFreqHz.getOrElse(idx) { 0 }
                        val freqLabel = if (freqHz >= 1000) "${freqHz / 1000} kHz" else "$freqHz Hz"
                        val db = levelMb / 100f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(freqLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "%+.1f dB".format(db),
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.primary
                            )
                        }
                        Slider(
                            value = levelMb.toFloat(),
                            onValueChange = { effectsManager.setBandLevel(idx, it.toInt()) },
                            valueRange = state.minBandLevelMb.toFloat()..state.maxBandLevelMb.toFloat(),
                            enabled = state.enabled,
                            modifier = Modifier.testTag("eq_band_slider_$idx")
                        )
                    }
                }
            }

            // Bass Boost & Loudness Enhancer
            item {
                ThemedCard {
                    Text("Enhancements", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Bass Boost", style = MaterialTheme.typography.titleSmall)
                        Text("${state.bassBoostStrength / 10}%", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    }
                    Slider(
                        value = state.bassBoostStrength.toFloat(),
                        onValueChange = { effectsManager.setBassBoostStrength(it.toInt()) },
                        valueRange = 0f..1000f,
                        enabled = state.enabled,
                        modifier = Modifier.testTag("eq_bass_boost_slider")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Loudness Enhancer", style = MaterialTheme.typography.titleSmall)
                        Text("+%.1f dB".format(state.loudnessGainMb / 100f), style = MaterialTheme.typography.labelLarge, color = tokens.accent)
                    }
                    Slider(
                        value = state.loudnessGainMb.toFloat(),
                        onValueChange = { effectsManager.setLoudnessGain(it.toInt()) },
                        valueRange = 0f..1500f,
                        enabled = state.enabled,
                        modifier = Modifier.testTag("eq_loudness_slider")
                    )
                }
            }
        }
    }
}
