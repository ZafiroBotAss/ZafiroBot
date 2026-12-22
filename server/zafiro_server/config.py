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


MIN_TOKEN_CHARS = 32


def load_or_create_token() -> str:
    directory = config_dir()
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    directory.chmod(0o700)
    path = token_path()
    if not path.exists():
        pending = directory / f".token.{os.getpid()}.tmp"
        fd = os.open(pending, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        try:
            with os.fdopen(fd, "w") as f:
                f.write(secrets.token_urlsafe(32) + "\n")
            try:
                os.link(pending, path)
            except FileExistsError:
                pass
        finally:
            os.unlink(pending)
    path.chmod(0o600)
    token = path.read_text().strip()
    if len(token) < MIN_TOKEN_CHARS:
        raise RuntimeError(f"El archivo del token está vacío o es demasiado corto: bórralo y vuelve a ejecutar ({path})")
    return token


def models_dir() -> Path:
    env = os.environ.get("ZAFIRO_MODELS_DIR")
    if env:
        return Path(env)
    return Path(__file__).resolve().parent.parent / "models"
