#!/usr/bin/env python3
"""VoiceMaude / Voracle — fabrique un embedding MeanVC2 depuis une voix Piper.

Ce script ne fait PAS d'entraînement. Il :
  1. synthétise un échantillon de référence avec une voix Piper déjà entraînée ;
  2. ré-échantillonne l'audio à 16 kHz mono ;
  3. passe l'échantillon dans l'encodeur locuteur officiel MeanVC2
     (WavLM-Large + ECAPA-TDNN, export ONNX) ;
  4. écrit un embedding .f32 de 256 float32 (1 024 octets) + son SHA-256.

Le résultat est compatible avec gtm.onnx et les 5 modèles MeanVC2 de
VoiceMaude/Voracle. C'est une vraie voix encodée, pas une interpolation
linéaire de deux embeddings existants.

Dépendances :
  python3 -m pip install piper-tts onnxruntime numpy

Exemple :
  python3 tools/voice-factory/piper_embed.py \
    --piper-bin ~/.local/bin/piper \
    --piper-model /models/fr_FR-siwis-medium.onnx \
    --piper-config /models/fr_FR-siwis-medium.onnx.json \
    --speaker-encoder /models/speaker.int8.onnx \
    --out android/app/src/main/assets/voices/siwis.f32 \
    --text "Bonjour, je teste une voix française claire et naturelle."

Licences : les voix Piper utilisées ici sont MIT (rhasspy/piper-voices).
L'encodeur locuteur MeanVC2 est CC BY-SA 3.0 (Microsoft UniSpeech WavLM +
ECAPA-TDNN, export kiarina/MeanVC2-ONNX). Les graphes MeanVC2 sont
Apache-2.0. Conserve les notices et attributions dans ton dépôt.
"""
from __future__ import annotations

import argparse
import hashlib
import subprocess
import sys
import tempfile
import wave
from pathlib import Path

import numpy as np
import onnxruntime as ort

TARGET_RATE = 16000
MAX_SECONDS = 12
DEFAULT_TEXT = (
    "Bonjour. Je teste une voix française claire et naturelle. "
    "La musique des mots compte autant que le silence entre eux. "
    "Prenez le temps de m'écouter, puis comparez avec votre propre voix."
)


def read_wav(path: Path) -> np.ndarray:
    with wave.open(str(path), "rb") as source:
        channels = source.getnchannels()
        rate = source.getframerate()
        frames = source.readframes(source.getnframes())
    pcm = np.frombuffer(frames, dtype="<i2").astype(np.float32) / 32768.0
    if channels > 1:
        pcm = pcm.reshape(-1, channels).mean(axis=1)
    if rate != TARGET_RATE:
        ratio = rate / TARGET_RATE
        count = max(1, int(len(pcm) / ratio))
        positions = np.arange(count) * ratio
        left = np.floor(positions).astype(int)
        right = np.minimum(left + 1, len(pcm) - 1)
        fraction = positions - left
        pcm = pcm[left] * (1.0 - fraction) + pcm[right] * fraction
    return pcm[: TARGET_RATE * MAX_SECONDS]


def synthesize(args: argparse.Namespace, text: str, wav: Path) -> None:
    with tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False, encoding="utf-8") as handle:
        handle.write(text)
        text_file = Path(handle.name)
    try:
        command = [
            args.piper_bin,
            "-m", str(args.piper_model),
            "-c", str(args.piper_config),
            "-i", str(text_file),
            "-f", str(wav),
            "-s", str(args.speaker),
        ]
        if args.length_scale:
            command += ["--length-scale", str(args.length_scale)]
        subprocess.run(command, check=True)
    finally:
        text_file.unlink(missing_ok=True)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--piper-bin", default="piper")
    parser.add_argument("--piper-model", required=True, type=Path)
    parser.add_argument("--piper-config", required=True, type=Path)
    parser.add_argument("--speaker", type=int, default=0)
    parser.add_argument("--length-scale", type=float, default=None)
    parser.add_argument("--speaker-encoder", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--text", default=DEFAULT_TEXT)
    parser.add_argument("--check-gtm", type=Path, default=None,
                        help="Chemin optionnel vers gtm.onnx pour vérifier la compatibilité")
    args = parser.parse_args()

    with tempfile.TemporaryDirectory(prefix="voicemaude-piper-") as temp:
        wav = Path(temp) / "reference.wav"
        synthesize(args, args.text, wav)
        pcm = read_wav(wav)

    if pcm.size < TARGET_RATE:
        print("Échantillon trop court pour l'encodeur locuteur", file=sys.stderr)
        return 2

    session = ort.InferenceSession(str(args.speaker_encoder), providers=["CPUExecutionProvider"])
    input_name = session.get_inputs()[0].name
    embedding = session.run(None, {input_name: pcm.reshape(1, -1).astype(np.float32)})[0][0]
    embedding = np.asarray(embedding, dtype="<f4")
    if embedding.shape != (256,) or not np.isfinite(embedding).all():
        print("Embedding invalide (forme ou valeurs non finies)", file=sys.stderr)
        return 2

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_bytes(embedding.tobytes())
    digest = hashlib.sha256(embedding.tobytes()).hexdigest()
    print(f"OK {args.out} ({embedding.nbytes} octets)")
    print(f"sha256 {digest}")
    print(f"norme  {float(np.linalg.norm(embedding)):.4f}")

    if args.check_gtm:
        gtm = ort.InferenceSession(str(args.check_gtm), providers=["CPUExecutionProvider"])
        name = gtm.get_inputs()[0].name
        outputs = gtm.run(None, {name: embedding.reshape(1, 256)})
        if not all(np.isfinite(output).all() for output in outputs):
            print("gtm.onnx a produit des valeurs non finies", file=sys.stderr)
            return 2
        print("gtm.onnx : sorties finies, embedding compatible")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
