// VoiceMaude — catalogue de voix extensible (base + customs).
// Propriétaire : agent Voix custom / Import MP3.
//
// RÈGLE : la liste des voix de base n'est JAMAIS codée en dur ici. Elle
// est lue dans assets/voices.json (copie du catalogue amont
// upstream/catalog/voices.json). Si le fichier est absent ou illisible, le
// chargement échoue explicitement (CatalogLoadResult.Failed) au lieu de
// retomber sur une liste figée — une liste figée redeviendrait vite fausse
// et masquerait un problème d'assets.
//
// Les voix custom (CustomVoiceStore) sont fusionnées par-dessus : le
// sélecteur de l'UI (agent UI) doit utiliser [allProfiles] et rien d'autre.
// (L'ancienne liste VOICES codée en dur de VoiceModels.kt — agent UI —
// est remplacée par ce catalogue dès que l'UI bascule dessus.)
//
// CONTRAT MOTEUR — rappel (voir VoiceProfile.kt) : le moteur amont ne
// connaît qu'un id de voix et un fichier filesDir/voices/<id>.f32.
// Pour un profil custom, [resolveEngineVoiceId] retourne l'id de la voix
// SOURCE : c'est lui qu'il faut écrire dans la clé "selectedVoiceId".
// Le profil custom est une surcouche de réglages, pas une voix moteur.

package com.joynix28.voicemaude.voice

import android.content.Context
import org.json.JSONObject
import java.io.IOException

/** Une voix de base, telle que décrite dans assets/voices.json. */
data class BuiltinVoice(
    val id: String,
    val displayName: String,
    val engine: String,
    /** Chemin de l'embedding dans les assets, ex. "voices/skye.f32". */
    val embeddingAsset: String,
    /** Taille attendue de l'embedding : 1024 octets = 256 float32. */
    val embeddingSizeBytes: Long,
    val embeddingSha256: String,
    val vocoderType: String,
    val vocoderSampleRateHz: Int,
) {
    /** Profil équivalent (kind BUILTIN, réglages d'origine). */
    fun toProfile(): VoiceProfile = VoiceProfile(
        id = id,
        displayName = displayName,
        kind = VoiceKind.BUILTIN,
        sourceVoiceId = id,
        embeddingRef = null,
        settings = AdvancedVoiceSettings(),
        reference = null,
    )
}

sealed interface CatalogLoadResult {
    data class Loaded(val voices: List<BuiltinVoice>) : CatalogLoadResult
    data class Failed(val reason: String) : CatalogLoadResult
}

object VoiceCatalog {

    const val CATALOG_ASSET_PATH = "voices.json"

    /** Taille d'un embedding MeanVC2 : 256 float32 little-endian = 1024 o. */
    const val EMBEDDING_FLOAT_COUNT = 256
    const val EMBEDDING_BYTE_SIZE = EMBEDDING_FLOAT_COUNT * 4

    /**
     * Lit les voix de base depuis assets/voices.json.
     * Ne contient AUCUNE liste codée en dur : si le catalogue est absent,
     * le résultat est Failed (à afficher dans l'UI, pas à masquer).
     */
    fun loadBuiltins(context: Context): CatalogLoadResult {
        return try {
            val text = context.assets.open(CATALOG_ASSET_PATH).bufferedReader().use { it.readText() }
            val json = JSONObject(text)
            val voicesJson = json.getJSONArray("voices")
            val voices = buildList {
                for (i in 0 until voicesJson.length()) {
                    val v = voicesJson.getJSONObject(i)
                    // Variantes interpolées masquées : on ne les propose plus
                    // dans le sélecteur, mais elles restent chargeables pour
                    // les profils déjà enregistrés.
                    if (v.optBoolean("hidden", false)) continue
                    val embedding = v.getJSONObject("embedding")
                    val vocoder = v.getJSONObject("vocoder")
                    val size = embedding.getLong("size")
                    require(size == EMBEDDING_BYTE_SIZE.toLong()) {
                        "Embedding ${v.getString("id")} : taille $size, " +
                            "attendue $EMBEDDING_BYTE_SIZE (256 float32)"
                    }
                    add(
                        BuiltinVoice(
                            id = v.getString("id"),
                            displayName = v.getString("name"),
                            engine = v.getString("engine"),
                            embeddingAsset = embedding.getString("asset"),
                            embeddingSizeBytes = size,
                            embeddingSha256 = embedding.getString("sha256"),
                            vocoderType = vocoder.getString("type"),
                            vocoderSampleRateHz = vocoder.getInt("sample_rate"),
                        ),
                    )
                }
            }
            require(voices.isNotEmpty()) { "Catalogue voices.json : aucune voix" }
            require(voices.map { it.id }.toSet().size == voices.size) {
                "Catalogue voices.json : ids en double"
            }
            CatalogLoadResult.Loaded(voices)
        } catch (e: IOException) {
            CatalogLoadResult.Failed("Catalogue voices.json introuvable dans les assets : ${e.message}")
        } catch (e: Exception) {
            CatalogLoadResult.Failed("Catalogue voices.json illisible : ${e.message}")
        }
    }

    /** Ids des voix de base (vide si le catalogue n'a pas pu être lu). */
    fun builtinIds(context: Context): Set<String> =
        when (val result = loadBuiltins(context)) {
            is CatalogLoadResult.Loaded -> result.voices.map { it.id }.toSet()
            is CatalogLoadResult.Failed -> emptySet()
        }

    /**
     * Toutes les voix à afficher dans le sélecteur : base (catalogue)
     * puis customs (store), triées par nom. C'est LA source de vérité
     * pour l'UI — ne pas utiliser une autre liste.
     */
    fun allProfiles(context: Context, store: CustomVoiceStore): List<VoiceProfile> {
        val builtins = when (val result = loadBuiltins(context)) {
            is CatalogLoadResult.Loaded -> result.voices.map { it.toProfile() }
            is CatalogLoadResult.Failed -> emptyList()
        }
        return (builtins + store.listProfiles())
            .sortedBy { it.displayName.lowercase() }
    }

    /** Retrouve un profil (base ou custom) par son id, ou null. */
    fun findProfile(context: Context, store: CustomVoiceStore, id: String): VoiceProfile? {
        store.getProfile(id)?.let { return it }
        return when (val result = loadBuiltins(context)) {
            is CatalogLoadResult.Loaded ->
                result.voices.firstOrNull { it.id == id }?.toProfile()
            is CatalogLoadResult.Failed -> null
        }
    }

    /**
     * Id de voix à écrire dans la clé moteur "selectedVoiceId" pour activer
     * ce profil. Pour un custom : l'id de sa voix SOURCE (le moteur charge
     * l'embedding de la source ; les réglages du profil s'appliquent
     * par-dessus). Pour une voix de base : son propre id.
     */
    fun resolveEngineVoiceId(profile: VoiceProfile): String = profile.engineVoiceId()

    /**
     * Fichier .f32 que le moteur doit charger pour ce profil
     * (relatif à filesDir) : toujours celui de la voix source.
     */
    fun engineEmbeddingFile(profile: VoiceProfile): String = profile.engineEmbeddingFile()

    /**
     * Vérifie qu'un profil custom peut être activé : sa voix source existe
     * dans le catalogue. Retourne un message d'erreur, ou null si OK.
     */
    fun activationError(context: Context, profile: VoiceProfile): String? {
        if (profile.kind == VoiceKind.BUILTIN) return null
        val ids = builtinIds(context)
        if (ids.isEmpty()) return "Catalogue de voix indisponible (voices.json illisible)."
        if (profile.sourceVoiceId !in ids) {
            return "Voix source inconnue : ${profile.sourceVoiceId}."
        }
        return null
    }
}
