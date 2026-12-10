# VoiceMaude — Extensions navigateur

Microphone virtuel de navigateur : ta voix réelle est convertie localement
(par WASM, modèles MeanVC2 + vocodeur Vocos) en l'une des 11 voix VoiceMaude
(Skye, Sébastien, Axel, Harper, Quinn, Justus, Solara + Siwis, Jessica, Tom, Pierre) avant d'être
envoyée au site (appel vocal, visioconférence, jeu…).

Trois paquets, même cœur :

| Dossier | Cible | Manifest |
| --- | --- | --- |
| `chromium/` | Chrome, Edge, Brave, Opera… | MV3 |
| `firefox-mv2/` | Firefox (recommandé pour l'instant) | MV2 |
| `firefox-mv3/` | Firefox 128+ | MV3 |

Le cœur WASM et les modèles sont identiques dans les trois paquets
(voir `BUILD-ZIPS.md` pour la composition exacte des zips).

## Ce que l'extension fait — et ne fait pas

- **C'est un micro virtuel de navigateur, pas un périphérique système.**
  Elle ajoute un micro « VoiceMaude Virtual Microphone » dans la liste des
  micros que les sites voient via le navigateur. Elle n'apparaît pas dans
  les réglages audio de Windows/macOS/Linux et ne peut pas être choisie par
  une application hors navigateur (Discord installé, OBS, etc.).
- **Le site doit permettre de choisir le micro.** Sur la plupart des sites
  (meet, visio, jeux web…), le micro se choisit dans les réglages audio du
  site ou via l'icône de micro dans la barre d'adresse. Si un site ne
  propose pas de choix, il utilisera le micro physique.
- **Tout est local.** L'audio ne quitte pas ton ordinateur : la conversion
  tourne en WASM dans le navigateur. La seule chose téléchargée est le
  paquet de modèles, au premier usage (voir ci-dessous).
- **Premier usage : ~176 Mo de modèles.** Au premier micro virtuel activé,
  l'extension télécharge les modèles (MeanVC2 + Vocos + embedding de la
  voix choisie) depuis la release `models-v1` et vérifie chaque fichier en
  SHA-256 avant de l'utiliser. Les modèles sont ensuite mis en cache
  (IndexedDB) : les sessions suivantes n'ont rien à télécharger.
- **48 kHz.** Le moteur exige un contexte audio à 48 kHz ; si le navigateur
  ne peut pas fournir 48 kHz, le micro virtuel refuse de démarrer
  (erreur affichée par le site).

## Installation

### Chrome / Edge / Brave (MV3, `chromium/`)

1. Décompresse `voicemaude-chromium-1.0.0.zip` dans un dossier permanent
   (ne le supprime pas après : Chrome lit les fichiers depuis ce dossier).
2. Ouvre `chrome://extensions` (Edge : `edge://extensions`).
3. Active le **mode développeur** (en haut à droite).
4. Clique sur **Charger l'extension non empaquetée** et sélectionne le
   dossier qui contient `manifest.json`.
5. L'icône VoiceMaude apparaît dans la barre d'outils. Clique dessus,
   choisis ta voix, puis recharge le site qui utilise ton micro et
   sélectionne **VoiceMaude Virtual Microphone** dans ses réglages audio.

Pour mettre à jour : remplace le contenu du dossier par la nouvelle
version, puis clique sur « Actualiser » sur la fiche de l'extension dans
`chrome://extensions`.

### Firefox — MV2 (`firefox-mv2/`, recommandé)

1. Décompresse `voicemaude-firefox-mv2-1.0.0.zip` dans un dossier permanent.
2. Ouvre `about:debugging#/runtime/this-firefox`.
3. Clique sur **Charger un module complémentaire temporaire…** et
   sélectionne le fichier `manifest.json` du dossier.
4. L'extension est active jusqu'au redémarrage de Firefox (c'est le
   fonctionnement normal d'un module temporaire : Firefox oublie les
   modules non signés à chaque redémarrage, il faudra recharger le
   `manifest.json`).
5. Clique sur l'icône VoiceMaude, choisis ta voix, puis recharge le site
   et sélectionne **VoiceMaude Virtual Microphone** dans ses réglages audio.

**Pour une installation durable** (sans recharger à chaque démarrage),
l'extension doit être **signée par Mozilla** : c'est la procédure
addons.mozilla.org (AMO), voir « Distribution (AMO) » plus bas.
La version MV2 est recommandée pour l'instant : Firefox continue de
supporter MV2 (Mozilla a déclaré en mars 2024 n'avoir « aucun projet de
retirer MV2 ») et sa page d'arrière-plan persistante convient mieux au
moteur WASM, qui doit rester en mémoire pendant l'appel.

### Firefox — MV3 (`firefox-mv3/`)

Même procédure que MV2, avec `about:debugging` et le `manifest.json` du
dossier `firefox-mv3/`. Nécessite **Firefox 128 ou plus** (monde `MAIN`
pour les scripts de contenu). La page d'arrière-plan est une page
d'évènement (non persistante) : elle reste en vie tant qu'un micro
virtuel est connecté, mais ce comportement doit encore être vérifié en
conditions réelles (voir « Reste à tester »).

## Utilisation

1. Autorise le micro physique quand le site le demande (l'extension a
   besoin de ton vrai micro comme source, puis convertit la voix).
2. Dans la popup VoiceMaude : choisis la voix (Skye par défaut) et
   active/désactive RNNoise (réduction du bruit avant / après conversion).
3. Dans le site, choisis **VoiceMaude Virtual Microphone** comme micro.
4. La conversion démarre à la demande, au premier micro virtuel utilisé.
   Le premier démarrage télécharge les modèles (~176 Mo) : prévois
   quelques dizaines de secondes selon ta connexion, puis c'est mis en cache.

### Diagnostics

La popup contient une section « Diagnostics du moteur » (Actualiser /
Copier / Effacer) : elle affiche les journaux du moteur WASM
(phases d'initialisation, métriques d'inférence, erreurs). Utile pour
rapporter un problème : copie le contenu et envoie-le avec la version de
ton navigateur.

## Distribution (AMO — signature Mozilla)

Pour installer durablement sur Firefox sans passer par
`about:debugging` à chaque démarrage, l'extension doit être signée sur
[addons.mozilla.org](https://addons.mozilla.org) (compte Mozilla gratuit,
aucun frais). Deux options :

- **Listée sur AMO** (publique, trouvable par tout le monde) ;
- **Auto-distribuée / non listée** : AMO signe le fichier, tu le
  distribues toi-même (lien direct vers le `.xpi` signé).

Dans les deux cas, le fichier envoyé est le zip Firefox (MV2 ou MV3)
renommé en `.xpi`, avec `manifest.json` à la racine.

Points à valider avant l'envoi (déjà préparés dans les manifests) :

- **ID d'extension** : `voicemaude@joynix28.fr` — **à valider par Joy**.
  Pour MV3, AMO exige un ID dans le manifeste et vérifie son unicité à
  la première signature. Pour MV2, l'ID est recommandé (sinon AMO
  attribue un GUID).
- **Déclaration de collecte de données** :
  `browser_specific_settings.gecko.data_collection_permissions` est déjà
  présent avec `"required": ["none"]` (l'extension ne collecte ni ne
  transmet aucune donnée personnelle : audio 100 % local, seul le
  téléchargement des modèles publics contacte GitHub). Obligatoire pour
  toute nouvelle soumission AMO depuis le 3 novembre 2025. **Joy doit
  confirmer cette déclaration** — c'est elle qui la certifie auprès de
  Mozilla.
- La validation automatisée AMO prend jusqu'à ~24 h (plus si revue manuelle).
- Les modèles ne sont pas dans le zip : ils se téléchargent au premier
  usage depuis la release `models-v1` (voir `BUILD-ZIPS.md`).

## Reste à tester (dans un vrai navigateur)

Rien de tout cela n'a été testé en conditions réelles : les paquets sont
préparés à partir du code amont lu, sans exécution.

- **Chrome/Edge** : charger le dossier, choisir la voix, vérifier que le
  micro « VoiceMaude Virtual Microphone » apparaît dans un site
  (ex. page de test micro), que le premier usage télécharge les modèles
  et que la voix convertie sort bien.
- **Firefox MV2** : idem ; vérifier en particulier que `world: "MAIN"`
  est bien accepté en MV2 sous Firefox 128+ et que la page
  d'arrière-plan persistante garde le moteur en vie pendant un appel
  de plusieurs minutes.
- **Firefox MV3** : idem ; vérifier que la page d'évènement ne se fait
  pas décharger pendant un appel (elle doit rester en vie tant qu'un
  micro est connecté) et que le worker WASM module se lance depuis la
  page d'arrière-plan.
- **Changement de voix en cours d'appel** et **RNNoise avant/après** :
  vérifier que le moteur se réinitialise proprement.
- **Premier usage hors ligne / cache** : après un premier téléchargement,
  couper le réseau et vérifier que le micro démarre depuis le cache.
- **AMO** : soumettre le zip MV2 (ou MV3) et noter les remarques du
  validateur.

## Licences

Les modèles embarqués/téléchargés gardent leurs licences d'origine
(conservées dans `licenses/` dans chaque paquet) :

- Graphes MeanVC2 convertis en ONNX (fbank, asr, gtm, dit, vocos) :
  **Apache-2.0**.
- Vocos (vocodeur) : **MIT** (Charactr Inc.).
- WavLM (encodeur de locuteur) : **MIT** (Microsoft).
- Modèle de vérification de locuteur UniSpeech (WavLM-Large +
  ECAPA-TDNN) : **CC BY-SA 3.0**.
- RNNoise : **Apache-2.0** (licence dans `wasm/rnnoise/LICENSE`).
- Détails et attributions complètes : `licenses/NOTICE` (repris de
  l'amont, projet Voracle de fox3000foxy).

VoiceMaude est un renommage/reconditionnement du projet amont
(Voracle) pour Joy / joynix28 ; les licences des modèles et du moteur
restent celles de leurs auteurs. Aucune approbation des auteurs
d'origine n'est impliquée.

## Sources

- Mozilla — MV2 toujours supporté, pas de retrait prévu (article add-ons,
  mars 2024) ; MV3 disponible depuis Firefox 109.
- MDN — `background` : Firefox ne supporte pas
  `background.service_worker` (bug 1573659) et utilise
  `background.scripts` (page d'évènement) ; depuis Firefox 121, les
  deux clés peuvent coexister.
- MDN — `browser_specific_settings` : ID requis pour signer une MV3,
  `data_collection_permissions` obligatoire pour les nouvelles
  soumissions AMO depuis le 3 novembre 2025.
- Extension Workshop — guide de migration MV3 : en MV3, `wasm-unsafe-eval`
  est obligatoire dans la CSP pour utiliser WebAssembly.
- MDN / compatibilité : `content_scripts` avec `world: "MAIN"` supporté
  depuis Firefox 128.

## Firefox pour Android

Le paquet Firefox (MV2 recommandé, MV3 possible) est maintenant marqué
compatible Android dans son manifeste (`browser_specific_settings.gecko_android`).
Il faut Firefox pour Android **142 ou plus**.

1. Ouvre Firefox sur Android, puis **Modules complémentaires**.
2. Installe VoiceMaude depuis addons.mozilla.org (AMO), ou charge le zip
   MV2 via le mode développeur.
3. La popup est accessible par **Modules complémentaires → VoiceMaude →
   Paramètres** (`options_ui`), car Android n'a pas la barre d'outils du
   bureau.
4. Le premier usage télécharge les modèles (environ 176 Mo). Utilise le
   Wi-Fi et garde Firefox ouvert pendant le téléchargement.

Limites mobiles connues :

- `AudioWorklet` est supporté depuis Firefox Android 79 ; `getUserMedia`
  audio dépend de la version et de l'appareil.
- Le contexte audio doit être à 48 kHz. Si Android impose 44,1 kHz,
  l'extension refuse de démarrer : c'est volontaire, le moteur MeanVC2
  n'a pas été validé à une autre fréquence.
- Le cache IndexedDB de 176 Mo peut être évincé par Android si le
  stockage est plein.
- Ce zip n'est **pas** un paquet Apple/Safari. L'App Store n'accepte pas
  les extensions Firefox. Pour Safari/iOS, il faut un projet Safari Web
  Extension séparé (Xcode + compte Apple Developer).
