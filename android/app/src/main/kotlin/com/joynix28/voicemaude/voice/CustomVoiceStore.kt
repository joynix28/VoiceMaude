// VoiceMaude — stockage des profils de voix custom.
// Propriétaire : agent Voix custom / Import MP3.
//
// Persistance : SharedPreferences DÉDIÉ "custom_voices_v1" (séparé du
// fichier "conversion" du moteur — on ne touche jamais aux clés moteur).
// Un seul document JSON : tableau de VoiceProfile. Les échantillons audio
// eux-mêmes vivent en fichiers WAV sous filesDir/custom_voices/<id>/.
// Aucun envoi réseau : tout reste sur l'appareil.
//
// L'agent UI observe [profiles] (StateFlow) pour le sélecteur de voix.
// L'agent Audio lit le profil actif via [getProfile] pour appliquer ses
// réglages (pitch dès maintenant ; EQ/tempo quand le moteur les supportera).

package com.joynix28.voicemaude.voice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class CustomVoiceStore(context: Context) {

    companion object {
        const val PREFS_NAME = "custom_voices_v1"
        private const val KEY_PROFILES_JSON = "profiles_json"

        /** Dossier des échantillons : filesDir/custom_voices/<profileId>/ */
        const val CUSTOM_VOICES_DIR = "custom_voices"
        const val REFERENCE_FILE_NAME = "reference.wav"

        /** Nombre max de voix custom (borne de bon sens, stockage local). */
        const val MAX_CUSTOM_VOICES = 20

        fun referenceDir(filesDir: File, profileId: String): File =
            File(File(filesDir, CUSTOM_VOICES_DIR), profileId)

        fun referenceFile(filesDir: File, profileId: String): File =
            File(referenceDir(filesDir, profileId), REFERENCE_FILE_NAME)

        /** Chemin relatif (stocké dans ReferenceSample) d'un échantillon. */
        fun referenceRelativePath(profileId: String): String =
            "$CUSTOM_VOICES_DIR/$profileId/$REFERENCE_FILE_NAME"
    }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(readAll())
    /** Profils custom, triés par nom. Observé par l'UI (sélecteur de voix). */
    val profiles: StateFlow<List<VoiceProfile>> = _profiles.asStateFlow()

    private fun readAll(): List<VoiceProfile> {
        val raw = prefs.getString(KEY_PROFILES_JSON, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    runCatching { add(VoiceProfile.fromJson(array.getJSONObject(i))) }
                }
            }.sortedBy { it.displayName.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<VoiceProfile>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PROFILES_JSON, array.toString()).apply()
        _profiles.value = list.sortedBy { it.displayName.lowercase() }
    }

    /** Tous les profils custom (copie). */
    fun listProfiles(): List<VoiceProfile> = _profiles.value.toList()

    fun getProfile(id: String): VoiceProfile? = _profiles.value.firstOrNull { it.id == id }

    fun profileExists(id: String): Boolean = getProfile(id) != null

    /**
     * Crée ou remplace un profil custom.
     * @throws IllegalArgumentException si le profil est invalide (voir
     *   [VoiceProfile.validate]) ou si la limite de 20 profils est atteinte.
     * La validation de la voix source se fait contre [knownBuiltinIds].
     */
    fun saveProfile(profile: VoiceProfile, knownBuiltinIds: Set<String>) {
        require(profile.kind == VoiceKind.CUSTOM_TRANSFORM) {
            "CustomVoiceStore ne stocke que les profils custom (pas les voix de base)"
        }
        val errors = profile.validate(knownBuiltinIds)
        require(errors.isEmpty()) { "Profil invalide : ${errors.joinToString("; ")}" }
        val current = _profiles.value.toMutableList()
        val index = current.indexOfFirst { it.id == profile.id }
        if (index < 0 && current.size >= MAX_CUSTOM_VOICES) {
            throw IllegalArgumentException(
                "Limite atteinte : $MAX_CUSTOM_VOICES voix custom maximum",
            )
        }
        val stamped = profile.copy(updatedAtMs = System.currentTimeMillis())
        if (index < 0) current += stamped else current[index] = stamped
        persist(current)
    }

    /**
     * Supprime un profil custom ET son échantillon de référence.
     * Retourne false si l'id n'existait pas.
     */
    fun deleteProfile(id: String): Boolean {
        val current = _profiles.value.toMutableList()
        val removed = current.removeAll { it.id == id }
        if (!removed) return false
        persist(current)
        referenceDir(appContext.filesDir, id).deleteRecursively()
        return true
    }

    /**
     * Met à jour uniquement les réglages d'un profil existant.
     * @throws IllegalArgumentException si l'id est inconnu ou invalide.
     */
    fun updateSettings(id: String, settings: AdvancedVoiceSettings, knownBuiltinIds: Set<String>) {
        val existing = getProfile(id)
            ?: throw IllegalArgumentException("Profil custom inconnu : $id")
        saveProfile(existing.copy(settings = settings.coerced()), knownBuiltinIds)
    }

    /**
     * Met à jour uniquement la référence échantillon d'un profil existant
     * (après un import réussi via [AudioImport]).
     */
    fun updateReference(id: String, reference: ReferenceSample, knownBuiltinIds: Set<String>) {
        val existing = getProfile(id)
            ?: throw IllegalArgumentException("Profil custom inconnu : $id")
        saveProfile(existing.copy(reference = reference), knownBuiltinIds)
    }

    /** Export JSON brut (sauvegarde locale, jamais envoyé). */
    fun exportJson(): String {
        val array = JSONArray()
        _profiles.value.forEach { array.put(it.toJson()) }
        return JSONObject().put("schema_version", 1).put("profiles", array).toString(2)
    }
}
