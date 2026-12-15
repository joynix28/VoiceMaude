# VoiceMaude

Conversion vocale locale, en temps réel, par MeanVC2 et Vocos.
Choisis l'une des **onze voix** : les sept originales (Skye, Sébastien,
Axel, Harper, Quinn, Justus, Solara) et quatre voix françaises Piper
(Siwis, Jessica, Tom, Pierre). Six anciennes variantes interpolées
restent dans le catalogue pour compatibilité mais ne sont plus
proposées, car une interpolation linéaire d'embeddings peut dégrader
le réalisme. Ta voix réelle est convertie sur ton
appareil, avant d'être envoyée à l'application ou au site qui utilise
ton micro.

VoiceMaude est un fork de **Voracle** par Foxy (fox3000foxy), renommé et
refondu par **Joy (joynix28)** : interface Android refaite en
Kotlin/Compose Material 3, guide d'installation multi-marques (dont
Xiaomi), resynchronisation Shizuku après redémarrage, notification
persistante, bouton flottant, et mode Appel inspiré d'Androcord.

> **État du projet — 09/12/2026.** Première version en cours de
> préparation. **Aucune APK ni extension n'a encore été publiée et rien
> n'a été compilé** (ni en local ni en CI) : le premier build CI
> démarrera dès que ce dépôt sera poussé sur GitHub.
> Modèles ONNX (184 Mo), embeddings des voix et RNNoise sont
> désormais récupérés et vérifiés (voir « Limites honnêtes »).
> Ce README décrit le fonctionnement visé ; les liens de
> téléchargement ci-dessous pointeront vers la première release dès
> qu'elle existera.

## Sommaire

- [Ce que fait VoiceMaude](#ce-que-fait-voicemaude)
- [Android](#android)
- [Xiaomi : « Paramètres restreints »](#xiaomi--paramètres-restreints-)
- [Shizuku et redémarrage](#shizuku-et-redémarrage)
- [Mode Appel (VoIP seulement)](#mode-appel-voip-seulement)
- [Voix custom / Import MP3](#voix-custom--import-mp3)
- [Chrome / Edge / Brave](#chrome--edge--brave)
- [Firefox](#firefox)
- [Modèles](#modèles)
- [Limites honnêtes](#limites-honnêtes)
- [Dépannage](#dépannage)
- [Crédits et licence](#crédits-et-licence)
- [Structure du dépôt](#structure-du-dépôt)

## Ce que fait VoiceMaude

- **Conversion locale.** L'audio est converti sur ton appareil (modèles
  ONNX MeanVC2 + vocodeur Vocos sur Android, WASM dans le navigateur).
  Aucun audio n'est envoyé sur un serveur.
- **Micro virtuel.** Sur Android, VoiceMaude injecte la voix convertie
  dans un micro virtuel que les applications voient comme un micro
  classique. Dans le navigateur, l'extension ajoute un micro
  « VoiceMaude Virtual Microphone » dans la liste des micros du site.
- **Onze voix incluses**, avec réglages en direct : hauteur (pitch
  −12 à +12 demi-tons), volumes d'entrée/sortie, réduction de bruit
  RNNoise (avant/après conversion), étapes ODE.
- **Notification persistante** de contrôle du micro virtuel et
  **bouton flottant** déplaçable (armer / couper sans rouvrir l'app).
- **Mode Appel** pour les appels VoIP (voir ci-dessous).
- **Voix custom** par transformation d'une des sept voix (voir
  ci-dessous) — pas un clonage d'identité.

## Aperçus de l'interface

> **Aperçu d'interface — pas une capture de l'app installée.** Les
> visuels ci-dessous sont des mockups SVG rendus fidèlement à partir du
> code Compose (titres, libellés et valeurs par défaut), faute
> d'émulateur ou d'appareil disponible ici. Ils montrent la disposition
> des écrans, pas le rendu réel sur le Xiaomi 15.

- **Accueil** — [docs/screenshots/home.svg](docs/screenshots/home.svg) : état par défaut (Skye, « Arrêté », pitch 0 st, entrée 100 %, sortie 80 %, RNNoise entrée off / sortie on, bouton « Configurer le micro virtuel »).
- **Voix** — [docs/screenshots/voices.svg](docs/screenshots/voices.svg) : les 11 voix proposées, Skye « Actuelle », réglages de la voix (hauteur, gains, graves/aigus).
- **Réglages** — [docs/screenshots/settings.svg](docs/screenshots/settings.svg) : 48 kHz, étapes ODE 2, buffer 350 ms, Système, À propos.
- **Guide** — [docs/screenshots/guide.svg](docs/screenshots/guide.svg) : marque Xiaomi sélectionnée, étapes Xiaomi + 5 cartes.

Légendes et écarts assumés (polices, retours à la ligne) :
[docs/screenshots/README.md](docs/screenshots/README.md). Le générateur
est conservé dans [docs/screenshots/generate.py](docs/screenshots/generate.py).

## Android

**Prérequis :** appareil ARM64, Android 8 ou plus. La première APK
sera publiée ici : <https://github.com/joynix28/VoiceMaude/releases/tag/latest>
(fichier `VoiceMaude-debug.apk`).

1. Télécharge l'APK depuis la release et ouvre-la. Autorise
   l'installation depuis l'application de téléchargement si Android le
   demande.
2. Lance VoiceMaude et accorde les autorisations **microphone** et
   **notifications**.
3. Choisis ta voix (Skye par défaut).
4. Suis le **guide intégré** (onglet Guide) : il adapte les étapes à ta
   marque (Samsung, Xiaomi, Pixel, OnePlus, Oppo) — Shizuku, service
   d'accessibilité, batterie, affichage par-dessus.
5. Arme le micro virtuel, puis lance l'enregistrement dans ton
   application (par exemple l'enregistreur vocal). Utilise des
   écouteurs pour éviter le larsen.

La première utilisation embarque les modèles dans l'APK (environ
184 Mo) : l'application fonctionne ensuite hors ligne.

### Micro virtuel (expérimental)

Le micro virtuel passe par **Shizuku** et par le **service
d'accessibilité** VoiceMaude :

1. Installe [Shizuku](https://shizuku.rikka.app/) et démarre-le en mode
   ADB (sans fil ou par câble, selon ton appareil).
2. Dans Shizuku, autorise VoiceMaude.
3. Active le service d'accessibilité VoiceMaude
   (Paramètres → Accessibilité → VoiceMaude).
4. Dans VoiceMaude, arme le micro virtuel puis lance l'enregistrement
   dans ton application cible.
5. Touche **Convertir** dans la notification pour démarrer la
   conversion, **Arrêter** pour la couper.

Shizuku n'est pas nécessaire pour l'écoute locale (monitoring avec
écouteurs).

### Nouveauté 1.1.1 : choix du micro

Dans **Réglages → Micro**, tu peux choisir comment VoiceMaude capte ta
voix : **Standard** (par défaut, comportement inchangé et recommandé sur
la plupart des téléphones), **Comme l'enregistreur**, ou **Brut, sans
antibruit** pour les téléphones — notamment certains Xiaomi — où
l'antibruit système dégrade la voix. Le volume peut être plus faible en
mode Brut. Si un mode n'est pas supporté ou échoue au démarrage, VoiceMaude
revient automatiquement à une source compatible. Le changement s'applique
au prochain démarrage de la capture.

## Xiaomi : « Paramètres restreints »

Sur Xiaomi (MIUI / HyperOS), une application installée hors Play Store
**ne peut pas activer un service d'accessibilité** tant que les
« Paramètres restreints » ne sont pas autorisés. Sans cette étape,
Shizuku ne peut pas démarrer le micro virtuel — c'est l'étape
bloquante sur Xiaomi.

1. **Paramètres → Applis → VoiceMaude → autoriser « Paramètres
   restreints »** (sur certaines versions, le réglage est dans le menu
   ⋮ en haut à droite de la fiche de l'application).
2. Installe Shizuku et démarre-le en mode ADB sans fil.
3. Dans Shizuku, autorise VoiceMaude.
4. Active le service d'accessibilité VoiceMaude.
5. **Paramètres → Applis → VoiceMaude → Économie de batterie →
   « Sans restriction »**, et active le **démarrage automatique**.
6. Dans VoiceMaude, arme le micro virtuel puis lance l'enregistrement
   dans ton application.

L'application te guide aussi pour cette étape : le guide intégré
affiche une carte « Paramètres restreints » mise en avant sur Xiaomi,
avec un bouton qui ouvre directement la fiche de l'application.
L'onboarding te demande de confirmer manuellement l'étape — Android
ne permet pas à une application de lire ce réglage par API.

## Shizuku et redémarrage

Après un redémarrage du téléphone, VoiceMaude remet le micro virtuel
en état **sans jamais démarrer la conversion toute seule** :

- **Shizuku sain et route armée avant le redémarrage** : le micro
  virtuel est ré-armé seul (état « prêt »). Il ne reste plus qu'à
  toucher **Convertir**.
- **Shizuku absent ou permission perdue** (révocation, restauration,
  profil) : une notification te prévient d'ouvrir VoiceMaude pour
  reconnecter. La réautorisation est un geste volontaire : bouton
  **« Tester / réautoriser Shizuku »** dans Réglages → Transport, qui
  teste réellement la liaison (binder / service) et la répare si elle
  est périmée — l'application n'affiche plus « associé » à tort quand
  le téléphone a coupé ADB/Shizuku.
- **Route non armée avant le redémarrage** : rien ne se passe (pas de
  notification, pas de service).

Pour que la conversion continue en arrière-plan et après un
redémarrage, désactive aussi l'optimisation de la batterie pour
VoiceMaude **et pour Shizuku**.

## Mode Appel (VoIP seulement)

Le mode Appel ne concerne que les **appels VoIP** (WhatsApp, Discord,
Telegram, Meet…). Pour ces appels, active le micro virtuel **avant**
de lancer l'appel. Si l'appli propose un choix de micro, sélectionne
« VoiceMaude Virtual Microphone » ; sinon le routage global s'en charge.
Garde VoiceMaude en arrière-plan et mets un casque pour éviter le
larsen. Le résultat dépend encore du constructeur : ce n'est pas
vérifié sur tous les téléphones.

**Limite honnête : l'injection dans l'uplink GSM natif est impossible
sans root / application système.** Pendant un appel téléphonique
classique (appel SIM), VoiceMaude prévient une fois que la voix ne peut
pas être injectée, et ne fait rien d'autre. Il n'existe pas de
contournement à cette limite depuis une application normale : le chemin
audio du modem n'est pas accessible.

## Voix custom / Import MP3

Les sept voix d'origine sont conservées. Les six variantes (Malo, Noé, Tristan, Lina, Maëlle, Zoé) sont
masquées : elles étaient obtenues par interpolation linéaire, ce qui
peut produire des timbres artificiels. Siwis, Jessica, Tom et Pierre
sont quatre voix françaises générées avec Piper (MIT), puis encodées
par l’encodeur locuteur MeanVC2. Ce sont des timbres synthétiques, pas
des identités réelles. Le module d’extraction est séparé :
https://github.com/joynix28/piper-meanvc2

Le catalogue reste extensible (un embedding
`voices/<id>.f32` de 1 024 octets + une entrée dans `voices.json`).

L'import MP3/WAV a été retiré de l'interface : il ne peut pas cloner une
voix, et laisser croire le contraire serait malhonnête. Pour ajouter de
nouvelles voix, le module séparé **piper-meanvc2** synthétise une voix
Piper puis extrait un embedding MeanVC2 réel :

https://github.com/joynix28/piper-meanvc2

Réglages avancés (vérifiés dans le code amont) :

| Réglage | Application |
|---|---|
| Hauteur (pitch −12 à +12 demi-tons) | En direct |
| Volumes d'entrée / sortie | En direct |
| RNNoise avant / après (+ forces) | En direct |
| Étapes ODE | En direct |
| Fréquence de sortie | En direct (reconstruite à la volée) |
| Taille du buffer audio | Au prochain démarrage |

Absents : tempo / vitesse, aigus / graves (EQ), contrôle du formant.

## Chrome / Edge / Brave

Paquet `voicemaude-chromium-1.0.0.zip` (Manifest V3), à paraître dans la
release : <https://github.com/joynix28/VoiceMaude/releases/tag/latest>

1. Décompresse le zip dans un dossier permanent (ne le supprime pas
   après : Chrome lit les fichiers depuis ce dossier).
2. Ouvre `chrome://extensions` (Edge : `edge://extensions`).
3. Active le **mode développeur** (en haut à droite).
4. Clique sur **Charger l'extension non empaquetée** et sélectionne le
   dossier qui contient `manifest.json`.
5. Clique sur l'icône VoiceMaude, choisis ta voix, puis recharge le site
   qui utilise ton micro et sélectionne **VoiceMaude Virtual
   Microphone** dans ses réglages audio.

Pour mettre à jour : remplace le contenu du dossier par la nouvelle
version, puis clique sur « Actualiser » sur la fiche de l'extension.

Le premier usage télécharge environ 176 Mo de modèles depuis GitHub
(release `models-v1`, vérification SHA-256). Les sessions suivantes
réutilisent le cache local. C'est un micro virtuel de navigateur, pas
un périphérique système : il n'apparaît pas dans les réglages audio de
Windows/macOS/Linux et ne peut pas être choisi par une application hors
navigateur (Discord installé, OBS…).

## Firefox

Deux paquets, même cœur (voir `extension/README.md` et
`extension/BUILD-ZIPS.md`) :

| Paquet | Cible |
|---|---|
| `voicemaude-firefox-mv2-1.0.0.zip` (**recommandé**) | Firefox, Manifest V2 |
| `voicemaude-firefox-mv3-1.0.0.zip` | Firefox 128+, Manifest V3 |

Installation (identique pour MV2 et MV3) :

1. Décompresse le zip dans un dossier permanent.
2. Ouvre `about:debugging#/runtime/this-firefox`.
3. Clique sur **Charger un module complémentaire temporaire…** et
   sélectionne le fichier `manifest.json` du dossier.
4. Clique sur l'icône VoiceMaude, choisis ta voix, puis recharge le site
   et sélectionne **VoiceMaude Virtual Microphone** dans ses réglages
   audio.

L'extension est active jusqu'au redémarrage de Firefox : c'est le
fonctionnement normal d'un module temporaire (Firefox oublie les
modules non signés à chaque redémarrage, il faudra recharger le
`manifest.json`). Pour une installation durable, l'extension doit être
signée par Mozilla (addons.mozilla.org — procédure AMO, voir
`extension/README.md`).

La version MV2 est recommandée pour l'instant : Firefox continue de
supporter MV2 et sa page d'arrière-plan persistante convient mieux au
moteur WASM, qui doit rester en mémoire pendant l'appel. La version
MV3 (Firefox 128+) utilise une page d'évènement non persistante : elle
reste en vie tant qu'un micro virtuel est connecté, mais ce
comportement doit encore être vérifié en conditions réelles.

La popup contient une section « Diagnostics du moteur » (Actualiser /
Copier / Effacer) : elle affiche les journaux du moteur WASM. Utile
pour rapporter un problème : copie le contenu et envoie-le avec la
version de ton navigateur.

## Modèles

Les modèles ne sont pas versionnés dans le dépôt. Détail complet
(tailles, SHA-256, reconstitution) : [`MODELS.md`](MODELS.md).

- **5 modèles ONNX** (total ~184 Mo) : `asr.onnx` (encodeur ASR),
  `dit.onnx` (convertisseur MeanVC2), `fbank.onnx` (filtre log-mel),
  `gtm.onnx` (module MeanVC2), `vocos.onnx` (vocodeur 16 kHz).
  Source vérifiée : release publique `models-v1` de
  `fox3000foxy/Voracle` (16 assets, SHA-256 vérifiés contre
  `catalog/voices.json`).
- **7 embeddings de voix** (`voices/*.f32`, 1 024 octets chacun) :
  absents du dépôt cloné et de la release `models-v1`. Piste à
  confirmer : les extraire de l'APK Voracle v1.0.1 publiée.
- Les poids des modèles gardent leurs propres licences : voir
  `docs/model-licenses/` (NOTICE, Apache-2.0, CC-BY-SA-3.0, MIT).

## Limites honnêtes

- **Aucun build réussi à ce jour (09/12/2026).** Rien n'a été compilé,
  ni en local ni en CI. Le premier build CI démarrera dès que ce dépôt
  sera poussé sur GitHub.
- **Modèles, embeddings et RNNoise — récupérés le 09/12/2026 :**
  modèles ONNX 5/5 (184 Mo, SHA vérifiés contre `catalog/voices.json`),
  embeddings des voix (7 d'origine, 6 variantes masquées, 4 Piper)
  v1.0.1), arbre RNNoise préparé sous `vendor/rnnoise/`
  (`src/rnnoise_data.c` présent, archive Debian vérifiée). Les modèles
  `.onnx` ne sont pas versionnés : le workflow les télécharge et
  vérifie leurs SHA à chaque build.
- **Micro virtuel expérimental** : l'arbitrage du microphone Android
  peut empêcher l'enregistrement simultané ; la fonctionnalité n'est
  pas garantie sur tous les appareils. Sur Samsung elle est prévue
  pour fonctionner avec Shizuku ; sur les autres marques, le résultat
  dépend de l'appareil (voir « Dépannage »).
- **Appels GSM** : uplink natif impossible sans root / app système
  (voir « Mode Appel »).
- **Voix custom** : transformation seulement, pas de clonage
  d'identité (voir « Voix custom »).
- **Extensions Firefox** : les fichiers JS/WASM/HTML/icônes ne sont
  pas encore copiés dans ce dépôt (en attente d'une confirmation
  explicite de Joy) — seuls les manifestes et la documentation
  d'assemblage sont présents.
- **Voix** : le moteur exige un contexte audio à 48 kHz dans le
  navigateur ; si le navigateur ne peut pas fournir 48 kHz, le micro
  virtuel refuse de démarrer.

## Dépannage

### « Audio déjà en cours d'utilisation » / la conversion ne démarre pas alors qu'une appli enregistre

Android n'autorise qu'un seul client à capturer le micro physique à la
fois : si une autre application enregistre déjà (appel, enregistreur,
assistant vocal), VoiceMaude ne peut pas ouvrir le micro et la
conversion ne démarre pas. C'est l'arbitrage du microphone Android,
pas un bug de l'application.

1. Ferme l'application qui utilise déjà le micro (ou termine son
   enregistrement / son appel), puis réessaie.
2. Vérifie que le micro virtuel est bien **armé** dans VoiceMaude avant
   de lancer l'enregistrement dans l'application cible — l'ordre
   compte : armer d'abord, enregistrer ensuite.
3. Si le problème persiste, touche **Arrêter** dans la notification,
   puis ré-arme le micro virtuel et relance l'enregistrement.
4. Sur Xiaomi, vérifie les « Paramètres restreints » (voir ci-dessus) :
   sans eux, le service d'accessibilité reste bloqué et le micro
   virtuel ne peut pas s'armer du tout.

### Shizuku ne démarre plus après un redémarrage

Ouvre VoiceMaude : la notification de resynchronisation t'indique la
marche à suivre. Dans **Réglages → Transport**, utilise le bouton
**« Tester / réautoriser Shizuku »** : il teste la liaison réelle et
la répare si elle est périmée. Vérifie aussi que l'optimisation de la
batterie est désactivée pour Shizuku.

### La voix convertie ne sort pas / l'application cible n'entend rien

- Vérifie que l'application cible utilise bien le micro virtuel
  (VoiceMaude) et pas le micro physique.
- Vérifie que tu as touché **Convertir** (le micro armé seul ne convertit
  pas).
- Utilise des écouteurs : sans eux, le retour audio peut créer un
  larsen et couper la capture.
- Dans le navigateur, recharge le site après avoir choisi la voix, et
  vérifie que le site a bien l'autorisation micro.

### L'extension Firefox disparaît à chaque redémarrage

Normal : un module temporaire non signé est oublié par Firefox à
chaque redémarrage. Recharge le `manifest.json` via
`about:debugging`, ou passe par la signature AMO pour une installation
durable (voir `extension/README.md`).

### L'application se ferme en arrière-plan

Désactive l'optimisation de la batterie pour VoiceMaude (et pour
Shizuku), et autorise le démarrage automatique sur Xiaomi / OnePlus /
Oppo. La notification persistante et le bouton flottant aident
l'application à rester en vie, mais ne remplacent pas ce réglage.

## Crédits et licence

**VoiceMaude — par Joy (joynix28), d'après Voracle par Foxy
(fox3000foxy).**

VoiceMaude n'existerait pas sans Voracle. Un immense merci à
**Foxy (fox3000foxy)** pour le moteur de conversion vocale locale, le
travail de recherche et d'ingénierie qui l'accompagne, et pour avoir
rendu ce code public. Si tu apprécies VoiceMaude, pense à remercier
aussi l'auteur original : <https://github.com/fox3000foxy/Voracle>

Licence : voir [`LICENSE`](LICENSE) (français + anglais). En résumé :
usage libre, y compris commercial, et modification libre, avec
**attribution obligatoire** à Joy (joynix28) — et à Foxy pour l'amont.
Si tu distribues publiquement VoiceMaude ou une version modifiée,
merci d'en informer Joy (par exemple en ouvrant une issue sur le
dépôt) : c'est une demande de courtoisie, pas une condition bloquante.

Les poids des modèles de conversion vocale (fichiers `.onnx` et
embeddings `.f32`) restent soumis à leurs propres licences — la licence
VoiceMaude ne les couvre pas. Voir `docs/model-licenses/` et
[`MODELS.md`](MODELS.md).

## Structure du dépôt

- `android/` : application Android (Gradle 8.9, JDK 17/21, SDK 35,
  AGP 8.7.3, `applicationId` `com.joynix28.voicemaude`, version 1.0.0,
  ARM64 uniquement, minSdk 26)
- `engine/` : moteur C++ d'inférence
- `extension/chromium/` : extension Manifest V3 (Chrome, Edge, Brave…)
- `extension/firefox-mv2/` et `extension/firefox-mv3/` : extensions
  Firefox (MV2 recommandée, MV3 = Firefox 128+)
- `catalog/voices.json` : catalogue des 5 modèles + 17 entrées (11 proposées) (tailles,
  SHA-256)
- `docs/model-licenses/` : licences des modèles (NOTICE, Apache-2.0,
  CC-BY-SA-3.0, MIT)
- `MODELS.md` : état et sources des modèles, vérifications SHA-256
- `JOURNAL.md` : journal du projet (décisions, blocages, vérifications)
