import stat

from zafiro_server import config


def test_token_file_is_private(tmp_path, monkeypatch):
    monkeypatch.setenv("ZAFIRO_SERVER_CONFIG_DIR", str(tmp_path / "cfg"))
    token = config.load_or_create_token()
    assert len(token) >= 40
    path = config.token_path()
    assert stat.S_IMODE(path.stat().st_mode) == 0o600
    assert stat.S_IMODE(path.parent.stat().st_mode) == 0o700
    assert config.load_or_create_token() == token


def test_loose_permissions_are_tightened(tmp_path, monkeypatch):
    monkeypatch.setenv("ZAFIRO_SERVER_CONFIG_DIR", str(tmp_path / "cfg"))
    config.load_or_create_token()
    config.token_path().chmod(0o644)
    config.load_or_create_token()
    assert stat.S_IMODE(config.token_path().stat().st_mode) == 0o600


def test_empty_token_file_is_rejected(tmp_path, monkeypatch):
    import pytest
    monkeypatch.setenv("ZAFIRO_SERVER_CONFIG_DIR", str(tmp_path / "cfg"))
    config.load_or_create_token()
    config.token_path().write_text("")
    with pytest.raises(RuntimeError):
        config.load_or_create_token()


def test_no_temp_file_left_behind(tmp_path, monkeypatch):
    monkeypatch.setenv("ZAFIRO_SERVER_CONFIG_DIR", str(tmp_path / "cfg"))
    config.load_or_create_token()
    assert [p.name for p in config.token_path().parent.iterdir()] == ["token"]
