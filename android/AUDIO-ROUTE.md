# AUDIO-ROUTE — VoiceMaude : route audio / appels

> Document de conception de la route micro virtuel + mode Appel.
> Propriétaire : agent Route audio / Appels. Ne pas modifier l'UI Compose
> ni le README depuis ce document.

## 0. Limite honnête — à lire avant tout test

**L'injection dans l'uplink GSM natif est IMPOSSIBLE sans root / app
système.** Le chemin voix du modem n'est exposé par aucun `AudioSource`
routable via `AudioPolicy`, et aucun preset de capture ne l'atteint depuis
l'UID shell (2000). **Ce qui peut marcher : les apps VoIP (Discord,
WhatsApp, Meet, Telegram…) qui capturent en `VOICE_COMMUNICATION`.**
Le mode Appel ne promet rien d'autre : un appel SIM classique déclenche
une notification d'information et ne démarre aucune conversion
(`CallMode.java`, `NotificationHelper.showGsmLimitation()`).
Ne jamais présenter VoiceMaude comme un injecteur d'appel GSM.

## 1. Emplacement et langage — décision

- **Un seul emplacement :** `android/app/src/main/java/com/joynix28/voicemaude/`
  (fichiers `.java`, même dossier que la base amont).
- **Java, pas Kotlin.** Le `build.gradle` amont
  (`upstream/android/app/build.gradle`) n'applique **aucun plugin Kotlin**
  et ne dépend d'aucune coroutine : écrire en Kotlin exigerait de toucher
  au build (hors périmètre de ce chantier). Le Java compile tel quel contre
  ce build, reprend le style de l'amont, et se convertit 1:1 en Kotlin le
  jour où l'agent UI ajoute le plugin Kotlin pour Compose.
- **Moteur intact :** `engine/` et `android/app/src/main/cpp/` ne sont pas
  modifiés par ce chantier (cf. § 8 pour ce qui concerne le DSP : les
  ajouts proposés — EQ, formant, tempo — sont spécifiés, pas implémentés
  ici ; ils appartiennent à l'agent moteur / au chantier DSP).

## 2. Fichiers créés

| Fichier | Rôle | Origine |
|---|---|---|
| `VirtualMicRoute.java` | Service utilisateur Shizuku (UID shell) : politique AudioMix, injecteur PCM, capture shell | Port de `VirtualMicUserService.java`, généralisé |
| `VirtualMicControls.java` | Contrôles côté app : armement, états, pompe PCM, sélecteur de cible | Port de `VirtualMicControls.java`, généralisé |
| `ShizukuHealth.java` | Santé Shizuku : pingBinder, liaison périmée, test/réparation | Port Java de `ShizukuClient.kt` + `DaemonHealth.kt` (Androcord 1.0.7) |
| `BootReceiver.java` | `BOOT_COMPLETED` : ré-armement seul, jamais de conversion | Nouveau |
| `CallMode.java` | Mode Appel : armer avant l'appel, détection cible, démarrage auto, classification SIM/VoIP | Nouveau (+ ports `CellularCall.kt`, `awaitVoiceMode`) |
| `FloatingButtonService.java` | Bouton flottant overlay + promotion FGS (port `OverlayTrick.kt`) | Nouveau |
| `NotificationHelper.java` | Notification persistante Armer / Convertir / Arrêter, état en direct | Extrait de `VirtualMicControls.show()` amont |

La base amont n'a **pas** été trouvée dans `voicemaude/voicemaude/`
(répertoire vide au 09/12) : ces fichiers référencent les classes de la
base renommée (`ConversionService`, `VoiceMaudeAccessibilityService`,
`MainActivity`, `IVirtualMicRoute`, `BuildConfig`, `R.drawable.voracle_notification`)
qui doivent arriver avec la copie de la base (cf. § 10).

## 3. Mécanismes repris d'Androcord (fichiers/lignes)

| Mécanisme | Source Androcord | Reprise dans VoiceMaude |
|---|---|---|
| Santé Shizuku : `pingBinder()` + `checkSelfPermission()` comme source de vérité ; un `Bound` n'est fiable que tant que le binder répond | `ShizukuClient.kt` l.95-128 (`recompute`), l.130-142 (`verifyHealth`) | `ShizukuHealth.java` : `recompute()`, `verifyHealth()` |
| Détection liaison périmée : binder mort sans `onServiceDisconnected` → jeter la liaison, re-dériver l'état (bug « associé à tort » corrigé en 1.0.7) | `ShizukuClient.kt` l.99-110 | `ShizukuHealth.java` : branche `BOUND` de `recompute()` |
| Test / réautorisation : ping → permission → sonde AIDL → rebind + attente bornée 6 s, ligne FR pour l'UI | `ShizukuClient.kt` l.149-187 (`testAndRepair`), `SettingsScreen.kt` (`TransportRow`, bouton « Tester / réautoriser Shizuku ») | `ShizukuHealth.java` : `testAndRepair(RepairCallback)` (mêmes messages FR) ; l'UI appellera cette méthode |
| États composites + `isFault` (IDLE n'est pas une faute) | `DaemonHealth.kt` l.20-42 | `ShizukuHealth.Health` + `isFault()` |
| Distinguer « non installé » / « non démarré » par sonde `PackageManager` sur `moe.shizuku.privileged.api` | `ShizukuClient.kt` l.230-233 | `ShizukuHealth.isShizukuInstalled()` |
| Capture shell UID 2000 : `AudioRecord.Builder.setContext()` + identité `com.android.shell` (RECORD_AUDIO, CAPTURE_AUDIO_OUTPUT) ; sources `VOICE_UPLINK` / `VOICE_DOWNLINK` / `VOICE_CALL` | `RecorderService.kt`, `AudioRecorderJob.kt` (ctor sur main Looper, `tryCtor` l.≈120-150), `WrappedShellContext.kt` l.51-160 | `VirtualMicRoute.openShellCapture(int)` (contexte shell léger de l'amont) ; escalade `WrappedShellContext` documentée § 9 |
| Classification SIM vs VoIP par abonnement (`callStateForSubscription`), échec → on suppose SIM | `CellularCall.kt` l.45-76 | `CallMode.isSimCallActive()` — **sens inversé** : ici le test sert à ÉCARTER le GSM, pas à le cibler (Androcord ignore les VoIP, VoiceMaude ignore les SIM) |
| Attente du mode voix via `OnModeChangedListener` (API 30+), pas de polling | `CallMonitorService.kt` (`awaitVoiceMode`) | `CallMode.startWatching()` (listener + sondage 500 ms de secours) |
| Promotion FGS depuis un receiver : overlay invisible 1×1 px ~3 s avant `startForegroundService()` (Android 14+) | `OverlayTrick.kt` l.34-72, `CallStateReceiver.kt` | `FloatingButtonService.promoteBriefly()` + `canShowOverlay()` ; appelé par `CallMode` |
| Exemption batterie (Doze / freezer Samsung) via `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | `BatteryOptimizations.kt` | Non repris en code (hors fichiers possédés) — **à reprendre par l'agent UI / onboarding** : sans elle, le service foreground peut être gelé en arrière-plan sur Xiaomi (MIUI agressif) |
| Permissions runtime : RECORD_AUDIO, POST_NOTIFICATIONS, READ_PHONE_STATE, READ_CALL_LOG, READ_CONTACTS | `AppPermissions.kt` | READ_PHONE_STATE reprise par `CallMode` ; les autres sont du périmètre UI/onboarding |

## 4. Ce qui est généralisé vs amont

| Amont (Voracle) | VoiceMaude |
|---|---|
| Cible codée en dur `com.dimowner.audiorecorder` (`VirtualMicControls.java` l.25) + `<queries>` figé (`AndroidManifest.xml`) | Sélecteur dynamique : `listRecordableApps()` (apps demandant `RECORD_AUDIO`), choix persisté `targetPackage`, UID résolu via `PackageManager` ; `null` = routage global par presets |
| `arm(uid=-1)` global uniquement (`VirtualMicUserService.java` l.34) | `armForPackage(packageName, …)` + `arm(uid, …)` conservé pour l'AIDL |
| `isTargetRecording()` ne matche que l'UID cible (`VirtualMicUserService.java` l.62-86) | Matche l'UID cible **ou** n'importe quel client sur l'adresse de route en mode global |
| Presets : MIC, CAMCORDER, VOICE_RECOGNITION, VOICE_COMMUNICATION, UNPROCESSED (`VirtualMicUserService.java` l.156-165) | + tentative `VOICE_CALL` avec **repli automatique** sur le jeu amont si `registerAudioPolicy` échoue ; `isVoiceCallPresetActive()` dit ce qui est réellement enregistré |
| `openPhysicalMicrophone()` : source MIC fixe (l.89-146) | `openShellCapture(int)` : source paramétrable (MIC vérifié ; VOICE_CALL / UPLINK / DOWNLINK repris d'Androcord, à tester) |
| Notification inline dans `VirtualMicControls.show()` (l.256-289), actions Armer / Arrêter | `NotificationHelper` : mêmes canal/ID/libellés + action **Convertir** (PREPARED → conversion) + alertes Shizuku / GSM |
| Pas de santé Shizuku structurée (gardes locales l.40-60) | `ShizukuHealth` : états, liaison périmée, `testAndRepair()` (Androcord 1.0.7) |
| Pas de boot, pas de mode appel, pas de bouton flottant | `BootReceiver`, `CallMode`, `FloatingButtonService` |
| Service utilisateur version 2 | Version **3** (`VirtualMicRoute.USER_SERVICE_VERSION`) — changement incompatible (classe renommée) |

## 5. Presets de capture — statut honnête

| Preset | Statut | Preuve |
|---|---|---|
| MIC | Vérifié dans le code amont | `VirtualMicUserService.start()` l.156-165 ; `openPhysicalMicrophone()` l.89 |
| CAMCORDER | Vérifié dans le code amont | idem |
| VOICE_RECOGNITION | Vérifié dans le code amont | idem (+ `ConversionService` l.≈230 et `VoracleAccessibilityService` l.≈60 l'utilisent) |
| VOICE_COMMUNICATION | Vérifié dans le code amont | idem — **c'est le preset des appels VoIP, le cas promis** |
| UNPROCESSED | Vérifié dans le code amont | idem |
| VOICE_CALL (règle AudioMix) | **Tenté, repli auto, à tester sur Xiaomi 15** | `VirtualMicRoute.start()` : tentative avec, repli sans ; jamais affirmé comme fonctionnel |
| VOICE_CALL / VOICE_UPLINK / VOICE_DOWNLINK (capture shell directe) | **Repris d'Androcord, à tester sur Xiaomi 15** | `AudioRecorderJob.kt` + `RecorderService.kt` ; `VirtualMicRoute.openShellCapture(int)` |
| Uplink GSM natif | **Impossible sans root / app système** | Aucun preset ne l'atteint ; voir § 0 |

## 6. États et flux

```
OFF --arm()--> ARMING --onServiceConnected--> PREPARED --begin()/claimStart()--> ACTIVE
  ^                 |                              |                              |
  +---- finish() ---+---- finish() ----------------+---- finish() ----------------+
```

- **Armer** = créer la politique AudioMix + l'injecteur (pas d'audio
  injecté tant que la conversion ne tourne pas ; pré-buffer 12 paquets
  avant la première sortie, `VirtualMicRoute.write()`).
- **Convertir** = `ConversionService` (moteur VoxCore) + capture physique
  (accessibilité en amont) + envoi PCM via `VirtualMicControls.Output`.
- **Mode Appel** : `CallMode.armForCall()` avant l'appel (PREPARED) →
  `PHONE_STATE` OFFHOOK/RINGING → si SIM : notification GSM, rien d'autre
  ; sinon surveillance (`getActiveRecordingConfigurations`, 500 ms, max
  60 s, + `OnModeChangedListener`) → cible sur la route → `begin()` →
  conversion ; IDLE → arrêt seulement si le mode Appel l'avait démarrée.
- **Boot** : `BootReceiver` ré-arme (PREPARED) si la route l'était avant
  le reboot et si Shizuku est sain ; notification si permission perdue ;
  **jamais** de conversion automatique.

## 7. Fichiers/lignes amont cités

- `VirtualMicUserService.java` : `arm()` l.34, `isTargetRecording()` l.62,
  `openPhysicalMicrophone()` l.89, `start()` l.148 (presets l.156-165,
  exclusion UID propre l.≈170), `write()` l.237, `destroy()` l.356.
- `VirtualMicControls.java` : `TARGET` l.25, `shizukuReady()` l.40,
  `arm()` l.92, `claimStart()` l.179, `updateCapture()` l.202,
  `finish()` l.217, `show()` l.256, `Output` l.291.
- `ConversionService.java` : `START_VIRTUAL` / `claimStart()` (démarrage
  virtuel), boucle de lecture des préférences par bloc (`pitch`, `steps`,
  `volume`, `outputRate` — voir § 8.3 pour le détail direct/différé),
  `readTargetFile()` (embedding 256 floats `.f32`).
- `VoracleAccessibilityService.java` : capture `VOICE_RECOGNITION`
  48 kHz (à renommer `VoiceMaudeAccessibilityService` lors de la copie).
- `AndroidManifest.xml` : `<queries>` `com.dimowner.audiorecorder`,
  permissions RECORD_AUDIO / FOREGROUND_SERVICE_MICROPHONE /
  POST_NOTIFICATIONS, `ShizukuProvider`.
- `IVirtualMicRoute.aidl` : `arm` = 0, `isTargetRecording` = 1,
  `openPhysicalMicrophone` = 2, `destroy` = 16777114.

## 8. DSP vérifié — RubberBand, pitch, EQ, formant, tempo

Vérification lecture seule du 09/12/2026 dans `engine/` et
`android/app/src/main/cpp/` (amont Voracle). **Le chemin réel sur Android
est `bridge.cpp` (`Stream::process`), pas `audio_pipeline.hpp`** (ce
dernier sert au CLI/serveur ; `pitch_shift.hpp` et `audio_pipeline.hpp`
contiennent chacun une copie identique de la classe `PitchShift`).

### 8.1 RubberBand 3.3.0 — usage réel

- Exigé par `android/app/src/main/cpp/CMakeLists.txt:28` (erreur fatale
  sans `-DrubberbandRoot` vers les sources 3.3.0) et linké l.40.
- Instancié **une seule fois pour le pitch** :
  `rubberband_new(22050, 1, 0x05000001, 1., 1.)`
  (`pitch_shift.hpp:12`, `audio_pipeline.hpp:10`).
  Options `0x05000001` = `ProcessRealTime` (0x1) +
  `PitchHighConsistency` (0x04000000) + `ChannelsTogether` (0x01000000).
  **FormantPreserved (0x00200000) n'est PAS activé** : aujourd'hui les
  formants dérivent avec le pitch (effet « chipmunk » sur les gros pitchs).
- Seul `rubberband_set_pitch_scale(state, exp2(st/12))` est appelé
  (`pitch_shift.hpp` : `reset()` / `set_pitch()`).
- **Aucun appel à `rubberband_set_time_ratio` ni à
  `rubberband_set_formant_scale` dans tout `engine/` et `cpp/`**
  (recherche du 09/12 : 0 occurrence). Le tempo et le formant ne sont
  donc **pas câblés aujourd'hui** — la bibliothèque les permet, le code
  ne les utilise pas.
- Conclusion : RubberBand sert aujourd'hui **uniquement au pitch-shift
  sans changement de tempo** (ratio temps fixe à 1,0). Le « tempo sans
  changement de pitch » est la fonction miroir de la même bibliothèque
  (ratio temps ≠ 1,0, pitch scale = 1,0), **non branchée**.

### 8.2 EQ aigus / graves et formant — état des lieux

- **Aucun EQ n'existe.** `audio_coefficients.hpp` ne contient que deux
  tables fixes : `input_sos` (filtre anti-repliement / décimation 48 kHz
  → 16 kHz de l'entrée, 4 sections SOS) et `resample_fir` (FIR 6401 taps
  pour `upsample48`, 22,05 kHz → 48 kHz). `audio_dsp.hpp` ne contient
  que `InputFilter`, `Gate` et `NoiseFilter` (RNNoise). Aucun biquad
  paramétrable, aucun shelving.
- **EQ possible, à ajouter** : 2 biquads RBJ (low-shelf ~200 Hz pour les
  graves, high-shelf ~4 kHz pour les aigus), à insérer dans
  `Stream::process()` (`bridge.cpp`, après `upsample48`, avant
  `OutputResampler`), coefficients recalculés depuis les dB à chaque
  bloc avec lissage (~20 ms) pour éviter les clics. Coût CPU négligeable
  (2 biquads mono à 48 kHz). **Application : en direct** (voir § 8.3).
- **Formant possible, à ajouter** : `rubberband_set_formant_scale()`
  (API RubberBand, non appelée aujourd'hui) — un facteur < 1 abaisse les
  formants sans toucher au pitch, > 1 les relève. À exposer comme
  `PitchShift::set_formant()` + plomberie JNI, appliqué par bloc comme le
  pitch. **Application : en direct (à tester — qualité non vérifiée)**,
  car le formant est aujourd'hui en mode « shifted » ; l'alternative
  `OptionFormantPreserved` (0x00200000) exigerait de **recréer** l'état
  RubberBand, donc un redémarrage de session (voir § 8.3).
- **Tempo / vitesse possible, à ajouter avec prudence** :
  `rubberband_set_time_ratio()` existe dans la bibliothèque mais n'est
  pas appelé. Le problème n'est pas la bibliothèque, c'est le
  **pacing temps réel** : la chaîne suppose 960 échantillons en entrée →
  ~960 en sortie par bloc (pré-buffer 12 paquets, file bornée 24,
  attente 5 s au démarrage dans `VirtualMicRoute.write()`). Un tempo
  ≠ 100 % fait dériver le débit (sortie plus courte/longe que l'entrée)
  : latence qui grandit ou trous (gaps) si rien ne compense. **Il faut
  une politique de dérive** (ré-échantillonnage de compensation ou
  drop/duplicate borné) avant de le proposer en direct. **Application
  v1 : au prochain démarrage** (tempo figé à la création du `Stream`,
  test dédié), le direct restant une phase 2 après mesure de dérive.

### 8.3 Réglages par profil — en direct ou au prochain démarrage ?

Règle générale vérifiée dans `ConversionService.stream()` : la boucle lit
les `SharedPreferences` **à chaque bloc de 20 ms** (`pitch`, `steps`,
`voice`, `pre`, `post`, `preStrength`, `postStrength`, `volume`,
`inputGain`, `outputRate`) et les transmet à `convert()` ; c'est
`bridge.cpp` `Stream::process()` qui décide si le changement est
appliqué sans reset ou avec reset.

| Réglage (par profil) | Application | Justification (fichier/ligne) |
|---|---|---|
| **Pitch** (demi-tons, existant) | **En direct** | `bridge.cpp` `Stream::process()` : changement non-zéro → non-zéro = `pitch.set_pitch()` sans reset ; seul le passage 0 → non-zéro fait `pitch.reset()` (bref artefact possible au premier pas). `ConversionService` relit `pitch` à chaque bloc. |
| **Aigus dB** (nouveau) | **En direct** | À implémenter : biquad high-shelf recalculé par bloc (cf. § 8.2). Pas de reset nécessaire, lissage ~20 ms. |
| **Graves dB** (nouveau) | **En direct** | Idem, low-shelf. |
| **Formant** (nouveau, si retenu) | **En direct — à tester** | `rubberband_set_formant_scale()` par bloc, comme le pitch. Qualité non vérifiée sur voix à 22,05 kHz ; l'option `FormantPreserved` (recréation d'état) serait elle **au prochain démarrage**. |
| **Vitesse / tempo %** (nouveau) | **Au prochain démarrage** | `rubberband_set_time_ratio()` non câblé + dérive de pacing temps réel non gérée (§ 8.2). Direct = phase 2 après politique de dérive + tests. |
| **Voix / embedding** (existante) | **Au prochain démarrage** (de la session de conversion) | Pas de setter JNI : `bridge.cpp` n'expose que `open/convert/close/setOutputRate`. `voracle_set_target()` existe côté C (`engine/src/api.cpp`, `engine.hpp:67`) mais n'est pas branché en JNI ; `ConversionService.acquireEngine()` rouvre le moteur quand la voix change, moteur en cours d'utilisation = réouverture impossible en cours de session. |
| **Steps** (existant) | **En direct, avec reset** | `bridge.cpp` : changement → `voracle_configure()` + reset filtres/pitch/rééchantillonneur. S'applique au bloc suivant, bref silence/artefact possible. |
| **Pré/post (RNNoise), forces** | **En direct** | `pre.strength()/post.strength()` à chaque bloc ; bascule pre/post = reset du filtre concerné seulement. |
| **Volume / gain d'entrée** | **En direct** | Appliqués par bloc côté Java (`ConversionService.stream()`). |
| **Fréquence de sortie** | **En direct** | `setOutputRate()` JNI + remplacement du `AudioTrack` (déjà implémenté). |

> ### NOTE À L'AGENT UI — À AFFICHER TELLE QUELLE
>
> **En direct** (l'utilisatrice entend le changement sans rien
> redémarrer) : **pitch, aigus (dB), graves (dB), formant** (formant =
> à tester, qualité non garantie)**, steps** (bref silence possible)**,
> pré/post, volume.**
>
> **Au prochain démarrage** (le changement ne s'applique qu'à la
> prochaine session de conversion — arrêter puis relancer l'écoute) :
> **voix (embedding), vitesse / tempo %.**
>
> Libellés recommandés dans l'UI : un badge « En direct » sur pitch /
> aigus / graves / formant, et « Au prochain démarrage » sur voix et
> tempo. Ne jamais afficher « en direct » pour la voix ou le tempo.

## 9. Voix custom par import MP3 — position honnête

Vérifié le 09/12/2026 :

- Le moteur MeanVC2 consomme un **embedding locuteur précalculé de 256
  floats** (`.f32`) : `ConversionService.readTargetFile()` lit
  `voices/<id>.f32` ; `Converter::set_target()` (`converter.hpp:46`)
  le passe à `gtm.onnx` pour construire `k_mem`/`v_mem`.
- Les 7 voix du catalogue (`catalog/voices.json` : skye, sebastien, axel,
  harper, quinn, justus, solara) ont leur embedding **précalculé hors
  appareil** et livré en asset (`PublicAssets.prepare()` extrait
  l'embedding depuis `voices.json`).
- **Aucun extracteur d'embedding on-device n'existe dans le repo** :
  les modèles livrés sont `asr, dit, fbank, gtm, vocos`
  (`catalog/voices.json`) — aucun modèle encodeur locuteur ; aucune
  occurrence de « speaker encoder » / extraction dans `engine/`,
  `cpp/`, et `voice-factory/` est **vide** (`.gitkeep` seul).
- **Conclusion : sans embedding MeanVC2 extractible on-device, la seule
  voie honnête pour une « voix custom » issue d'un MP3 est la
  transformation paramétrique d'une voix source choisie** (l'une des 7
  embeddings) : pitch + formant + EQ aigus/graves (+ tempo au prochain
  démarrage) appliqués par la chaîne DSP du § 8. **Ce n'est pas du
  clonage** et ne doit jamais être présenté comme tel : le timbre de
  base reste celui de la voix source, on ne fait que le déplacer
  (hauteur, formants, couleur).
- **Répartition des responsabilités** : l'agent Voix custom dédié est
  propriétaire de l'import MP3, du décodage PCM et du catalogue
  (référence audio + voix source choisie + paramètres) ; l'agent Route
  audio / Appels (ce chantier) reste propriétaire de **l'application
  DSP** : c'est la chaîne du § 8.3 qui applique les paramètres du
  profil custom au moment de la conversion, avec les règles
  direct/différé du tableau.

## 10. Intégration requise (hors périmètre de ce chantier)

À faire par l'agent d'intégration / copie de la base (ne pas modifier
`upstream/`) :

1. **Copier la base** `upstream/android/` → `voicemaude/android/` et
   renommer le package `com.fox3000foxy.voracle` →
   `com.joynix28.voicemaude` (classes, `AndroidManifest.xml`,
   `MainActivity`, `ConversionService`,
   `VoracleAccessibilityService` → `VoiceMaudeAccessibilityService`,
   `BuildConfig.APPLICATION_ID`).
2. **AIDL** : déplacer `IVirtualMicRoute.aidl` dans le nouveau package ;
   ajouter `getVersion()` (index 3) pour la détection `STALE`
   (`ShizukuHealth`) et, si besoin, `getRouteAddress()` /
   `openShellCapture(int)` (index 4-5) pour `CallMode` /
   `VirtualMicControls` (aujourd'hui ces méthodes ne sont appelables
   que dans le processus du service).
3. **Manifeste** : permissions `READ_PHONE_STATE`,
   `SYSTEM_ALERT_WINDOW`, `RECEIVE_BOOT_COMPLETED` ; receivers
   `BootReceiver` (BOOT_COMPLETED) et `CallMode`
   (`PHONE_STATE_CHANGED`) ; services `VirtualMicRoute` (via Shizuku,
   pas de déclaration classique), `FloatingButtonService`,
   `ConversionService` (existant) ; `<queries>` :
   `moe.shizuku.privileged.api` (santé Shizuku) + requête large pour
   `listRecordableApps()` (sinon Android 11+ filtre la liste ;
   `QUERY_ALL_PACKAGES` à éviter sur le Play Store — distribution
   sideload/GitHub ici) ; remplacer le `<queries>`
   `com.dimowner.audiorecorder`.
4. **Batterie** : demander l'exemption Doze
   (`BatteryOptimizations.kt` d'Androcord) dans l'onboarding — critique
   sur Xiaomi/MIUI, sinon le service est gelé en arrière-plan.
5. **Drawables** : `R.drawable.voracle_notification` est repris tel quel
   (nom amont) ; renommer en `voicemaude_notification` si l'agent
   ressources le fait, et mettre à jour les 2 références
   (`NotificationHelper`, `FloatingButtonService`).
6. **Kotlin** : si l'agent UI ajoute le plugin Kotlin, ces fichiers Java
   restent valides tels quels (interop totale).

## 11. Escalades documentées (si un test échoue)

- `AudioRecord` VOICE_CALL/VOICE_UPLINK `STATE_UNINITIALIZED` en UID
  shell → reprendre `WrappedShellContext` d'Androcord
  (`WrappedShellContext.kt` l.51-160 : patch `ActivityThread`
  `mSystemThread=true`, `mInitialApplication`, `AppBindData.appInfo`,
  `AttributionSource` avec package) + `HiddenApiBootstrap.kt`
  (exemptions hidden API) ; la construction de l'`AudioRecord` doit
  alors se faire sur le main Looper (`AudioRecorderJob.kt`).
- `registerAudioPolicy` refuse le preset VOICE_CALL → le repli
  automatique couvre déjà ce cas ; vérifier le log
  `VoiceMaudeRoute … WITH VOICE_CALL preset` vs `(fallback, no VOICE_CALL)`.
- `getActiveRecordingConfigurations()` vide sur Xiaomi → MIUI peut
  filtrer ; tester avec la cible en `VOICE_COMMUNICATION` (WhatsApp /
  Discord) et vérifier le log `Recording UID=… source=… device=…`.

## 12. Tests à faire sur le Xiaomi 15 de Joy

Pré-requis : Shizuku démarré (débogage sans fil), VoiceMaude installée,
permission micro + notifications accordées, service d'accessibilité
VoiceMaude activé, exemption batterie accordée. Logs :
`adb logcat -s VoiceMaudeRoute:V Voracle:V VoracleA11y:V VoiceMaudeBoot:V VoiceMaudeCall:V VoiceMaudeFloat:V`
(ne jamais coller de numéro de téléphone dans les logs).

| # | Test | Quoi observer | Logs attendus |
|---|---|---|---|
| T1 | Réglages → « Tester / réautoriser Shizuku » (Shizuku OK) | Message « Shizuku OK : permission accordée et service joignable. » | `Shizuku health … → BOUND`, `onServiceConnected route v=3` |
| T2 | Couper le débogage sans fil (Shizuku meurt), rouvrir Réglages | L'état ne doit **plus** afficher « associé » ; `testAndRepair` doit proposer de redémarrer Shizuku | `Bound but binder dead — dropping stale binding` |
| T3 | Armer (sans cible = global) | Notification « Prêt · Toutes les apps — convertir ? », bouton Convertir | `Virtual injector started uid=-1 address=…`, `WITH VOICE_CALL preset` **ou** `(fallback, no VOICE_CALL)` (noter lequel) |
| T4 | Choisir WhatsApp comme cible, armer, lancer un appel vocal WhatsApp, parler | La voix convertie doit être entendue par l'interlocuteur ; **pas de promesse GSM** | `Target <uid> on virtual input; silenced …`, `PCM consumer … nonzero=…`, `PCM pipe forwarded=…` |
| T5 | Appel GSM classique, route armée | Notification « Appel GSM détecté » ; **aucune** conversion ne démarre ; la voix de Joy reste normale pour l'interlocuteur | `SIM call active — GSM uplink cannot be injected, skipping` |
| T6 | Mode Appel : armer avant un appel WhatsApp (démarrage auto activé) | La conversion démarre seule quand WhatsApp commence à capturer ; s'arrête à la fin de l'appel | `No SIM call — watching…`, `Target recording on virtual input — starting conversion` |
| T7 | Redémarrage du téléphone, route armée avant | Au boot : route ré-armée (PREPARED), **pas** de conversion ; notification si Shizuku perdu | `BOOT_COMPLETED wasArmed=true`, `Re-arming virtual microphone after boot` |
| T8 | Bouton flottant : toucher pour armer/couper, déplacer le bouton | Le bouton suit l'état (VOIX OFF / PRÊTE / ON) et survit aux changements d'app | `VoiceMaudeFloat` (pas d'erreur `addView`) |
| T9 | Pitch en direct : changer le pitch pendant une conversion | La hauteur change sans couper la session (bref artefact toléré au passage 0 → ±N) | `Pitch shift N st` (log `Voracle`) |
| T10 | Capture shell `VOICE_COMMUNICATION` (si exposée) | Si `STATE_UNINITIALIZED` : noter l'erreur exacte pour l'escalade `WrappedShellContext` (§ 11) | `Shell capture source=7 …` ou `Shell capture init failed source=7` |
| T11 | Cible désinstallée après choix | L'armement retombe en routage global sans planter | `Target package gone: …` |
| T12 | DSP (quand implémenté) : aigus/graves/formant en direct, tempo au prochain démarrage | Vérifier les badges UI (§ 8.3) : le tempo ne change rien en cours de session, tout le reste oui | — |

## 13. Ce qui n'est PAS vérifié ici (frontière de preuve)

- Aucun build, aucune exécution : code écrit, non compilé (consigne du
  chantier). La compilation attend la copie de la base (§ 10).
- Aucun test sur appareil : tous les comportements « à tester » ci-dessus
  restent ouverts jusqu'au retour de Joy sur son Xiaomi 15.
- La qualité perçue du pitch/formant/EQ/tempo n'est pas évaluable sans
  écoute réelle ; les statuts du § 8 disent ce que le code permet, pas
  ce que l'oreille validera.
