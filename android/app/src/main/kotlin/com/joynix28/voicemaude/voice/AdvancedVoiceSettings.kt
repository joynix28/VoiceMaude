// VoiceMaude — réglages avancés par profil de voix.
// Propriétaire : agent Voix custom / Import MP3.
//
// HONNÊTETÉ CENTRALE — lire avant de toucher à ce fichier :
// Une « voix custom » VoiceMaude est une TRANSFORMATION PARAMÉTRIQUE d'une
// des 7 voix de base (pitch / EQ / tempo / gains) + un échantillon audio de
// référence conservé localement. Ce N'EST PAS un clonage d'identité vérifié :
// le dépôt amont ne contient AUCUN encodeur locuteur (pas de modèle ONNX
// d'extraction d'embedding, pas de script d'extraction — voir
// tools/voice-import/README.md et android/VOICES-CUSTOM.md). L'échantillon
// importé sert de référence audible et de base de réglage, il ne produit
// PAS d'embedding locuteur.
//
// Pour CHAQUE réglage, ce fichier indique s'il est appliqué en direct,
// au prochain démarrage, s'il exige un câblage moteur (agent Audio) ou
// s'il est non supporté par le moteur. Ne jamais afficher un réglage comme
// actif tant que son `application` n'est pas LIVE.

package com.joynix28.voicemaude.voice

/** Moment / condition d'application d'un réglage. */
enum class SettingApplication {
    /** Lu par le moteur à chaque bloc audio : effet immédiat, sans redémarrage. */
    LIVE,

    /** Pris en compte à la prochaine ouverture du moteur (re-création du Stream). */
    NEXT_START,

    /** Possible en théorie, mais aucun code moteur ne le câble aujourd'hui. */
    REQUIRES_ENGINE_SUPPORT,

    /** Aucun mécanisme moteur ne le permet aujourd'hui. */
    UNSUPPORTED,
}

/** Description d'un réglage, à afficher telle quelle dans l'UI. */
data class SettingDescriptor(
    val key: String,
    val label: String,
    val rangeText: String,
    val application: SettingApplication,
    /** Explication courte, sourcée, de l'état du réglage. */
    val engineNote: String,
)

/**
 * Réglages avancés d'un profil de voix.
 *
 * Plages et défauts :
 * - pitch : -12..+12 demi-tons (défaut 0) — repris de l'amont (clé "pitch",
 *   VoiceSettings.KEY_PITCH ; ConversionService le relit à chaque bloc).
 * - aigus / graves : -12..+12 dB (défaut 0).
 * - tempo : 50..200 % (défaut 100 = vitesse d'origine).
 * - formant : null = non supporté (voir FORMANT_SUPPORTED).
 * - gains : repris de l'amont (clés "inputGain" / "volume").
 */
data class AdvancedVoiceSettings(
    val pitchSemitones: Int = DEFAULT_PITCH,
    val trebleDb: Float = DEFAULT_TREBLE_DB,
    val bassDb: Float = DEFAULT_BASS_DB,
    val tempoPercent: Int = DEFAULT_TEMPO_PERCENT,
    /** Décalage de formant en demi-tons. Toujours null : non supporté (cf. ci-dessous). */
    val formantSemitones: Float? = null,
    val inputGainPercent: Int = DEFAULT_INPUT_GAIN,
    val outputGainPercent: Int = DEFAULT_OUTPUT_GAIN,
) {
    companion object {
        const val DEFAULT_PITCH = 0
        const val MIN_PITCH = -12
        const val MAX_PITCH = 12

        const val DEFAULT_TREBLE_DB = 0f
        const val DEFAULT_BASS_DB = 0f
        const val MIN_EQ_DB = -12f
        const val MAX_EQ_DB = 12f

        const val DEFAULT_TEMPO_PERCENT = 100
        const val MIN_TEMPO_PERCENT = 50
        const val MAX_TEMPO_PERCENT = 200

        const val DEFAULT_INPUT_GAIN = 100
        const val DEFAULT_OUTPUT_GAIN = 80
        const val MIN_GAIN = 0
        const val MAX_GAIN = 200

        // --- État du moteur, vérifié dans l'amont le 09/12/2026 ---
        //
        // PITCH — supporté, LIVE.
        //   upstream/engine/include/pitch_shift.hpp + audio_pipeline.hpp :
        //   RubberBand 3.3.0, seul rubberband_set_pitch_scale() est appelé
        //   (exp2(demi-tons / 12)). ConversionService.java relit la clé
        //   "pitch" à chaque bloc de 960 échantillons (stream(), boucle
        //   while) et bridge.cpp applique PitchShift en direct.
        //
        // AIGUS / GRAVES (EQ) — NON câblé aujourd'hui.
        //   upstream/engine/include/audio_dsp.hpp ne contient que :
        //   InputFilter (filtre SOS FIXE, coefficients figés dans
        //   audio_coefficients.hpp), Gate, NoiseFilter (RNNoise) et
        //   upsample48. Aucun égaliseur paramétrique, aucun gain par bande.
        //   L'agent Audio doit ajouter un EQ natif (biquad) pour les activer.
        //
        // TEMPO / VITESSE — possible via RubberBand, NON câblé aujourd'hui.
        //   RubberBand 3.3.0 est déjà lié (upstream/android/app/src/main/
        //   cpp/CMakeLists.txt:27-40, target rubberband ; engine/CMakeLists.txt
        //   :135-144) et expose rubberband_set_time_ratio(), qui change le
        //   tempo SANS changer le pitch. Mais le moteur n'appelle JAMAIS
        //   set_time_ratio (grep : 0 occurrence dans tout le dépôt amont) :
        //   pitch_shift.hpp construit l'état avec time ratio = 1.0 et ne
        //   touche ensuite qu'au pitch scale. L'agent Audio doit câbler un
        //   paramètre tempo jusqu'au JNI (bridge.cpp : la signature convert()
        //   ne prend aujourd'hui que `pitch` en paramètre de transformation).
        //
        // FORMANT — NON SUPPORTÉ par le moteur.
        //   Aucune occurrence de « formant » dans engine/ ni android/ amont.
        //   RubberBand ne fournit pas de décalage de formant indépendant
        //   dans le câblage actuel (options 0x05000001 = temps réel, pas de
        //   contrôle de formant exposé), et aucun autre code du moteur ne
        //   fait de traitement formantique. Ne pas proposer ce curseur comme
        //   fonctionnel : le garder désactivé avec la mention
        //   « non supporté par le moteur ».
        const val EQ_SUPPORTED_BY_ENGINE = false
        const val TEMPO_SUPPORTED_BY_ENGINE = false
        const val FORMANT_SUPPORTED = false

        /** Descripteurs stables pour l'UI (agent UI : les afficher tels quels). */
        val DESCRIPTORS: List<SettingDescriptor> = listOf(
            SettingDescriptor(
                key = "pitch",
                label = "Hauteur (pitch)",
                rangeText = "-12 à +12 demi-tons",
                application = SettingApplication.LIVE,
                engineNote = "Appliqué en direct par RubberBand 3.3.0 " +
                    "(pitch_shift.hpp). Aucun redémarrage nécessaire.",
            ),
            SettingDescriptor(
                key = "treble",
                label = "Aigus (EQ hautes fréquences)",
                rangeText = "-12 à +12 dB",
                application = SettingApplication.REQUIRES_ENGINE_SUPPORT,
                engineNote = "Réglage enregistré, pas encore appliqué : le moteur " +
                    "ne contient aucun égaliseur (audio_dsp.hpp : filtre SOS " +
                    "fixe uniquement). Activation à venir côté moteur.",
            ),
            SettingDescriptor(
                key = "bass",
                label = "Graves (EQ basses fréquences)",
                rangeText = "-12 à +12 dB",
                application = SettingApplication.REQUIRES_ENGINE_SUPPORT,
                engineNote = "Réglage enregistré, pas encore appliqué : le moteur " +
                    "ne contient aucun égaliseur (audio_dsp.hpp : filtre SOS " +
                    "fixe uniquement). Activation à venir côté moteur.",
            ),
            SettingDescriptor(
                key = "tempo",
                label = "Vitesse (tempo)",
                rangeText = "50 à 200 % (100 % = origine)",
                application = SettingApplication.REQUIRES_ENGINE_SUPPORT,
                engineNote = "Réglage enregistré, pas encore appliqué : RubberBand " +
                    "3.3.0 le permet (set_time_ratio, sans changer le pitch) " +
                    "mais le moteur ne l'appelle jamais aujourd'hui. Câblage " +
                    "natif à venir.",
            ),
            SettingDescriptor(
                key = "formant",
                label = "Formant",
                rangeText = "non supporté par le moteur",
                application = SettingApplication.UNSUPPORTED,
                engineNote = "Non supporté par le moteur : aucun traitement " +
                    "formantique dans engine/ ni dans android/ amont.",
            ),
            SettingDescriptor(
                key = "inputGain",
                label = "Gain d'entrée",
                rangeText = "0 à 200 % (100 % = origine)",
                application = SettingApplication.LIVE,
                engineNote = "Appliqué en direct par ConversionService (clé " +
                    "\"inputGain\", relue à chaque bloc).",
            ),
            SettingDescriptor(
                key = "outputGain",
                label = "Gain de sortie",
                rangeText = "0 à 200 % (80 % = défaut amont)",
                application = SettingApplication.LIVE,
                engineNote = "Appliqué en direct par ConversionService (clé " +
                    "\"volume\", relue à chaque bloc).",
            ),
        )

        fun descriptorFor(key: String): SettingDescriptor? =
            DESCRIPTORS.firstOrNull { it.key == key }
    }

    /** Vrai si tous les réglages sont à leur défaut (profil = voix source pure). */
    fun isIdentity(): Boolean = this == AdvancedVoiceSettings()

    /** Liste des violations de plage (vide = valide). */
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (pitchSemitones !in MIN_PITCH..MAX_PITCH)
            errors += "pitch hors plage ($MIN_PITCH..$MAX_PITCH) : $pitchSemitones"
        if (trebleDb !in MIN_EQ_DB..MAX_EQ_DB)
            errors += "aigus hors plage ($MIN_EQ_DB..$MAX_EQ_DB dB) : $trebleDb"
        if (bassDb !in MIN_EQ_DB..MAX_EQ_DB)
            errors += "graves hors plage ($MIN_EQ_DB..$MAX_EQ_DB dB) : $bassDb"
        if (tempoPercent !in MIN_TEMPO_PERCENT..MAX_TEMPO_PERCENT)
            errors += "tempo hors plage ($MIN_TEMPO_PERCENT..$MAX_TEMPO_PERCENT %) : $tempoPercent"
        if (formantSemitones != null)
            errors += "formant non supporté par le moteur : refuser toute valeur non nulle"
        if (inputGainPercent !in MIN_GAIN..MAX_GAIN)
            errors += "gain d'entrée hors plage ($MIN_GAIN..$MAX_GAIN %) : $inputGainPercent"
        if (outputGainPercent !in MIN_GAIN..MAX_GAIN)
            errors += "gain de sortie hors plage ($MIN_GAIN..$MAX_GAIN %) : $outputGainPercent"
        return errors
    }

    /** Version bornée aux plages valides (formant forcé à null). */
    fun coerced(): AdvancedVoiceSettings = copy(
        pitchSemitones = pitchSemitones.coerceIn(MIN_PITCH, MAX_PITCH),
        trebleDb = trebleDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB),
        bassDb = bassDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB),
        tempoPercent = tempoPercent.coerceIn(MIN_TEMPO_PERCENT, MAX_TEMPO_PERCENT),
        formantSemitones = null,
        inputGainPercent = inputGainPercent.coerceIn(MIN_GAIN, MAX_GAIN),
        outputGainPercent = outputGainPercent.coerceIn(MIN_GAIN, MAX_GAIN),
    )

    /**
     * Hauteur à écrire dans la clé moteur existante "pitch"
     * (VoiceSettings.KEY_PITCH). Seul réglage de ce fichier qui correspond
     * aujourd'hui à une clé moteur : les autres attendent l'agent Audio.
     */
    fun enginePitchSemitones(): Int = pitchSemitones

    /**
     * Résumé lisible pour l'UI. Mentionne explicitement ce qui n'est PAS
     * encore appliqué, pour ne jamais faire croire à un effet immédiat.
     */
    fun summaryForUi(): String {
        val parts = mutableListOf<String>()
        if (pitchSemitones != 0) parts += "pitch ${if (pitchSemitones > 0) "+" else ""}$pitchSemitones demi-tons"
        if (trebleDb != 0f) parts += "aigus ${formatDb(trebleDb)} (enregistré, moteur à venir)"
        if (bassDb != 0f) parts += "graves ${formatDb(bassDb)} (enregistré, moteur à venir)"
        if (tempoPercent != 100) parts += "vitesse $tempoPercent % (enregistré, moteur à venir)"
        if (inputGainPercent != DEFAULT_INPUT_GAIN) parts += "gain entrée $inputGainPercent %"
        if (outputGainPercent != DEFAULT_OUTPUT_GAIN) parts += "gain sortie $outputGainPercent %"
        if (parts.isEmpty()) return "Réglages d'origine (voix source inchangée)."
        return parts.joinToString(" · ")
    }

    private fun formatDb(value: Float): String =
        "${if (value > 0) "+" else ""}${value} dB"
}
