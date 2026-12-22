import argparse
import logging
import os
import sys

from . import __version__
from .config import load_or_create_token, models_dir, token_path
from .engine import VoiceStore, measure
from .splitter import split_sentences

DEFAULT_PORT = 8765


def default_threads(concurrency: int) -> int:
    return max(1, (os.cpu_count() or 2) // concurrency)


def build_store(args) -> VoiceStore:
    return VoiceStore(models_dir(), args.threads or default_threads(args.concurrency), args.voice)


def cmd_serve(args) -> int:
    import uvicorn

    from .app import create_app

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    store = build_store(args)
    if not store.default:
        print(f"No hay voces en {models_dir()}. Ejecuta scripts/download_voice.sh", file=sys.stderr)
        return 1
    store.get(None)
    token = load_or_create_token()
    if args.host not in ("127.0.0.1", "::1", "localhost"):
        print(f"Aviso: escuchando en {args.host}; no lo expongas a internet.", file=sys.stderr)
    app = create_app(store, token, args.concurrency, args.rate_limit)
    uvicorn.run(app, host=args.host, port=args.port, log_level="info", access_log=False)
    return 0


def cmd_token(args) -> int:
    print(load_or_create_token())
    return 0


def cmd_doctor(args) -> int:
    ok = True
    print(f"zafiro-server {__version__}")
    models = models_dir()
    store = build_store(args)
    if not store.default:
        print(f"[FALLO] sin modelos en {models}")
        return 1
    print(f"[ok] voces: {', '.join(store.names)} (por defecto: {store.default})")
    try:
        engine = store.get(None)
    except Exception as exc:
        print(f"[FALLO] el motor no carga: {exc}")
        return 1
    print(f"[ok] motor cargado, {engine.sample_rate} Hz, {args.threads or default_threads(args.concurrency)} hilos")
    one = "Hola, ¿cómo estás hoy?"
    three = "Hola, soy Zafiro. Hoy son las 10:30 y hace 23,5 grados. ¿Quieres que te lea las noticias?"
    measure(engine, one)
    for label, text in (("1 frase", one), ("3 frases", three)):
        sentences = split_sentences(text)
        first_t, first_a = measure(engine, sentences[0])
        total_t, total_a = first_t, first_a
        for s in sentences[1:]:
            t, a = measure(engine, s)
            total_t += t
            total_a += a
        print(
            f"[ok] {label}: primer audio {first_t * 1000:.0f} ms, total {total_t * 1000:.0f} ms, "
            f"audio {total_a:.2f} s, RTF {total_t / max(total_a, 1e-9):.3f}"
        )
    path = token_path()
    if path.exists():
        mode = path.stat().st_mode & 0o777
        flag = "ok" if mode == 0o600 else "FALLO"
        ok = ok and mode == 0o600
        print(f"[{flag}] token en {path} con permisos {oct(mode)}")
    else:
        print(f"[info] token aún no generado ({path}); se crea en el primer serve o token")
    return 0 if ok else 1


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(prog="zafiro-server")
    sub = parser.add_subparsers(dest="command", required=True)
    for name, fn, helptext in (
        ("serve", cmd_serve, "arranca el servidor"),
        ("token", cmd_token, "imprime el token (lo crea si no existe)"),
        ("doctor", cmd_doctor, "diagnostica modelo y motor, mide tiempos"),
    ):
        p = sub.add_parser(name, help=helptext)
        p.set_defaults(func=fn)
        if name != "token":
            p.add_argument("--voice", help="voz por defecto (nombre de carpeta en models/)")
            p.add_argument("--threads", type=int, help="hilos de CPU por síntesis")
            p.add_argument("--concurrency", type=int, default=2, help="síntesis simultáneas máximas")
        if name == "serve":
            p.add_argument("--host", default="127.0.0.1")
            p.add_argument("--port", type=int, default=DEFAULT_PORT)
            p.add_argument("--rate-limit", type=int, default=60, help="solicitudes por minuto")
    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
