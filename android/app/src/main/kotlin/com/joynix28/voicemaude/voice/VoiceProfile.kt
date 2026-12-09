// VoiceMaude — modèle de profil de voix (base + custom).
// Propriétaire : agent Voix custom / Import MP3.
//
// Deux sortes de profils :
// - BUILTIN : une des 7 voix amont (Skye, Sébastien, Axel, Harper, Quinn,
//   Justus, Solara). Embedding .f32 fourni dans les assets, vérifié par
//   SHA-256 (upstream/catalog/voices.json ; PublicAssets.java).
// - CUSTOM_TRANSFORM : voix custom PAR TRANSFORMATION. Elle dérive d'une
//   voix de base (sourceVoiceId) + des réglages avancés
//   (AdvancedVoiceSettings) + un échantillon audio de référence importé.
//   Son embedding est TOUJOURS celui de la voix source : embeddingRef est
//   null. Ce n'est PAS un clonage d'identité vérifié — voir l'en-tête
//   d'AdvancedVoiceSettings.kt et android/VOICES-CUSTOM.md.
//
// CONTRAT MOTEUR (à respecter par l'agent Audio et l'agent UI) :
// Le moteur amont ne connaît qu'un id de voix et un fichier
// filesDir/voices/<id>.f32 (ConversionService.readTargetFile + PublicAssets
// .prepare, qui rejette tout id absent du catalogue assets avec
// "Unknown voice"). Un profil custom ne peut donc PAS être passé tel quel
// au moteur : c'est engineVoiceId() — l'id de la voix SOURCE — qui doit
// être écrit dans la clé "selectedVoiceId". Le profil custom est une
// surcouche de réglages appliquée PAR-DESSUS la voix source.
// Voir VoiceCatalog.resolveEngineVoiceId().

package com.joynix28.voicemaude.voice

import org.json.JSONObject

/** Nature d'un profil de voix. */
enum class VoiceKind {
    /** Voix amont, embedding .f32 fourni et vérifié. */
    BUILTIN,

    /** Voix custom par transformation d'une voix de base (pas de clonage). */
    CUSTOM_TRANSFORM,
}

/** Échantillon audio de référence importé par l'utilisateur (local uniquement). */
data class ReferenceSample(
    /** Chemin relatif sous filesDir, ex. "custom_voices/custom_ma_voix/reference.wav". */
    val relativePath: String,
    /** Nom du fichier d'origine choisi par l'utilisateur (affichage). */
    val originalFileName: String,
    /** Durée en millisecondes (après découpe éventuelle). */
    val durationMs: Long,
    /** Taille du WAV stocké, en octets. */
    val sizeBytes: Long,
    /** Pic mesuré après normalisation, en dBFS (ex. -3.0). */
    val peakDbfs: Float,
    /** Horodatage de l'import (epoch ms). */
    val importedAtMs: Long,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("relativePath", relativePath)
        put("originalFileName", originalFileName)
        put("durationMs", durationMs)
        put("sizeBytes", sizeBytes)
        put("peakDbfs", peakDbfs.toDouble())
        put("importedAtMs", importedAtMs)
    }

    companion object {
        fun fromJson(json: JSONObject): ReferenceSample = ReferenceSample(
            relativePath = json.getString("relativePath"),
            originalFileName = json.optString("originalFileName", "audio importé"),
            durationMs = json.getLong("durationMs"),
            sizeBytes = json.getLong("sizeBytes"),
            peakDbfs = json.getDouble("peakDbfs").toFloat(),
            importedAtMs = json.getLong("importedAtMs"),
        )
    }
}

/**
 * Profil de voix.
 *
 * @param id identifiant stable. Base : l'id du catalogue ("skye", …).
 *   Custom : "custom_<slug>" (voir [isValidCustomId]).
 * @param displayName nom affiché dans le sélecteur.
 * @param kind [VoiceKind.BUILTIN] ou [VoiceKind.CUSTOM_TRANSFORM].
 * @param sourceVoiceId pour un custom : id de la voix de base dont il
 *   dérive (et dont l'embedding est réutilisé). Pour un builtin : = id.
 * @param embeddingRef chemin relatif d'un embedding .f32 PROPRE au profil
 *   (ex. "voices/custom_x.f32"), ou null. TOUJOURS null aujourd'hui :
 *   aucun embedding custom ne peut être produit (pas d'encodeur locuteur
 *   dans le dépôt — voir tools/voice-import/README.md). Le champ existe
 *   pour le jour où un vrai embedding validé côté PC pourra être importé ;
 *   tant qu'il est null, le profil utilise l'embedding de la voix source.
 * @param settings réglages avancés du profil.
 * @param reference échantillon de référence importé (custom uniquement).
 */
data class VoiceProfile(
    val id: String,
    val displayName: String,
    val kind: VoiceKind,
    val sourceVoiceId: String,
    val embeddingRef: String? = null,
    val settings: AdvancedVoiceSettings = AdvancedVoiceSettings(),
    val reference: ReferenceSample? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    companion object {
        /**
         * VRAI OU FAUX, EN DUR, POUR TOUTE L'APP : aucune voix custom
         * VoiceMaude n'est un clonage d'identité vérifié. L'UI doit
         * afficher la mention honnête (voir [honestLabel]) et ne jamais
         * présenter un import MP3 comme un clonage.
         */
        const val IS_VOICE_CLONE = false

        /** Mention exacte à afficher dans l'UI pour une voix custom. */
        const val CUSTOM_HONEST_LABEL =
            "Voix custom par transformation, pas un clonage d'identité vérifié"

        const val CUSTOM_ID_PREFIX = "custom_"
        private val CUSTOM_ID_REGEX = Regex("^custom_[a-z0-9_]{1,32}$")

        fun isValidCustomId(id: String): Boolean = CUSTOM_ID_REGEX.matches(id)

        /** Fabrique un id custom valide à partir d'un nom libre. */
        fun customIdFromName(name: String): String {
            val slug = name.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(32)
                .ifBlank { "voix" }
            return CUSTOM_ID_PREFIX + slug
        }

        fun fromJson(json: JSONObject): VoiceProfile {
            val settingsJson = json.optJSONObject("settings")
            return VoiceProfile(
                id = json.getString("id"),
                displayName = json.getString("displayName"),
                kind = VoiceKind.valueOf(json.optString("kind", VoiceKind.CUSTOM_TRANSFORM.name)),
                sourceVoiceId = json.getString("sourceVoiceId"),
                embeddingRef = json.optString("embeddingRef", null),
                settings = settingsJson?.let { AdvancedVoiceSettingsJson.fromJson(it) }
                    ?: AdvancedVoiceSettings(),
                reference = json.optJSONObject("reference")?.let { ReferenceSample.fromJson(it) },
                createdAtMs = json.optLong("createdAtMs", 0L),
                updatedAtMs = json.optLong("updatedAtMs", 0L),
            )
        }
    }

    /** Id à passer au moteur (clé "selectedVoiceId") : la voix source. */
    fun engineVoiceId(): String = if (kind == VoiceKind.BUILTIN) id else sourceVoiceId

    /** Fichier .f32 que le moteur doit charger : celui de la voix source. */
    fun engineEmbeddingFile(): String = "voices/${engineVoiceId()}.f32"

    /** Vrai si ce profil transforme une voix de base (jamais un clonage). */
    val isCustomTransform: Boolean get() = kind == VoiceKind.CUSTOM_TRANSFORM

    /** Libellé honnête à afficher dans le sélecteur / les réglages. */
    fun honestLabel(): String = when (kind) {
        VoiceKind.BUILTIN -> "Voix d'origine"
        VoiceKind.CUSTOM_TRANSFORM -> CUSTOM_HONEST_LABEL
    }

    /** Violations de cohérence du profil (vide = valide). */
    fun validate(knownBuiltinIds: Set<String>): List<String> {
        val errors = mutableListOf<String>()
        if (displayName.isBlank()) errors += "nom affiché vide"
        if (displayName.length > 40) errors += "nom affiché trop long (max 40 caractères)"
        when (kind) {
            VoiceKind.BUILTIN -> {
                if (id !in knownBuiltinIds) errors += "voix de base inconnue : $id"
                if (sourceVoiceId != id) errors += "voix de base : sourceVoiceId doit être égal à id"
            }
            VoiceKind.CUSTOM_TRANSFORM -> {
                if (!isValidCustomId(id)) errors += "id custom invalide : $id (attendu custom_<slug>)"
                if (sourceVoiceId !in knownBuiltinIds)
                    errors += "voix source inconnue : $sourceVoiceId"
                if (embeddingRef != null)
                    errors += "embeddingRef doit être null : aucun embedding custom " +
                        "ne peut être produit aujourd'hui (pas d'encodeur locuteur)"
            }
        }
        errors += settings.validate()
        return errors
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("displayName", displayName)
        put("kind", kind.name)
        put("sourceVoiceId", sourceVoiceId)
        if (embeddingRef != null) put("embeddingRef", embeddingRef)
        put("settings", AdvancedVoiceSettingsJson.toJson(settings))
        if (reference != null) put("reference", reference.toJson())
        put("createdAtMs", createdAtMs)
        put("updatedAtMs", updatedAtMs)
    }
}

/** Sérialisation JSON d'AdvancedVoiceSettings (org.json, pas de nouvelle dép.). */
internal object AdvancedVoiceSettingsJson {
    fun toJson(s: AdvancedVoiceSettings): JSONObject = JSONObject().apply {
        put("pitchSemitones", s.pitchSemitones)
        put("trebleDb", s.trebleDb.toDouble())
        put("bassDb", s.bassDb.toDouble())
        put("tempoPercent", s.tempoPercent)
        // formant : toujours null aujourd'hui ; on ne persiste rien.
        put("inputGainPercent", s.inputGainPercent)
        put("outputGainPercent", s.outputGainPercent)
    }

    fun fromJson(json: JSONObject): AdvancedVoiceSettings = AdvancedVoiceSettings(
        pitchSemitones = json.optInt("pitchSemitones", AdvancedVoiceSettings.DEFAULT_PITCH),
        trebleDb = json.optDouble("trebleDb", 0.0).toFloat(),
        bassDb = json.optDouble("bassDb", 0.0).toFloat(),
        tempoPercent = json.optInt("tempoPercent", AdvancedVoiceSettings.DEFAULT_TEMPO_PERCENT),
        formantSemitones = null, // Non supporté : toute valeur persistée est ignorée.
        inputGainPercent = json.optInt("inputGainPercent", AdvancedVoiceSettings.DEFAULT_INPUT_GAIN),
        outputGainPercent = json.optInt("outputGainPercent", AdvancedVoiceSettings.DEFAULT_OUTPUT_GAIN),
    ).coerced()
}
