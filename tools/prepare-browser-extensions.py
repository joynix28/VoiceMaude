#!/usr/bin/env python3
"""Assemble les paquets d'extension navigateur VoiceMaude.

Le dépôt ne versionne ni le runtime onnxruntime-web (~15 Mo), ni les
embeddings dans wasm/assets/ : ce script les ajoute avant le zip (CI) ou
pour un test local. Il copie aussi le cœur wasm/ de chromium/ vers les
deux paquets Firefox, qui partagent exactement le même moteur.

Usage :
  python3 tools/prepare-browser-extensions.py
  ORT_TARBALL=/tmp/onnxruntime-web-1.31.1.tgz \
      python3 tools/prepare-browser-extensions.py
"""
from __future__ import annotations

import json
import os
import shutil
import tarfile
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
EXT = ROOT / "extension"
CATALOG = ROOT / "catalog" / "voices.json"
MODELS_MANIFEST = ROOT / "catalog" / "models-manifest.json"
VOICE_DIR = ROOT / "catalog" / "voices"
LICENSES = ROOT / "docs" / "model-licenses"
ORT_VERSION = os.environ.get("ORT_VERSION", "1.31.1")
ORT_TARBALL = os.environ.get("ORT_TARBALL")

# Uniquement le runtime WASM simple (numThreads=1) utilisé par VoiceMaude.
RUNTIME_FILES = (
    "ort.wasm.min.mjs",
    "ort-wasm-simd-threaded.mjs",
    "ort-wasm-simd-threaded.wasm",
)


def fetch_ort() -> Path:
    if ORT_TARBALL:
        return Path(ORT_TARBALL)
    destination = Path(tempfile.gettempdir()) / f"onnxruntime-web-{ORT_VERSION}.tgz"
    if destination.is_file() and destination.stat().st_size > 10_000_000:
        return destination
    url = f"https://registry.npmjs.org/onnxruntime-web/-/onnxruntime-web-{ORT_VERSION}.tgz"
    print(f"Téléchargement {url}")
    urllib.request.urlretrieve(url, destination)
    return destination


def extract_ort_dist(tarball: Path, workdir: Path) -> Path:
    with tarfile.open(tarball) as archive:
        archive.extractall(workdir, filter="data")
    dist = workdir / "package" / "dist"
    missing = [name for name in RUNTIME_FILES if not (dist / name).is_file()]
    if missing:
        raise SystemExit(f"onnxruntime-web : fichiers manquants {missing}")
    return dist


def copied_wasm_source() -> Path:
    return EXT / "chromium" / "wasm"


def prepare(ext_dir: Path, dist: Path, catalog: dict, models: dict) -> None:
    wasm = ext_dir / "wasm"
    if ext_dir.name != "chromium":
        # Firefox et Chromium partagent exactement le même cœur wasm/.
        # On le resynchronise à chaque assemblage pour éviter une copie
        # divergente (le runtime/assets est régénéré juste après).
        source = copied_wasm_source()
        if not source.is_dir():
            raise SystemExit(f"cœur wasm manquant : {source}")
        shutil.rmtree(wasm, ignore_errors=True)
        shutil.copytree(source, wasm)
        shutil.rmtree(wasm / "runtime", ignore_errors=True)
        shutil.rmtree(wasm / "assets", ignore_errors=True)
    elif not wasm.is_dir():
        raise SystemExit(f"cœur wasm manquant : {wasm}")

    runtime = wasm / "runtime"
    runtime.mkdir(parents=True, exist_ok=True)
    for name in RUNTIME_FILES:
        shutil.copy2(dist / name, runtime / name)

    assets = wasm / "assets"
    shutil.rmtree(assets, ignore_errors=True)
    (assets / "voices").mkdir(parents=True)

    for voice in catalog["voices"]:
        asset = voice["embedding"]["asset"]
        source = VOICE_DIR / Path(asset).name
        if not source.is_file():
            raise SystemExit(f"embedding manquant : {source}")
        shutil.copy2(source, assets / asset)

    manifest = dict(models)
    for voice in catalog["voices"]:
        asset = voice["embedding"]["asset"]
        manifest[asset] = {
            "parts": [asset],
            "sha256": voice["embedding"]["sha256"],
            "size": voice["embedding"]["size"],
        }

    (assets / "voices.json").write_text(
        json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    (assets / "manifest.json").write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )

    licenses = ext_dir / "licenses"
    licenses.mkdir(exist_ok=True)
    for license_file in LICENSES.glob("*.txt"):
        shutil.copy2(license_file, licenses / license_file.name)
    notice = LICENSES / "NOTICE"
    if notice.is_file():
        shutil.copy2(notice, licenses / "NOTICE")


def main() -> None:
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    models = json.loads(MODELS_MANIFEST.read_text(encoding="utf-8"))
    tarball = fetch_ort()
    with tempfile.TemporaryDirectory(prefix="voicemaude-ort-") as tmp:
        dist = extract_ort_dist(tarball, Path(tmp))
        for name in ("chromium", "firefox-mv2", "firefox-mv3"):
            ext_dir = EXT / name
            if not (ext_dir / "manifest.json").is_file():
                raise SystemExit(f"extension absente : {ext_dir}")
            prepare(ext_dir, dist, catalog, models)
            print(f"OK {name}: runtime + {len(catalog['voices'])} voix")


if __name__ == "__main__":
    main()
