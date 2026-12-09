# Aperçus d'interface VoiceMaude

> **Ce ne sont pas des captures de l'app installée.** Chaque visuel est un
> fichier SVG dessiné à la main à partir du code Compose
> (`ui/home/HomeScreen.kt`, `ui/voices/VoicesScreen.kt`,
> `ui/settings/SettingsScreen.kt`, `ui/guide/GuideScreen.kt`) et des
> libellés exacts de `res/values/strings.xml`. Aucun émulateur ni appareil
> n'a été utilisé. Chaque SVG porte le surtitre
> « Aperçu d'interface — pas une capture de l'app installée ».
>
> Couleurs : thème sombre Material 3 du projet (`ui/theme/Color.kt`,
> palette de repli seed sarcelle) — fond `#0B0F14`, sarcelle `#00D4B3`,
> primaire sombre `#5EEAD4`. Sur un appareil Android 12+, la couleur
> dynamique (Material You) peut modifier ces teintes.
>
> Chaque SVG montre le **contenu défilant complet** de l'écran (pas un seul
> viewport), barre de navigation inférieure comprise
> (Accueil / Voix / Réglages / Guide). Régénération :
> `python3 generate.py` (dans ce dossier).

## home.svg — Accueil

Montre l'écran dans son état par défaut (arrêt, voix Skye) : titre
« VoiceMaude », sous-titre « MICROPHONE VIRTUEL / ANDROID », carte héros
(pitch « 0 st », icône d'écoute locale, « Microphone virtuel », état
« Arrêté », waveform entrée/sortie), section « Voix actuelle » (Skye,
bouton « Changer de voix »), « Contrôles » (Volume d'entrée 100 %,
Volume de sortie 80 %, badges « En direct »), « Réduction du bruit »
(Entrée désactivée / Sortie activée, intensités 100 % / 70 %),
« Microphone physique » (champ « Automatique »), boutons
« Configurer le micro virtuel » + « Ouvrir le guide », et la note
« Traitement 100 % local · VoxCore · Aucun audio n'est envoyé en ligne. »

Non vérifié / non rendu fidèlement :

- La ligne de statut dynamique sous « Arrêté » (`snapshot.statusText`,
  valeur d'exécution) n'est pas rendue — son contenu dépend de l'état
  réel du moteur.
- La waveform est dessinée plate (aucun signal à l'arrêt) ; les vraies
  traces animées n'ont pas été observées.
- La section « Microphone physique » n'apparaît dans le code que si des
  micros sont détectés ; l'aperçu la montre avec « Automatique ».
- Le bouton principal correspond à l'état « micro virtuel pas prêt »
  (configurer + guide). Les autres états (« Armer le micro virtuel »,
  « Convertir (écoute locale) », « Arrêter… ») ne sont pas représentés.
- Dans les cartes « Réduction du bruit », le badge « En direct » est
  placé sur sa propre ligne : la carte (~170 px) est trop étroite pour
  tenir libellé + valeur + badge sur une ligne — dans l'app, cette ligne
  est serrée et peut être rognée.
- L'icône d'écoute locale est dessinée désactivée ; sa disponibilité
  réelle dépend de l'état du moteur.

## voices.svg — Voix

Montre les 7 voix du catalogue (`assets/voices.json`) : Skye
(sélectionnée, badge « Actuelle »), Sebastien, Axel, Harper, Quinn,
Justus, Solara ; la note sur le chargement par VoxCore ; la carte
« Importer un MP3 / WAV » (sous-titre, avertissement « Voix custom par
transformation, pas un clonage d'identité vérifié. », source
« Nouvelle voix basée sur Skye… », bouton d'import) ; puis
« Réglages custom » : Pitch « 0 st », Volume d'entrée 100 %,
Volume de sortie 80 % (badges « En direct »), et Aigus, Graves,
Vitesse / tempo, Formant (badges « Non supporté », grisés, avec la
description « Le moteur ne prend pas encore ce réglage en charge… »).

Non vérifié / non rendu fidèlement :

- Aucune voix custom n'est montrée (aucune par défaut) ; l'écran ne
  montre donc pas de libellé de source (`sourceLabel`) ni de dialogue
  d'import (succès / indisponible / échec).
- Les 4 paramètres custom sont « Non supporté » parce que
  `VoiceEngine.supportedCustomParams()` retourne un ensemble vide
  (`EngineAdapter.kt`) — c'est l'état du code, pas une hypothèse.
- Police DejaVu (plus large que Roboto) : les libellés longs
  (« Aigus (EQ hautes fréquences) », « Graves (EQ basses fréquences) »)
  passent sur 2 lignes dans l'aperçu alors que l'app les tient
  probablement sur une ligne.

## settings.svg — Réglages

Montre la section « Audio » : « Fréquence de sortie » (champ « 48 kHz »
+ description complète), « Étapes ODE » (2, « En direct » + description),
« Buffer audio (prochain démarrage) » (350 ms, « Au prochain démarrage »
+ description), interrupteurs « Écoute locale (monitoring) » et
« Notification de contrôle du micro virtuel » (désactivés par défaut,
descriptions complètes) ; la section « Système » (4 boutons) ; la section
« À propos » (carte « VoiceMaude 1.0.0-voicemaude… »).

Non vérifié / non rendu fidèlement :

- Le curseur de buffer n'apparaît dans le code que sur SDK ≥ 31
  (le Xiaomi 15 est en SDK 35 : il est montré ici).
- Les libellés longs passent sur 2 lignes dans l'aperçu (police DejaVu
  plus large que Roboto), notamment « Buffer audio (prochain
  démarrage) » — dans l'app, le libellé tient probablement sur 2 lignes
  aussi, mais la coupure peut différer.
- Les actions des boutons Système (ouverture des réglages Android) et
  le rendu réel des descriptions longues n'ont pas été vérifiés sur
  appareil.

## guide.svg — Guide

Montre le guide avec la marque Xiaomi sélectionnée (marque par défaut
sur Xiaomi, `defaultBrand()`), les étapes Xiaomi complètes
(« Paramètres restreints », Shizuku, accessibilité, batterie,
démarrage automatique), puis les 5 cartes : « Shizuku : le pont
privilégié », « Xiaomi : “Paramètres restreints” » (mise en avant car
marque Xiaomi), « Service d'accessibilité », « Batterie : ne pas
optimiser », « Affichage par-dessus les autres applis », chacune avec
son texte et son bouton d'ouverture des réglages.

Non vérifié / non rendu fidèlement :

- Seules les étapes Xiaomi sont rendues ; les étapes Samsung, Pixel,
  OnePlus et Oppo (dans `strings.xml`) ne sont pas représentées.
- Les chips de marque sont dessinées sur 2 lignes pour rester lisibles ;
  le code utilise une `Row` simple (sans défilement ni retour à la
  ligne) — sur un écran étroit, les dernières chips peuvent être
  rognées dans l'app.
- Les chemins de réglages par marque sont les chemins documentés
  habituels ; la formulation exacte varie selon les versions de
  surcouche — à vérifier sur le Xiaomi 15 (voir `NOTES-UI.md`).
- Les deep links des boutons n'ont pas été testés.
