package com.example.kilo.audio.effects

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.kilo.playback.NativeAudioEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class EqualizerViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        class Factory(private val application: Application) : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return EqualizerViewModel(application) as T
            }
        }
    }
    private val prefs = application.getSharedPreferences("kilo_equalizer", 0)
    private val json = Json { ignoreUnknownKeys = true; allowStructuredMapKeys = true }

    // 10-band EQ state
    private val _gainsDb = MutableStateFlow<FloatArray>(loadGains())
    val gainsDb: StateFlow<FloatArray> = _gainsDb

    private val _frequenciesHz = MutableStateFlow<FloatArray>(NativeAudioEngine.EQ_BAND_FREQUENCIES)
    val frequenciesHz: StateFlow<FloatArray> = _frequenciesHz

    private val _qValues = MutableStateFlow<FloatArray>(FloatArray(10) { 0.707f })
    val qValues: StateFlow<FloatArray> = _qValues

    private val _enabled = MutableStateFlow<Boolean>(prefs.getBoolean("eq_enabled", true))
    val enabled: StateFlow<Boolean> = _enabled

    private val _selectedPresetId = MutableStateFlow<String>(prefs.getString("eq_preset", "flat") ?: "flat")
    val selectedPresetId: StateFlow<String> = _selectedPresetId

    private val _masterGainDb = MutableStateFlow<Float>(prefs.getFloat("eq_master_gain", 0f))
    val masterGainDb: StateFlow<Float> = _masterGainDb

    // Limiter state
    private val _limiterEnabled = MutableStateFlow<Boolean>(prefs.getBoolean("limiter_enabled", true))
    val limiterEnabled: StateFlow<Boolean> = _limiterEnabled

    private val _limiterThresholdDb = MutableStateFlow<Float>(prefs.getFloat("limiter_threshold", 0f))
    val limiterThresholdDb: StateFlow<Float> = _limiterThresholdDb

    private val _limiterAttackMs = MutableStateFlow<Float>(prefs.getFloat("limiter_attack", 0.5f))
    val limiterAttackMs: StateFlow<Float> = _limiterAttackMs

    private val _limiterReleaseMs = MutableStateFlow<Float>(prefs.getFloat("limiter_release", 50f))
    val limiterReleaseMs: StateFlow<Float> = _limiterReleaseMs

    private val _limiterLookaheadMs = MutableStateFlow<Float>(prefs.getFloat("limiter_lookahead", 2f))
    val limiterLookaheadMs: StateFlow<Float> = _limiterLookaheadMs

    // Compressor state
    private val _compressorEnabled = MutableStateFlow<Boolean>(prefs.getBoolean("compressor_enabled", false))
    val compressorEnabled: StateFlow<Boolean> = _compressorEnabled

    private val _compressorThresholdDb = MutableStateFlow<Float>(prefs.getFloat("compressor_threshold", -12f))
    val compressorThresholdDb: StateFlow<Float> = _compressorThresholdDb

    private val _compressorRatio = MutableStateFlow<Float>(prefs.getFloat("compressor_ratio", 2.5f))
    val compressorRatio: StateFlow<Float> = _compressorRatio

    private val _compressorAttackMs = MutableStateFlow<Float>(prefs.getFloat("compressor_attack", 30f))
    val compressorAttackMs: StateFlow<Float> = _compressorAttackMs

    private val _compressorReleaseMs = MutableStateFlow<Float>(prefs.getFloat("compressor_release", 200f))
    val compressorReleaseMs: StateFlow<Float> = _compressorReleaseMs

    private val _compressorKneeDb = MutableStateFlow<Float>(prefs.getFloat("compressor_knee", 6f))
    val compressorKneeDb: StateFlow<Float> = _compressorKneeDb

    // Custom presets
    private val _customPresets = MutableStateFlow<List<EqualizerPreset>>(loadCustomPresets())
    val customPresets: StateFlow<List<EqualizerPreset>> = _customPresets

    init {
        applyToNative()
    }

    private fun loadGains(): FloatArray {
        val saved = prefs.getString("eq_gains", null)
        if (saved != null) {
            return json.decodeFromString(saved)
        }
        return FloatArray(10) { 0f }
    }

    private fun loadCustomPresets(): List<EqualizerPreset> {
        val saved = prefs.getString("eq_custom_presets", null)
        if (saved != null) {
            return json.decodeFromString(saved)
        }
        return emptyList()
    }

    private fun saveGains(gains: FloatArray) {
        prefs.edit().putString("eq_gains", json.encodeToString(gains)).apply()
    }

    private fun saveCustomPresets(presets: List<EqualizerPreset>) {
        prefs.edit().putString("eq_custom_presets", json.encodeToString(presets)).apply()
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        val clamped = gainDb.coerceIn(NativeAudioEngine.EQ_GAIN_MIN_DB, NativeAudioEngine.EQ_GAIN_MAX_DB)
        val newGains = _gainsDb.value.copyOf()
        newGains[bandIndex] = clamped
        _gainsDb.value = newGains
        saveGains(newGains)
        NativeAudioEngine.setEqBandGain(bandIndex, clamped)
        _selectedPresetId.value = "custom"
        prefs.edit().putString("eq_preset", "custom").apply()
    }

    fun setBandFrequency(bandIndex: Int, frequencyHz: Float) {
        val clamped = frequencyHz.coerceIn(20f, 20000f)
        val newFreqs = _frequenciesHz.value.copyOf()
        newFreqs[bandIndex] = clamped
        _frequenciesHz.value = newFreqs
        NativeAudioEngine.setEqBandFrequency(bandIndex, clamped)
    }

    fun setBandQ(bandIndex: Int, q: Float) {
        val clamped = q.coerceIn(NativeAudioEngine.EQ_Q_MIN, NativeAudioEngine.EQ_Q_MAX)
        val newQ = _qValues.value.copyOf()
        newQ[bandIndex] = clamped
        _qValues.value = newQ
        NativeAudioEngine.setEqBandQ(bandIndex, clamped)
    }

    fun setBandEnabled(bandIndex: Int, enabled: Boolean) {
        NativeAudioEngine.setEqBandEnabled(bandIndex, enabled)
    }

    fun setMasterEnabled(enabled: Boolean) {
        _enabled.value = enabled
        prefs.edit().putBoolean("eq_enabled", enabled).apply()
        NativeAudioEngine.setEqEnabled(enabled)
    }

    fun setMasterGainDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(-12f, 12f)
        _masterGainDb.value = clamped
        prefs.edit().putFloat("eq_master_gain", clamped).apply()
        // Apply as overall gain offset to all bands
        val newGains = _gainsDb.value.copyOf()
        for (i in newGains.indices) {
            newGains[i] = (newGains[i] + clamped).coerceIn(NativeAudioEngine.EQ_GAIN_MIN_DB, NativeAudioEngine.EQ_GAIN_MAX_DB)
            NativeAudioEngine.setEqBandGain(i, newGains[i])
        }
        _gainsDb.value = newGains
        saveGains(newGains)
    }

    fun applyPreset(preset: EqualizerPreset) {
        _selectedPresetId.value = preset.id
        prefs.edit().putString("eq_preset", preset.id).apply()

        val newGains = FloatArray(10) { preset.gainsDb[it] }
        _gainsDb.value = newGains
        saveGains(newGains)

        val newFreqs = FloatArray(10) { preset.frequenciesHz[it] }
        _frequenciesHz.value = newFreqs

        val newQ = FloatArray(10) { preset.qValues[it] }
        _qValues.value = newQ

        // Apply to native
        for (i in 0..9) {
            NativeAudioEngine.setEqBandGain(i, newGains[i])
            NativeAudioEngine.setEqBandFrequency(i, newFreqs[i])
            NativeAudioEngine.setEqBandQ(i, newQ[i])
            NativeAudioEngine.setEqBandEnabled(i, true)
        }
    }

    fun resetToFlat() {
        val flat = EqualizerPreset.findById("flat")!!
        applyPreset(flat)
    }

    // Limiter controls
    fun setLimiterEnabled(enabled: Boolean) {
        _limiterEnabled.value = enabled
        prefs.edit().putBoolean("limiter_enabled", enabled).apply()
        NativeAudioEngine.setLimiterEnabled(enabled)
    }

    fun setLimiterThresholdDb(thresholdDb: Float) {
        val clamped = thresholdDb.coerceIn(NativeAudioEngine.LIMITER_THRESHOLD_MIN_DB, NativeAudioEngine.LIMITER_THRESHOLD_MAX_DB)
        _limiterThresholdDb.value = clamped
        prefs.edit().putFloat("limiter_threshold", clamped).apply()
        NativeAudioEngine.setLimiterThreshold(clamped)
    }

    fun setLimiterAttackMs(attackMs: Float) {
        val clamped = attackMs.coerceIn(NativeAudioEngine.LIMITER_ATTACK_MIN_MS, NativeAudioEngine.LIMITER_ATTACK_MAX_MS)
        _limiterAttackMs.value = clamped
        prefs.edit().putFloat("limiter_attack", clamped).apply()
        NativeAudioEngine.setLimiterAttack(clamped)
    }

    fun setLimiterReleaseMs(releaseMs: Float) {
        val clamped = releaseMs.coerceIn(NativeAudioEngine.LIMITER_RELEASE_MIN_MS, NativeAudioEngine.LIMITER_RELEASE_MAX_MS)
        _limiterReleaseMs.value = clamped
        prefs.edit().putFloat("limiter_release", clamped).apply()
        NativeAudioEngine.setLimiterRelease(clamped)
    }

    fun setLimiterLookaheadMs(lookaheadMs: Float) {
        val clamped = lookaheadMs.coerceIn(NativeAudioEngine.LIMITER_LOOKAHEAD_MIN_MS, NativeAudioEngine.LIMITER_LOOKAHEAD_MAX_MS)
        _limiterLookaheadMs.value = clamped
        prefs.edit().putFloat("limiter_lookahead", clamped).apply()
        NativeAudioEngine.setLimiterLookahead(clamped)
    }

    fun setLimiterBrickWall() {
        setLimiterThresholdDb(0f)
        setLimiterAttackMs(0.5f)
        setLimiterReleaseMs(50f)
        setLimiterLookaheadMs(2f)
        setLimiterEnabled(true)
    }

    // Compressor controls
    fun setCompressorEnabled(enabled: Boolean) {
        _compressorEnabled.value = enabled
        prefs.edit().putBoolean("compressor_enabled", enabled).apply()
        NativeAudioEngine.setCompressorEnabled(enabled)
    }

    fun setCompressorThresholdDb(thresholdDb: Float) {
        val clamped = thresholdDb.coerceIn(NativeAudioEngine.COMPRESSOR_THRESHOLD_MIN_DB, NativeAudioEngine.COMPRESSOR_THRESHOLD_MAX_DB)
        _compressorThresholdDb.value = clamped
        prefs.edit().putFloat("compressor_threshold", clamped).apply()
        NativeAudioEngine.setCompressorThreshold(clamped)
    }

    fun setCompressorRatio(ratio: Float) {
        val clamped = ratio.coerceIn(NativeAudioEngine.COMPRESSOR_RATIO_MIN, NativeAudioEngine.COMPRESSOR_RATIO_MAX)
        _compressorRatio.value = clamped
        prefs.edit().putFloat("compressor_ratio", clamped).apply()
        NativeAudioEngine.setCompressorRatio(clamped)
    }

    fun setCompressorAttackMs(attackMs: Float) {
        val clamped = attackMs.coerceIn(NativeAudioEngine.COMPRESSOR_ATTACK_MIN_MS, NativeAudioEngine.COMPRESSOR_ATTACK_MAX_MS)
        _compressorAttackMs.value = clamped
        prefs.edit().putFloat("compressor_attack", clamped).apply()
        NativeAudioEngine.setCompressorAttack(clamped)
    }

    fun setCompressorReleaseMs(releaseMs: Float) {
        val clamped = releaseMs.coerceIn(NativeAudioEngine.COMPRESSOR_RELEASE_MIN_MS, NativeAudioEngine.COMPRESSOR_RELEASE_MAX_MS)
        _compressorReleaseMs.value = clamped
        prefs.edit().putFloat("compressor_release", clamped).apply()
        NativeAudioEngine.setCompressorRelease(clamped)
    }

    fun setCompressorKneeDb(kneeDb: Float) {
        val clamped = kneeDb.coerceIn(NativeAudioEngine.COMPRESSOR_KNEE_MIN_DB, NativeAudioEngine.COMPRESSOR_KNEE_MAX_DB)
        _compressorKneeDb.value = clamped
        prefs.edit().putFloat("compressor_knee", clamped).apply()
        NativeAudioEngine.setCompressorKnee(clamped)
    }

    fun setCompressorBusGlue() {
        setCompressorThresholdDb(-12f)
        setCompressorRatio(2.5f)
        setCompressorAttackMs(30f)
        setCompressorReleaseMs(200f)
        setCompressorKneeDb(6f)
        setCompressorEnabled(true)
    }

    fun setCompressorLoudness() {
        setCompressorThresholdDb(-6f)
        setCompressorRatio(8f)
        setCompressorAttackMs(5f)
        setCompressorReleaseMs(100f)
        setCompressorKneeDb(3f)
        setCompressorEnabled(true)
    }

    fun resetDynamics() {
        setLimiterEnabled(false)
        setCompressorEnabled(false)
    }

    // Custom preset management
    fun saveCustomPreset(name: String, description: String = ""): EqualizerPreset {
        val preset = EqualizerPreset(
            id = "custom_${System.currentTimeMillis()}",
            name = name,
            description = description,
            gainsDb = _gainsDb.value.toList(),
            frequenciesHz = _frequenciesHz.value.toList(),
            qValues = _qValues.value.toList(),
            isCustom = true
        )
        val updated = _customPresets.value + preset
        _customPresets.value = updated
        saveCustomPresets(updated)
        return preset
    }

    fun deleteCustomPreset(presetId: String) {
        val updated = _customPresets.value.filter { it.id != presetId }
        _customPresets.value = updated
        saveCustomPresets(updated)
    }

    fun renameCustomPreset(presetId: String, newName: String) {
        val updated = _customPresets.value.map { if (it.id == presetId) it.copy(name = newName) else it }
        _customPresets.value = updated
        saveCustomPresets(updated)
    }

    fun exportPreset(preset: EqualizerPreset): String {
        return json.encodeToString(preset)
    }

    fun importPreset(jsonString: String): EqualizerPreset? {
        return try {
            json.decodeFromString<EqualizerPreset>(jsonString)
        } catch (e: Exception) {
            null
        }
    }

    private fun applyToNative() {
        // Apply saved state to native engine
        for (i in 0..9) {
            NativeAudioEngine.setEqBandGain(i, _gainsDb.value[i])
            NativeAudioEngine.setEqBandFrequency(i, _frequenciesHz.value[i])
            NativeAudioEngine.setEqBandQ(i, _qValues.value[i])
        }
        NativeAudioEngine.setEqEnabled(_enabled.value)

        NativeAudioEngine.setLimiterEnabled(_limiterEnabled.value)
        NativeAudioEngine.setLimiterThreshold(_limiterThresholdDb.value)
        NativeAudioEngine.setLimiterAttack(_limiterAttackMs.value)
        NativeAudioEngine.setLimiterRelease(_limiterReleaseMs.value)
        NativeAudioEngine.setLimiterLookahead(_limiterLookaheadMs.value)

        NativeAudioEngine.setCompressorEnabled(_compressorEnabled.value)
        NativeAudioEngine.setCompressorThreshold(_compressorThresholdDb.value)
        NativeAudioEngine.setCompressorRatio(_compressorRatio.value)
        NativeAudioEngine.setCompressorAttack(_compressorAttackMs.value)
        NativeAudioEngine.setCompressorRelease(_compressorReleaseMs.value)
        NativeAudioEngine.setCompressorKnee(_compressorKneeDb.value)
    }
}