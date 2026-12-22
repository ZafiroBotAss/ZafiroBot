import os
import secrets
from pathlib import Path

MAX_TEXT_CHARS = 2000


def config_dir() -> Path:
    base = os.environ.get("ZAFIRO_SERVER_CONFIG_DIR")
    if base:
        return Path(base)
    xdg = os.environ.get("XDG_CONFIG_HOME")
    root = Path(xdg) if xdg else Path.home() / ".config"
    return root / "zafiro-server"


def token_path() -> Path:
    return config_dir() / "token"


def load_or_create_token() -> str:
    directory = config_dir()
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    directory.chmod(0o700)
    path = token_path()
    if not path.exists():
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, "w") as f:
            f.write(secrets.token_urlsafe(32) + "\n")
    path.chmod(0o600)
    return path.read_text().strip()


def models_dir() -> Path:
    env = os.environ.get("ZAFIRO_MODELS_DIR")
    if env:
        return Path(env)
    return Path(__file__).resolve().parent.parent / "models"
