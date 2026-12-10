// VoiceMaude — import audio MP3/WAV (et autres formats décodables).
// Propriétaire : agent Voix custom / Import MP3.
//
// Ce que fait ce fichier :
// - Décoder un fichier audio choisi par l'utilisateur (sélecteur système,
//   Uri SAF) en PCM 16 bits mono 48 kHz via MediaExtractor + MediaCodec
//   (aucune bibliothèque tierce, aucun envoi réseau — tout est local).
// - Normaliser le pic à -3 dBFS, couper les silences de début/fin.
// - Stocker l'échantillon en WAV sous
//   filesDir/custom_voices/<profileId>/reference.wav.
// - Rendre les métadonnées (durée, taille, pic) pour l'UI.
//
// Ce que ce fichier NE fait PAS :
// - Extraire un embedding locuteur : impossible on-device (aucun encodeur
//   locuteur dans le dépôt — voir tools/voice-import/README.md). L'audio
//   importé est un ÉCHANTILLON DE RÉFÉRENCE, pas une voix clonée.
// - Envoyer quoi que ce soit sur le réseau : l'import ne lit que le Uri
//   local fourni par le sélecteur système.
//
// Limites (bornes de bon sens pour un échantillon de référence) :
// - durée conseillée max 60 s, refus au-delà de 120 s ;
// - fichier source max 50 Mo ;
// - formats : tout ce que MediaExtractor décode sur l'appareil
//   (MP3, WAV, AAC/M4A, OGG/Vorbis, FLAC, … — selon l'appareil).

package com.joynix28.voicemaude.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Audio décodé et normalisé, prêt à stocker / prévisualiser. */
data class ImportedAudio(
    /** PCM float mono 48 kHz, normalisé (pic = [AudioImport.NORMALIZE_PEAK]). */
    val pcm48kMono: FloatArray,
    val durationMs: Long,
    val sourceSampleRateHz: Int,
    val sourceChannelCount: Int,
    val sourceDurationMs: Long,
    val sourceSizeBytes: Long,
    /** Pic d'origine avant normalisation, en dBFS. */
    val originalPeakDbfs: Float,
    /** Pic après normalisation, en dBFS (≈ -3.0). */
    val normalizedPeakDbfs: Float,
    /** Nombre d'échantillons coupés au début / à la fin (silence). */
    val trimmedStartSamples: Int,
    val trimmedEndSamples: Int,
) {
    val sampleCount: Int get() = pcm48kMono.size
}

/** Erreurs d'import, à afficher telles quelles dans l'UI. */
sealed class ImportError(message: String) : Exception(message) {
    class UnsupportedFormat(detail: String) :
        ImportError("Format audio non pris en charge : $detail")

    class NoAudioTrack :
        ImportError("Aucune piste audio trouvée dans ce fichier.")

    class TooLong(val durationMs: Long, val maxMs: Long) :
        ImportError(
            "Audio trop long (${durationMs / 1000} s). " +
                "Maximum ${maxMs / 1000} s pour un échantillon de référence.",
        )

    class TooLarge(val sizeBytes: Long, val maxBytes: Long) :
        ImportError(
            "Fichier trop lourd (${sizeBytes / 1_048_576} Mo). Maximum ${maxBytes / 1_048_576} Mo.",
        )

    class DecodeFailed(detail: String) :
        ImportError("Décodage impossible : $detail")

    class IoError(detail: String) :
        ImportError("Lecture du fichier impossible : $detail")
}

sealed interface ImportResult {
    data class Success(val audio: ImportedAudio, val storedFile: File) : ImportResult
    data class Failure(val error: ImportError) : ImportResult
}

object AudioImport {

    /** Fréquence cible : le moteur travaille en 48 kHz (ConversionService.RATE). */
    const val TARGET_SAMPLE_RATE_HZ = 48000

    /** Durée max conseillée pour un échantillon de référence. */
    const val RECOMMENDED_MAX_DURATION_MS = 60_000L

    /** Durée max acceptée (refus au-delà). */
    const val HARD_MAX_DURATION_MS = 120_000L

    /** Taille max du fichier source. */
    const val MAX_FILE_SIZE_BYTES = 50L * 1024L * 1024L

    /** Pic cible après normalisation : -3 dBFS (≈ 0,7079). */
    const val NORMALIZE_PEAK = 0.7079f

    /** Seuil de silence pour la découpe début/fin : -50 dBFS. */
    const val SILENCE_THRESHOLD_DBFS = -50f

    /** Petite marge conservée autour du signal utile après découpe. */
    const val TRIM_MARGIN_MS = 50

    /** Taille max d'un aperçu décodé (30 s suffisent pour écouter). */
    const val PREVIEW_MAX_DURATION_MS = 30_000L

    /**
     * Importe un fichier audio et le stocke comme échantillon de référence
     * du profil [profileId].
     *
     * Étapes : contrôle taille/durée → décodage MediaCodec → mono 48 kHz →
     * découpe des silences → normalisation -3 dBFS → écriture WAV.
     * Le fichier source n'est jamais modifié ; rien n'est envoyé.
     * Le nom du fichier d'origine est à passer à [buildReference] par
     * l'appelant (il n'est pas nécessaire au décodage lui-même).
     */
    suspend fun importReferenceSample(
        context: Context,
        uri: Uri,
        profileId: String,
    ): ImportResult = withContext(Dispatchers.IO) {
        val filesDir = context.filesDir
        val storedFile = CustomVoiceStore.referenceFile(filesDir, profileId)
        try {
            val sizeBytes = querySizeBytes(context, uri)
            if (sizeBytes > MAX_FILE_SIZE_BYTES) {
                return@withContext ImportResult.Failure(
                    ImportError.TooLarge(sizeBytes, MAX_FILE_SIZE_BYTES),
                )
            }
            val decoded = decodeToPcm(context, uri, HARD_MAX_DURATION_MS)
                ?: return@withContext ImportResult.Failure(ImportError.NoAudioTrack())
            val processed = processPcm(decoded, sizeBytes)
            storedFile.parentFile?.mkdirs()
            writeWavPcm16Mono(storedFile, processed.pcm48kMono, TARGET_SAMPLE_RATE_HZ)
            // La métadonnée ReferenceSample est construite par l'appelant
            // avec buildReference() puis persistée via
            // CustomVoiceStore.updateReference().
            ImportResult.Success(processed, storedFile)
        } catch (e: ImportError) {
            storedFile.delete()
            ImportResult.Failure(e)
        } catch (e: Exception) {
            storedFile.delete()
            ImportResult.Failure(ImportError.DecodeFailed(e.message ?: e.javaClass.simpleName))
        }
    }

    /**
     * Construit la métadonnée [ReferenceSample] correspondant au dernier
     * import réussi (à appeler après [importReferenceSample] quand le
     * résultat est [ImportResult.Success]).
     */
    fun buildReference(
        profileId: String,
        originalFileName: String,
        audio: ImportedAudio,
        storedFile: File,
    ): ReferenceSample = ReferenceSample(
        relativePath = CustomVoiceStore.referenceRelativePath(profileId),
        originalFileName = originalFileName,
        durationMs = audio.durationMs,
        sizeBytes = storedFile.length(),
        peakDbfs = audio.normalizedPeakDbfs,
        importedAtMs = System.currentTimeMillis(),
    )

    /**
     * Découpe un extrait (aperçu) d'un fichier audio : PCM float mono
     * 48 kHz normalisé, entre [startMs] et [startMs] + [lengthMs].
     * Sert à écouter l'échantillon avant de valider le profil (l'agent UI
     * le joue via AudioTrack). Ne stocke rien.
     */
    suspend fun decodePreview(
        context: Context,
        uri: Uri,
        startMs: Long,
        lengthMs: Long,
    ): Result<FloatArray> = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = decodeToPcm(
                context, uri,
                maxDurationMs = (startMs + lengthMs).coerceAtMost(HARD_MAX_DURATION_MS),
            ) ?: throw ImportError.NoAudioTrack()
            val pcm = decoded.pcm
            val start = ((startMs * TARGET_SAMPLE_RATE_HZ) / 1000).toInt()
                .coerceIn(0, pcm.size)
            val end = (((startMs + lengthMs) * TARGET_SAMPLE_RATE_HZ) / 1000).toInt()
                .coerceIn(start, pcm.size)
            val slice = pcm.copyOfRange(start, end)
            normalizeInPlace(slice, NORMALIZE_PEAK)
            slice
        }
    }

    // ------------------------------------------------------------------
    // Décodage
    // ------------------------------------------------------------------

    /** Résultat brut du décodage, avant normalisation/découpe. */
    private data class DecodedPcm(
        val pcm: FloatArray, // mono, 48 kHz
        val sourceSampleRateHz: Int,
        val sourceChannelCount: Int,
        val sourceDurationMs: Long,
    )

    /**
     * Décode [uri] en PCM float mono 48 kHz.
     * Retourne null si aucune piste audio n'est trouvée.
     * @throws ImportError.TooLong si la durée dépasse [maxDurationMs].
     * @throws ImportError.DecodeFailed en cas d'échec du codec.
     */
    private fun decodeToPcm(context: Context, uri: Uri, maxDurationMs: Long): DecodedPcm? {
        // WAV/PCM : MediaCodec n'a pas toujours de décodeur « audio/raw ».
        // On lit directement les chunks RIFF, ce qui rend l'import WAV fiable.
        decodeWav(context, uri, maxDurationMs)?.let { return it }
        val extractor = MediaExtractor()
        var pfd: ParcelFileDescriptor? = null
        try {
            // setDataSource(Context, Uri) est la voie fiable pour les Uri
            // SAF (Documents, Drive, Téléchargements). setDataSource(fd)
            // échoue sur certains fournisseurs et faisait échouer tout import.
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: Exception) {
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw ImportError.IoError("impossible d'ouvrir le fichier")
                extractor.setDataSource(pfd.fileDescriptor)
            }
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return null
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }
            val durationMs = durationUs / 1000
            if (durationMs > maxDurationMs) throw ImportError.TooLong(durationMs, maxDurationMs)

            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw ImportError.UnsupportedFormat("mime inconnu")
            extractor.selectTrack(trackIndex)
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            val pcmShorts = ArrayList<Short>(1 shl 20)
            var sourceRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                TARGET_SAMPLE_RATE_HZ
            }
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
            try {
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                while (!outputDone) {
                    if (!inputDone) {
                        val inIndex = codec.dequeueInputBuffer(10_000)
                        if (inIndex >= 0) {
                            val inBuffer = codec.getInputBuffer(inIndex)!!
                            val read = extractor.readSampleData(inBuffer, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIndex >= 0 -> {
                            val outBuffer = codec.getOutputBuffer(outIndex)!!
                            if (bufferInfo.size > 0) {
                                val shorts = readShorts(outBuffer, bufferInfo)
                                for (s in shorts) pcmShorts.add(s)
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFormat = codec.outputFormat
                            if (outFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sourceRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (inputDone) outputDone = true
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
            if (pcmShorts.isEmpty()) throw ImportError.DecodeFailed("aucun échantillon décodé")
            val mono = mixToMono(pcmShorts, channels)
            val resampled = resampleLinear(mono, sourceRate, TARGET_SAMPLE_RATE_HZ)
            return DecodedPcm(resampled, sourceRate, channels, durationMs)
        } catch (e: ImportError) {
            throw e
        } catch (e: Exception) {
            throw ImportError.DecodeFailed(e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }
    }

    /** Décodeur WAV RIFF minimal (PCM 8/16/24/32 bits et float 32). */
    private fun decodeWav(context: Context, uri: Uri, maxDurationMs: Long): DecodedPcm? {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        } ?: return null
        if (bytes.size < 44 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
        ) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var format = 1
        var channels = 1
        var sampleRate = 48000
        var bits = 16
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = buffer.getInt(offset + 4)
            val body = offset + 8
            if (size < 0 || body + size > bytes.size) break
            when (id) {
                "fmt " -> {
                    if (size >= 16) {
                        format = buffer.getShort(body).toInt() and 0xffff
                        channels = buffer.getShort(body + 2).toInt() and 0xffff
                        sampleRate = buffer.getInt(body + 4)
                        bits = buffer.getShort(body + 14).toInt() and 0xffff
                        if (format == 0xfffe && size >= 26) {
                            format = buffer.getShort(body + 24).toInt() and 0xffff
                        }
                    }
                }
                "data" -> {
                    dataOffset = body
                    dataSize = size.coerceAtMost(bytes.size - body)
                }
            }
            offset = body + size + (size and 1)
        }
        if (dataOffset < 0 || dataSize <= 0 || channels !in 1..8 || sampleRate <= 0) return null
        val bytesPerSample = (bits + 7) / 8
        if (bytesPerSample !in 1..4) return null
        val frameCount = dataSize / (bytesPerSample * channels)
        if (frameCount <= 0) return null
        val durationMs = frameCount * 1000L / sampleRate
        if (durationMs > maxDurationMs) throw ImportError.TooLong(durationMs, maxDurationMs)
        val pcm = FloatArray(frameCount)
        var cursor = dataOffset
        for (frame in 0 until frameCount) {
            var sum = 0f
            for (channel in 0 until channels) {
                val value = when {
                    format == 3 && bits == 32 ->
                        Float.intBitsToFloat(buffer.getInt(cursor))
                    bits == 8 -> ((buffer.get(cursor).toInt() and 0xff) - 128) / 128f
                    bits == 16 -> buffer.getShort(cursor) / 32768f
                    bits == 24 -> {
                        val raw = (buffer.get(cursor).toInt() and 0xff) or
                            ((buffer.get(cursor + 1).toInt() and 0xff) shl 8) or
                            (buffer.get(cursor + 2).toInt() shl 16)
                        raw / 8388608f
                    }
                    bits == 32 -> buffer.getInt(cursor) / 2147483648f
                    else -> 0f
                }
                sum += value
                cursor += bytesPerSample
            }
            pcm[frame] = sum / channels
        }
        val resampled = resampleLinear(pcm, sampleRate, TARGET_SAMPLE_RATE_HZ)
        return DecodedPcm(resampled, sampleRate, channels, durationMs)
    }

    private fun readShorts(buffer: ByteBuffer, info: MediaCodec.BufferInfo): ShortArray {
        val dup = buffer.duplicate()
        dup.position(info.offset)
        dup.limit(info.offset + info.size)
        dup.order(ByteOrder.LITTLE_ENDIAN)
        val shorts = ShortArray(info.size / 2)
        dup.asShortBuffer().get(shorts)
        return shorts
    }

    // ------------------------------------------------------------------
    // Traitement PCM (pur Kotlin, testable sans Android)
    // ------------------------------------------------------------------

    /** Stéréo/multi-canal → mono (moyenne des canaux). */
    internal fun mixToMono(interleaved: List<Short>, channels: Int): FloatArray {
        if (channels <= 1) return FloatArray(interleaved.size) { interleaved[it] / 32768f }
        val frames = interleaved.size / channels
        return FloatArray(frames) { frame ->
            var sum = 0f
            for (c in 0 until channels) sum += interleaved[frame * channels + c] / 32768f
            sum / channels
        }
    }

    /** Ré-échantillonnage linéaire (suffisant pour un échantillon de référence). */
    internal fun resampleLinear(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate) return input
        if (input.isEmpty()) return input
        val ratio = fromRate.toDouble() / toRate
        val outSize = (input.size / ratio).toInt().coerceAtLeast(1)
        return FloatArray(outSize) { i ->
            val pos = i * ratio
            val index = pos.toInt().coerceIn(0, input.size - 1)
            val frac = (pos - index).toFloat()
            val next = (index + 1).coerceAtMost(input.size - 1)
            input[index] * (1f - frac) + input[next] * frac
        }
    }

    /** Pic absolu (0..1) et RMS d'un buffer. */
    internal fun peakAndRms(pcm: FloatArray): Pair<Float, Float> {
        var peak = 0f
        var sumSq = 0.0
        for (v in pcm) {
            val a = abs(v)
            if (a > peak) peak = a
            sumSq += (v * v).toDouble()
        }
        val rms = if (pcm.isEmpty()) 0f else sqrt(sumSq / pcm.size).toFloat()
        return peak to rms
    }

    /** Normalise le pic à [targetPeak] (en place). Retourne le gain appliqué. */
    internal fun normalizeInPlace(pcm: FloatArray, targetPeak: Float): Float {
        val (peak, _) = peakAndRms(pcm)
        if (peak <= 0f) return 1f
        val gain = (targetPeak / peak).coerceIn(0f, 10f)
        for (i in pcm.indices) pcm[i] = (pcm[i] * gain).coerceIn(-1f, 1f)
        return gain
    }

    /**
     * Bornes du signal utile : premier / dernier échantillon au-dessus du
     * seuil de silence, avec une marge de [TRIM_MARGIN_MS].
     */
    internal fun trimBounds(pcm: FloatArray, sampleRateHz: Int): Pair<Int, Int> {
        val threshold = dbfsToLinear(SILENCE_THRESHOLD_DBFS)
        var start = 0
        while (start < pcm.size && abs(pcm[start]) < threshold) start++
        var end = pcm.size
        while (end > start && abs(pcm[end - 1]) < threshold) end--
        val margin = (TRIM_MARGIN_MS * sampleRateHz) / 1000
        start = (start - margin).coerceAtLeast(0)
        end = (end + margin).coerceAtMost(pcm.size)
        return start to end
    }

    private fun dbfsToLinear(db: Float): Float =
        Math.pow(10.0, (db / 20.0).toDouble()).toFloat()

    private fun linearToDbfs(value: Float): Float =
        if (value <= 0f) -120f else (20f * log10(value))

    /** Découpe des silences + normalisation. Ne touche pas au fichier source. */
    private fun processPcm(decoded: DecodedPcm, sourceSizeBytes: Long): ImportedAudio {
        val (peakBefore, _) = peakAndRms(decoded.pcm)
        val originalPeakDbfs = linearToDbfs(peakBefore)
        val (trimStart, trimEnd) = trimBounds(decoded.pcm, TARGET_SAMPLE_RATE_HZ)
        val trimmed = decoded.pcm.copyOfRange(trimStart, trimEnd)
        normalizeInPlace(trimmed, NORMALIZE_PEAK)
        val (peakAfter, _) = peakAndRms(trimmed)
        return ImportedAudio(
            pcm48kMono = trimmed,
            durationMs = (trimmed.size * 1000L) / TARGET_SAMPLE_RATE_HZ,
            sourceSampleRateHz = decoded.sourceSampleRateHz,
            sourceChannelCount = decoded.sourceChannelCount,
            sourceDurationMs = decoded.sourceDurationMs,
            sourceSizeBytes = sourceSizeBytes,
            originalPeakDbfs = originalPeakDbfs,
            normalizedPeakDbfs = linearToDbfs(peakAfter),
            trimmedStartSamples = trimStart,
            trimmedEndSamples = decoded.pcm.size - trimEnd,
        )
    }

    // ------------------------------------------------------------------
    // Fichiers
    // ------------------------------------------------------------------

    private fun querySizeBytes(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (index >= 0) return cursor.getLong(index)
                }
            }
        return -1L // Taille inconnue : on laisse passer, le décodage tranchera.
    }

    /** Écrit un WAV PCM 16 bits mono (en-tête RIFF standard). */
    fun writeWavPcm16Mono(file: File, pcm: FloatArray, sampleRateHz: Int) {
        val dataSize = pcm.size * 2
        FileOutputStream(file).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // taille du chunk fmt
            header.putShort(1) // PCM
            header.putShort(1) // mono
            header.putInt(sampleRateHz)
            header.putInt(sampleRateHz * 2) // byte rate
            header.putShort(2) // block align
            header.putShort(16) // bits
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            out.write(header.array())
            val buffer = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            var pending = 0
            for (sample in pcm) {
                val value = (sample.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                buffer.putShort(value)
                pending += 2
                if (pending == 8192) {
                    out.write(buffer.array(), 0, pending)
                    buffer.clear()
                    pending = 0
                }
            }
            if (pending > 0) out.write(buffer.array(), 0, pending)
        }
    }

    /** Supprime l'échantillon stocké d'un profil (appelé par CustomVoiceStore). */
    fun deleteStoredReference(filesDir: File, profileId: String): Boolean =
        CustomVoiceStore.referenceFile(filesDir, profileId).delete()
}
