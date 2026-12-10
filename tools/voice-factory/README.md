# Voice factory — embeddings Piper pour MeanVC2

Ce dossier outille la création de **vraies voix** pour VoiceMaude/Voracle :
une voix Piper est synthétisée, puis passée dans l'encodeur locuteur
officiel MeanVC2 pour produire un embedding de 256 float32.

**On n'interpole pas deux embeddings.** Fox a raison : une moyenne
linéaire de vecteurs locuteur peut produire un point qui ne correspond à
aucun locuteur réel, et dégrader le rendu. Les six anciennes variantes
`malo`, `noe`, `tristan`, `lina`, `maelle`, `zoe` sont donc désormais
marquées `hidden` dans `catalog/voices.json` : elles ne sont plus
proposées dans le sélecteur, mais restent chargeables pour ne pas casser
un profil déjà sélectionné.

## Voix actuellement générées

| Voix | Sexe | Source Piper | Modèle | Licence |
|---|---|---|---|---|
| Siwis | F | rhasspy/piper-voices | `fr_FR-siwis-medium` | MIT |
| Tom | H | rhasspy/piper-voices | `fr_FR-tom-medium` | MIT |
| Jessica | F | rhasspy/piper-voices | `fr_FR-upmc-medium`, speaker 0 | MIT |
| Pierre | H | rhasspy/piper-voices | `fr_FR-upmc-medium`, speaker 1 | MIT |

Embeddings dans `catalog/voices/*.f32` et
`android/app/src/main/assets/voices/*.f32`.

## Script

```bash
python3 -m pip install piper-tts onnxruntime numpy

python3 tools/voice-factory/piper_embed.py \
  --piper-bin ~/.local/bin/piper \
  --piper-model /models/fr_FR-siwis-medium.onnx \
  --piper-config /models/fr_FR-siwis-medium.onnx.json \
  --speaker-encoder /models/speaker.int8.onnx \
  --check-gtm /models/gtm.onnx \
  --out android/app/src/main/assets/voices/siwis.f32 \
  --text "Bonjour, je teste une voix française claire et naturelle."
```

Le script :
1. synthétise un échantillon avec Piper ;
2. ré-échantillonne à 16 kHz mono ;
3. exécute l'encodeur WavLM-Large + ECAPA-TDNN (export
   `kiarina/MeanVC2-ONNX/speaker/speaker.int8.onnx`) ;
4. écrit le `.f32` + SHA-256 et vérifie éventuellement `gtm.onnx`.

Il n'y a **pas de script d'entraînement Piper** ici : on utilise des voix
Piper déjà entraînées. Pour entraîner une nouvelle voix Piper, il faut le
pipeline Piper (dataset + `piper_train`), hors périmètre de ce dépôt.

## Ajouter la voix au catalogue

Ajouter une entrée dans `catalog/voices.json` et
`android/app/src/main/assets/voices.json` avec :

```json
{
  "id": "siwis",
  "name": "Siwis",
  "engine": "meanvc2",
  "gender": "female",
  "source": {"kind": "piper_tts", "model": "fr_FR-siwis-medium", "license": "MIT"},
  "embedding": {
    "asset": "voices/siwis.f32",
    "size": 1024,
    "sha256": "…"
  },
  "vocoder": {"type": "vocos", "asset": "models_int8/vocos.onnx", "sample_rate": 16000}
}
```

Le workflow CI vérifie taille et SHA-256 de chaque embedding du
catalogue.

## Filtres audio

Si Fox parle des **filtres audio** (et pas des embeddings), le filtre
VoiceMaude est `android/app/src/main/java/com/joynix28/voicemaude/AudioEq.java` :
deux shelves RBJ (graves 220 Hz, aigus 4,2 kHz), appliqués sur le PCM
converti avant le gain de sortie. C'est du biquad classique, sans
allocation par bloc.

## Licences

- Voix Piper : MIT, `rhasspy/piper-voices`.
- Encodeur locuteur MeanVC2 : CC BY-SA 3.0, Microsoft UniSpeech
  WavLM-Large + ECAPA-TDNN, export `kiarina/MeanVC2-ONNX`.
- Graphes MeanVC2/Vocos : Apache-2.0 / MIT, voir
  `docs/model-licenses/`.
- Conserve les notices et attributions dans toute redistribution.
