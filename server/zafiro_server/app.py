import asyncio
import hmac
import logging
import time
from collections import deque
from concurrent.futures import ThreadPoolExecutor

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse, StreamingResponse

from . import __version__
from .config import MAX_TEXT_CHARS
from .splitter import split_sentences

log = logging.getLogger("zafiro")

MAX_BODY_BYTES = 16 * 1024


class RateLimiter:
    def __init__(self, per_minute: int):
        self.per_minute = per_minute
        self._hits: deque[float] = deque()

    def allow(self, now: float | None = None) -> bool:
        now = time.monotonic() if now is None else now
        while self._hits and now - self._hits[0] >= 60:
            self._hits.popleft()
        if len(self._hits) >= self.per_minute:
            return False
        self._hits.append(now)
        return True


def error(status: int, message: str, headers: dict | None = None) -> JSONResponse:
    return JSONResponse({"error": message}, status_code=status, headers=headers)


def create_app(store, token: str, max_concurrent: int = 2, rate_per_minute: int = 60) -> FastAPI:
    app = FastAPI(title="Zafiro server", version=__version__, docs_url=None, redoc_url=None, openapi_url=None)
    executor = ThreadPoolExecutor(max_workers=max_concurrent, thread_name_prefix="tts")
    slots = asyncio.Semaphore(max_concurrent)
    limiter = RateLimiter(rate_per_minute)
    token_bytes = token.encode()

    def authorized(request: Request) -> bool:
        if not token_bytes:
            return False
        header = request.headers.get("authorization", "")
        scheme, _, value = header.partition(" ")
        if scheme.lower() != "bearer":
            return False
        candidate = value.strip().encode()
        return bool(candidate) and hmac.compare_digest(candidate, token_bytes)

    @app.get("/health")
    async def health():
        rate = 0
        if store.default:
            rate = (await asyncio.get_running_loop().run_in_executor(executor, store.get, None)).sample_rate
        return {"status": "ok", "version": __version__, "voices": store.names, "sample_rate": rate}

    @app.post("/v1/tts")
    async def tts(request: Request):
        if not authorized(request):
            return error(401, "token inválido o ausente", {"WWW-Authenticate": "Bearer"})
        if not limiter.allow():
            return error(429, "demasiadas solicitudes", {"Retry-After": "60"})
        declared = request.headers.get("content-length")
        if declared and declared.isdigit() and int(declared) > MAX_BODY_BYTES:
            return error(413, "cuerpo demasiado grande")
        try:
            body = await request.json()
        except ValueError:
            return error(400, "JSON inválido")
        if not isinstance(body, dict) or not isinstance(body.get("text"), str):
            return error(400, "se requiere el campo text (cadena)")
        text = body["text"].strip()
        if not text:
            return error(400, "text vacío")
        if len(text) > MAX_TEXT_CHARS:
            return error(413, f"text excede {MAX_TEXT_CHARS} caracteres")
        voice = body.get("voice")
        speed = body.get("speed", 1.0)
        if voice is not None and not isinstance(voice, str):
            return error(400, "voice debe ser cadena")
        if isinstance(speed, bool) or not isinstance(speed, (int, float)) or not 0.5 <= speed <= 2.0:
            return error(400, "speed debe estar entre 0.5 y 2.0")
        if voice is not None and voice not in store.names:
            return error(400, "voz desconocida")
        sentences = split_sentences(text)
        if not sentences:
            return error(400, "text sin contenido hablable")
        loop = asyncio.get_running_loop()
        try:
            engine = await loop.run_in_executor(executor, store.get, voice)
        except KeyError:
            return error(503, "no hay voces instaladas")

        async def stream():
            started = time.perf_counter()
            first_ms = None
            audio_bytes = 0
            done = 0
            try:
                for sentence in sentences:
                    if await request.is_disconnected():
                        break
                    async with slots:
                        pcm = await loop.run_in_executor(executor, engine.synthesize, sentence, float(speed))
                    if first_ms is None:
                        first_ms = (time.perf_counter() - started) * 1000
                    audio_bytes += len(pcm)
                    done += 1
                    yield pcm
            finally:
                total = time.perf_counter() - started
                log.info(
                    "tts chars=%d sentences=%d/%d first_ms=%s total_ms=%d audio_s=%.2f",
                    len(text), done, len(sentences),
                    "-" if first_ms is None else int(first_ms),
                    int(total * 1000), audio_bytes / 2 / engine.sample_rate,
                )

        return StreamingResponse(
            stream(),
            media_type=f"audio/L16; rate={engine.sample_rate}; channels=1",
            headers={
                "X-Sample-Rate": str(engine.sample_rate),
                "X-Sentences": str(len(sentences)),
                "Cache-Control": "no-store",
            },
        )

    return app
