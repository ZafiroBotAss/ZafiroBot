import pytest

from zafiro_server.config import models_dir
from zafiro_server.engine import VoiceStore

pytestmark = pytest.mark.real_model


def test_real_synthesis():
    store = VoiceStore(models_dir(), threads=2)
    if not store.default:
        pytest.skip("modelo no descargado")
    engine = store.get(None)
    pcm = engine.synthesize("Hola, ¿cómo estás?", 1.0)
    assert len(pcm) > engine.sample_rate
