"""Genera docs/js/strings.js dalle stringhe dell'app Android (values = inglese, values-it = italiano),
così la web app usa esattamente gli stessi testi. Uso: python3 gen-strings.py"""
import json, re, xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
# testi solo per il web (sostituiscono o si aggiungono a quelli Android)
WEB = json.loads((Path(__file__).parent / "web-strings.json").read_text(encoding="utf-8"))

def clean(t):
    t = t or ""
    t = re.sub(r"\\n", "\n", t)
    t = t.replace("\\'", "'").replace('\\"', '"').replace("\\@", "@").replace("\\?", "?")
    return t

def text_of(el):
    # mantiene eventuali tag <b>…</b> come testo
    inner = (el.text or "") + "".join(ET.tostring(c, encoding="unicode") for c in el)
    return clean(inner.strip() if el.get("formatted") is None else inner)

def load(folder):
    out = {}
    tree = ET.parse(RES / folder / "strings.xml")
    for el in tree.getroot():
        name = el.get("name")
        if el.tag == "string":
            out[name] = text_of(el)
        elif el.tag == "plurals":
            out[name] = {i.get("quantity"): text_of(i) for i in el}
        elif el.tag == "string-array":
            out[name] = [text_of(i) for i in el]
    return out

en, it = load("values"), load("values-it")
for k, v in en.items():
    it.setdefault(k, v)
for k, (e, i) in WEB.items():
    en[k], it[k] = e, i
js = "// Generato da web/gen-strings.py: non modificare a mano.\nexport const STRINGS = " + json.dumps({"en": en, "it": it}, ensure_ascii=False, indent=1) + ";\n"
(ROOT / "docs/js/strings.js").write_text(js, encoding="utf-8")
print(len(en), "stringhe")
