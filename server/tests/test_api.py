import asyncio
import hmac

from zafiro_server import app as app_module

from conftest import FakeEngine, FakeStore, TOKEN


def test_health_is_public_and_minimal(client):
    r = client.get("/health")
    assert r.status_code == 200
    assert set(r.json()) == {"status", "version", "voices", "sample_rate"}
    assert r.json()["sample_rate"] == 8000


def test_auth_required(client, auth):
    body = {"text": "Hola."}
    assert client.post("/v1/tts", json=body).status_code == 401
    assert client.post("/v1/tts", json=body, headers={"Authorization": "Bearer mal"}).status_code == 401
    assert client.post("/v1/tts", json=body, headers={"Authorization": TOKEN}).status_code == 401
    assert client.post("/v1/tts", json=body, headers=auth).status_code == 200


def test_constant_time_compare_is_used(client, auth, monkeypatch):
    seen = []
    real = hmac.compare_digest
    monkeypatch.setattr(app_module.hmac, "compare_digest", lambda a, b: seen.append(1) or real(a, b))
    client.post("/v1/tts", json={"text": "Hola."}, headers=auth)
    assert seen


def test_text_limit_413(client, auth):
    assert client.post("/v1/tts", json={"text": "a" * 2001}, headers=auth).status_code == 413
    assert client.post("/v1/tts", json={"text": "a" * 2000}, headers=auth).status_code == 200


def test_bad_input_400(client, auth):
    for body in ({}, {"text": 5}, {"text": "  "}, {"text": "Hola", "speed": 9}, {"text": "Hola", "voice": "x"}, {"text": "..."}):
        assert client.post("/v1/tts", json=body, headers=auth).status_code == 400, body
    r = client.post("/v1/tts", content=b"no json", headers=auth)
    assert r.status_code == 400


def test_streams_pcm_in_order(client, auth, engine):
    r = client.post("/v1/tts", json={"text": "Uno. Dos. Tres."}, headers=auth)
    assert r.status_code == 200
    assert r.headers["x-sample-rate"] == "8000"
    assert r.headers["content-type"].startswith("audio/L16")
    assert engine.calls == ["Uno.", "Dos.", "Tres."]
    assert len(r.content) == 600
    assert [r.content[0], r.content[200], r.content[400]] == [1, 2, 3]


def test_rate_limit(make_client, auth):
    c = make_client(rate_per_minute=2)
    codes = [c.post("/v1/tts", json={"text": "Hola."}, headers=auth).status_code for _ in range(3)]
    assert codes == [200, 200, 429]


def test_rate_limiter_window():
    limiter = app_module.RateLimiter(1)
    assert limiter.allow(0)
    assert not limiter.allow(30)
    assert limiter.allow(61)


def test_cancellation_stops_synthesis(auth):
    engine = FakeEngine()
    app = app_module.create_app(FakeStore(engine), TOKEN)
    route = next(r for r in app.routes if getattr(r, "path", "") == "/v1/tts")
    state = {"disconnected": False}

    class Req:
        headers = {"authorization": f"Bearer {TOKEN}", "content-length": "40"}

        async def json(self):
            return {"text": "Uno. Dos. Tres. Cuatro."}

        async def is_disconnected(self):
            return state["disconnected"]

    async def run():
        response = await route.endpoint(Req())
        it = response.body_iterator
        await it.__anext__()
        state["disconnected"] = True
        chunks = [c async for c in it]
        return chunks

    assert asyncio.run(run()) == []
    assert engine.calls == ["Uno."]


def test_aclose_stops_synthesis():
    engine = FakeEngine()
    app = app_module.create_app(FakeStore(engine), TOKEN)
    route = next(r for r in app.routes if getattr(r, "path", "") == "/v1/tts")

    class Req:
        headers = {"authorization": f"Bearer {TOKEN}"}

        async def json(self):
            return {"text": "Uno. Dos. Tres."}

        async def is_disconnected(self):
            return False

    async def run():
        response = await route.endpoint(Req())
        it = response.body_iterator
        await it.__anext__()
        await it.aclose()

    asyncio.run(run())
    assert engine.calls == ["Uno."]


def test_empty_server_token_never_authorizes(auth):
    from fastapi.testclient import TestClient
    app = app_module.create_app(FakeStore(FakeEngine()), "")
    c = TestClient(app)
    for header in ({}, {"Authorization": "Bearer"}, {"Authorization": "Bearer "}):
        assert c.post("/v1/tts", json={"text": "hola"}, headers=header).status_code == 401
