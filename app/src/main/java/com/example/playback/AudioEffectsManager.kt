package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.compose.runtime.Immutable
import com.example.data.model.UserSettings
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

@Immutable
data class AudioEffectsState(
    val isSupported: Boolean = true,
    val attachedAudioSessionId: Int = 0,
    val enabled: Boolean = false,
    val bandCount: Int = 5,
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500,
    val centerFreqHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val presetName: String = PRESET_FLAT,
    val bassBoostStrength: Int = 0,
    val loudnessGainMb: Int = 0
) {
    companion object {
        const val PRESET_FLAT = "Flat"
        const val PRESET_BASS_BOOST = "Bass Boost"
        const val PRESET_VOCAL = "Vocal"
        const val PRESET_ACOUSTIC = "Acoustic"
        const val PRESET_ELECTRONIC = "Electronic"
        const val PRESET_TREBLE_BOOST = "Treble Boost"
        const val PRESET_LATE_NIGHT = "Late Night"
        const val PRESET_CUSTOM = "Custom"

        val BUILT_IN_PRESETS = listOf(
            PRESET_FLAT,
            PRESET_BASS_BOOST,
            PRESET_VOCAL,
            PRESET_ACOUSTIC,
            PRESET_ELECTRONIC,
            PRESET_TREBLE_BOOST,
            PRESET_LATE_NIGHT
        )

        fun computePresetLevels(
            presetName: String,
            bandCount: Int,
            minMb: Int,
            maxMb: Int
        ): List<Int> {
            val count = bandCount.coerceAtLeast(1)
            val pattern5 = when (presetName) {
                PRESET_BASS_BOOST -> listOf(600, 350, 0, -100, -150)
                PRESET_VOCAL -> listOf(-250, 150, 450, 350, 100)
                PRESET_ACOUSTIC -> listOf(300, 150, 50, 200, 350)
                PRESET_ELECTRONIC -> listOf(450, 250, -100, 200, 450)
                PRESET_TREBLE_BOOST -> listOf(-150, -50, 100, 400, 650)
                PRESET_LATE_NIGHT -> listOf(-300, 100, 250, 150, -200)
                else -> listOf(0, 0, 0, 0, 0)
            }
            if (count == 5) {
                return pattern5.map { it.coerceIn(minMb, maxMb) }
            }
            return List(count) { idx ->
                val pos = if (count == 1) 0f else (idx.toFloat() / (count - 1).toFloat()) * 4f
                val low = pos.toInt().coerceIn(0, 4)
                val high = (low + 1).coerceIn(0, 4)
                val frac = pos - low
                val interpolated = pattern5[low] + (pattern5[high] - pattern5[low]) * frac
                interpolated.roundToInt().coerceIn(minMb, maxMb)
            }
        }
    }
}

class AudioEffectsManager(
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var lastSettings: UserSettings = UserSettings()
    private val settingsMutex = Mutex()
    private val pendingSettingsUpdates = AtomicInteger(0)

    init {
        scope.launch {
            settingsRepository.userSettings.collect { settings ->
                lastSettings = settings
                if (pendingSettingsUpdates.get() == 0) {
                    syncStateWithSettings(settings)
                    applyNativeEffects(settings)
                }
            }
        }
    }

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        if (_state.value.attachedAudioSessionId == audioSessionId && equalizer != null) {
            return
        }
        releaseNativeEffects()

        var hardwareSupported = false
        var bands = 5
        var minMb = -1500
        var maxMb = 1500
        val freqs = mutableListOf<Int>()

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val eqBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            if (eqBands > 0 && range != null && range.size >= 2 && range[1] > range[0]) {
                bands = eqBands
                minMb = range[0].toInt()
                maxMb = range[1].toInt()
                for (i in 0 until bands) {
                    freqs.add((eq.getCenterFreq(i.toShort()) / 1000).coerceAtLeast(20))
                }
                hardwareSupported = true
            }
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
        }
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }

        _state.update { current ->
            val currentLevels = normalizeBandLevels(
                raw = lastSettings.eqBandLevelsMb.ifEmpty { current.bandLevelsMb },
                bandCount = bands,
                minMb = minMb,
                maxMb = maxMb
            )
            current.copy(
                isSupported = hardwareSupported,
                attachedAudioSessionId = audioSessionId,
                bandCount = bands,
                minBandLevelMb = minMb,
                maxBandLevelMb = maxMb,
                centerFreqHz = if (freqs.isNotEmpty()) freqs else current.centerFreqHz.take(bands),
                bandLevelsMb = currentLevels
            )
        }
        applyNativeEffects(lastSettings)
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        applyNativeEffectsFromState()
        persistSettingsUpdate { it.copy(eqEnabled = enabled) }
    }

    fun selectPreset(presetName: String) {
        val current = _state.value
        val levels = AudioEffectsState.computePresetLevels(
            presetName = presetName,
            bandCount = current.bandCount,
            minMb = current.minBandLevelMb,
            maxMb = current.maxBandLevelMb
        )
        _state.update {
            it.copy(
                enabled = true,
                presetName = presetName,
                bandLevelsMb = levels
            )
        }
        applyNativeEffectsFromState()
        persistSettingsUpdate {
            it.copy(
                eqEnabled = true,
                eqPresetName = presetName,
                eqBandLevelsMb = levels
            )
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        if (bandIndex !in 0 until current.bandCount) return
        val clamped = levelMb.coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
        val updated = normalizeBandLevels(
            raw = current.bandLevelsMb,
            bandCount = current.bandCount,
            minMb = current.minBandLevelMb,
            maxMb = current.maxBandLevelMb
        ).toMutableList()
        updated[bandIndex] = clamped

        _state.update {
            it.copy(
                enabled = true,
                presetName = AudioEffectsState.PRESET_CUSTOM,
                bandLevelsMb = updated
            )
        }
        applyNativeEffectsFromState()
        persistSettingsUpdate {
            it.copy(
                eqEnabled = true,
                eqPresetName = AudioEffectsState.PRESET_CUSTOM,
                eqBandLevelsMb = updated
            )
        }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.update { it.copy(bassBoostStrength = clamped) }
        applyNativeEffectsFromState()
        persistSettingsUpdate { it.copy(bassBoostStrength = clamped) }
    }

    fun setLoudnessGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1500)
        _state.update { it.copy(loudnessGainMb = clamped) }
        applyNativeEffectsFromState()
        persistSettingsUpdate { it.copy(loudnessGainMb = clamped) }
    }

    fun resetToFlat() {
        val current = _state.value
        val zeroLevels = List(current.bandCount) { 0 }
        _state.update {
            it.copy(
                presetName = AudioEffectsState.PRESET_FLAT,
                bandLevelsMb = zeroLevels,
                bassBoostStrength = 0,
                loudnessGainMb = 0
            )
        }
        applyNativeEffectsFromState()
        persistSettingsUpdate {
            it.copy(
                eqPresetName = AudioEffectsState.PRESET_FLAT,
                eqBandLevelsMb = zeroLevels,
                bassBoostStrength = 0,
                loudnessGainMb = 0
            )
        }
    }

    private fun persistSettingsUpdate(transform: (UserSettings) -> UserSettings) {
        pendingSettingsUpdates.incrementAndGet()
        scope.launch {
            settingsMutex.withLock {
                try {
                    settingsRepository.updateSettings(transform)
                } finally {
                    val remaining = pendingSettingsUpdates.decrementAndGet().coerceAtLeast(0)
                    if (remaining == 0) {
                        val latest = settingsRepository.getSettingsOnce()
                        lastSettings = latest
                        syncStateWithSettings(latest)
                        applyNativeEffects(latest)
                    }
                }
            }
        }
    }

    fun release() {
        releaseNativeEffects()
        _state.update { it.copy(attachedAudioSessionId = 0) }
    }

    private fun syncStateWithSettings(settings: UserSettings) {
        _state.update { current ->
            val levels = normalizeBandLevels(
                raw = if (settings.eqBandLevelsMb.isNotEmpty()) {
                    settings.eqBandLevelsMb
                } else {
                    AudioEffectsState.computePresetLevels(
                        presetName = settings.eqPresetName,
                        bandCount = current.bandCount,
                        minMb = current.minBandLevelMb,
                        maxMb = current.maxBandLevelMb
                    )
                },
                bandCount = current.bandCount,
                minMb = current.minBandLevelMb,
                maxMb = current.maxBandLevelMb
            )
            current.copy(
                enabled = settings.eqEnabled,
                presetName = settings.eqPresetName,
                bandLevelsMb = levels,
                bassBoostStrength = settings.bassBoostStrength.coerceIn(0, 1000),
                loudnessGainMb = settings.loudnessGainMb.coerceIn(0, 1500)
            )
        }
    }

    private fun applyNativeEffectsFromState() {
        val current = _state.value
        applyNativeEffectsValues(
            enabled = current.enabled,
            rawBandLevels = current.bandLevelsMb,
            bassBoostStrength = current.bassBoostStrength,
            loudnessGainMb = current.loudnessGainMb
        )
    }

    private fun applyNativeEffects(settings: UserSettings) {
        val current = _state.value
        val rawLevels = if (settings.eqBandLevelsMb.isNotEmpty()) settings.eqBandLevelsMb else current.bandLevelsMb
        applyNativeEffectsValues(
            enabled = settings.eqEnabled,
            rawBandLevels = rawLevels,
            bassBoostStrength = settings.bassBoostStrength,
            loudnessGainMb = settings.loudnessGainMb
        )
    }

    private fun applyNativeEffectsValues(
        enabled: Boolean,
        rawBandLevels: List<Int>,
        bassBoostStrength: Int,
        loudnessGainMb: Int
    ) {
        val current = _state.value
        val normalizedLevels = normalizeBandLevels(
            raw = rawBandLevels,
            bandCount = current.bandCount,
            minMb = current.minBandLevelMb,
            maxMb = current.maxBandLevelMb
        )
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = enabled
                for (i in 0 until eq.numberOfBands.toInt()) {
                    val lvl = normalizedLevels.getOrElse(i) { 0 }
                        .coerceIn(current.minBandLevelMb, current.maxBandLevelMb)
                    eq.setBandLevel(i.toShort(), lvl.toShort())
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                val active = enabled && bassBoostStrength > 0
                bb.enabled = active
                if (bb.strengthSupported) {
                    bb.setStrength(bassBoostStrength.coerceIn(0, 1000).toShort())
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                val active = enabled && loudnessGainMb > 0
                le.enabled = active
                le.setTargetGain(loudnessGainMb.coerceIn(0, 1500))
            }
        }
    }

    private fun releaseNativeEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
    }

    private fun normalizeBandLevels(
        raw: List<Int>,
        bandCount: Int,
        minMb: Int,
        maxMb: Int
    ): List<Int> = List(bandCount.coerceAtLeast(1)) { idx ->
        raw.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
    }
}
