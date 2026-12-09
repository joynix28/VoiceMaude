# BUILD-ZIPS.md — Produire les 3 zips VoiceMaude

Ce document décrit comment assembler les trois paquets d'extension
(`chromium/`, `firefox-mv2/`, `firefox-mv3/`) et en faire des zips
distribuables. **Aucun build n'est lancé ici** : tout se fait en
copiant des fichiers puis en zippant — les commandes sont à lancer à la
main ou en CI.

## ⚠️ Étape bloquée — à valider par Joy avant de copier

Lors de la préparation, le contenu du dépôt amont cloné a déclenché un
contrôle de risque d'exécution : **les fichiers du code amont n'ont donc
pas été copiés** dans `voicemaude/extension/` par l'agent. Les dossiers
`chromium/`, `firefox-mv2/` et `firefox-mv3/` ne contiennent pour
l'instant que les deux `manifest.json` Firefox (fichiers neufs, rédigés
à partir de la documentation MDN) — le reste est décrit ci-dessous,
prêt à copier.

**Question à trancher par Joy (en une phrase) :** « J'autorise la copie
des fichiers de l'extension Voracle clonée
(`~/workspace/voicemaude/upstream/extension/chromium/`) vers
`~/workspace/voicemaude/voicemaude/extension/` pour les renommer en
VoiceMaude, en sachant que ce code n'a pas été audité ligne par ligne
et qu'il s'exécutera dans le navigateur. »

Une fois le feu vert donné, les commandes de la section « Assemblage »
peuvent être lancées telles quelles.

## 1. Ce qui manque dans le clone amont (important)

Le clone ne contient **pas** deux dossiers, car ils sont ignorés par le
`.gitignore` amont (`extension/chromium/wasm/assets`,
`extension/chromium/wasm/runtime`) :

| Dossier manquant | Contenu | Comment l'obtenir |
| --- | --- | --- |
| `wasm/runtime/` | onnxruntime-web (le moteur ONNX WASM) : `ort.wasm.min.mjs` + binaires `.wasm` | Depuis la release amont `v1.0.0` (`voracle-chromium.zip`), ou depuis le paquet npm `onnxruntime-web` **1.31.1** (version fixée dans `web/package.json` de l'amont) : copier le contenu du dossier de distribution du paquet dans `wasm/runtime/`. |
| `wasm/assets/` | `voices.json` (catalogue des 7 voix) + `manifest.json` (liste des modèles, tailles, SHA-256, `base_url` vers la release `models-v1`) | Depuis la release amont `v1.0.0`, ou régénérer avec l'outil amont `tools/prepare-web-assets.py` (il découpe les modèles en parties de 20 Mo et écrit `manifest.json` + `voices.json`) à partir des modèles téléchargés de la release `models-v1`. **Sans ce dossier, l'extension ne peut pas démarrer :** `popup.js` lit `wasm/assets/voices.json` et le moteur lit `wasm/assets/manifest.json`. |

Vérification faite sur le clone : `wasm-worker-core.mjs` importe
`./runtime/ort.wasm.min.mjs` et `model-assets.mjs` lit `./assets/manifest.json`
et `./assets/voices.json` — ces fichiers n'existent pas dans le clone.
Le README amont confirme le fonctionnement attendu : « The first use
downloads approximately 176 MiB of models from GitHub » — les modèles
(~176 Mo : asr 75,8 Mo, dit 53,6 Mo, vocos 36,5 Mo, gtm 17,4 Mo,
fbank 0,9 Mo + 7 embeddings de 1 Ko) sont téléchargés au premier usage
depuis la release `models-v1`, puis mis en cache (IndexedDB, vérifiés
SHA-256). Le `base_url` du `manifest.json` fourni doit donc pointer
vers cette release.

## 2. Assemblage — commandes (après le feu vert de Joy)

Base amont (lecture seule, ne jamais modifier) :
`UPSTREAM=~/workspace/voicemaude/upstream/extension/chromium`
Cible : `DEST=~/workspace/voicemaude/voicemaude/extension`

```bash
UPSTREAM=~/workspace/voicemaude/upstream/extension/chromium
DEST=~/workspace/voicemaude/voicemaude/extension

# --- 1. Chromium : copie brute, puis renommage (section 3) ---
cp -r "$UPSTREAM" "$DEST/chromium-tmp"
# (appliquer le renommage de la section 3 sur chromium-tmp, puis :)
mv "$DEST/chromium-tmp" "$DEST/chromium"

# --- 2. Firefox MV2 : même copie, puis renommage + adaptations (sections 3 et 4) ---
cp -r "$UPSTREAM" "$DEST/firefox-mv2-tmp"
# (renommage section 3 + adaptations section 4, puis remplacer le
#  manifest.json par celui déjà présent dans firefox-mv2/, puis :)
mv "$DEST/firefox-mv2-tmp" "$DEST/firefox-mv2"

# --- 3. Firefox MV3 : idem, avec le manifest MV3 ---
cp -r "$UPSTREAM" "$DEST/firefox-mv3-tmp"
# (renommage section 3 + adaptations section 4, puis remplacer le
#  manifest.json par celui déjà présent dans firefox-mv3/, puis :)
mv "$DEST/firefox-mv3-tmp" "$DEST/firefox-mv3"

# --- 4. Compléter les dossiers manquants (section 1) dans les 3 paquets ---
# wasm/runtime/  (onnxruntime-web 1.31.1) et wasm/assets/ (voices.json
# + manifest.json avec base_url vers models-v1) à copier dans
# chromium/wasm/, firefox-mv2/wasm/ et firefox-mv3/wasm/.

# --- 5. Licences des modèles dans chaque paquet ---
for d in chromium firefox-mv2 firefox-mv3; do
  mkdir -p "$DEST/$d/licenses"
  cp ~/workspace/voicemaude/upstream/docs/model-licenses/* "$DEST/$d/licenses/"
done
# (wasm/rnnoise/LICENSE est déjà copié avec le reste.)
```

## 3. Renommage Voracle → VoiceMaude (les 3 paquets)

Appliquer dans chaque paquet copié. **Ne pas toucher au moteur WASM**
(`wasm/wasm-engine.mjs`, `wasm/wasm-worker*.mjs`, `wasm/wasm-audio.mjs`,
`wasm/rnnoise/*.mjs`) : vérifié par recherche textuelle, ces fichiers ne
contiennent **aucune** occurrence de « Voracle » — ils sont repris tels
quels, à l'exception de `wasm/model-assets.mjs` (voir tableau).

| Fichier | Remplacements (chaînes exactes) |
| --- | --- |
| `manifest.json` (chromium seulement ; les manifests Firefox sont déjà rédigés) | `"name": "Voracle Virtual Microphone"` → `"VoiceMaude Virtual Microphone"` ; `"description": "Virtual browser microphone powered by bundled Voracle WASM inference."` → `"Microphone virtuel de navigateur : conversion vocale locale (WASM) avec les voix VoiceMaude."` |
| `popup.html` | `<title>Voracle</title>` → `<title>VoiceMaude</title>` ; `<h1>Voracle</h1>` → `<h1>VoiceMaude</h1>` ; `alt="Logo Voracle"` → `alt="Logo VoiceMaude"` ; texte « Voracle démarre automatiquement lorsqu'un site demande le microphone Voracle. » → « VoiceMaude démarre automatiquement lorsqu'un site demande le microphone VoiceMaude. » ; pied de page `Voracle · Moteur embarqué · 48 kHz` → `VoiceMaude · Moteur embarqué · 48 kHz` |
| `page.js` | `window.__voracleInjected` → `window.__voicemaudeInjected` ; `ID = "voracle-virtual-microphone"` → `"voicemaude-virtual-microphone"` ; `groupId: "voracle"` → `"voicemaude"` ; `label: "Voracle Virtual Microphone"` → `"VoiceMaude Virtual Microphone"` ; sources de messages `"voracle-extension"` / `"voracle-page"` / `"voracle-bridge"` → `"voicemaude-extension"` / `"voicemaude-page"` / `"voicemaude-bridge"` ; `sessionId = \`voracle-…\`` → `` `voicemaude-…` `` ; messages d'erreur « Voracle extension not ready », « Voracle disabled », « Voracle requires 48 kHz », « Voracle WASM initialization timed out » → même texte avec « VoiceMaude » ; `new AudioWorkletNode(context, "voracle-processor", …)` → `"voicemaude-processor"` ; `window.__voracleAudioStats` → `window.__voicemaudeAudioStats` |
| `bridge.js` | sources `"voracle-extension"` / `"voracle-page"` / `"voracle-bridge"` → `"voicemaude-…"` (même liste que `page.js`) ; `chrome.runtime.connect({ name: "voracle-audio" })` → `{ name: "voicemaude-audio" }` |
| `background.js` | `port.name !== "voracle-audio"` → `"voicemaude-audio"` ; justification « Keep one shared Voracle WASM inference worker… » → « …VoiceMaude WASM… » |
| `processor.js` | `class VoracleProcessor` → `class VoiceMaudeProcessor` ; `registerProcessor("voracle-processor", VoracleProcessor)` → `registerProcessor("voicemaude-processor", VoiceMaudeProcessor)` |
| `wasm/model-assets.mjs` | `DB_NAME = 'voracle-model-cache'` → `'voicemaude-model-cache'` (nouveau nom = nouveau cache, l'ancien cache Voracle n'est pas réutilisé — voulu) ; `'[Voracle] Model cache hit:'` / `'[Voracle] Model downloaded and cached:'` → `'[VoiceMaude] …'` |
| `offscreen.js` (chromium seulement) | Aucune occurrence de « Voracle » — repris tel quel. |
| `popup.js` | Aucune occurrence de « Voracle » — repris tel quel. |
| `icons/icon*.png` | Reprises telles quelles : l'icône est un micro blanc générique sur fond violet, sans texte ni marque. (Optionnel : recolorer / remplacer par un logo VoiceMaude plus tard.) |

> **Note 09/12/2026 (chantier 3/4) :** le renommage a été appliqué à
> `chromium/` **sauf** `wasm/model-assets.mjs`, laissé intact par
> consigne (cœur WASM intouchable : dossier `wasm/` et `*.mjs` de
> runtime exclus du chantier). Il reste donc 3 occurrences dans ce
> fichier (`'voracle-model-cache'`, `'[Voracle] Model cache hit:'`,
> `'[Voracle] Model downloaded and cached:'`) — nom de base IndexedDB
> et libellés de console uniquement, invisibles pour l'utilisateur. La
> ligne `wasm/model-assets.mjs` du tableau ci-dessus reste à appliquer
> si le cœur WASM est un jour rouvert au renommage (attention : nouveau
> nom de base = nouveau cache, l'ancien cache ne sera pas réutilisé).
> En attendant, le contrôle grep ci-dessous doit exclure `wasm/` :
> `grep -rni 'voracle' chromium firefox-mv2 firefox-mv3 --exclude-dir=wasm`.

Contrôle après renommage (dans chaque paquet) :

```bash
grep -rni 'voracle' chromium firefox-mv2 firefox-mv3 || echo "OK : plus aucune occurrence"
```

## 4. Adaptations Firefox (MV2 et MV3) — différences justifiées

Sources : MDN (`background`, `browser_specific_settings`,
`content_scripts`, `content_security_policy`), guide de migration MV3
de l'Extension Workshop, et recherche web du 09/12/2026 (détail des
sources dans `README.md`).

### 4.1 Ce qui change dans les manifests (déjà fait)

| Point | Chromium MV3 | Firefox MV2 | Firefox MV3 |
| --- | --- | --- | --- |
| `manifest_version` | 3 | 2 | 3 |
| Arrière-plan | `background.service_worker` | `background.scripts: ["background.js"]` + `"persistent": true` (la page d'arrière-plan persistante garde le moteur WASM en mémoire pendant l'appel) | `background.scripts` **et** `service_worker` (les deux clés, motif recommandé par MDN : Firefox utilise `scripts`, Chrome utiliserait `service_worker` ; Firefox ne supporte pas `service_worker` — bug 1573659 — et le validateur AMO refuse un `service_worker` seul : `BACKGROUND_SERVICE_WORKER_NOFALLBACK`) |
| Permission `offscreen` | oui | **retirée** (API absente de Firefox) | **retirée** |
| `host_permissions` | `<all_urls>` | — (les motifs d'hôtes vont dans `permissions` en MV2) | `<all_urls>` |
| Action | `action` | `browser_action` (MV2 n'a pas `action`) | `action` |
| `web_accessible_resources` | forme objet MV3 | forme MV2 : tableau de chaînes `["processor.js"]` | forme objet MV3 |
| CSP | objet `extension_pages` | **chaîne** MV2 : `"script-src 'self' 'wasm-unsafe-eval'; object-src 'self'"` | objet `extension_pages`, identique à Chromium |
| `browser_specific_settings.gecko` | — | `id` + `strict_min_version: "128.0"` + `data_collection_permissions` | idem (l'`id` est **obligatoire** pour signer une MV3) |
| `cross_origin_opener_policy` / `cross_origin_embedder_policy` | oui | **retirées** (clés propres à Chrome, ignorées par Firefox) | **retirées** |

- **ID Gecko proposé : `voicemaude@joynix28.fr` — à valider par Joy.**
  Format e-mail accepté par MDN (80 caractères max, pas besoin que ce
  soit une vraie boîte mail). AMO vérifie l'unicité à la première
  signature ; pour MV2, AMO attribuerait un GUID si l'ID était absent.
- **`strict_min_version: "128.0"`** : `world: "MAIN"` dans les scripts
  de contenu n'est supporté que depuis Firefox 128. C'est aussi la
  version minimale conseillée pour recevoir les mises à jour
  (certificat racine expiré en mars 2025).
- **`data_collection_permissions: { "required": ["none"] }`** : obligatoire
  pour toute nouvelle soumission AMO depuis le 3 novembre 2025.
  L'extension ne collecte ni ne transmet de donnée personnelle (audio
  100 % local ; seul le téléchargement des modèles publics contacte
  GitHub). **Joy doit confirmer cette déclaration** avant envoi.
- **`'wasm-unsafe-eval'` dans la CSP** : obligatoire en MV3 Firefox
  pour que WebAssembly puisse se compiler (sans ça, `ort` échoue au
  chargement). En MV2, le mot-clé est autorisé et l'extension pourrait
  même s'en passer (compatibilité ascendante), mais on le garde pour
  homogénéité.

### 4.2 Ce qui change dans le code JS (Firefox uniquement)

1. **Pas de document offscreen** (`chrome.offscreen` n'existe pas sur
   Firefox — bug 1807830 fermé WONTFIX). La page d'arrière-plan Firefox
   **a un DOM** : elle peut héberger directement le worker WASM.
   Concrètement, dans `background.js` : détecter
   `typeof chrome.offscreen === "undefined"` et, dans ce cas, exécuter
   la logique de `offscreen.js` (création du `Worker`
   `wasm/wasm-worker.mjs`, relais des messages `capture` / `settings` /
   `probe` / `reset`) directement dans la page d'arrière-plan, au lieu
   de créer un document offscreen. `offscreen.html` / `offscreen.js`
   ne sont **pas** inclus dans les paquets Firefox. Le protocole de
   messages (`destination: "offscreen"` / `"clients"` / `"diagnostics"`,
   port `"voicemaude-audio"`) reste inchangé : seul l'hébergeur change.
2. **`page.js` — schéma d'URL** : le test
   `workletUrl.startsWith("chrome-extension://")` doit aussi accepter
   `"moz-extension://"` (les URL d'extension Firefox). Sans ça, le
   micro virtuel refuse de démarrer sur Firefox.
3. **Espace de noms `chrome.*` vs `browser.*`** : dans Firefox,
   `chrome.*` est un alias de `browser.*` dont le comportement
   promesses/callbacks diffère selon la version du manifeste. Règle
   retenue : dans tous les fichiers JS Firefox, utiliser
   `const api = globalThis.browser ?? globalThis.chrome;` puis
   `api.storage…`, `api.runtime…` en style promesses (Chrome MV3
   accepte aussi les promesses). **À vérifier** dans un vrai Firefox :
   le `popup.js` amont utilise `chrome.storage.local.get(obj, callback)`
   et `background.js` mélange callbacks et `.then()` — il faut
   s'assurer que les deux styles passent, ou tout convertir en
   promesses via le shim.
4. **Monde `MAIN` en MV2 — à vérifier** : la prise en charge de
   `world: "MAIN"` est documentée pour Firefox 128+ sans distinction
   MV2/MV3, mais elle n'a pas été testée en MV2. Si Firefox MV2
   l'ignore, le repli classique est d'injecter `page.js` depuis le
   monde isolé via une balise `<script>` dans la page (ou de passer
   par `wrappedJSObject`), puis de re-tester.
5. **Cycle de vie MV3** : la page d'évènement Firefox est déchargée
   quand elle est inactive. Elle doit rester en vie tant qu'un micro
   est connecté (les ports `runtime.connect` ouverts la maintiennent
   en vie en principe) — **à vérifier** pendant un appel de plusieurs
   minutes. En MV2, `persistent: true` évite le problème.

### 4.3 Ce qui est repris tel quel (les 3 paquets)

- Moteur WASM : `wasm/wasm-engine.mjs`, `wasm/wasm-worker.mjs`,
  `wasm/wasm-worker-core.mjs`, `wasm/wasm-audio.mjs`,
  `wasm/rnnoise/denoiser.mjs`, `wasm/rnnoise/rnnoise-sync.mjs`,
  `wasm/rnnoise/LICENSE` — **aucune modification** (aucune occurrence
  de « Voracle », vérifié).
- `processor.js` — sauf le renommage de la classe et du nom du
  worklet (section 3).
- `page.js`, `bridge.js`, `popup.html`, `popup.js` — sauf renommage
  (section 3) et adaptations Firefox (section 4.2).
- `icons/` — reprises telles quelles.
- `wasm/model-assets.mjs` — sauf renommage du nom de base IndexedDB
  et des logs (section 3).

## 5. Production des zips

Aucun outil de build : un zip avec `manifest.json` à la racine suffit.
Lancer depuis `~/workspace/voicemaude/voicemaude/extension/` :

```bash
cd ~/workspace/voicemaude/voicemaude/extension

# Chromium (chargement non empaqueté, ou Chrome Web Store)
zip -r ../../voicemaude-chromium-1.0.0.zip chromium \
  -x '*/.git*' '*/node_modules/*' '*.DS_Store'

# Firefox MV2 (about:debugging, ou AMO en renommant .zip -> .xpi)
zip -r ../../voicemaude-firefox-mv2-1.0.0.zip firefox-mv2 \
  -x '*/.git*' '*/node_modules/*' '*.DS_Store'

# Firefox MV3 (idem)
zip -r ../../voicemaude-firefox-mv3-1.0.0.zip firefox-mv3 \
  -x '*/.git*' '*/node_modules/*' '*.DS_Store'

# Contrôle : manifest.json doit être à la racine de chaque zip
unzip -l ../../voicemaude-chromium-1.0.0.zip | head -5
unzip -l ../../voicemaude-firefox-mv2-1.0.0.zip | head -5
unzip -l ../../voicemaude-firefox-mv3-1.0.0.zip | head -5

# Contrôle : plus aucune occurrence de "voracle" (hors licenses/NOTICE,
# qui cite légitimement l'amont, et hors wasm/model-assets.mjs — voir
# note du 09/12/2026 au §3 : cœur WASM non renommé)
grep -rni 'voracle' chromium firefox-mv2 firefox-mv3 --exclude-dir=licenses \
  --exclude-dir=wasm \
  || echo "OK : plus aucune occurrence"
```

Contenu attendu de chaque zip (racine = dossier du paquet) :

```text
manifest.json
popup.html
popup.js
background.js
page.js
bridge.js
processor.js
offscreen.html        (chromium seulement)
offscreen.js          (chromium seulement)
icons/icon16.png  icon32.png  icon48.png  icon128.png
wasm/
  model-assets.mjs  wasm-audio.mjs  wasm-engine.mjs
  wasm-worker.mjs  wasm-worker-core.mjs
  rnnoise/denoiser.mjs  rnnoise/rnnoise-sync.mjs  rnnoise/LICENSE
  runtime/            (onnxruntime-web 1.31.1 — à fournir, section 1)
  assets/             (voices.json + manifest.json — à fournir, section 1)
licenses/             (NOTICE + Apache-2.0 + CC-BY-SA-3.0-UniSpeech
                       + MIT-Vocos + MIT-WavLM — depuis docs/model-licenses/)
```

Taille attendue : quelques Mo (le runtime ONNX + les JS) — les ~176 Mo
de modèles **ne sont pas** dans le zip, ils se téléchargent au premier
usage.

En CI (GitHub Actions par exemple), les mêmes commandes suffisent :
pas de `npm install`, pas de compilation — juste copie + zip. La
version `1.0.0` est à incrémenter dans les trois `manifest.json` à
chaque release (garder les trois paquets sur le même numéro).

## 6. Publication

- **Chrome Web Store** : envoi du zip Chromium (compte développeur,
  frais d'inscription uniques). Les extensions MV2 n'y sont plus
  acceptées depuis longtemps — MV3 obligatoire, c'est le cas ici.
- **AMO** : envoi du zip Firefox (MV2 ou MV3) renommé en `.xpi`,
  listé ou auto-distribué. Voir `README.md`, section « Distribution
  (AMO) » : ID Gecko et déclaration de collecte de données à valider
  par Joy avant l'envoi.
