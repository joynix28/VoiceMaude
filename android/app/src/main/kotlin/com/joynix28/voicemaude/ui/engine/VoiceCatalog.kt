// VoiceMaude — catalogue de voix branché sur le vrai package voice.
// Propriétaire : agent Android UI (adaptateur) + agent Voix custom (package voice).
//
// Historique : ce fichier définissait d'abord une INTERFACE ATTENDUE
// (BuiltInVoiceCatalog, 7 voix codées en dur, importAudio() = NotSupported)
// en attendant le package com.joynix28.voicemaude.voice. Depuis le
// 09/12/2026, le vrai catalogue existe : cet adaptateur ne fait plus que
// traduire entre l'API du package voice et les types que l'UI Compose
// consomme déjà (VoiceEntry / VoiceCatalogProvider / ImportResult UI).
// AUCUNE voix n'est codée en dur ici : les 7 voix d'origine sont lues
// dans assets/voices.json par VoiceCatalog.loadBuiltins().
//
// Règles (contrat moteur, voir voice/VoiceProfile.kt et VOICES-CUSTOM.md) :
// - L'UI liste des VoiceEntry (id = id du PROFIL, "custom_xxx" pour un custom).
// - Le moteur ne connaît que l'id de la voix SOURCE : VoiceEntry.engineVoiceId
//   (== id pour une voix d'origine, == sourceVoiceId pour un custom).
//   C'est engineVoiceId — jamais id — qu'il faut écrire dans la clé
//   moteur "selectedVoiceId" (VoiceSettings.setVoiceId).
// - Les réglages par profil (VoiceProfileStore, UI) restent keyés par l'id
//   du PROFIL (VoiceSettings.selectedProfileId), pas par l'id moteur.
// - Un import MP3/WAV crée un profil CUSTOM_TRANSFORM par transformation
//   (voix source + réglages + échantillon de référence local). Ce n'est
//   PAS un clonage d'identité vérifié : la mention honnête
//   VoiceProfile.CUSTOM_HONEST_LABEL est affichée telle quelle.

package com.joynix28.voicemaude.ui.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.joynix28.voicemaude.voice.AdvancedVoiceSettings
import com.joynix28.voicemaude.voice.AudioImport
import com.joynix28.voicemaude.voice.CustomVoiceStore
import com.joynix28.voicemaude.voice.ImportResult as VoiceImportResult
// Beatrice 20k (agent intégration Android) : les 15 voix FR multispeaker
// sont listées à côté des voix MeanVC2 (ids "b20_*", voir engine/BeatriceVoices).
import com.joynix28.voicemaude.engine.BeatriceVoices
import com.joynix28.voicemaude.voice.VoiceCatalog as RealVoiceCatalog
import com.joynix28.voicemaude.voice.VoiceKind
import com.joynix28.voicemaude.voice.VoiceProfile as RealVoiceProfile

/** Une voix sélectionnable. isCustom = ajoutée via le catalogue custom. */
data class VoiceEntry(
    val id: String,
    val displayName: String,
    val isCustom: Boolean = false,
    /** Libellé d'origine affiché sous le nom (ex. « Voix d'origine », mention honnête custom). */
    val sourceLabel: String? = null,
    /**
     * Id à écrire dans la clé moteur "selectedVoiceId".
     * Voix d'origine : == id. Voix custom : id de la voix SOURCE
     * (le moteur charge l'embedding de la source ; le profil custom est
     * une surcouche de réglages — voir RealVoiceCatalog.resolveEngineVoiceId).
     */
    val engineVoiceId: String = id,
)

/** Résultat d'un import MP3/WAV comme voix custom. */
sealed interface ImportResult {
    /** Voix créée et listable. */
    data class Imported(val voice: VoiceEntry) : ImportResult

    /** Extraction d'embedding / transformation indisponible sur l'appareil. */
    data object NotSupported : ImportResult

    /** Échec (fichier illisible, format refusé, …). */
    data class Failed(val reason: String) : ImportResult
}

interface VoiceCatalogProvider {
    /** Toutes les voix : 7 d'origine + customs, triées par nom (ordre de allProfiles). */
    fun listVoices(context: Context): List<VoiceEntry>

    /**
     * Importe un MP3/WAV comme voix custom PAR TRANSFORMATION.
     * [sourceVoiceId] = id de la voix d'origine dont le profil dérive
     * (son embedding est réutilisé ; l'audio importé devient l'échantillon
     * de référence local, pas un embedding). Suspend : décodage MediaCodec
     * sur Dispatchers.IO côté AudioImport.
     * Honnêteté requise : ne jamais présenter le résultat comme un clonage
     * d'identité vérifié (voir VoiceProfile.CUSTOM_HONEST_LABEL).
     */
    suspend fun importAudio(
        context: Context,
        uri: Uri,
        displayName: String,
        sourceVoiceId: String,
    ): ImportResult
}

/** Traduit un profil du package voice en entrée listable par l'UI. */
private val PIPER_VOICE_IDS = setOf("siwis", "jessica", "tom", "pierre")

private fun RealVoiceProfile.toVoiceEntry(): VoiceEntry = VoiceEntry(
    id = id,
    displayName = displayName,
    isCustom = kind == VoiceKind.CUSTOM_TRANSFORM,
    sourceLabel = when {
        kind == VoiceKind.CUSTOM_TRANSFORM -> honestLabel()
        id in PIPER_VOICE_IDS -> "Voix Piper (MIT)"
        else -> "Voix Voracle d'origine"
    },
    engineVoiceId = engineVoiceId(),
)

/**
 * Adaptateur UI ↔ vrai catalogue (package voice). Point de branchement
 * unique du catalogue, résolu par [resolveVoiceCatalog].
 */
object VoiceCatalogAdapter : VoiceCatalogProvider {

    override fun listVoices(context: Context): List<VoiceEntry> =
        BeatriceVoices.IDS.map { id ->
            // Voix Beatrice 20k : engineVoiceId == id ("b20_*"), routé vers
            // le backend rc.0 par ConversionService (pas par PublicAssets).
            VoiceEntry(
                id = id,
                displayName = BeatriceVoices.displayName(id),
                sourceLabel = BeatriceVoices.BACKEND_LABEL,
                engineVoiceId = id,
            )
        }

    override suspend fun importAudio(
        context: Context,
        uri: Uri,
        displayName: String,
        sourceVoiceId: String,
    ): ImportResult {
        val store = CustomVoiceStore(context)
        val knownIds = RealVoiceCatalog.builtinIds(context)
        if (knownIds.isEmpty()) {
            return ImportResult.Failed(
                "Catalogue de voix indisponible (voices.json illisible).",
            )
        }
        if (sourceVoiceId !in knownIds) {
            return ImportResult.Failed("Voix source inconnue : $sourceVoiceId.")
        }
        val cleanName = displayName.trim().take(40).ifBlank { "Voix importée" }
        val profileId = freeCustomId(store, cleanName)
        val profile = RealVoiceProfile(
            id = profileId,
            displayName = cleanName,
            kind = VoiceKind.CUSTOM_TRANSFORM,
            sourceVoiceId = sourceVoiceId,
            embeddingRef = null,
            settings = AdvancedVoiceSettings(),
            reference = null,
        )
        return when (val result = AudioImport.importReferenceSample(context, uri, profileId)) {
            is VoiceImportResult.Success -> {
                val reference = AudioImport.buildReference(
                    profileId,
                    queryDisplayName(context, uri) ?: cleanName,
                    result.audio,
                    result.storedFile,
                )
                try {
                    store.saveProfile(profile.copy(reference = reference), knownIds)
                } catch (e: IllegalArgumentException) {
                    AudioImport.deleteStoredReference(context.filesDir, profileId)
                    return ImportResult.Failed("Profil invalide : ${e.message}")
                }
                ImportResult.Imported(profile.copy(reference = reference).toVoiceEntry())
            }
            is VoiceImportResult.Failure -> ImportResult.Failed(result.error.message ?: "Échec de l'import.")
        }
    }

    /**
     * Id custom libre : "custom_<slug>", suffixé _2, _3… en cas de collision.
     * Le slug est tronqué à 29 caractères pour que l'id reste valide
     * (regex custom_[a-z0-9_]{1,32}) même avec un suffixe à deux chiffres.
     */
    private fun freeCustomId(store: CustomVoiceStore, displayName: String): String {
        val base = RealVoiceProfile.customIdFromName(displayName)
        var candidate = base
        var suffix = 2
        while (store.profileExists(candidate)) {
            candidate = base.take(29) + "_$suffix"
            suffix++
        }
        return candidate
    }

    /** Nom affiché du fichier choisi (colonne SAF), ou null. */
    private fun queryDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)?.takeIf { it.isNotBlank() }
                }
            }
        return null
    }
}

/**
 * Point de branchement unique du catalogue : le vrai catalogue
 * (package voice) via son adaptateur UI. Les 7 voix d'origine viennent
 * de assets/voices.json, les customs de CustomVoiceStore.
 */
fun resolveVoiceCatalog(): VoiceCatalogProvider = VoiceCatalogAdapter
