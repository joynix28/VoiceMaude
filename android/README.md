# VoiceMaude Android 2.0

Conversion vocale locale Beatrice 2.0, même visuel qu'en 1.1.1
(Compose Material 3), guide multi-marques (dont Xiaomi), micro virtuel
Shizuku, bouton flottant, mode Appel VoIP, choix du micro
(Standard / Comme l'enregistreur / Brut).

Nouveautés 2.0 : 15 voix intégrées au pitch calibré, packs de voix
importables/mettables à jour/supprimables, breath gate Silero,
ambiances environnementales, choix de la sortie audio, interface
français/anglais.

## Build

Prérequis : JDK 17, Gradle 9.6.1, Android SDK 36, NDK 27.0.12077973,
CMake 3.22.1, PocketFFT (branche `cpp` de mreineck/pocketfft),
`vendor/rnnoise/` (fourni dans le dépôt).

Stager d'abord les modèles (voir `../MODELS.md`), puis :

```bash
gradle :app:testDebugUnitTest :app:assembleDebug \
  -PrnnoiseRoot="$PWD/../vendor/rnnoise" \
  -PpocketfftRoot=/chemin/vers/pocketfft
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Package : `com.joynix28.voicemaude` (inchangé), version 2.0.0
(versionCode 20), ARM64, Android 8+.
