# Modèles VoiceMaude — état, sources et reconstitution

> Dernière vérification : 09/12/2026 ~21h20 (API GitHub publique, lecture
> seule, sans token). Release `models-v1` de `fox3000foxy/Voracle` :
> « Voracle models v1 (FP32) », id 474913579, publiée le 09/12/2026 à
> 09:03:51 UTC. Page : https://github.com/fox3000foxy/Voracle/releases/tag/models-v1
>
> Mise à jour 09/12/2026 ~21h40 (chantier 4/4) : les 5 modèles ont été
> téléchargés, reconstitués et vérifiés (tailles + SHA-256 conformes à
> `catalog/voices.json` et au `manifest.json` de la release) et placés
> dans `android/app/src/main/assets/models_int8/` ; les 7 embeddings ont
> été extraits de l'APK Voracle v1.0.1, vérifiés et placés dans
> `android/app/src/main/assets/voices/` (copie de référence dans
> `catalog/voices/`) ; l'arbre RNNoise préparé est fourni sous
> `vendor/rnnoise/` (voir § RNNoise). Détail et SHA-256 ci-dessous.

## État actuel (09/12/2026 ~21h40)

| Élément | État |
|---|---|
| Modèles `.onnx` dans le dépôt cloné | **Présents et vérifiés** — `android/app/src/main/assets/models_int8/` (5 fichiers, 184 193 801 o au total) |
| Embeddings de voix (7 × `voices/*.f32`) | **Présents et vérifiés** — `android/app/src/main/assets/voices/` (7 × 1 024 o) + copie de référence dans `catalog/voices/` |
| Release publique `models-v1` | **Présente et vérifiée** — 16 assets, voir liste exacte ci-dessous |
| Catalogue local | `catalog/voices.json` — tailles et SHA-256 des 5 modèles + des 7 embeddings |
| Arbre RNNoise préparé | **Présent** — `vendor/rnnoise/` (sources 0.2 + modèle pré-entraîné + patch arm64), voir § RNNoise |

Les modèles ne sont pas versionnés dans le dépôt (voir `.gitignore`
amont : `*.onnx`, `android/app/src/main/assets/models_int8/`,
`android/app/src/main/assets/voices/`). Ils sont téléchargés au moment du
build par le workflow GitHub Actions (`.github/workflows/build.yml`) puis
vérifiés par SHA-256 avant l'assemblage de l'APK.

**Exception ajoutée le 09/12/2026 au `.gitignore` :** les 7 embeddings
(7 Ko au total) DOIVENT être versionnés — le workflow les exige présents
au checkout (étape « Check voice embeddings »). Le `.gitignore` contient
désormais :
```
!android/app/src/main/assets/voices/
!android/app/src/main/assets/voices/*.f32
```
Vérifié par test dans un dépôt git temporaire : `voices/skye.f32` est
versionnable, `models_int8/asr.onnx` reste ignoré. Les modèles `.onnx`
restent exclus (téléchargés par le workflow).

## Les 5 modèles (total : 184 193 801 octets ≈ 184,2 Mo / 175,7 Mio)

Tailles et SHA-256 repris de `catalog/voices.json` (identiques à ceux du
`manifest.json` de la release). Les sommes des parts correspondent
exactement aux tailles du catalogue ; les SHA-256 des fichiers
reconstitués sont ceux du catalogue.

| Modèle | Rôle | Taille (octets) | SHA-256 du fichier reconstitué |
|---|---|---|---|
| `asr.onnx` | Encodeur ASR streaming Fast-U2++ (WeNet) | 75 781 489 | `27b03b3c64ef89d7d0b60e686b62f84ee5ef4f9ca943d1fab6def306721e33d9` |
| `dit.onnx` | Convertisseur MeanVC2 (backbone DiT) | 53 572 968 | `6e56208ad1de532ffac9c0fc622049049908096dabb1b9816e9ded45a505dce3` |
| `fbank.onnx` | Filtre log-mel compatible Kaldi | 908 339 | `ecbe193170abe98a8c0ba9299e8fe21b418145aca924e351c667b9257c3e28c8` |
| `gtm.onnx` | Module MeanVC2 (issu de `meanvc2_120ms_40ms.safetensors`) | 17 441 893 | `f03ff1e9da3c373445f7518fa36fc99980fe4326447235fa89ea1923f57ee224` |
| `vocos.onnx` | Vocodeur Vocos 16 kHz | 36 489 112 | `f5f08602215204d1da27df5f74939084f0a9f7709fa1a1c976e330fa0391c95d` |

Destination dans l'APK : `android/app/src/main/assets/models_int8/`
(`asr.onnx`, `dit.onnx`, `fbank.onnx`, `gtm.onnx`, `vocos.onnx`).

## Liste exacte des 16 assets de la release `models-v1` (vérifiés le 09/12/2026)

Base des URL : `https://github.com/fox3000foxy/Voracle/releases/download/models-v1/`

### Parts des modèles (13 fichiers, découpage de 20 Mio par `tools/prepare-web-assets.py`)

| Asset | Taille (octets) | SHA-256 de la part (digest GitHub) | URL |
|---|---|---|---|
| `asr.onnx.part000` | 20 971 520 | `333a8b61a1fb6703124586d02efbcea727a150b0a1053776a5ba2da9b9ff3aa4` | `…/download/models-v1/asr.onnx.part000` |
| `asr.onnx.part001` | 20 971 520 | `04d8c4eb6248bd844b4b67010da5f75b1fa058e4cc824e0b8d0d954782b57444` | `…/download/models-v1/asr.onnx.part001` |
| `asr.onnx.part002` | 20 971 520 | `443f7042ea58a29034dd72cb1d0855b375e873c1eb99352058c3df79b709bcf2` | `…/download/models-v1/asr.onnx.part002` |
| `asr.onnx.part003` | 12 866 929 | `f45a09c78365fd846f72fdfb8bcc8e82676f4b69e446b7e1c6492107a5906e4d` | `…/download/models-v1/asr.onnx.part003` |
| `dit.onnx.part000` | 20 971 520 | `fd6c979a297a6cf09a113cc84f457828bdb008e04d233b0d6fb4fabe6e338328` | `…/download/models-v1/dit.onnx.part000` |
| `dit.onnx.part001` | 20 971 520 | `e4bbcfa47a47b700de211021ac1ca3f43ea474902e3f078742e6d7a713886813` | `…/download/models-v1/dit.onnx.part001` |
| `dit.onnx.part002` | 11 629 928 | `7ab325c2d6c698e3d1b70bfc41e57f482d2c42c017d11acb57f2e12724f30a2d` | `…/download/models-v1/dit.onnx.part002` |
| `fbank.onnx.part000` | 908 339 | `ecbe193170abe98a8c0ba9299e8fe21b418145aca924e351c667b9257c3e28c8` | `…/download/models-v1/fbank.onnx.part000` |
| `gtm.onnx.part000` | 17 441 893 | `f03ff1e9da3c373445f7518fa36fc99980fe4326447235fa89ea1923f57ee224` | `…/download/models-v1/gtm.onnx.part000` |
| `vocos.onnx.part000` | 20 971 520 | `827659eb44285f7cbf9f56cb7546a190dc86c3f2487560157417e9b1fb599c08` | `…/download/models-v1/vocos.onnx.part000` |
| `vocos.onnx.part001` | 15 517 592 | `2ba9031ae5d7c4a145975c82439d3f36a5df7713a63f2a612d3b0a0877705228` | `…/download/models-v1/vocos.onnx.part001` |

Vérifications croisées effectuées le 09/12/2026 :

- Somme des parts = taille du catalogue pour chacun des 5 modèles.
- Pour les modèles en une seule part (`fbank`, `gtm`), le digest GitHub
  de la part est identique au SHA-256 du catalogue.
- Le `manifest.json` de la release reprend les mêmes listes de parts, les
  mêmes tailles et les mêmes SHA-256 que `catalog/voices.json`.

### Fichiers d'accompagnement (3 fichiers)

| Asset | Taille (octets) | SHA-256 (digest GitHub) | Contenu |
|---|---|---|---|
| `licenses.tar.gz` | 11 281 | `5eeb2ca1fb2f77f6ab58e8f84774b959b8f86894d2fb85eca1082ea8ce975a00` | Licences des modèles (archive) |
| `manifest.json` | 1 457 | `10790e467813b02cda263b1fa847eb7b80c6e3fe4c02a9f2d6c67d527be57851` | Liste des parts + SHA-256 + tailles + `base_url` |
| `NOTICE.txt` | 3 668 | `43601c6f6ebc091550a049b87313d779b237526091e0990dfa6257cd5bef0d60` | Attribution des modèles (MeanVC2, WavLM, Vocos…) |

Le SHA-256 du `NOTICE.txt` de la release est identique à celui du
fichier `docs/model-licenses/NOTICE` du dépôt : c'est le même document.

## Procédure de reconstitution des assets (manuelle)

Le script amont `tools/prepare-web-assets.py` fait l'inverse (il découpe
des fichiers complets en parts de 20 Mio et produit un `manifest.json`).
Pour reconstituer, on fait l'opération inverse : télécharger les parts
dans l'ordre, les concaténer, puis vérifier taille + SHA-256.

```bash
BASE="https://github.com/fox3000foxy/Voracle/releases/download/models-v1"
mkdir -p models_int8

# asr (4 parts)
curl -sfL "$BASE/asr.onnx.part000" -o /tmp/asr.onnx.part000
curl -sfL "$BASE/asr.onnx.part001" -o /tmp/asr.onnx.part001
curl -sfL "$BASE/asr.onnx.part002" -o /tmp/asr.onnx.part002
curl -sfL "$BASE/asr.onnx.part003" -o /tmp/asr.onnx.part003
cat /tmp/asr.onnx.part00* > models_int8/asr.onnx

# dit (3 parts), fbank (1 part), gtm (1 part), vocos (2 parts) : même principe
cat /tmp/dit.onnx.part00*  > models_int8/dit.onnx
cat /tmp/fbank.onnx.part000 > models_int8/fbank.onnx
cat /tmp/gtm.onnx.part000   > models_int8/gtm.onnx
cat /tmp/vocos.onnx.part00* > models_int8/vocos.onnx

# Vérification (valeurs attendues : voir tableau ci-dessus)
sha256sum models_int8/*.onnx
ls -l models_int8/
```

Le workflow GitHub Actions (`.github/workflows/build.yml`) automatise
exactement cette procédure et bloque le build si un SHA-256 ou une taille
ne correspond pas à `catalog/voices.json`.

## Embeddings de voix — récupérés et vérifiés (09/12/2026 ~21h35)

Le catalogue contient 11 voix proposées : les 7 voix d'origine (Skye,
Sebastien, Axel, Harper, Quinn, Justus, Solara) et 4 voix françaises
Piper (Siwis, Jessica, Tom, Pierre). Six anciennes variantes interpolées
restent dans le fichier pour compatibilité mais sont masquées. Chaque voix a un embedding de 1 024 octets (`voices/<id>.f32`),
SHA-256 listés dans `catalog/voices.json`.

**Source confirmée : l'APK Voracle v1.0.1 publiée.** L'APK
(`voracle-android.apk`, 213 205 633 o,
https://github.com/fox3000foxy/Voracle/releases/download/v1.0.1/voracle-android.apk,
SHA-256 `b87321b26d1a5d771929e54da24af1d145864a6d5d9261722c278eaf924e14bd`)
a été téléchargée puis décompressée (zip, jamais exécutée). Elle contient
`assets/voices/` avec les 7 fichiers `.f32` (1 024 o chacun) et
`assets/models_int8/` avec les 5 modèles — dont les SHA-256 sont
identiques à ceux reconstitués depuis `models-v1` (triple confirmation).

| Voix | Taille (octets) | SHA-256 vérifié | Chemin final |
|---|---|---|---|
| Skye | 1 024 | `3542dfa239d636b47fab72588c73f705007eb4b556d9a2ff58b7508440b9e4ad` | `android/app/src/main/assets/voices/skye.f32` |
| Sebastien | 1 024 | `6ae6f8c21c9426bf9c407017e7e2345d3789b4e1d67add40dda0522512b0f044` | `android/app/src/main/assets/voices/sebastien.f32` |
| Axel | 1 024 | `be09c53c489fd6ee6bfe0cfb8c5b6e6b23459110dd52a2b389343eeb791c7014` | `android/app/src/main/assets/voices/axel.f32` |
| Harper | 1 024 | `59ab78fd0bfe2e1f7e93cd569bb426739b9c4ea3c796df6ae856d046fd555ec4` | `android/app/src/main/assets/voices/harper.f32` |
| Quinn | 1 024 | `93f90df4aebaa9390e728a5c51c2d4b89b5cc3c0e954780e4a1f7a7aa75b7050` | `android/app/src/main/assets/voices/quinn.f32` |
| Justus | 1 024 | `74a70c9539b2a199339bcb2e0cbc8b9f0547ef46985fe62acfc3ee3ad3f8d466` | `android/app/src/main/assets/voices/justus.f32` |
| Solara | 1 024 | `c4cb9f792f600f9176f079e4acad44fce7eba629f29997f2802075c0a9fac3b5` | `android/app/src/main/assets/voices/solara.f32` |

Les 7 SHA-256 concordent avec `catalog/voices.json`. Les fichiers sont
placés dans `android/app/src/main/assets/voices/` (chemin attendu par
l'app Android et par l'étape « Check voice embeddings » du workflow) et
en copie de référence dans `catalog/voices/` (à côté du catalogue qui les
décrit). L'APK téléchargée et son extraction ont été supprimées après
vérification (espace disque) ; la source reste l'URL ci-dessus.

**Où l'extension les attend :** l'extension Chromium (`extension/chromium/`)
charge les assets via `wasm/model-assets.mjs` (`loadAsset`) depuis
`extension/chromium/wasm/assets/` (dossier gitignoré) : `manifest.json` +
`voices.json` + parts des modèles + `voices/*.f32`. L'app web (`web/`)
attend une racine servie contenant `models_int8/` + `voices/`. Ces deux
emplacements relèvent de l'assemblage des extensions / de la webapp, pas
de ce chantier — les fichiers sources vérifiés sont ceux ci-dessus.

## RNNoise — arbre préparé fourni (09/12/2026 ~21h40)

**Blocage levé.** L'arbre RNNoise préparé est présent sous
`vendor/rnnoise/` (43 Mo). Détail complet et provenance :
`vendor/rnnoise/README-VENDOR.md`.

### Source vérifiée

Archive Debian `rnnoise_0.2+ds.orig.tar.xz` — URL HTTP 200, SHA-256 vérifié
contre le `.dsc` signé de Debian :

- URL : https://deb.debian.org/debian/pool/main/r/rnnoise/rnnoise_0.2+ds.orig.tar.xz
- Taille : 19 277 416 o
- SHA-256 : `db2718ee4a0b294bfbbe198fe94aabfdc8cd0d77cb9cd95d76c7a818ad805f0b`
- `.dsc` : https://deb.debian.org/debian/pool/main/r/rnnoise/rnnoise_0.2+ds-1.dsc
  (même SHA-256, signature PGP Debian).
- Licence : BSD (voir `vendor/rnnoise/COPYING`) — compatible avec la
  licence VoiceMaude.
- Archive conservée dans `~/workspace/voicemaude/downloads/rnnoise-0.2-ds.orig.tar.xz`.

Le `+ds` signifie que Debian a reconditionné l'archive amont en y
intégrant le modèle pré-entraîné : son script `debian/repack.sh`
télécharge `https://media.xiph.org/rnnoise/models/rnnoise_data-<version>.tar.gz`
(version `0b50c45`, lue dans `model_version`) et en extrait
`src/rnnoise_data.{c,h}`. L'arbre est donc auto-cohérent :
`src/rnnoise_data.c` (29 271 713 o, SHA-256
`522b6a64fded05bf85e58c06206eafe57ce7d94f3af58c725b17628b481d7890`)
définit `rnnoise_arrays` et `init_rnnoise()`, utilisés par
`src/denoise.c` quand `rnnoise_create(NULL)` est appelé — c'est le cas
de `engine/src/rnnoise.cpp`.

### Patch appliqué (obligatoire sur arm64)

`fix-compilation-errors.patch` du paquet Debian (reprise verbatim du
commit amont xiph/rnnoise `372f7b4`, correctif de l'issue #222 ; SHA-256
de `rnnoise_0.2+ds-1.debian.tar.xz` :
`a51dbd031514a5dd98244ffa6ecbe3f9d0f3159d7ee02c3a682179c19bdd55d4`).
Sans ce patch, l'arbre 0.2 brut **ne compile pas sur arm64** :
`src/vec_neon.h` inclut `os_support.h`, qui n'existe pas dans l'arbre
RNNoise (il vient de libopus) — erreur fatale sur la cible arm64-v8a.
Le patch remplace `OPUS_CLEAR` par `RNN_CLEAR` et corrige les inclusions
x86. Fichiers modifiés : `src/common.h`, `src/vec.h`, `src/vec_avx.h`,
`src/vec_neon.h`, `src/x86/x86cpu.h`. Appliqué proprement (`patch -p1`,
5 fichiers, aucune erreur).

### Vérifications effectuées

- Les 10 fichiers `.c` exigés par `android/app/src/main/cpp/CMakeLists.txt`
  (`denoise`, `rnn`, `pitch`, `kiss_fft`, `celt_lpc`, `nnet`, `nnet_default`,
  `parse_lpcnet_weights`, `rnnoise_data`, `rnnoise_tables`) + `include/rnnoise.h`
  sont présents dans `vendor/rnnoise/`.
- `gcc -fsyntax-only -DRNNOISE_BUILD` OK sur les 9 petits `.c` (hôte
  x86_64, 09/12/2026). Le fichier de poids `rnnoise_data.c` (270 198
  lignes) n'a pas été compilé localement (machine limitée en mémoire),
  mais l'arbre est exactement celui du paquet binaire Debian
  `librnnoise0 0.2+ds-1`, compilé et distribué par Debian.
- L'étape « Check RNNoise » du workflow (`.github/workflows/build.yml`)
  passe avec cet arbre — vérifié par simulation locale des mêmes tests.
  Le garde-fou reste en place : si `vendor/rnnoise/` disparaît, le
  workflow échoue avec un message explicite au lieu de produire une APK
  cassée. **Aucune modification du workflow n'a été nécessaire** (le
  garde-fou existait déjà).

### Impasses vérifiées (à ne pas retenter sans raison)

- `xiph/rnnoise` master (API GitHub, 09/12/2026) : `src/rnnoise_data.c`
  absent ; l'arborescence a changé (`rnn_data.c` au lieu de
  `rnnoise_data.c`, plus de `nnet.c` / `nnet_default.c` /
  `parse_lpcnet_weights.c` / `rnnoise_tables.c`) — incompatible avec le
  `CMakeLists.txt` actuel.
- Tarball `rnnoise-0.2` sur `media.xiph.org` et `downloads.xiph.org` :
  404 (redirection vers `ftp.osuosl.org` également 404).
- Tarball de modèles Xiph de janvier 2025
  (`https://media.xiph.org/rnnoise/models/rnnoise_data-0a8755f8e2d834eff6a54714ecc7d75f9932e845df35f8b59bc52a7cfe6e8b37.tar.gz`,
  HTTP 200, 58 603 099 o, SHA-512 vérifié
  `b327d2fc5095be9ed66c5246a86b1a1ce180e9de875c4e5e8778f975560d1f035da40a8686dc1c3fd91c8e709be65d2638eccaa9f866b6f3d85f8d0d16bd2184`) :
  contient bien `src/rnnoise_data.c`, mais au format **nouveau modèle**
  (78 Mo, couches CONV/GRU, version `rnnoise10G`) — **ne pas substituer**
  au `rnnoise_data.c` de l'arbre 0.2 sans test de build, la version du
  modèle n'est pas validée avec cet arbre.

### Reproduction de l'arbre (si besoin)

```bash
curl -sfL "https://deb.debian.org/debian/pool/main/r/rnnoise/rnnoise_0.2+ds.orig.tar.xz" -o rnnoise_0.2+ds.orig.tar.xz
echo "db2718ee4a0b294bfbbe198fe94aabfdc8cd0d77cb9cd95d76c7a818ad805f0b  rnnoise_0.2+ds.orig.tar.xz" | sha256sum -c -
tar -xf rnnoise_0.2+ds.orig.tar.xz
cp -r rnnoise-0.2/src rnnoise-0.2/include rnnoise-0.2/COPYING vendor/rnnoise/
cd vendor/rnnoise && patch -p1 < <chemin-vers-fix-compilation-errors.patch>
# (patch extrait de rnnoise_0.2+ds-1.debian.tar.xz, debian/patches/)
```

## Licences des modèles

La licence VoiceMaude (`LICENSE`) ne couvre **pas** les poids des
modèles. Voir `docs/model-licenses/` :

- `NOTICE` — attribution complète (MeanVC2, Fast-U2++/WeNet, Vocos,
  WavLM, F5-TTS, torchaudio).
- `Apache-2.0.txt` — graphes de conversion MeanVC2 (`fbank`, `asr`,
  `gtm`, `dit`, `vocos`).
- `CC-BY-SA-3.0-UniSpeech.txt` — encodeur de locuteur (speaker encoder,
  WavLM-Large + ECAPA-TDNN, Microsoft UniSpeech). **Ce n'est pas
  Apache-2.0** : toute redistribution doit respecter le partage dans les
  mêmes conditions (ShareAlike) et l'attribution.
- `MIT-Vocos.txt` — architecture Vocos (Charactr Inc., 2023).
- `MIT-WavLM.txt` — WavLM-Large (Microsoft Corporation).
