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
import kotlinx.coroutines.flow.conflate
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
    val isHardwareActive: Boolean
        get() = attachedAudioSessionId > 0 && isSupported && enabled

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
            val safeMin = minOf(minMb, maxMb)
            val safeMax = maxOf(minMb, maxMb)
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
                return pattern5.map { it.coerceIn(safeMin, safeMax) }
            }
            return List(count) { idx ->
                val pos = if (count == 1) 0f else (idx.toFloat() / (count - 1).toFloat()) * 4f
                val low = pos.toInt().coerceIn(0, 4)
                val high = (low + 1).coerceIn(0, 4)
                val frac = pos - low
                val interpolated = pattern5[low] + (pattern5[high] - pattern5[low]) * frac
                interpolated.roundToInt().coerceIn(safeMin, safeMax)
            }
        }
    }
}

internal interface NativeEqualizerHandle {
    val numberOfBands: Int
    val bandLevelRange: Pair<Int, Int>?
    fun getCenterFreqMilliHz(band: Int): Int
    fun setEnabled(enabled: Boolean)
    fun setBandLevel(band: Int, levelMb: Int)
    fun release()
}

internal interface NativeBassBoostHandle {
    val strengthSupported: Boolean
    fun setEnabled(enabled: Boolean)
    fun setStrength(strength: Int)
    fun release()
}

internal interface NativeLoudnessEnhancerHandle {
    fun setEnabled(enabled: Boolean)
    fun setTargetGain(gainMb: Int)
    fun release()
}

internal interface NativeAudioEffectProvider {
    fun createEqualizer(audioSessionId: Int): NativeEqualizerHandle
    fun createBassBoost(audioSessionId: Int): NativeBassBoostHandle
    fun createLoudnessEnhancer(audioSessionId: Int): NativeLoudnessEnhancerHandle
}

private object AndroidNativeAudioEffectProvider : NativeAudioEffectProvider {
    override fun createEqualizer(audioSessionId: Int): NativeEqualizerHandle {
        val eq = Equalizer(0, audioSessionId)
        return object : NativeEqualizerHandle {
            override val numberOfBands: Int
                get() = eq.numberOfBands.toInt()
            override val bandLevelRange: Pair<Int, Int>?
                get() {
                    val r = eq.bandLevelRange
                    return if (r != null && r.size >= 2) r[0].toInt() to r[1].toInt() else null
                }
            override fun getCenterFreqMilliHz(band: Int): Int = eq.getCenterFreq(band.toShort())
            override fun setEnabled(enabled: Boolean) {
                eq.enabled = enabled
            }
            override fun setBandLevel(band: Int, levelMb: Int) {
                eq.setBandLevel(band.toShort(), levelMb.toShort())
            }
            override fun release() {
                eq.release()
            }
        }
    }

    override fun createBassBoost(audioSessionId: Int): NativeBassBoostHandle {
        val bb = BassBoost(0, audioSessionId)
        return object : NativeBassBoostHandle {
            override val strengthSupported: Boolean
                get() = bb.strengthSupported
            override fun setEnabled(enabled: Boolean) {
                bb.enabled = enabled
            }
            override fun setStrength(strength: Int) {
                bb.setStrength(strength.toShort())
            }
            override fun release() {
                bb.release()
            }
        }
    }

    override fun createLoudnessEnhancer(audioSessionId: Int): NativeLoudnessEnhancerHandle {
        val le = LoudnessEnhancer(audioSessionId)
        return object : NativeLoudnessEnhancerHandle {
            override fun setEnabled(enabled: Boolean) {
                le.enabled = enabled
            }
            override fun setTargetGain(gainMb: Int) {
                le.setTargetGain(gainMb)
            }
            override fun release() {
                le.release()
            }
        }
    }
}

class AudioEffectsManager internal constructor(
    private val settingsRepository: SettingsRepository,
    private val effectProvider: NativeAudioEffectProvider
) {
    constructor(settingsRepository: SettingsRepository) : this(
        settingsRepository = settingsRepository,
        effectProvider = AndroidNativeAudioEffectProvider
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    private var equalizer: NativeEqualizerHandle? = null
    private var bassBoost: NativeBassBoostHandle? = null
    private var loudnessEnhancer: NativeLoudnessEnhancerHandle? = null
    private var lastSettings: UserSettings = UserSettings()
    @Volatile
    private var hasLoadedSettings: Boolean = false
    private val settingsMutex = Mutex()
    private val pendingSettingsUpdates = AtomicInteger(0)

    init {
        scope.launch {
            settingsRepository.userSettings.conflate().collect {
                settingsMutex.withLock {
                    val latest = settingsRepository.getSettingsOnce()
                    lastSettings = latest
                    hasLoadedSettings = true
                    if (pendingSettingsUpdates.get() == 0) {
                        syncStateWithSettings(latest)
                        applyNativeEffectsFromState()
                    }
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

        var createdEq: NativeEqualizerHandle? = null
        try {
            createdEq = effectProvider.createEqualizer(audioSessionId)
            val eqBands = createdEq.numberOfBands
            val range = createdEq.bandLevelRange
            if (eqBands > 0 && range != null && range.second > range.first) {
                val parsedFreqs = mutableListOf<Int>()
                for (i in 0 until eqBands) {
                    parsedFreqs.add((createdEq.getCenterFreqMilliHz(i) / 1000).coerceAtLeast(20))
                }
                bands = eqBands
                minMb = range.first
                maxMb = range.second
                freqs.addAll(parsedFreqs)
                equalizer = createdEq
                hardwareSupported = true
            } else {
                runCatching { createdEq.release() }
            }
        } catch (_: Throwable) {
            runCatching { createdEq?.release() }
            equalizer = null
        }

        runCatching {
            bassBoost = effectProvider.createBassBoost(audioSessionId)
        }
        runCatching {
            loudnessEnhancer = effectProvider.createLoudnessEnhancer(audioSessionId)
        }

        _state.update { current ->
            val rawLevels = if (pendingSettingsUpdates.get() == 0 && hasLoadedSettings) {
                if (lastSettings.eqBandLevelsMb.isNotEmpty()) {
                    lastSettings.eqBandLevelsMb
                } else {
                    AudioEffectsState.computePresetLevels(
                        presetName = lastSettings.eqPresetName,
                        bandCount = bands,
                        minMb = minMb,
                        maxMb = maxMb
                    )
                }
            } else {
                current.bandLevelsMb
            }
            val currentLevels = normalizeBandLevels(
                raw = rawLevels,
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
        applyNativeEffectsFromState()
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
        val safeMin = minOf(current.minBandLevelMb, current.maxBandLevelMb)
        val safeMax = maxOf(current.minBandLevelMb, current.maxBandLevelMb)
        val clamped = levelMb.coerceIn(safeMin, safeMax)
        val updated = normalizeBandLevels(
            raw = current.bandLevelsMb,
            bandCount = current.bandCount,
            minMb = safeMin,
            maxMb = safeMax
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
        val safeMin = minOf(current.minBandLevelMb, current.maxBandLevelMb)
        val safeMax = maxOf(current.minBandLevelMb, current.maxBandLevelMb)
        val zeroVal = 0.coerceIn(safeMin, safeMax)
        val zeroLevels = List(current.bandCount.coerceAtLeast(1)) { zeroVal }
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
                        hasLoadedSettings = true
                        syncStateWithSettings(latest)
                        applyNativeEffectsFromState()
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

    private fun applyNativeEffectsValues(
        enabled: Boolean,
        rawBandLevels: List<Int>,
        bassBoostStrength: Int,
        loudnessGainMb: Int
    ) {
        val current = _state.value
        val safeMin = minOf(current.minBandLevelMb, current.maxBandLevelMb)
        val safeMax = maxOf(current.minBandLevelMb, current.maxBandLevelMb)
        val normalizedLevels = normalizeBandLevels(
            raw = rawBandLevels,
            bandCount = current.bandCount,
            minMb = safeMin,
            maxMb = safeMax
        )
        runCatching {
            if (current.isSupported) {
                equalizer?.let { eq ->
                    eq.setEnabled(enabled)
                    for (i in 0 until eq.numberOfBands) {
                        val lvl = normalizedLevels.getOrElse(i) { 0 }
                            .coerceIn(safeMin, safeMax)
                        eq.setBandLevel(i, lvl)
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                val active = enabled && bassBoostStrength > 0
                bb.setEnabled(active)
                if (bb.strengthSupported) {
                    bb.setStrength(bassBoostStrength.coerceIn(0, 1000))
                }
            }
        }
        runCatching {
            loudnessEnhancer?.let { le ->
                val active = enabled && loudnessGainMb > 0
                le.setEnabled(active)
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
    ): List<Int> {
        val safeMin = minOf(minMb, maxMb)
        val safeMax = maxOf(minMb, maxMb)
        return List(bandCount.coerceAtLeast(1)) { idx ->
            raw.getOrElse(idx) { 0 }.coerceIn(safeMin, safeMax)
        }
    }
}
