#!/usr/bin/env python3
"""Scrive docs/sw.js con l'elenco dei file da tenere offline e una versione calcolata dal loro contenuto:
quando un file cambia cambia anche sw.js, e il browser scarica la nuova versione dell'app."""
import hashlib, os, json

DOCS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "docs")
SKIP = {"sw.js", ".nojekyll"}
files, h = [], hashlib.sha256()
for dirpath, _, names in sorted(os.walk(DOCS)):
    for n in sorted(names):
        rel = os.path.relpath(os.path.join(dirpath, n), DOCS).replace(os.sep, "/")
        if n in SKIP or rel.endswith("package.json"):
            continue
        files.append(rel)
        h.update(rel.encode())
        h.update(open(os.path.join(dirpath, n), "rb").read())
version = h.hexdigest()[:12]
template = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "sw-template.js")).read()
out = template.replace("__VERSION__", version).replace("__FILES__", json.dumps(["./"] + files, indent=2))
open(os.path.join(DOCS, "sw.js"), "w").write(out)
print("sw.js", version, len(files), "file")
