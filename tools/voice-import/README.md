# Import de voix — extraction d'embedding : verdict et piste côté PC

> **Verdict vérifié le 09/12/2026 : l'extraction d'embedding locuteur est
> IMPOSSIBLE avec ce qui existe dans le dépôt, sur l'appareil comme sur PC
> sans apport extérieur. L'import MP3 de VoiceMaude ne produit donc PAS un
> clonage de voix : il produit une voix custom *par transformation*
> (voix de base + pitch / EQ / tempo / gains + échantillon de référence).
> Voir `android/VOICES-CUSTOM.md` pour la conception complète.**

## Ce qui existe (vérifié, fichiers cités)

| Élément | Fichier | Constat |
|---|---|---|
| Catalogue des voix | `upstream/catalog/voices.json` | 7 voix, embedding = `voices/<id>.f32`, **1024 octets = 256 float32**, SHA-256 vérifié. Aucun encodeur. |
| Modèles ONNX embarqués | `upstream/catalog/voices.json` → `models` | `asr`, `dit`, `fbank`, `gtm`, `vocos` uniquement. **Aucun modèle d'encodeur locuteur** (pas d'ECAPA, x-vector, Resemblyzer…). |
| Consommation de l'embedding | `upstream/engine/include/converter.hpp:44-58` | `Converter::set_target()` exige **exactement 256 float** et les injecte dans `gtm` (k/v memory). Le moteur ne fait que *consommer* un embedding, jamais en produire un. |
| Chargement Android | `upstream/android/app/src/main/java/com/fox3000foxy/voracle/ConversionService.java` (`readTargetFile`) | Lit `filesDir/voices/<id>.f32`, 256 float32 little-endian, rejette tout fichier de taille différente ou à valeur non finie. |
| Chargement Android | `upstream/android/app/src/main/java/com/fox3000foxy/voracle/PublicAssets.java` (`prepare`) | Extrait modèles + `.f32` depuis les assets, vérifie SHA-256, rejette tout id absent du catalogue (`Unknown voice`). |
| Seul script d'export | `upstream/engine/tools/export_crepe.py` | Exporte **CREPE tiny** (estimation de hauteur, pitch) en ONNX. Ce n'est PAS un encodeur locuteur. |
| Feuille de route amont | `upstream/ROADMAP.md:9` | « Implement dataset import, cleanup, **embedding extraction** and automated evaluation. » — case **non cochée** : à faire, pas fait. |
| Feuille de route amont | `upstream/ROADMAP.md:8` | « Validate compatible embeddings from the **Flamingo research project**; do not assume interchangeability. » — les embeddings existants viennent du projet de recherche Flamingo, pas d'un outil du dépôt. |

## Pourquoi on ne peut pas extraire un embedding on-device

1. **Aucun modèle d'encodeur locuteur dans le dépôt.** Les 5 ONNX
   (`asr/dit/fbank/gtm/vocos`) servent à la conversion ; aucun ne prend un
   audio en entrée pour sortir un vecteur locuteur de 256 dimensions.
2. **Aucun code d'extraction.** `grep` sur tout l'amont : aucune fonction
   d'extraction, aucun script dataset, aucun entraînement.
3. **On ne peut pas inventer l'encodeur.** L'embedding attendu est un
   vecteur de 256 float produit par l'encodeur MeanVC2 d'origine (projet
   Flamingo). Un vecteur aléatoire, un MFCC, ou un embedding d'un autre
   encodeur (ECAPA, Resemblyzer…) n'a **aucune raison** d'être compatible
   avec `gtm.onnx` : le résultat serait du bruit ou une voix cassée, pas
   la voix importée. La ROADMAP le dit elle-même : ne pas supposer
   l'interchangeabilité.
4. **Le format est connu, la provenance ne l'est pas.** On sait *lire* un
   `.f32` (256 float32 little-endian, cf. `ConversionService.readTargetFile`)
   et le CLI accepte un `TARGET.npy` (voir ci-dessous), mais rien dans le
   dépôt ne dit *comment* ces 256 nombres ont été calculés à partir d'un
   audio.

## Piste côté PC (quand / si un encodeur compatible devient disponible)

Prérequis bloquant : **obtenir l'encodeur locuteur MeanVC2 exact** qui a
produit les 7 embeddings (projet Flamingo) — modèle ONNX ou code PyTorch —
ou prouver qu'un autre encodeur produit des vecteurs interchangeables
(validation croisée exigée par la ROADMAP, jamais faite à ce jour).

Si cet encodeur est obtenu, la chaîne serait :

```
audio de référence (WAV 16 kHz mono, voix seule, 30–60 s, sans musique)
  → encodeur locuteur MeanVC2 (PC, PyTorch/ONNX)
  → vecteur 256 float32
  → validate_embedding.py (ce dossier) : contrôle taille / valeurs finies
  → <id>.f32 (1024 o, little-endian) + entrée dans voices.json (sha256)
  → test A/B contre une voix de base connue avant toute distribution
```

Le CLI amont accepte déjà un embedding externe au format NPY, ce qui
permet de tester un candidat sans toucher à l'app :

```
# upstream/engine/cli/main.cpp — usage :
voracle-cli INPUT.wav OUTPUT.wav MODELS TARGET.npy [--pitch ST] [...]
# TARGET.npy : NPY v1, dtype <f4, exactement 256 valeurs, EOF juste après.
```

## Outil fourni ici : `validate_embedding.py`

**Ce n'est PAS un extracteur.** C'est un contrôleur / convertisseur de
format, à utiliser uniquement sur un embedding déjà produit par un
encodeur compatible (voir ci-dessus) :

- lit un `.npy` v1 (`<f4`, 256 valeurs) ou un `.f32` brut ;
- refuse tout vecteur de taille ≠ 256, toute valeur non finie (NaN/inf),
  tout fichier tronqué ou trop long ;
- écrit un `.f32` little-endian de 1024 octets ;
- affiche le SHA-256 à recopier dans `voices.json` ;
- peut vérifier un `.f32` existant contre le SHA-256 du catalogue.

```bash
# Convertir + valider un embedding candidat (NPY -> F32)
python3 validate_embedding.py candidat.npy --out ma_voix.f32

# Vérifier un .f32 existant contre le catalogue
python3 validate_embedding.py voices/skye.f32 --check-sha256 3542dfa2...

# Vérifier un .f32 brut sans conversion
python3 validate_embedding.py ma_voix.f32
```

Dépendances : **aucune** (stdlib Python 3.8+ uniquement, pas de numpy).

## Ce que VoiceMaude fait en attendant (déjà implémenté)

- Import MP3/WAV → PCM 48 kHz mono, normalisation −3 dBFS, découpe des
  silences, stockage local (`android/.../voice/AudioImport.kt`).
- Profil custom par transformation : voix de base + réglages avancés
  (`AdvancedVoiceSettings.kt` : pitch en direct, aigus/graves/vitesse
  enregistrés en attente du câblage moteur, formant non supporté).
- Catalogue extensible sans liste codée en dur (`VoiceCatalog.kt`).
- Stockage des profils (`CustomVoiceStore.kt`).

Limite exacte à afficher dans l'UI (reprendre telle quelle) :

> **« Voix custom par transformation, pas un clonage d'identité vérifié. »**
