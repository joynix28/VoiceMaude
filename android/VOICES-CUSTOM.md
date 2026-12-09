# Voix custom & import MP3 — document de conception (VoiceMaude)

> **Phrase exacte à afficher dans l'UI (reprendre telle quelle) :**
> **« Voix custom par transformation, pas un clonage d'identité vérifié. »**

## 1. Verdict vérifié : pas d'extraction d'embedding

L'import d'un MP3 **ne clone pas** la voix de l'enregistrement. C'est un
fait établi par lecture de l'amont (09/12/2026), pas une prudence :

- Les seuls modèles ONNX du dépôt sont `asr`, `dit`, `fbank`, `gtm`,
  `vocos` (`upstream/catalog/voices.json`, section `models`). **Aucun
  modèle d'encodeur locuteur** (ECAPA, x-vector, Resemblyzer, …).
- Le moteur ne fait que *consommer* un embedding : `Converter::set_target()`
  exige exactement 256 float et les injecte dans `gtm`
  (`upstream/engine/include/converter.hpp:44-58`). Aucun code ne produit
  un embedding à partir d'un audio.
- Le seul script d'export, `upstream/engine/tools/export_crepe.py`,
  exporte CREPE tiny — un estimateur de **hauteur (pitch)**, pas un
  encodeur locuteur.
- La ROADMAP amont liste « Implement dataset import, cleanup, **embedding
  extraction** and automated evaluation » comme **à faire, non coché**
  (`upstream/ROADMAP.md:9`), et précise que les embeddings existants
  viennent du « Flamingo research project » sans supposer
  l'interchangeabilité (`upstream/ROADMAP.md:8`).
- Un embedding MeanVC2, c'est 256 float32 little-endian = 1024 octets
  (`upstream/catalog/voices.json`, chaque voix ; vérifié par SHA-256 dans
  `PublicAssets.java`). On sait le *lire*, pas le *calculer* : un vecteur
  inventé (aléatoire, MFCC, autre encodeur) n'a aucune raison d'être
  compatible avec `gtm.onnx`.

**Conséquence :** la piste « vrai clonage » est documentée côté PC dans
`tools/voice-import/README.md` (prérequis bloquant : obtenir l'encodeur
locuteur MeanVC2 exact du projet Flamingo, ou prouver une interchangeabilité
— jamais faite). En attendant, VoiceMaude implémente ce qui est faisable et
honnête : **import + profil custom par transformation**.

## 2. Ce qu'est une voix custom VoiceMaude

Une voix custom = **une voix de base + des réglages + un échantillon de
référence** :

| Composant | Rôle | Stockage |
|---|---|---|
| Voix source (une des 7) | Fournit l'embedding `.f32` réellement utilisé par le moteur | assets, inchangé |
| Réglages avancés | Pitch, aigus, graves, vitesse, gains | `AdvancedVoiceSettings` dans le profil |
| Échantillon de référence | Audio importé, écoutable, base de réglage — **pas** un embedding | `filesDir/custom_voices/<id>/reference.wav` (WAV 48 kHz mono) |

Le moteur ne voit jamais l'id custom : il reçoit l'id de la **voix source**
(clé `selectedVoiceId`), car `PublicAssets.prepare()` rejette tout id
absent du catalogue assets (`Unknown voice`) et `ConversionService.
readTargetFile()` ne lit que `filesDir/voices/<id>.f32`.

## 3. État des réglages (vérifié dans l'amont)

| Réglage | Plage | Application | Source de vérité |
|---|---|---|---|
| Pitch | −12…+12 demi-tons | **En direct** | `pitch_shift.hpp` (RubberBand 3.3.0, `set_pitch_scale`) ; `ConversionService` relit `pitch` à chaque bloc ; `bridge.cpp` applique `PitchShift` en direct. |
| Gain d'entrée | 0…200 % | **En direct** | `ConversionService.stream()` applique `inputGain` à chaque bloc. |
| Gain de sortie | 0…200 % | **En direct** | `ConversionService.stream()` applique `volume` à chaque bloc. |
| Aigus (EQ) | −12…+12 dB | **Enregistré, non appliqué** — moteur à venir | `audio_dsp.hpp` : filtre SOS **fixe** uniquement, aucun EQ. Agent Audio : ajouter un EQ natif (biquad). |
| Graves (EQ) | −12…+12 dB | **Enregistré, non appliqué** — moteur à venir | Idem. |
| Vitesse / tempo | 50…200 % | **Enregistré, non appliqué** — moteur à venir | RubberBand 3.3.0 est lié (`CMakeLists.txt:27-40`) et expose `rubberband_set_time_ratio()` (tempo sans changer le pitch), mais le moteur ne l'appelle **jamais** (0 occurrence dans le dépôt). Agent Audio : câbler un paramètre tempo jusqu'au JNI (`bridge.cpp` : `convert()` ne prend aujourd'hui que `pitch`). |
| Formant | — | **Non supporté par le moteur** | 0 occurrence de « formant » dans `engine/` et `android/` amont. Ne pas proposer comme fonctionnel. |

Détail des sources : `upstream/engine/include/audio_dsp.hpp`
(InputFilter / Gate / RNNoise / upsample48 — pas d'EQ),
`upstream/engine/include/audio_pipeline.hpp` (duplique `PitchShift`),
`upstream/android/app/src/main/cpp/bridge.cpp` (signature JNI `convert`,
pitch seul), `upstream/engine/CMakeLists.txt:135-144` (liaison RubberBand).

## 4. Fichiers livrés (ce chantier, agent Voix custom)

```
android/app/src/main/kotlin/com/joynix28/voicemaude/voice/
  VoiceCatalog.kt            catalogue extensible (lit assets/voices.json + customs)
  VoiceProfile.kt            modèle de profil (base / custom par transformation)
  CustomVoiceStore.kt        persistance des profils (SharedPreferences dédié)
  AudioImport.kt             import MP3/WAV -> PCM 48 kHz mono, normalisation, WAV
  AdvancedVoiceSettings.kt   réglages par profil + état d'application de chacun

tools/voice-import/
  README.md                  verdict embedding + piste côté PC
  validate_embedding.py      validation/conversion .npy/.f32 (PAS un extracteur)

android/VOICES-CUSTOM.md     ce document
```

Aucun secret/token n'est écrit nulle part. Aucun build lancé (consigne).

## 5. API stable — contrat pour l'agent UI et l'agent Audio

Package : `com.joynix28.voicemaude.voice`. Noms à ne pas renommer sans
coordination.

### Catalogue — `VoiceCatalog` (object)
- `loadBuiltins(context): CatalogLoadResult` — lit `assets/voices.json`.
  `Loaded(voices)` ou `Failed(reason)`. **Jamais de liste codée en dur.**
- `allProfiles(context, store): List<VoiceProfile>` — **LA** liste du
  sélecteur (base + customs, triée par nom). Remplace la liste `VOICES`
  codée en dur de `VoiceModels.kt` (agent UI).
- `findProfile(context, store, id): VoiceProfile?`
- `resolveEngineVoiceId(profile): String` — id à écrire dans
  `selectedVoiceId` (voix source pour un custom).
- `engineEmbeddingFile(profile): String` — `voices/<id>.f32` à charger.
- `activationError(context, profile): String?` — null si activable.
- `EMBEDDING_FLOAT_COUNT = 256`, `EMBEDDING_BYTE_SIZE = 1024`.

### Profil — `VoiceProfile` (data class) + `VoiceKind`
- Champs : `id`, `displayName`, `kind` (`BUILTIN` / `CUSTOM_TRANSFORM`),
  `sourceVoiceId`, `embeddingRef: String?` (toujours null aujourd'hui),
  `settings: AdvancedVoiceSettings`, `reference: ReferenceSample?`,
  `createdAtMs`, `updatedAtMs`.
- `engineVoiceId(): String`, `engineEmbeddingFile(): String`,
  `honestLabel(): String`, `validate(knownBuiltinIds): List<String>`.
- `VoiceProfile.IS_VOICE_CLONE = false` (constante, en dur, partout).
- `VoiceProfile.CUSTOM_HONEST_LABEL` — mention exacte pour l'UI.
- `customIdFromName(name): String` — id `custom_<slug>`.
- `ReferenceSample` : `relativePath`, `originalFileName`, `durationMs`,
  `sizeBytes`, `peakDbfs`, `importedAtMs`.
- Sérialisation JSON via `toJson()` / `fromJson()` (org.json).

### Stockage — `CustomVoiceStore(context)`
- Prefs dédiées `custom_voices_v1` (séparées du fichier `conversion` moteur).
- `profiles: StateFlow<List<VoiceProfile>>` — observé par l'UI.
- `listProfiles()`, `getProfile(id)`, `saveProfile(profile, knownBuiltinIds)`,
  `deleteProfile(id)` (supprime aussi le WAV), `updateSettings(id, settings, ids)`,
  `updateReference(id, reference, ids)`, `exportJson()`.
- `MAX_CUSTOM_VOICES = 20`.
- `referenceFile(filesDir, profileId): File`,
  `referenceRelativePath(profileId): String`.

### Import — `AudioImport` (object)
- `importReferenceSample(context, uri, profileId): ImportResult`
  (suspend, IO) — décode, normalise, écrit le WAV. Puis l'appelant fait
  `buildReference(profileId, originalFileName, audio, storedFile)` et
  `store.updateReference(...)`.
- `ImportResult.Success(audio: ImportedAudio, storedFile: File)` /
  `Failure(error: ImportError)` — messages prêts à afficher.
- `decodePreview(context, uri, startMs, lengthMs): Result<FloatArray>` —
  PCM float mono 48 kHz normalisé, à jouer via AudioTrack (agent UI).
- `writeWavPcm16Mono(file, pcm, sampleRateHz)`.
- Limites : `TARGET_SAMPLE_RATE_HZ = 48000`,
  `RECOMMENDED_MAX_DURATION_MS = 60_000`, `HARD_MAX_DURATION_MS = 120_000`,
  `MAX_FILE_SIZE_BYTES = 50 Mo`, `NORMALIZE_PEAK = 0.7079` (−3 dBFS),
  `SILENCE_THRESHOLD_DBFS = -50`. Aucun envoi réseau (Uri local SAF only).

### Réglages — `AdvancedVoiceSettings` (data class)
- Champs : `pitchSemitones` (−12…+12, défaut 0),
  `trebleDb` / `bassDb` (−12…+12 dB, défaut 0),
  `tempoPercent` (50…200, défaut 100), `formantSemitones: Float?`
  (toujours null — non supporté), `inputGainPercent` (0…200, défaut 100),
  `outputGainPercent` (0…200, défaut 80).
- `DESCRIPTORS: List<SettingDescriptor>` — `key`, `label`, `rangeText`,
  `application` (`LIVE` / `NEXT_START` / `REQUIRES_ENGINE_SUPPORT` /
  `UNSUPPORTED`), `engineNote` : **à afficher tels quels dans l'UI**.
- `EQ_SUPPORTED_BY_ENGINE = false`, `TEMPO_SUPPORTED_BY_ENGINE = false`,
  `FORMANT_SUPPORTED = false`.
- `validate(): List<String>`, `coerced()`, `isIdentity()`,
  `enginePitchSemitones(): Int` (valeur de la clé moteur `pitch`),
  `summaryForUi(): String`.

## 6. Flux d'activation d'une voix custom (agent Audio / UI)

1. UI : `VoiceCatalog.allProfiles()` → sélecteur ; l'utilisateur choisit
   un profil custom.
2. UI : `VoiceCatalog.activationError()` → si non null, afficher l'erreur.
3. UI/Audio : écrire `VoiceCatalog.resolveEngineVoiceId(profile)` dans la
   clé moteur `selectedVoiceId` (fichier `conversion`, via `VoiceSettings.
   setVoiceId()` — agent UI) : le moteur charge l'embedding de la source.
4. Audio : appliquer `profile.settings.enginePitchSemitones()` dans la clé
   `pitch` (en direct, déjà supporté) + gains `inputGain` / `volume`.
5. Audio (quand câblé) : appliquer `trebleDb`, `bassDb`, `tempoPercent`
   via les nouveaux paramètres natifs ; tant que ce n'est pas câblé,
   l'UI affiche les descripteurs `REQUIRES_ENGINE_SUPPORT` (réglage
   enregistré, effet à venir) — jamais comme actif.

## 7. Ce qui est implémenté vs impossible

**Implémenté (ce chantier) :**
- (a) Import MP3/WAV + profil custom par transformation (voix source +
  réglages + échantillon de référence local).
- (b) Contrôles aigus / graves / vitesse : modèle + persistance +
  descripteurs honnêtes ; application moteur en attente de l'agent Audio
  (EQ natif + `set_time_ratio` RubberBand).
- (c) Doc honnête + piste PC pour un vrai embedding
  (`tools/voice-import/README.md` + `validate_embedding.py`).

**Impossible aujourd'hui (ne pas promettre) :**
- Extraire un embedding locuteur d'un MP3, sur l'appareil ou sur PC sans
  apport extérieur — aucun encodeur dans le dépôt.
- Cloner l'identité d'une voix importée.
- Décaler le formant (aucun mécanisme moteur).
- Appliquer EQ / tempo sans travail natif supplémentaire (agent Audio).

## 8. Limites exactes (UI / README)

- « Voix custom par transformation, pas un clonage d'identité vérifié. »
- Échantillon de référence : 60 s conseillées, 120 s max, 50 Mo max,
  formats décodables par l'appareil (MP3, WAV, AAC, OGG, FLAC…).
- Tout reste local : aucun envoi réseau lors de l'import.
- Le formant est affiché comme « non supporté par le moteur », jamais
  comme un curseur fonctionnel.

## 9. Branchement UI (chantier 2/4 — 09/12/2026)

L'API du package `voice` ci-dessus n'a **pas** changé. Le branchement
s'est fait côté UI, dans `ui/engine/VoiceCatalog.kt` (adaptateur) :

- `resolveVoiceCatalog()` retourne désormais `VoiceCatalogAdapter`
  (l'ancien `BuiltInVoiceCatalog` — 7 voix codées en dur, import =
  `NotSupported` — est supprimé ; plus aucune voix codée en dur côté UI).
- `VoiceCatalogAdapter.listVoices()` = `VoiceCatalog.allProfiles()` mappé
  en `VoiceEntry` (ordre : tri par nom, base + customs mélangées).
  `sourceLabel` = `VoiceProfile.honestLabel()` (« Voix d'origine » /
  « Voix custom par transformation, pas un clonage d'identité vérifié »).
- `VoiceEntry` gagne le champ `engineVoiceId` (= `resolveEngineVoiceId()`) :
  c'est lui — jamais `id` — que l'UI écrit dans la clé moteur
  `selectedVoiceId`. Pour un custom, `id` = `custom_xxx` et
  `engineVoiceId` = voix source.
- `VoiceSettings` gagne la clé UI uniquement `selectedProfileId`
  (fichier `conversion`, jamais lue par le moteur) : id du PROFIL
  sélectionné. `VoiceProfileStore.selectVoice()` et l'écran Accueil sont
  keyés par ce `profileId`, pas par `voiceId` — sinon un custom
  chargerait le profil de réglages de sa voix source.
- `importAudio()` devient `suspend` (+ paramètre `sourceVoiceId`) et
  appelle le vrai `AudioImport.importReferenceSample()` puis
  `buildReference()` + `CustomVoiceStore.saveProfile()`. La voix source
  d'un import est la voix moteur ACTUELLEMENT sélectionnée (affichée
  dans la carte d'import) ; l'id custom est `customIdFromName(nom)`,
  suffixé `_2`, `_3`… en cas de collision. Le `NotSupported` de
  l'interface UI est conservé comme cas défensif (l'adaptateur ne le
  retourne jamais) ; les erreurs d'`AudioImport` sont affichées telles
  quelles (`ImportResult.Failed`).
- Badges revérifiés le 09/12/2026 (pas de changement) : signature JNI
  `convert(engine, input, steps, voice, pre, post, preStrength,
  postStrength, pitch)` (`upstream/android/app/src/main/cpp/bridge.cpp:118-122`,
  `ConversionService.java:64-65`) — pitch seul, aucun paramètre
  aigus/graves/tempo/formant ; 0 occurrence de `set_time_ratio` et de
  `formant` dans tout l'amont. Les curseurs restent donc badge
  « Non supporté » (valeurs persistées par profil, voir `VoiceProfileStore`),
  pitch/gains « En direct ». Aucun build lancé (pas de JDK local) :
  vérification par lecture croisée uniquement.
