#!/usr/bin/env python3
"""Valide (et convertit) un embedding locuteur MeanVC2 candidat.

CE N'EST PAS UN EXTRACTEUR : il ne produit aucun embedding à partir d'un
audio. Il contrôle uniquement le FORMAT d'un vecteur déjà produit par un
encodeur locuteur compatible (voir README.md de ce dossier) :
  - exactement 256 float32, valeurs finies (pas de NaN/inf) ;
  - entrée .npy v1 (dtype <f4) ou .f32 brut (little-endian) ;
  - sortie .f32 de 1024 octets + SHA-256 à recopier dans voices.json.

Usage :
  python3 validate_embedding.py candidat.npy --out ma_voix.f32
  python3 validate_embedding.py ma_voix.f32
  python3 validate_embedding.py voices/skye.f32 --check-sha256 3542dfa2...

Dépendances : aucune (stdlib uniquement, pas de numpy).
"""
import argparse
import hashlib
import struct
import sys

EXPECTED_COUNT = 256
EXPECTED_BYTES = EXPECTED_COUNT * 4  # 1024 octets


def fail(message: str) -> "SystemExit":
    print(f"ERREUR : {message}", file=sys.stderr)
    return SystemExit(2)


def parse_npy_v1(data: bytes) -> list:
    """Parse minimal d'un NPY v1, dtype <f4, sans numpy."""
    if len(data) < 10 or data[:6] != b"\x93NUMPY":
        raise ValueError("pas un fichier NPY (magic absent)")
    if data[6] != 1:
        raise ValueError(f"version NPY {data[6]} non prise en charge (v1 attendue)")
    header_len = struct.unpack("<H", data[8:10])[0]
    header = data[10:10 + header_len].decode("latin1")
    if "'<f4'" not in header and '"<f4"' not in header and "<f4" not in header:
        raise ValueError(f"dtype attendu <f4 (float32 little-endian), en-tête : {header.strip()}")
    # Forme : (256,) ou (1, 256) — on accepte, on aplatira.
    body = data[10 + header_len:]
    if len(body) != EXPECTED_BYTES:
        raise ValueError(
            f"corps NPY : {len(body)} octets, attendus {EXPECTED_BYTES} "
            f"(256 float32). Vérifiez la forme du tableau."
        )
    return list(struct.unpack("<256f", body))


def parse_f32(data: bytes) -> list:
    if len(data) != EXPECTED_BYTES:
        raise ValueError(
            f"fichier .f32 : {len(data)} octets, attendus {EXPECTED_BYTES} "
            f"(256 float32 little-endian)."
        )
    return list(struct.unpack("<256f", data))


def validate(values: list) -> list:
    if len(values) != EXPECTED_COUNT:
        raise ValueError(f"{len(values)} valeurs, attendues {EXPECTED_COUNT}")
    bad = [i for i, v in enumerate(values) if v != v or v in (float("inf"), float("-inf"))]
    if bad:
        raise ValueError(f"valeurs non finies (NaN/inf) aux index : {bad[:10]}")
    return values


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", help="fichier .npy (v1, <f4) ou .f32 brut")
    parser.add_argument("--out", help="écrire le .f32 validé (1024 o) à ce chemin")
    parser.add_argument("--check-sha256", help="SHA-256 attendu (vérification contre le catalogue)")
    args = parser.parse_args()

    try:
        with open(args.input, "rb") as fh:
            data = fh.read()
    except OSError as exc:
        print(f"ERREUR : lecture impossible : {exc}", file=sys.stderr)
        return 2

    try:
        values = parse_npy_v1(data) if data[:6] == b"\x93NUMPY" else parse_f32(data)
        validate(values)
    except ValueError as exc:
        print(f"ERREUR : {exc}", file=sys.stderr)
        return 2

    raw = struct.pack("<256f", *values)
    sha256 = hashlib.sha256(raw).hexdigest()
    mean_abs = sum(abs(v) for v in values) / len(values)
    print(f"OK : {EXPECTED_COUNT} float32, toutes finies.")
    print(f"  moyenne |v| : {mean_abs:.4f} | min : {min(values):.4f} | max : {max(values):.4f}")
    print(f"  sha256   : {sha256}")
    print(f"  taille   : {len(raw)} octets")

    if args.check_sha256:
        expected = args.check_sha256.strip().lower()
        if sha256 == expected:
            print("  SHA-256 conforme au catalogue.")
        else:
            print(f"ERREUR : SHA-256 différent de celui attendu ({expected}).", file=sys.stderr)
            return 2

    if args.out:
        try:
            with open(args.out, "wb") as fh:
                fh.write(raw)
        except OSError as exc:
            print(f"ERREUR : écriture impossible : {exc}", file=sys.stderr)
            return 2
        print(f"  écrit    : {args.out} ({len(raw)} octets)")

    print("Rappel : ce script ne prouve PAS que l'embedding correspond à une")
    print("voix donnée — seule une validation A/B contre le moteur (voracle-cli")
    print("ou l'app) peut le faire. Voir README.md.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
