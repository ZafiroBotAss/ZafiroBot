import threading
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Protocol

import numpy as np


class Engine(Protocol):
    sample_rate: int

    def synthesize(self, text: str, speed: float) -> bytes: ...


def to_pcm16(samples) -> bytes:
    arr = np.clip(np.asarray(samples, dtype=np.float32), -1.0, 1.0)
    return (arr * 32767.0).astype("<i2").tobytes()


class SherpaEngine:
    def __init__(self, model_dir: Path, threads: int):
        import sherpa_onnx

        onnx = next(model_dir.glob("*.onnx"))
        config = sherpa_onnx.OfflineTtsConfig(
            model=sherpa_onnx.OfflineTtsModelConfig(
                vits=sherpa_onnx.OfflineTtsVitsModelConfig(
                    model=str(onnx),
                    tokens=str(model_dir / "tokens.txt"),
                    data_dir=str(model_dir / "espeak-ng-data"),
                ),
                num_threads=threads,
                provider="cpu",
            ),
        )
        self._tts = sherpa_onnx.OfflineTts(config)
        self.sample_rate = self._tts.sample_rate

    def synthesize(self, text: str, speed: float) -> bytes:
        audio = self._tts.generate(text, sid=0, speed=speed)
        return to_pcm16(audio.samples)


@dataclass
class Voice:
    name: str
    path: Path


def available_voices(models: Path) -> list[Voice]:
    if not models.is_dir():
        return []
    voices = []
    for d in sorted(models.iterdir()):
        if d.is_dir() and (d / "tokens.txt").exists() and any(d.glob("*.onnx")):
            voices.append(Voice(d.name, d))
    return voices


class VoiceStore:
    def __init__(self, models: Path, threads: int, default: str | None = None):
        self._voices = {v.name: v for v in available_voices(models)}
        self._loaded: dict[str, Engine] = {}
        self._threads = threads
        self._lock = threading.Lock()
        self.default = default if default in self._voices else next(iter(self._voices), None)

    @property
    def names(self) -> list[str]:
        return list(self._voices)

    def get(self, name: str | None) -> Engine:
        name = name or self.default
        if name not in self._voices:
            raise KeyError(name)
        with self._lock:
            if name not in self._loaded:
                self._loaded[name] = SherpaEngine(self._voices[name].path, self._threads)
            return self._loaded[name]


def measure(engine: Engine, text: str, speed: float = 1.0) -> tuple[float, float]:
    start = time.perf_counter()
    pcm = engine.synthesize(text, speed)
    elapsed = time.perf_counter() - start
    return elapsed, len(pcm) / 2 / engine.sample_rate
