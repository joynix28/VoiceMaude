# NOTES-UI.md — Agent Android UI VoiceMaude

Date : 09/12/2026. Tout en français. Aucun build lancé (consigne), aucune
exécution de script du repo cloné. Preuve : relecture statique uniquement.

## 0. Point de départ constaté (important)

La copie de travail `~/workspace/voicemaude/voicemaude/` était **vide** à
l'arrivée (aucun fichier, pas de squelette Gradle, pas de sources Java).
L'agent UI a donc créé **uniquement** ses fichiers propres (liste §1). Il
manque, hors périmètre UI, le squelette projet à copier depuis
`~/workspace/voicemaude/upstream/android/` : `settings.gradle`,
`gradle.properties`, wrapper Gradle, `app/src/main/cpp/`, `app/src/main/aidl/`,
`app/src/main/assets/`, `app/src/main/res/drawable/` + `res/xml/`, et les
sources Java du moteur **re-packagées** en `com.joynix28.voicemaude`
(voir §2). Sans ce squelette, le premier build ne peut pas être lancé.

## 1. Fichiers créés / modifiés (agent UI uniquement)

### Code Kotlin Compose — `android/app/src/main/kotlin/com/joynix28/voicemaude/ui/`
| Fichier | Rôle |
|---|---|
| `MainActivity.kt` (package `com.joynix28.voicemaude`) | Activity : splash, edge-to-edge, précharge VoxCore, `onRequestPermissionsResult` → adaptateur, `onStart` → notification de contrôle. Remplace `MainActivity.java`. |
| `theme/Theme.kt` | `VoiceMaudeTheme` : Material You dynamique sur S+, palettes de repli clair/sombre, `MaterialExpressiveTheme` + `MotionScheme.expressive()`. |
| `theme/Color.kt` | `SeedColors` clair/sombre (seed sarcelle amont #00D4B3 ; sombre = fond amont rgb(11,15,20)). |
| `theme/Shapes.kt` | Rôles canoniques M3 (4/8/12/16/28 dp). |
| `theme/Type.kt` | Échelle typographique de base (15 styles, `FontFamily.Default`). |
| `engine/VoiceModels.kt` | `EngineSnapshot`, `VirtualMicState`, `ShizukuState`, `InputDevice`, `OUTPUT_RATES_HZ`, `formatOutputRate`. |
| `engine/VoiceSettings.kt` | `VoiceSettings` : SharedPreferences `"conversion"`, clés amont exactes (§3), `StateFlow<SettingsSnapshot>`. |
| `engine/VoiceEngine.kt` | Interface UI ↔ moteur + `CustomParam` (TREBLE/BASS/TEMPO/FORMANT) + `supportedCustomParams()`. |
| `engine/EngineAdapter.kt` (package `com.joynix28.voicemaude`) | Implémentation contre les statiques Java (mêmes séquences que `MainActivity.java` : codes 1/2, attente 8 s, `connectShizuku`, deep links). |
| `engine/VoiceCatalog.kt` | **Sélecteur extensible** : `VoiceEntry`, `VoiceCatalogProvider`, `ImportResult`, `VoiceCatalogAdapter` (vrai catalogue : 7 voix + customs), `resolveVoiceCatalog()`. Contrat pour l'agent Voix custom (§4). |
| `engine/VoiceProfileStore.kt` | **Profils par voix** : fichier `"voicemaude_voice_profiles"`, miroir des paramètres moteur vers les clés globales (§5). |
| `nav/VoiceMaudeApp.kt` | Onboarding gate + `NavHost` (Accueil/Voix/Réglages/Guide) + `NavigationBar` + sondage moteur 100 ms + application du profil à chaque changement de voix. |
| `components/VoiceComponents.kt` | `ApplyMode` (badge En direct / Au prochain démarrage / Non supporté), `SettingSlider`, `SettingSwitch`, `SectionTitle`, `StepCard`. |
| `components/Waveform.kt` | Waveform entrée/sortie (auto-gain visuel par voie, comme `WaveformView` amont). |
| `home/HomeScreen.kt` | Héros (état, waveform, monitoring, pitch stepper), voix actuelle, gains, RNNoise, micro physique, boutons Armer/Convertir/Arrêter/Configurer. |
| `voices/VoicesScreen.kt` | Liste des voix (catalogue), import MP3/WAV + avertissement, section « Réglages custom ». |
| `settings/SettingsScreen.kt` | Fréquence de sortie, étapes ODE, buffer (31+), monitoring, notice, raccourcis système, à propos. |
| `guide/GuideScreen.kt` | Guide multi-marques (Samsung, Xiaomi, Pixel, OnePlus, Oppo) + cartes Shizuku / Paramètres restreints / accessibilité / batterie / overlay. |
| `onboarding/OnboardingScreen.kt` | Onboarding guidé avec vérifications en direct (re-lecture à chaque RESUMED). |

### Ressources — `android/app/src/main/res/`
| Fichier | Rôle |
|---|---|
| `values/strings.xml` | Toutes les chaînes FR (UI, guide, onboarding, réglages custom, import). |
| `values/themes.xml` | `Theme.VoiceMaude` + `Theme.VoiceMaude.Splash` (`postSplashScreenTheme`). |
| `values/colors.xml` / `values-night/colors.xml` | Fond de fenêtre clair/sombre (sombre = #0B0F14 amont). |

### Build / manifest
| Fichier | Rôle |
|---|---|
| `android/app/build.gradle.kts` | Module Kotlin + Compose, BOM alignée Androcord (§6), `applicationId com.joynix28.voicemaude`, `versionName 1.0.0-voicemaude`, `versionCode 1`, `compileSdk 35`, `minSdk 26`, Shizuku 13.1.5, `externalNativeBuild`/CMake repris de l'amont. |
| `android/app/src/main/AndroidManifest.xml` | Base amont + ajouts UI (§7) + en-tête de coordination. |
| `android/MANIFEST-NOTES.md` | Journal des ajouts UI au manifest + marche à suivre en cas de conflit. |

## 2. Re-packaging moteur (à faire par l'agent qui copie les sources)

- Les classes Java amont (`ConversionService`, `VirtualMicControls`,
  `VoracleAccessibilityService`, `VirtualMicUserService`, `PublicAssets`,
  `RouteProbeOutput`) doivent passer du package `com.fox3000foxy.voracle` à
  `com.joynix28.voicemaude` (namespace du module). `MainActivity.java` ne doit
  **pas** être copié (remplacé par `MainActivity.kt`).
- `EngineAdapter.kt` et `MainActivity.kt` déclarent volontairement le package
  `com.joynix28.voicemaude` tout en vivant sous `ui/` : les membres du moteur
  sont package-private Java, seul ce package y a accès. Ne pas les déplacer
  sans adapter ces deux fichiers.
- Drawables amont conservés sous leur nom (`voracle_launcher`,
  `voracle_notification`, `voracle_settings`, `voracle_speaker_on/off`) :
  ils existent dans `upstream/.../res/drawable` et doivent être copiés avec
  le reste de `res/`. Renommage cosmétique en `voicemaude_*` = suivi séparé.
- `VoracleAccessibilityService.available()` est utilisé par l'adaptateur
  (existe dans l'amont, utilisé par `ConversionService`/`VirtualMicControls`).

## 3. Clés SharedPreferences conservées (fichier `"conversion"`)

`selectedVoiceId`, `pitch`, `inputGain`, `volume`, `pre`, `preStrength`,
`post`, `postStrength`, `steps`, `buffer`, `outputRateHz` (+ lecture de
compatibilité `outputRateKhz`), `monitor`, `virtualNotice`, `inputDeviceId`,
`voice`. Défauts = amont (`skye`, 0, 100, 80, pre=false/100, post=true/70,
2, 350, 48000). Clés nouvelles, UI uniquement : `onboardingDone` et
`selectedProfileId` (id du PROFIL sélectionné, §4-§5).
Profils par voix : fichier séparé `"voicemaude_voice_profiles"` (§5).

## 4. Contrat pour l'agent Voix custom — LIVRÉ ET BRANCHÉ (09/12/2026, chantier 2/4)

`android/VOICES-CUSTOM.md` et le package `com.joynix28.voicemaude.voice`
existent désormais (agent Voix custom). L'API livrée diffère du contrat
initial sur trois points, d'où l'adaptateur `VoiceCatalogAdapter`
(`ui/engine/VoiceCatalog.kt`) au lieu d'une implémentation directe :

1. `com.joynix28.voicemaude.voice.VoiceCatalog` est un `object` avec
   `allProfiles(context, store): List<VoiceProfile>` et
   `resolveEngineVoiceId(profile): String` — il n'implémente PAS
   `VoiceCatalogProvider` et ne connaît pas `VoiceEntry`.
2. L'import réel est `AudioImport.importReferenceSample(context, uri, profileId)`
   (`suspend`, retourne `voice.ImportResult.Success/Failure`) — pas
   `importAudio(context, uri, displayName)`.
3. Les ids custom sont préfixés `"custom_"` (ex. `"custom:nom-fichier"`
   initialement envisagé → `"custom_nom_fichier"` réel, voir
   `VoiceProfile.customIdFromName()`), et le profil custom exige une
   **voix source** (une des 7) : l'import UI utilise la voix moteur
   actuellement sélectionnée, affichée dans la carte d'import.

Ce que fait l'adaptateur : `listVoices()` = `allProfiles()` mappé en
`VoiceEntry` (+ champ nouveau `engineVoiceId` = id SOURCE pour un custom) ;
`importAudio()` (désormais `suspend`, + `sourceVoiceId`) = import réel +
`buildReference()` + `saveProfile()`. `resolveVoiceCatalog()` retourne
`VoiceCatalogAdapter` ; `BuiltInVoiceCatalog` est supprimé. La mention
honnête reste affichée telle quelle : « Voix custom par transformation,
pas un clonage d'identité vérifié. »
Point ouvert : à la suppression d'une voix custom (pas encore d'UI de
suppression), appeler `VoiceProfileStore.removeProfile(voiceId)` pour
purger son profil de réglages.

## 5. Réglages custom par profil de voix

`VoiceProfileStore` (`"voicemaude_voice_profiles"`, clés `"<voiceId>.<param>"`) :
- Profil : pitch, inputGain, volume, pre/preStrength, post/postStrength,
  steps (moteur, recopiés dans les clés globales à chaque sélection et à
  chaque modification) + treble, bass, tempo, formant (profil seul).
- **Depuis le 09/12/2026 (chantier 2/4)** : le profil est keyé par l'id du
  PROFIL (`VoiceSettings.selectedProfileId`, clé UI uniquement, `"custom_xxx"`
  pour un custom), pas par la clé moteur `selectedVoiceId` qui, elle, reçoit
  l'id de la voix SOURCE (`VoiceEntry.engineVoiceId`). `selectVoice(voiceId, settings)`
  est appelé par `VoiceMaudeApp` à chaque changement de `profileId` ; les écrans
  Accueil/Voix/Réglages écrivent via le store. Sans cette distinction, un custom
  chargerait le profil de réglages de sa voix source.
- Plages custom définies par l'UI (à confirmer par l'agent Audio) :
  aigus/graves -100..+100 % (pas 5, défaut 0) ; tempo 50..150 % (pas 5,
  défaut 100) ; formant -12..+12 st (pas 1, défaut 0).

## 6. Table de vivacité des paramètres (badges UI)

Vérifié dans `ConversionService.stream()` (lecture par bloc de 20 ms) :
| Paramètre | Badge UI | Preuve |
|---|---|---|
| pitch, inputGain, volume, pre/post + strengths, steps | En direct | lus à chaque bloc |
| Fréquence de sortie | En direct | changement live dans `stream()` |
| Buffer audio | Au prochain démarrage | lu à la création de l'`AudioTrack` |
| Aigus, graves, tempo, formant | **Non supporté** | signature native `convert(engine, input, steps, voice, pre, post, preStrength, postStrength, pitch)` sans ces paramètres |

Revérifié le 09/12/2026 (chantier 2/4) : `bridge.cpp:118-122` +
`ConversionService.java:64-65` confirment la signature (pitch seul) ;
0 occurrence de `set_time_ratio` et de `formant` dans tout l'amont.
Badges inchangés.

## 7. Ce que l'agent Audio doit brancher

- `VoiceEngine.supportedCustomParams(): Set<CustomParam>` — `EngineAdapter`
  retourne `emptySet()` (amont). Quand un paramètre est branché côté moteur,
  l'ajouter ici : l'UI active alors son curseur (badge « Au prochain
  démarrage » par prudence, sauf confirmation explicite « en direct »).
- Confirmer (ou corriger) : plages et unités des paramètres custom (aigus/
  graves en %, tempo en %, formant en demi-tons), et s'ils s'appliquent en
  direct ou au prochain démarrage.
- Confirmer l'extraction d'embedding on-device (ou son absence) pour l'import
  MP3/WAV — en lien avec l'agent Voix custom (§4).

## 8. Manifest — ajouts UI justifiés

`RECEIVE_BOOT_COMPLETED` (notification de contrôle après reboot),
`SYSTEM_ALERT_WINDOW` (bouton flottant), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
(exemption batterie), `uses-feature microphone required=true`,
`MainActivity` → `.MainActivity` + `singleTop`, `label="VoiceMaude"`,
thème splash. Conservés : `RECORD_AUDIO`, `FOREGROUND_SERVICE[_MICROPHONE]`,
`POST_NOTIFICATIONS`, `WAKE_LOCK`, `queries` Audio Recorder, provider
Shizuku, service accessibilité + `BIND_ACCESSIBILITY_SERVICE`, receiver,
`ConversionService` (`microphone`).

## 9. Versions (sources vérifiées dans les fichiers, non inventées)

- Compose/BOM/material3/navigation/activity/lifecycle/splashscreen/coroutines/
  kotlin/shizuku : reprises de `androcord-repo/gradle/libs.versions.toml`
  (lu le 09/12/2026) : BOM `2026.06.01`, material3 `1.5.0-alpha14`,
  material-icons `1.7.8`, navigation-compose `2.9.8`, activity-compose
  `1.13.0`, core-ktx `1.19.0`, lifecycle `2.11.0`, splashscreen `1.2.0`,
  coroutines `1.11.0`, kotlin `2.3.21`, shizuku `13.1.5`.
- **Incertain, à vérifier au premier build** :
  - AGP conservé à `8.7.3` (amont, prouvé avec compileSdk 35 + CMake) au lieu
    du `9.4.1` d'Androcord ; Kotlin `2.3.21` + AGP 8.7.3 et BOM 2026.06.01 +
    compileSdk 35 / minSdk 26 n'ont pas été éprouvés ensemble (pas de build
    lancé). Si la résolution échoue, piste : aligner AGP sur Androcord
    (9.4.1) et vérifier l'exigence de compileSdk qui va avec.
  - `MaterialExpressiveTheme` / `MotionScheme.expressive()` publics en
    material3 `1.5.0-alpha14` : affirmé par le commentaire du catalogue
    Androcord, non vérifié par build. Repli documenté dans `Theme.kt` :
    remplacer par `MaterialTheme` et retirer `motionScheme`.
  - `dynamic*ColorScheme` appelées uniquement sur S+ (garde `SDK_INT` explicite).
  - `FilterChip`, `ExposedDropdownMenuBox` + `MenuAnchorType.PrimaryNotEditable`,
    `NavigationBar`, `AlertDialog`, `GetContent("audio/*")` : API stables
    Material3 / Activity Result, utilisées comme dans Androcord.

## 10. À vérifier sur le Xiaomi 15 (Joy, ROM EEA EUXM)

- Ouverture de l'appli (premier lancement : splash + onboarding).
- Onboarding : Shizuku détecté / démarré / autorisé ; service
  d'accessibilité activable après l'étape « Paramètres restreints ».
- **Libellé exact « Paramètres restreints » sur HyperOS** : le guide écrit
  « Paramètres → Applis → VoiceMaude → autoriser « Paramètres restreints »
  (menu ⋮ en haut à droite sur certaines versions) ». La position exacte du
  contrôle varie selon les versions MIUI/HyperOS — à confirmer sur l'appareil
  et corriger les chaînes `guide_restricted_*` / `onboarding_step_restricted*`
  en conséquence.
- Chemins batterie Xiaomi (« Sans restriction » + démarrage automatique) :
  libellés à confirmer sur HyperOS.
- Waveform entrée/sortie animée pendant une conversion ; compteurs et états
  en direct ; boutons Armer/Convertir/Arrêter.
- Sélecteur de voix : les 7 voix listées + les customs importés ; changement
  de voix → profil rechargé (pitch/gains propres à chaque voix conservés).
- Import MP3/WAV : import réel (profil custom par transformation, voix source
  = voix active, échantillon de référence stocké localement) ; le dialogue
  « Import indisponible pour le moment » ne sert plus que de repli défensif.
- Thème clair/sombre + Material You (fond d'écran) sur HyperOS.

## 11. Limites de preuve (honnêtes)

- Aucun build Gradle lancé (consigne explicite) : ni compilation, ni
  signature, ni lancement sur appareil. Le code est relu statiquement, pas
  prouvé.
- `MainActivity.java` amont n'a pas été exécuté ; la reprise de sa logique
  dans `EngineAdapter` est une transcription lue ligne à ligne, pas un test.
- Le premier build tranchera : résolution des versions (§9), re-packaging
  moteur (§2), squelette projet manquant (§0).
