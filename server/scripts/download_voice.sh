#!/usr/bin/env bash
set -euo pipefail

NAME="vits-piper-es_MX-ald-medium"
VOICE="es_MX-ald-medium"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${NAME}.tar.bz2"
SHA256="c60cf7bc853eb01a875fba0756523fecf9d9f46c763b19785d223fc981fb4fb6"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${ZAFIRO_MODELS_DIR:-$ROOT/models}"

if [ -f "$DEST/$VOICE/tokens.txt" ]; then
  echo "La voz $VOICE ya está en $DEST/$VOICE"
  exit 0
fi

TMP="$(mktemp -d)"
trap 'rm -rf "${TMP:?}"' EXIT

curl --fail --location --proto '=https' --silent --show-error -o "$TMP/voice.tar.bz2" "$URL"
echo "$SHA256  $TMP/voice.tar.bz2" | sha256sum --check --status || {
  echo "sha256 no coincide; descarga descartada" >&2
  exit 1
}

mkdir -p "$TMP/x" "$DEST"
tar --extract --bzip2 --no-same-owner --no-same-permissions -f "$TMP/voice.tar.bz2" -C "$TMP/x"
mv "$TMP/x/$NAME" "$DEST/$VOICE"
echo "Voz instalada en $DEST/$VOICE"
