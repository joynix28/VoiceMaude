// VoiceMaude 2.0 — catalogue de voix de l'UI, branché sur le moteur
// Beatrice 2.0 (package com.joynix28.voicemaude.engine, repris de
// Voracle 2.4.6 par Foxy, Apache-2.0).
//
// - 15 voix intégrées (pack Flamingo officiel) lues dans
//   assets/voice-catalog.json, pitch par défaut calibré par voix.
// - Packs de voix runtime importables (ZIP), mettables à jour et
//   supprimables sans reconstruire l'app ; leurs voix sont préfixées
//   "<pack_id>:<voice_id>" côté moteur.
// - L'ancien import MP3/WAV par transformation (moteur MeanVC2) a disparu
//   avec l'ancien moteur : les voix custom passent maintenant par les
//   packs Beatrice (voir docs/voice-packs.md).

package com.joynix28.voicemaude.ui.engine

import android.content.Context
import android.net.Uri
import com.joynix28.voicemaude.EnginePreload
import com.joynix28.voicemaude.engine.VoiceCatalog as EngineVoiceCatalog
import com.joynix28.voicemaude.engine.VoicePackStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Une voix sélectionnable dans l'UI. */
data class VoiceEntry(
    val id: String,
    val displayName: String,
    /** true si la voix vient d'un pack importé (supprimable avec le pack). */
    val isCustom: Boolean = false,
    /** Libellé d'origine affiché sous le nom. */
    val sourceLabel: String? = null,
    /** Id à écrire dans la clé moteur "selectedVoiceId" (== id en 2.0). */
    val engineVoiceId: String = id,
    /** Pitch par défaut calibré de la voix (demi-tons, ajouté au réglage). */
    val pitchDefault: Int = 0,
    /** Pack d'origine, null pour une voix intégrée. */
    val packId: String? = null,
    val packName: String? = null,
)

/** Résultat d'un import de pack de voix. */
sealed interface ImportResult {
    data class Imported(val packName: String, val voiceCount: Int) : ImportResult
    data class Failed(val reason: String) : ImportResult
}

interface VoiceCatalogProvider {
    /** Voix intégrées + voix des packs importés. */
    fun listVoices(context: Context): List<VoiceEntry>

    /** Importe (ou met à jour) un pack de voix ZIP Beatrice v2. */
    suspend fun importPack(context: Context, uri: Uri): ImportResult

    /** Supprime un pack importé et ses voix. False si échec. */
    suspend fun deletePack(context: Context, packId: String): Boolean
}

object VoiceCatalogAdapter : VoiceCatalogProvider {

    override fun listVoices(context: Context): List<VoiceEntry> {
        val catalog = EngineVoiceCatalog(context)
        val packNames = catalog.packs.associate { it.packId to it.name }
        return catalog.voices.map { voice ->
            VoiceEntry(
                id = voice.id,
                displayName = voice.label,
                isCustom = voice.packId != null,
                sourceLabel = if (voice.packId == null) {
                    "Voix Beatrice intégrée"
                } else {
                    "Pack ${packNames[voice.packId] ?: voice.packId}"
                },
                engineVoiceId = voice.id,
                pitchDefault = voice.pitch,
                packId = voice.packId,
                packName = voice.packId?.let { packNames[it] },
            )
        }
    }

    override suspend fun importPack(context: Context, uri: Uri): ImportResult =
        withContext(Dispatchers.IO) {
            var tmp: File? = null
            try {
                tmp = File.createTempFile("pack-import-", ".zip", context.cacheDir)
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Fichier illisible")
                input.use { stream ->
                    FileOutputStream(tmp).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = stream.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                        }
                    }
                }
                val store = VoicePackStore(File(context.filesDir, "voice-packs")) { id, args ->
                    if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
                }
                val pack = store.importZip(tmp)
                // Le moteur préchargé ne connaît pas encore les nouvelles voix.
                EnginePreload.releaseIdlePreload(context)
                ImportResult.Imported(pack.name, pack.voices.size)
            } catch (failure: Exception) {
                ImportResult.Failed(failure.message ?: failure.javaClass.simpleName)
            } finally {
                tmp?.delete()
            }
        }

    override suspend fun deletePack(context: Context, packId: String): Boolean =
        withContext(Dispatchers.IO) {
            val store = VoicePackStore(File(context.filesDir, "voice-packs")) { id, args ->
                if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
            }
            val deleted = try {
                store.delete(packId)
            } catch (failure: Exception) {
                false
            }
            if (deleted) EnginePreload.releaseIdlePreload(context)
            deleted
        }
}

fun resolveVoiceCatalog(): VoiceCatalogProvider = VoiceCatalogAdapter
