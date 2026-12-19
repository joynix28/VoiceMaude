# VoiceMaude

**Conversion vocale locale, en temps réel, par Beatrice 2.0.**
Android, Windows, Linux et macOS. Ta voix est convertie sur ton
appareil : aucun audio n'est envoyé sur un serveur.

VoiceMaude est un fork de **Voracle** par Foxy (fox3000foxy), renommé et
refondu par **Joy (joynix28)** : interface Android Compose Material 3,
guide d'installation multi-marques (dont Xiaomi), micro virtuel
Shizuku, bouton flottant, mode Appel, et applications desktop
Windows/Linux/macOS à la même identité visuelle.

## Sommaire

- [Ce que fait VoiceMaude](#ce-que-fait-voicemaude)
- [Télécharger](#télécharger)
- [Android](#android)
- [Desktop Windows / Linux / macOS](#desktop-windows--linux--macos)
- [Voix et packs de voix](#voix-et-packs-de-voix)
- [Xiaomi : « Paramètres restreints »](#xiaomi--paramètres-restreints)
- [Shizuku et redémarrage](#shizuku-et-redémarrage)
- [Mode Appel (VoIP seulement)](#mode-appel-voip-seulement)
- [Extensions navigateur (legacy)](#extensions-navigateur-legacy)
- [Modèles](#modèles)
- [Limites honnêtes](#limites-honnêtes)
- [Dépannage](#dépannage)
- [Crédits et licence](#crédits-et-licence)
- [Structure du dépôt](#structure-du-dépôt)

## Ce que fait VoiceMaude

- **Conversion locale Beatrice 2.0**, en temps réel, sans cloud.
- **15 voix intégrées** au pitch par défaut calibré : Skye, Sébastien,
  Axel, Harper, Quinn, Justus, Solara, Lina, Maelle, Malo, Noe, Siwis,
  Tom, Tristan, Zoe. Pitch réglable en direct (−12 à +12 demi-tons,
  ajouté au pitch calibré de la voix).
- **Packs de voix importables** : importe un pack Beatrice (.zip),
  mets-le à jour en le réimportant, supprime-le sans toucher aux voix
  intégrées. Les packs Voracle sont compatibles.
- **Micro virtuel Android** via Shizuku : les applications voient la
  voix convertie comme un micro classique (expérimental, selon
  l'appareil).
- **Réduction de bruit RNNoise** avant/après conversion, avec forces
  réglables.
- **Breath gate** : atténue les respirations entre les phrases
  (détection Silero locale, désactivé par défaut).
- **Ambiances environnementales** : forêt, pluie, appartement… derrière
  ta voix convertie (24/48 kHz).
- **Choix du micro et de la sortie**, volumes d'entrée/sortie, graves
  et aigus, fréquence de sortie.
- **Android** : guide multi-marques, notification persistante, bouton
  flottant, mode Appel VoIP, choix du micro Standard / Comme
  l'enregistreur / Brut sans antibruit, interface français/anglais.
- **Desktop** : Windows, Linux et macOS, interface en 16 langues.

## Télécharger

Dans les [Releases](https://github.com/joynix28/VoiceMaude/releases) :

- **Android** (ARM64, Android 8+) : `VoiceMaude-debug.apk`
  (dernière build, pré-release `latest`) ou l'APK de la release
  versionnée. APK debug : si Android refuse la mise à jour par-dessus
  une ancienne version (clé de signature différente), désinstalle
  l'ancienne d'abord — tes réglages seront perdus.
- **Windows** (x64 AVX2 ou SSE2, ARM64) : archive ZIP, décompresse et
  lance `voicemaude-desktop.exe`. Garde le dossier `models/` et
  `environmental/` à côté de l'exécutable.
- **Linux** (x64 AVX2 ou SSE2, ARM64) : archive tar.gz, décompresse et
  lance `./voicemaude-desktop`. Sur Debian/Ubuntu il faut les paquets
  Qt 6, PulseAudio et libsamplerate (voir `desktop/README.md`).
- **macOS** (Intel et Apple Silicon) : archive de l'application,
  **non notarisée** : au premier lancement, clic droit → **Ouvrir**
  (ou Réglages Système → Confidentialité et sécurité → Ouvrir quand
  même). Garde `models/` et `environmental/` à côté de l'application
  comme indiqué dans `desktop/README.md`.

Choisis AVX2 si ton processeur x64 le supporte (la plupart depuis
2013), SSE2 pour les très vieux processeurs.

## Android

1. Télécharge l'APK depuis les Releases et installe-la (autorise
   l'installation depuis l'application de téléchargement si Android le
   demande).
2. Lance VoiceMaude, accorde **microphone** et **notifications**.
3. Choisis ta voix (Skye par défaut) dans l'onglet **Voix**.
4. Pour le micro virtuel, suis le **guide intégré** (onglet Guide) :
   il adapte les étapes à ta marque (Samsung, Xiaomi, Pixel, OnePlus,
   Oppo) — Shizuku, service d'accessibilité, batterie, affichage
   par-dessus.
5. Arme le micro virtuel, puis lance l'enregistrement dans ton
   application. Utilise des écouteurs pour éviter le larsen.

L'écoute locale (sans micro virtuel) ne demande ni Shizuku ni le
service d'accessibilité.

### Choix du micro

Dans **Réglages → Micro** : **Standard** (par défaut, recommandé sur
la plupart des téléphones), **Comme l'enregistreur**, ou **Brut, sans
antibruit** pour les téléphones — notamment certains Xiaomi — où
l'antibruit système dégrade la voix. Le volume peut être plus faible en
mode Brut. Si un mode n'est pas supporté, VoiceMaude revient
automatiquement à une source compatible. Le changement s'applique au
prochain démarrage de la capture.

## Desktop Windows / Linux / macOS

L'application desktop convertit ton micro en direct et joue le
résultat sur la sortie audio choisie, avec les mêmes 15 voix, packs
importables, pitch, RNNoise, breath gate et ambiances que sur Android.
Interface en 16 langues (suit la langue du système).

**Limite honnête : il n'y a pas de micro virtuel système sur desktop.**
La voix convertie sort sur tes haut-parleurs/casque ; pour l'envoyer
dans Discord, OBS ou un jeu, il faut un câble audio virtuel tiers
(VB-Cable sous Windows, BlackHole sous macOS, module loopback
PulseAudio/PipeWire sous Linux) et router la sortie de VoiceMaude
dedans. Sur Android, le micro virtuel Shizuku fait ce travail.

Détails d'installation par système : `desktop/README.md`.

## Voix et packs de voix

- Les 15 voix intégrées sont dans l'onglet **Voix** (Android) ou la
  liste des voix (desktop). Chaque voix a un pitch par défaut calibré ;
  ton réglage de pitch s'ajoute dessus.
- **Importer un pack** : écran Voix → « Importer un pack de voix
  (.zip) ». Ses voix s'ajoutent à la liste, avec leurs icônes si le
  pack en fournit. Réimporter le même pack le met à jour. La corbeille
  à côté d'une voix de pack supprime tout le pack.
- Créer ton propre pack : `docs/create-voice-pack.md` et
  `tools/create-voice-pack.py`. Format : `docs/voice-packs.md`.
- **Depuis la 1.x** : Siwis et Tom existent dans les voix intégrées
  Beatrice. Jessica, Pierre et les anciens profils custom MP3/WAV
  n'existent plus (ancien moteur) : la sélection retombe sur Skye.

## Xiaomi : « Paramètres restreints »

Sur Xiaomi (MIUI / HyperOS), une application installée hors Play Store
**ne peut pas activer un service d'accessibilité** tant que les
« Paramètres restreints » ne sont pas autorisés. C'est l'étape
bloquante pour le micro virtuel sur Xiaomi.

1. **Paramètres → Applis → VoiceMaude → autoriser « Paramètres
   restreints »** (sur certaines versions, dans le menu ⋮ en haut à
   droite de la fiche de l'application).
2. Installe Shizuku et démarre-le en mode ADB sans fil.
3. Dans Shizuku, autorise VoiceMaude.
4. Active le service d'accessibilité VoiceMaude.
5. **Paramètres → Applis → VoiceMaude → Économie de batterie →
   « Sans restriction »**, et active le **démarrage automatique**.
6. Dans VoiceMaude, arme le micro virtuel puis lance l'enregistrement
   dans ton application.

Le guide intégré affiche cette étape en avant sur Xiaomi, avec un
bouton qui ouvre directement la fiche de l'application.

## Shizuku et redémarrage

Après un redémarrage du téléphone, VoiceMaude remet le micro virtuel
en état **sans jamais démarrer la conversion toute seule** :

- **Shizuku sain et route armée avant le redémarrage** : le micro
  virtuel est ré-armé seul (état « prêt »), il ne reste qu'à toucher
  **Convertir**.
- **Shizuku absent ou permission perdue** : une notification te
  prévient d'ouvrir VoiceMaude pour reconnecter, avec le bouton
  **« Tester / réautoriser Shizuku »** dans les réglages.
- **Route non armée avant le redémarrage** : rien ne se passe.

Désactive aussi l'optimisation de la batterie pour VoiceMaude **et**
pour Shizuku.

## Mode Appel (VoIP seulement)

Le mode Appel concerne les **appels VoIP** (WhatsApp, Discord,
Telegram, Meet…). Active le micro virtuel **avant** de lancer l'appel.
Si l'appli propose un choix de micro, sélectionne « VoiceMaude
Virtual Microphone ». Garde VoiceMaude en arrière-plan et mets un
casque. Le résultat dépend du constructeur.

**Limite honnête : l'injection dans un appel téléphonique classique
(SIM/GSM) est impossible sans root.** VoiceMaude te prévient et ne
fait rien d'autre pendant ces appels.

## Extensions navigateur (legacy)

Les extensions Chrome/Firefox de la 1.x utilisent l'ancien moteur
MeanVC2. Elles ne sont plus construites ni mises à jour depuis la 2.0
(voir `extension/LEGACY.md`). Utilise l'application Android ou desktop.

## Modèles

Moteur Beatrice 2.0, poids des 15 voix (~60 Mo) intégrés à l'APK et
aux paquets desktop, vérifiés par SHA-256. Détail, source et
reconstitution : `MODELS.md`. Tout tourne hors ligne après
l'installation.

## Limites honnêtes

- **Micro virtuel Android expérimental** : l'arbitrage du micro
  Android peut empêcher l'enregistrement simultané ; pas garanti sur
  tous les appareils ni toutes les marques.
- **Appels SIM/GSM** : injection impossible sans root (voir Mode
  Appel).
- **Desktop sans micro virtuel système** : câble audio virtuel tiers
  nécessaire pour Discord/OBS/jeux.
- **macOS non notarisé** : premier lancement par clic droit → Ouvrir.
- **APK debug** : pas de signature Play Store ; une mise à jour peut
  exiger de désinstaller l'ancienne version si la clé debug a changé.
- **Qualité** : Beatrice 2.0 est un modèle léger temps réel, pas un
  clonage d'identité. Le résultat dépend de ta voix, de ton micro et
  du pitch choisi.
- **Langues** : interface Android français/anglais, desktop 16
  langues.

## Dépannage

### « Audio déjà en cours d'utilisation »

Android n'autorise qu'un seul client à capturer le micro physique à la
fois. Ferme l'application qui enregistre déjà, arme le micro virtuel
dans VoiceMaude **avant** de lancer l'enregistrement dans l'autre
application, puis réessaie. Sur Xiaomi, vérifie les « Paramètres
restreints ».

### Shizuku ne démarre plus après un redémarrage

Ouvre VoiceMaude, utilise **« Tester / réautoriser Shizuku »** dans les
réglages, et vérifie que l'optimisation de la batterie est désactivée
pour Shizuku et VoiceMaude.

### La voix convertie ne sort pas

Vérifie que l'application cible utilise bien le micro virtuel
VoiceMaude, que tu as touché **Convertir** (le micro armé seul ne
convertit pas), et utilise des écouteurs pour éviter le larsen.

### L'application se ferme en arrière-plan

Désactive l'optimisation de la batterie pour VoiceMaude et Shizuku, et
autorise le démarrage automatique (Xiaomi / OnePlus / Oppo).

### macOS refuse d'ouvrir l'application

C'est la notarisation manquante, pas un virus : clic droit sur
l'application → **Ouvrir**, puis confirme. Si macOS bloque encore :
Réglages Système → Confidentialité et sécurité → **Ouvrir quand même**.

## Crédits et licence

**VoiceMaude — par Joy (joynix28), d'après Voracle par Foxy
(fox3000foxy).** Un immense merci à Foxy pour le moteur de conversion
vocale locale et le travail d'ingénierie rendu public. Si tu apprécies
VoiceMaude, remercie aussi l'auteur original :
https://github.com/fox3000foxy/Voracle

Licence VoiceMaude : voir `LICENSE` (usage libre, y compris
commercial, modification libre, attribution obligatoire à Joy et à
Foxy pour l'amont). Le code repris de Voracle est sous Apache-2.0
(voir `NOTICE`) ; Beatrice, le port Kotlin d'IchiGirl (MIT), RNNoise,
Silero VAD, Opus/Ogg et les poids de voix gardent leurs licences
propres. Ne redistribue que les voix dont tu as les droits.

## Structure du dépôt

- `android/` : application Android (Kotlin/Compose, package
  `com.joynix28.voicemaude`, version 2.0.0).
- `desktop/` : application desktop Qt 6 (Windows, Linux, macOS).
- `engine/` : moteur Beatrice 2.0 partagé, breath gate Silero,
  ambiances, codecs Opus/Ogg.
- `tools/` : stage du pack officiel, création de packs de voix.
- `templates/voice-pack/` : modèle de pack de voix.
- `docs/` : packs de voix, création de pack, localisation, breath gate.
- `extension/`, `web/` : legacy 1.x (ancien moteur), non maintenus.
- `MODELS.md` : modèles, source, vérification.
