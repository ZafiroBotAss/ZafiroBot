# Voces

## es_MX-ald-medium (instalada por defecto)

| Campo | Valor |
|---|---|
| Nombre | es_MX-ald-medium (español de México, 1 hablante, 22 050 Hz, calidad media) |
| Origen | Paquete oficial de k2-fsa/sherpa-onnx: https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-es_MX-ald-medium.tar.bz2 |
| Voz original | rhasspy/piper-voices (Hugging Face), carpeta `es/es_MX/ald/medium` |
| Licencia de los datos | Unlicense (dominio público), según el MODEL_CARD incluido |
| Datos de entrenamiento | https://huggingface.co/datasets/rmcpantoja/Ald_Mexican_Spanish_speech_dataset |
| Base del ajuste fino | voz davefx en español (medium), datos CC0 (OHF-Voice/voice-datasets) |
| sha256 del paquete .tar.bz2 | `c60cf7bc853eb01a875fba0756523fecf9d9f46c763b19785d223fc981fb4fb6` |
| sha256 de `es_MX-ald-medium.onnx` | `b8198f4e0495029a686db2f7a7cb70bd4b3d6fe4300e3ee743d8a82602194389` |
| sha256 de `tokens.txt` | `87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9` |

El MODEL_CARD del paquete se leyó antes de usarlo: la licencia es permisiva y permite uso personal y comercial. El sha256 del paquete se fijó tras la primera descarga desde la fuente oficial (confianza en el primer uso) y `scripts/download_voice.sh` lo verifica siempre.

El paquete de sherpa-onnx incluye `espeak-ng-data`, que es GPL-3.0 (proyecto espeak-ng). Es un dato que solo lee este servidor, un programa aparte de la app (Apache-2.0).

Otras voces consideradas y descartadas: es_AR-daniela-high (CC BY-SA 4.0, ajustada desde la voz inglesa lessac, procedencia de datos menos clara) y es_MX-claude-high (Apache-2.0 declarada, pero datos de origen poco documentados).

## Añadir otra voz

Coloca una carpeta en `models/<nombre>/` con `*.onnx`, `tokens.txt` y `espeak-ng-data/` (formato de los paquetes `vits-piper-*` de sherpa-onnx). Lee su MODEL_CARD y registra aquí nombre, fuente, licencia y sha256 antes de usarla.
