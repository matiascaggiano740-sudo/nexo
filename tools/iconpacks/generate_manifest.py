#!/usr/bin/env python3
"""Write a provenance manifest for every bundled icon-pack WebP asset.

Each file is listed under its collection. The collection entry carries the source
project, pinned commit, npm package version, license, notice asset and renderer
version, so every WebP maps to source/commit/license/renderer version.
"""
import hashlib
import json
import pathlib
import sys

COLLECTIONS = {
    "arc": {
        "source": "Arcticons",
        "repo": "https://github.com/Arcticons-Team/Arcticons",
        "commit": "987fef3612fe9ae745c936cc539c60caa894d06d",
        "package": "@iconify-json/arcticons@1.2.64",
        "license": "CC-BY-SA-4.0",
        "notice": "licenses/Arcticons-CC-BY-SA-4.0.txt",
    },
    "si": {
        "source": "Simple Icons",
        "repo": "https://github.com/simple-icons/simple-icons",
        "commit": "npm:@iconify-json/simple-icons@1.2.107",
        "package": "@iconify-json/simple-icons@1.2.107",
        "license": "CC0-1.0",
        "notice": "licenses/Simple-Icons-CC0-1.0.txt",
    },
    "logo": {
        "source": "SVG Logos",
        "repo": "https://github.com/gilbarbara/logos",
        "commit": "npm:@iconify-json/logos@1.2.21",
        "package": "@iconify-json/logos@1.2.21",
        "license": "CC0-1.0",
        "notice": "licenses/SVG-Logos-CC0-1.0.txt",
    },
}

MAPPING_INPUTS = {
    "arcticons_appfilter": {
        "source": "Arcticons",
        "repo": "https://github.com/Arcticons-Team/Arcticons",
        "commit": "987fef3612fe9ae745c936cc539c60caa894d06d",
        "license": "CC-BY-SA-4.0",
        "notice": "licenses/Arcticons-CC-BY-SA-4.0.txt",
    },
    "lawnicons_appfilter": {
        "source": "Lawnicons",
        "repo": "https://github.com/LawnchairLauncher/lawnicons",
        "commit": "6caee04a1f45fbe7950bc1b98f966c48141a55ef",
        "license": "Apache-2.0",
        "notice": "licenses/Lawnicons-Apache-2.0.txt",
    },
}


def main() -> int:
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/iconpacks")
    renderer = 2
    collections = {}
    for name, meta in COLLECTIONS.items():
        folder = out / name
        files = sorted(folder.glob("*.webp")) if folder.is_dir() else []
        entry = dict(meta)
        entry["rendererVersion"] = renderer
        entry["files"] = [
            {"name": asset.name, "sha256": hashlib.sha256(asset.read_bytes()).hexdigest().upper()}
            for asset in files
        ]
        collections[name] = entry
    manifest = {
        "schema": 2,
        "generatedBy": "tools/iconpacks/generate_manifest.py",
        "rendererVersion": renderer,
        "note": "Every file entry inherits source, repo, commit, package, license, notice and rendererVersion from its collection; sha256 identifies the exact packaged WebP bytes.",
        "mappingInputs": MAPPING_INPUTS,
        "collections": collections,
    }
    target = out / "manifest.json"
    target.write_text(json.dumps(manifest, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    total = sum(len(v["files"]) for v in collections.values())
    print(f"manifest: {total} WebP files -> {target}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
