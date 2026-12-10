// VoiceMaude — réglages persistés PAR PROFIL DE VOIX.
// Propriétaire : agent Android UI.
//
// Principe : le moteur ne connaît que des clés GLOBALES ("conversion").
// Pour persister des réglages par voix sans toucher au moteur, ce store
// conserve un profil par voiceId (fichier "voicemaude_voice_profiles") et
// RECOPIE les paramètres supportés par le moteur dans les clés globales
// à chaque sélection de voix et à chaque modification.
//   - Paramètres moteur (pitch, gains, RNNoise, steps) : profil + miroir global.
//   - Paramètres custom (aigus, graves, tempo, formant) : profil seul, tant
//     que l'agent Audio ne les a pas branchés (voir VoiceEngine.supportedCustomParams).
// Les valeurs custom sont conservées même si non supportées : elles seront
// appliquées dès que le moteur les supportera.
// Plages custom (définies par l'UI, à confirmer par l'agent Audio) :
//   aigus / graves : -100..+100 %, pas de 5, défaut 0.
//   tempo : 50..150 %, pas de 5, défaut 100.
//   formant : -12..+12 demi-tons, pas de 1, défaut 0.

package com.joynix28.voicemaude.ui.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceProfile(
    val voiceId: String,
    val pitch: Int,
    val inputGain: Int,
    val volume: Int,
    val preNoise: Boolean,
    val preStrength: Int,
    val postNoise: Boolean,
    val postStrength: Int,
    val steps: Int,
    val treble: Int,
    val bass: Int,
    val tempo: Int,
    val formant: Int,
)

class VoiceProfileStore(context: Context) {

    companion object {
        const val PREFS_NAME = "voicemaude_voice_profiles"
        const val DEFAULT_TREBLE = 0
        const val DEFAULT_BASS = 0
        const val DEFAULT_TEMPO = 100
        const val DEFAULT_FORMANT = 0
        const val TREBLE_MIN = -12
        const val TREBLE_MAX = 12
        const val BASS_MIN = -12
        const val BASS_MAX = 12
        const val TEMPO_MIN = 50
        const val TEMPO_MAX = 150
        const val FORMANT_MIN = -12
        const val FORMANT_MAX = 12
    }

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _currentProfile = MutableStateFlow<VoiceProfile?>(null)
    val currentProfile: StateFlow<VoiceProfile?> = _currentProfile.asStateFlow()

    private fun key(voiceId: String, param: String) = "$voiceId.$param"

    /** Profil stocké, ou défauts repris des réglages globaux actuels (moteur). */
    fun readProfile(voiceId: String, settings: VoiceSettings): VoiceProfile {
        // Défauts DÉTERMINISTES par voix. Avant, une voix jamais réglée
        // héritait des valeurs de la voix précédente, d'où l'impression
        // que les réglages changeaient au hasard.
        return VoiceProfile(
            voiceId = voiceId,
            pitch = prefs.getInt(key(voiceId, "pitch"), VoiceSettings.DEFAULT_PITCH),
            inputGain = prefs.getInt(key(voiceId, "inputGain"), VoiceSettings.DEFAULT_INPUT_GAIN),
            volume = prefs.getInt(key(voiceId, "volume"), VoiceSettings.DEFAULT_VOLUME),
            preNoise = prefs.getBoolean(key(voiceId, "pre"), VoiceSettings.DEFAULT_PRE),
            preStrength = prefs.getInt(key(voiceId, "preStrength"), VoiceSettings.DEFAULT_PRE_STRENGTH),
            postNoise = prefs.getBoolean(key(voiceId, "post"), VoiceSettings.DEFAULT_POST),
            postStrength = prefs.getInt(key(voiceId, "postStrength"), VoiceSettings.DEFAULT_POST_STRENGTH),
            steps = prefs.getInt(key(voiceId, "steps"), VoiceSettings.DEFAULT_STEPS),
            treble = prefs.getInt(key(voiceId, "treble"), DEFAULT_TREBLE)
                .coerceIn(TREBLE_MIN, TREBLE_MAX),
            bass = prefs.getInt(key(voiceId, "bass"), DEFAULT_BASS)
                .coerceIn(BASS_MIN, BASS_MAX),
            tempo = prefs.getInt(key(voiceId, "tempo"), DEFAULT_TEMPO),
            formant = prefs.getInt(key(voiceId, "formant"), DEFAULT_FORMANT),
        )
    }

    private fun saveProfile(profile: VoiceProfile) {
        prefs.edit()
            .putInt(key(profile.voiceId, "pitch"), profile.pitch)
            .putInt(key(profile.voiceId, "inputGain"), profile.inputGain)
            .putInt(key(profile.voiceId, "volume"), profile.volume)
            .putBoolean(key(profile.voiceId, "pre"), profile.preNoise)
            .putInt(key(profile.voiceId, "preStrength"), profile.preStrength)
            .putBoolean(key(profile.voiceId, "post"), profile.postNoise)
            .putInt(key(profile.voiceId, "postStrength"), profile.postStrength)
            .putInt(key(profile.voiceId, "steps"), profile.steps)
            .putInt(key(profile.voiceId, "treble"), profile.treble)
            .putInt(key(profile.voiceId, "bass"), profile.bass)
            .putInt(key(profile.voiceId, "tempo"), profile.tempo)
            .putInt(key(profile.voiceId, "formant"), profile.formant)
            .apply()
    }

    /** Recopie les paramètres moteur du profil dans les clés globales. */
    private fun mirrorToEngine(profile: VoiceProfile, settings: VoiceSettings) {
        settings.setPitch(profile.pitch)
        settings.setInputGain(profile.inputGain)
        settings.setVolume(profile.volume)
        settings.setPreNoise(profile.preNoise)
        settings.setPreStrength(profile.preStrength)
        settings.setPostNoise(profile.postNoise)
        settings.setPostStrength(profile.postStrength)
        settings.setSteps(profile.steps)
        settings.setTreble(profile.treble)
        settings.setBass(profile.bass)
    }

    /** À appeler à chaque sélection de voix : charge le profil et l'applique au moteur. */
    fun selectVoice(voiceId: String, settings: VoiceSettings) {
        val profile = readProfile(voiceId, settings)
        _currentProfile.value = profile
        mirrorToEngine(profile, settings)
    }

    /** Supprime le profil stocké d'une voix (ex. voix custom supprimée). */
    fun removeProfile(voiceId: String) {
        val editor = prefs.edit()
        for (param in listOf(
            "pitch", "inputGain", "volume", "pre", "preStrength",
            "post", "postStrength", "steps", "treble", "bass", "tempo", "formant",
        )) editor.remove(key(voiceId, param))
        editor.apply()
        if (_currentProfile.value?.voiceId == voiceId) _currentProfile.value = null
    }

    private fun updateCurrent(
        settings: VoiceSettings,
        transform: (VoiceProfile) -> VoiceProfile,
    ) {
        val current = _currentProfile.value ?: return
        val updated = transform(current)
        saveProfile(updated)
        _currentProfile.value = updated
        mirrorToEngine(updated, settings)
    }

    private fun updateCustom(transform: (VoiceProfile) -> VoiceProfile) {
        val current = _currentProfile.value ?: return
        val updated = transform(current)
        saveProfile(updated)
        _currentProfile.value = updated
        // Pas de miroir moteur : paramètre non supporté (profil seul).
    }

    // ─── Paramètres moteur : profil + miroir global ──────────────────────
    fun setPitch(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(pitch = value.coerceIn(-12, 12)) }

    fun setInputGain(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(inputGain = value.coerceIn(0, 200)) }

    fun setVolume(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(volume = value.coerceIn(0, 200)) }

    fun setPreNoise(enabled: Boolean, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(preNoise = enabled) }

    fun setPreStrength(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(preStrength = value.coerceIn(0, 100)) }

    fun setPostNoise(enabled: Boolean, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(postNoise = enabled) }

    fun setPostStrength(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(postStrength = value.coerceIn(0, 100)) }

    fun setSteps(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(steps = value.coerceIn(1, 8)) }

    // ─── Paramètres custom : EQ désormais appliqué en direct ────────────────
    fun setTreble(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(treble = value.coerceIn(TREBLE_MIN, TREBLE_MAX)) }

    fun setBass(value: Int, settings: VoiceSettings) =
        updateCurrent(settings) { it.copy(bass = value.coerceIn(BASS_MIN, BASS_MAX)) }

    fun setTempo(value: Int) =
        updateCustom { it.copy(tempo = value.coerceIn(TEMPO_MIN, TEMPO_MAX)) }

    fun setFormant(value: Int) =
        updateCustom { it.copy(formant = value.coerceIn(FORMANT_MIN, FORMANT_MAX)) }
}
