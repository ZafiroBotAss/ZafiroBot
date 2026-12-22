import pytest
from fastapi.testclient import TestClient

from zafiro_server.app import create_app

TOKEN = "t" * 43


class FakeEngine:
    sample_rate = 8000

    def __init__(self):
        self.calls: list[str] = []

    def synthesize(self, text: str, speed: float) -> bytes:
        self.calls.append(text)
        return (len(self.calls) % 256).to_bytes(1, "little") * 200


class FakeStore:
    default = "fake"
    names = ["fake"]

    def __init__(self, engine):
        self.engine = engine

    def get(self, name):
        return self.engine


@pytest.fixture
def engine():
    return FakeEngine()


@pytest.fixture
def make_client(engine):
    def build(**kwargs):
        return TestClient(create_app(FakeStore(engine), TOKEN, **kwargs))

    return build


@pytest.fixture
def client(make_client):
    return make_client()


@pytest.fixture
def auth():
    return {"Authorization": f"Bearer {TOKEN}"}
