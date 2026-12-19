// VoiceMaude — accès aux réglages persistés.
// Propriétaire : agent Android UI.
//
// CLÉS SharedPreferences : reprises EXACTEMENT de l'amont (ConversionService /
// MainActivity.java) pour ne pas casser le moteur. Le fichier de prefs est
// "conversion" (ConversionService.PREFERENCES). Ne renommer AUCUNE clé.
// Clés nouvelles, UI uniquement (jamais lues par le moteur) :
// "onboardingDone" et "selectedProfileId" (id du PROFIL sélectionné —
// "custom_xxx" pour un custom — distinct de "selectedVoiceId", qui reste
// l'id de la voix SOURCE vu par le moteur ; voir ui/engine/VoiceCatalog.kt).

package com.joynix28.voicemaude.ui.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SettingsSnapshot(
    val voiceId: String,
    /** Id du PROFIL sélectionné (== voiceId pour une voix d'origine, "custom_xxx" sinon). */
    val profileId: String,
    val pitch: Int,
    val inputGain: Int,
    val volume: Int,
    val preNoise: Boolean,
    val preStrength: Int,
    val postNoise: Boolean,
    val postStrength: Int,
    val steps: Int,
    val bufferMs: Int,
    val outputRateHz: Int,
    val monitor: Boolean,
    val virtualNotice: Boolean,
    val floatingButton: Boolean,
    val autoRestart: Boolean,
    val inputDeviceId: Int,
    /** Mode micro physique : "standard" (défaut), "recorder" ou "raw". */
    val micMode: String,
    val onboardingDone: Boolean,
    /** Breath gate Silero (Voracle 2.4.6), défaut désactivé. */
    val breathGate: Boolean,
    val breathAttenuation: Int,
    /** Profil d'ambiance environnementale ("off" = aucun). */
    val environmentProfile: String,
    /** Sortie audio préférée (-1 = automatique). */
    val outputDeviceId: Int,
)

class VoiceSettings(context: Context) {

    companion object {
        const val PREFS_NAME = "conversion"

        // Clés moteur (amont) — NE PAS RENOMMER.
        const val KEY_VOICE_ID = "selectedVoiceId"
        const val KEY_PITCH = "pitch"
        const val KEY_INPUT_GAIN = "inputGain"
        const val KEY_VOLUME = "volume"
        const val KEY_PRE = "pre"
        const val KEY_PRE_STRENGTH = "preStrength"
        const val KEY_POST = "post"
        const val KEY_POST_STRENGTH = "postStrength"
        const val KEY_STEPS = "steps"
        const val KEY_BUFFER = "buffer"
        const val KEY_OUTPUT_RATE_HZ = "outputRateHz"
        const val KEY_OUTPUT_RATE_KHZ_LEGACY = "outputRateKhz"
        const val KEY_TREBLE = "treble"
        const val KEY_BASS = "bass"
        const val KEY_MONITOR = "monitor"
        const val KEY_VIRTUAL_NOTICE = "virtualNotice"
        const val KEY_FLOATING_BUTTON = "floatingButton"
        const val KEY_AUTO_RESTART = "autoRestart"
        const val KEY_INPUT_DEVICE_ID = "inputDeviceId"
        const val KEY_VOICE_ENABLED = "voice"
        // Nouvelle clé 1.1.1, lue par ConversionService et le service
        // d'accessibilité à chaque ouverture de capture.
        const val KEY_MIC_MODE = "micMode"
        // Clés 2.0 (moteur Beatrice / Voracle 2.4.6).
        const val KEY_BREATH_GATE = "breathGate"
        const val KEY_BREATH_ATTENUATION = "breathAttenuation"
        const val KEY_ENVIRONMENT_PROFILE = "environmentProfile"
        const val KEY_OUTPUT_DEVICE_ID = "outputDeviceId"
        const val MIC_MODE_STANDARD = "standard"
        const val MIC_MODE_RECORDER = "recorder"
        const val MIC_MODE_RAW = "raw"

        // Clé UI uniquement.
        const val KEY_ONBOARDING_DONE = "onboardingDone"
        const val KEY_SELECTED_PROFILE_ID = "selectedProfileId"

        // Défauts amont (MainActivity.java / ConversionService.java).
        const val DEFAULT_VOICE_ID = "skye"
        const val DEFAULT_PITCH = 0
        const val DEFAULT_INPUT_GAIN = 100
        const val DEFAULT_VOLUME = 80
        const val DEFAULT_PRE = false
        const val DEFAULT_PRE_STRENGTH = 100
        const val DEFAULT_POST = true
        const val DEFAULT_POST_STRENGTH = 70
        const val DEFAULT_STEPS = 2
        const val DEFAULT_BUFFER_MS = 350
        const val DEFAULT_OUTPUT_RATE_HZ = 48000
        const val DEFAULT_INPUT_DEVICE_ID = -1
        const val DEFAULT_MIC_MODE = MIC_MODE_STANDARD
        const val DEFAULT_FLOATING_BUTTON = false
        const val DEFAULT_AUTO_RESTART = true
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _snapshot = MutableStateFlow(readSnapshot())
    val snapshot: StateFlow<SettingsSnapshot> = _snapshot.asStateFlow()

    private fun readSnapshot(): SettingsSnapshot = SettingsSnapshot(
        voiceId = prefs.getString(KEY_VOICE_ID, DEFAULT_VOICE_ID) ?: DEFAULT_VOICE_ID,
        profileId = prefs.getString(KEY_SELECTED_PROFILE_ID, DEFAULT_VOICE_ID)
            ?: DEFAULT_VOICE_ID,
        pitch = prefs.getInt(KEY_PITCH, DEFAULT_PITCH),
        inputGain = prefs.getInt(KEY_INPUT_GAIN, DEFAULT_INPUT_GAIN),
        volume = prefs.getInt(KEY_VOLUME, DEFAULT_VOLUME),
        preNoise = prefs.getBoolean(KEY_PRE, DEFAULT_PRE),
        preStrength = prefs.getInt(KEY_PRE_STRENGTH, DEFAULT_PRE_STRENGTH),
        postNoise = prefs.getBoolean(KEY_POST, DEFAULT_POST),
        postStrength = prefs.getInt(KEY_POST_STRENGTH, DEFAULT_POST_STRENGTH),
        steps = prefs.getInt(KEY_STEPS, DEFAULT_STEPS),
        bufferMs = prefs.getInt(KEY_BUFFER, DEFAULT_BUFFER_MS),
        // Compat amont : l'ancien réglage était en kHz (outputRateKhz).
        outputRateHz = prefs.getInt(
            KEY_OUTPUT_RATE_HZ,
            prefs.getInt(KEY_OUTPUT_RATE_KHZ_LEGACY, 48) * 1000,
        ),
        monitor = prefs.getBoolean(KEY_MONITOR, false),
        virtualNotice = prefs.getBoolean(KEY_VIRTUAL_NOTICE, false),
        floatingButton = prefs.getBoolean(KEY_FLOATING_BUTTON, DEFAULT_FLOATING_BUTTON),
        autoRestart = prefs.getBoolean(KEY_AUTO_RESTART, DEFAULT_AUTO_RESTART),
        inputDeviceId = prefs.getInt(KEY_INPUT_DEVICE_ID, DEFAULT_INPUT_DEVICE_ID),
        micMode = normalizeMicMode(prefs.getString(KEY_MIC_MODE, DEFAULT_MIC_MODE)),
        onboardingDone = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
        breathGate = prefs.getBoolean(KEY_BREATH_GATE, false),
        breathAttenuation = prefs.getInt(KEY_BREATH_ATTENUATION, 16),
        environmentProfile = prefs.getString(KEY_ENVIRONMENT_PROFILE, "off") ?: "off",
        outputDeviceId = prefs.getInt(KEY_OUTPUT_DEVICE_ID, -1),
    )

    private fun normalizeMicMode(value: String?): String = when (value) {
        MIC_MODE_RECORDER, MIC_MODE_RAW -> value
        else -> MIC_MODE_STANDARD
    }

    private fun refresh() {
        _snapshot.value = readSnapshot()
    }

    /** Relit les préférences (bouton flottant retiré par appui long, etc.). */
    fun reload() = refresh()

    /** Reprend MainActivity.java onCreate : la conversion vocale est activée. */
    fun ensureVoiceEnabled() {
        if (!prefs.getBoolean(KEY_VOICE_ENABLED, true)) {
            prefs.edit().putBoolean(KEY_VOICE_ENABLED, true).apply()
        }
    }

    fun setVoiceId(id: String) = apply { prefs.edit().putString(KEY_VOICE_ID, id).apply(); refresh() }
    /** Id du PROFIL sélectionné (UI uniquement ; le moteur ne lit jamais cette clé). */
    fun setProfileId(id: String) = apply { prefs.edit().putString(KEY_SELECTED_PROFILE_ID, id).apply(); refresh() }
    fun setPitch(value: Int) = apply { prefs.edit().putInt(KEY_PITCH, value.coerceIn(-12, 12)).apply(); refresh() }
    fun setInputGain(value: Int) = apply { prefs.edit().putInt(KEY_INPUT_GAIN, value.coerceIn(0, 200)).apply(); refresh() }
    fun setVolume(value: Int) = apply { prefs.edit().putInt(KEY_VOLUME, value.coerceIn(0, 200)).apply(); refresh() }
    fun setPreNoise(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_PRE, enabled).apply(); refresh() }
    fun setPreStrength(value: Int) = apply { prefs.edit().putInt(KEY_PRE_STRENGTH, value.coerceIn(0, 100)).apply(); refresh() }
    fun setPostNoise(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_POST, enabled).apply(); refresh() }
    fun setPostStrength(value: Int) = apply { prefs.edit().putInt(KEY_POST_STRENGTH, value.coerceIn(0, 100)).apply(); refresh() }
    fun setSteps(value: Int) = apply { prefs.edit().putInt(KEY_STEPS, value.coerceIn(1, 8)).apply(); refresh() }
    fun setBufferMs(value: Int) = apply { prefs.edit().putInt(KEY_BUFFER, value.coerceIn(40, 350)).apply(); refresh() }
    fun setOutputRateHz(value: Int) = apply { prefs.edit().putInt(KEY_OUTPUT_RATE_HZ, value).apply(); refresh() }
    fun setMonitor(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_MONITOR, enabled).apply(); refresh() }
    fun setTreble(db: Int) = apply { prefs.edit().putInt(KEY_TREBLE, db.coerceIn(-12, 12)).apply(); refresh() }
    fun setBass(db: Int) = apply { prefs.edit().putInt(KEY_BASS, db.coerceIn(-12, 12)).apply(); refresh() }
    fun setVirtualNotice(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_VIRTUAL_NOTICE, enabled).apply(); refresh() }
    fun setFloatingButton(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_FLOATING_BUTTON, enabled).apply(); refresh() }
    fun setAutoRestart(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_AUTO_RESTART, enabled).apply(); refresh() }
    fun setInputDeviceId(id: Int) = apply { prefs.edit().putInt(KEY_INPUT_DEVICE_ID, id).apply(); refresh() }
    fun setMicMode(mode: String) = apply {
        prefs.edit().putString(KEY_MIC_MODE, normalizeMicMode(mode)).apply(); refresh()
    }
    fun setBreathGate(enabled: Boolean) = apply { prefs.edit().putBoolean(KEY_BREATH_GATE, enabled).apply(); refresh() }
    fun setBreathAttenuation(db: Int) = apply { prefs.edit().putInt(KEY_BREATH_ATTENUATION, db.coerceIn(0, 40)).apply(); refresh() }
    fun setEnvironmentProfile(id: String) = apply { prefs.edit().putString(KEY_ENVIRONMENT_PROFILE, id).apply(); refresh() }
    fun setOutputDeviceId(id: Int) = apply { prefs.edit().putInt(KEY_OUTPUT_DEVICE_ID, id).apply(); refresh() }
    fun setOnboardingDone(done: Boolean) = apply { prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply(); refresh() }

    /** Lecture directe (sans flow) pour l'adaptateur moteur. */
    fun rawPrefs(): SharedPreferences = prefs
}
