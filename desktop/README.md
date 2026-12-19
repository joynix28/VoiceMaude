# VoiceMaude Desktop 2.0 — Windows, Linux, macOS

Même moteur Beatrice 2.0 et même identité visuelle que VoiceMaude
Android : 15 voix intégrées au pitch calibré, packs de voix
importables/mettables à jour/supprimables, pitch, RNNoise, breath
gate, ambiances, choix du micro et de la sortie, interface en
16 langues.

## Installation

Télécharge le paquet de ton système dans les Releases, décompresse-le
et garde les dossiers `models/` et `environmental/` **à côté** de
l'application (sous macOS : à côté du bundle `VoiceMaude.app`, dans le
même dossier).

- **Windows** x64 (AVX2 ou SSE2) et ARM64 : lance
  `voicemaude-desktop.exe`. Installe le runtime Microsoft Visual C++
  si Windows le demande.
- **Linux** x64 (AVX2 ou SSE2) et ARM64 : lance
  `./voicemaude-desktop`. Dépendances Debian/Ubuntu :
  `qt6-base` (bibliothèques), `libpulse0`, `libsamplerate0`,
  `pulseaudio-utils` (pour lister les périphériques).
- **macOS** Intel et Apple Silicon : application **non notarisée**.
  Premier lancement : clic droit sur `VoiceMaude.app` → **Ouvrir**,
  puis confirme. Autorise l'accès au micro quand macOS le demande.

AVX2 : processeurs x64 depuis ~2013. SSE2 : très vieux processeurs.

## Limite importante : pas de micro virtuel système

L'application convertit ton micro et joue le résultat sur la sortie
choisie. Elle ne crée **pas** de micro virtuel système : pour envoyer
la voix convertie dans Discord, OBS ou un jeu, installe un câble audio
virtuel tiers et choisis-le comme sortie dans VoiceMaude, puis comme
micro dans l'autre application :

- Windows : VB-Cable (ou équivalent)
- macOS : BlackHole (ou équivalent)
- Linux : module loopback PulseAudio/PipeWire (`pactl load-module
  module-loopback` ou un sink virtuel)

Sur Android, le micro virtuel Shizuku fait ce travail sans câble.

## Build

Prérequis : CMake, Qt 6 (Widgets, Multimedia sous Windows/macOS,
LinguistTools), zlib, PocketFFT (branche `cpp`), libsamplerate,
PulseAudio sous Linux. Modèles stagés comme en CI (voir `../MODELS.md`).

```bash
cmake -S desktop -B build -DCMAKE_BUILD_TYPE=Release \
  -DVOICEMAUDE_SIMD=avx2 -DPOCKETFFT_ROOT=/chemin/vers/pocketfft
cmake --build build --parallel
```

Tests : `locale-test`, `breath-gate-test`, `voice-packs-test`,
`beatrice-lifecycle-test` (voir `.github/workflows/desktop.yml`).
