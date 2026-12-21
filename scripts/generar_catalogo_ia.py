#!/usr/bin/env python3
"""Genera app/src/main/assets/ai_catalog.json a partir de una copia de https://models.dev/api.json (MIT).

Uso, desde la raíz del repositorio:
    curl -fsSL -o /ruta/a/carpeta/vacia/api.json https://models.dev/api.json
    python3 -I scripts/generar_catalogo_ia.py /ruta/a/carpeta/vacia/api.json

El archivo descargado son datos sin confianza: solo se leen como JSON y cada campo se valida.
"""
import datetime
import json
import pathlib
import re
import sys
from urllib.parse import urlsplit

SALIDA = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/ai_catalog.json"
# Ya vienen incluidos en la app (enum FreeProvider o Claude).
INCLUIDOS = {"anthropic", "cerebras", "deepseek", "google", "groq", "mistral", "nvidia", "openai", "openrouter", "xai"}
MAX_MODELOS = 6
ID_PROVEEDOR = re.compile(r"[a-z0-9][a-z0-9._-]{0,63}")
ID_MODELO = re.compile(r"[A-Za-z0-9~@][A-Za-z0-9._:/@+-]{0,99}")
HOST = re.compile(r"[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z][a-z0-9-]*")


def url_base(valor):
    if not isinstance(valor, str) or "$" in valor or any(c.isspace() or c in "\\{}" for c in valor):
        return None
    partes = urlsplit(valor)
    if partes.scheme != "https" or partes.username or partes.password or partes.query or partes.fragment:
        return None
    if not HOST.fullmatch(partes.hostname or ""):
        return None
    return valor.rstrip("/").removesuffix("/chat/completions")


def modelos(proveedor):
    validos = []
    for m in (proveedor.get("models") or {}).values():
        if not isinstance(m, dict) or m.get("status") == "deprecated":
            continue
        if "text" not in ((m.get("modalities") or {}).get("output") or []):
            continue
        if isinstance(m.get("id"), str) and ID_MODELO.fullmatch(m["id"]):
            validos.append(m)
    validos.sort(key=lambda m: (str(m.get("release_date", "")), m["id"]), reverse=True)
    return [m["id"] for m in validos[:MAX_MODELOS]]


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    datos = json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
    salida = []
    for clave, p in datos.items():
        if clave in INCLUIDOS or not ID_PROVEEDOR.fullmatch(clave) or p.get("npm") != "@ai-sdk/openai-compatible":
            continue
        url = url_base(p.get("api"))
        nombre = "".join(c for c in str(p.get("name", "")) if c.isprintable()).strip()[:40]
        lista = modelos(p)
        if url and nombre and lista:
            salida.append({"id": clave, "name": nombre, "url": url, "models": lista})
    salida.sort(key=lambda p: (p["name"].lower(), p["id"]))
    documento = {
        "source": "https://models.dev (MIT, Copyright (c) 2025 models.dev)",
        "generated": datetime.date.today().isoformat(),
        "providers": salida,
    }
    SALIDA.parent.mkdir(parents=True, exist_ok=True)
    SALIDA.write_text(json.dumps(documento, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{len(salida)} proveedores en {SALIDA}")


if __name__ == "__main__":
    main()
