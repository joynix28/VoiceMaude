# Modèles VoiceMaude 2.0 — Beatrice 2.0

Depuis la 2.0, le moteur est **Beatrice 2.0** (natif, local), repris de
[Voracle 2.4.6](https://github.com/fox3000foxy/Voracle) par Foxy
(Apache-2.0). L'ancien moteur MeanVC2 + Vocos et ses modèles ONNX
(~184 Mo) ont été retirés.

## Voix intégrées

- **15 voix** du pack Flamingo officiel, pitch par défaut calibré par
  voix : Skye, Sébastien, Axel, Harper, Quinn, Justus, Solara, Lina,
  Maelle, Malo, Noe, Siwis, Tom, Tristan, Zoe.
- Catalogue : `android/app/src/main/assets/voice-catalog.json`.
- Poids : 18 fichiers `.weights` (~60 Mo) dans
  `android/app/src/main/assets/beatrice-native/`, **non versionnés**
  (seul `manifest.json` avec leurs SHA-256 est dans le dépôt).

## D'où viennent les poids au build

La CI (et le build local) télécharge le pack officiel épinglé :

- URL : `https://github.com/fox3000foxy/Voracle/releases/download/models-beatrice-native-v1/Official-Flamingo-Runtime-Pack.zip`
- SHA-256 : `a9e1f1ad0d7087c91b48b53c492871a905db9b04de6fa266b7f5bf6857c77b0f`
- Stage : `python3 tools/official-flamingo-pack.py stage --zip <pack.zip>
  --catalog-out android/app/src/main/assets/voice-catalog.json
  --models-dir android/app/src/main/assets/beatrice-native --manifest`

Au premier lancement, l'app extrait les poids des assets vers son
dossier privé en vérifiant chaque SHA-256 du manifeste.

## Packs de voix importables

Un pack Beatrice v2 (ZIP) s'importe dans l'app (écran Voix) ou sur
desktop, se met à jour en le réimportant, et se supprime sans toucher
aux voix intégrées. Format et création : `docs/voice-packs.md` et
`docs/create-voice-pack.md`. Les packs Voracle sont compatibles.

## Anciennes voix 1.x

- Siwis et Tom existent dans le pack Beatrice intégré.
- Jessica et Pierre (voix Piper MeanVC2) et les profils custom par
  transformation MP3/WAV n'existent plus : la sélection retombe sur
  Skye à la première ouverture de la 2.0. Pour recréer une voix, il
  faut un pack Beatrice v2 (voir `docs/create-voice-pack.md`).

## Licences

Code Voracle : Apache-2.0 (voir `NOTICE`). Beatrice, port Kotlin
IchiGirl (MIT, `android/third-party/beatrice-kotlin-MIT.txt`), RNNoise,
Silero VAD (MIT), Opus/Ogg : chaque composant garde sa licence. Les
poids de voix gardent leurs propres conditions : ne redistribue que
les voix dont tu as les droits.
