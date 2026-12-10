# Voice factory

Le code d'extraction **Piper TTS → embedding MeanVC2** vit désormais dans son
propre projet :

https://github.com/joynix28/piper-meanvc2

Il est séparé de VoiceMaude pour rester réutilisable comme module autonome :
synthèse Piper, ré-échantillonnage 16 kHz, encodeur locuteur MeanVC2
(WavLM + ECAPA), sortie `.f32` 1 024 octets, SHA-256, vérification `gtm.onnx`.

Ce dépôt VoiceMaude ne conserve que les embeddings déjà générés dans
`catalog/voices/` et `android/app/src/main/assets/voices/`.
