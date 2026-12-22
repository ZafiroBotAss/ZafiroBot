# Servidor de voz de Zafiro (v1: solo texto a voz)

Pequeño servidor HTTP que sintetiza voz en español con CPU y la envía en streaming al teléfono. Corre igual en un portátil Linux x86_64 y en una Raspberry Pi 5 (aarch64). Protocolo: ver [PROTOCOL.md](PROTOCOL.md). Voces y licencias: ver [VOICES.md](VOICES.md).

## Motor elegido: sherpa-onnx

- Es la misma familia de runtime (onnxruntime + espeak-ng) que usa el complemento de voz del teléfono, y publica ruedas para x86_64 y aarch64 (cp312 a cp314), sin compilar nada.
- Carga directamente las voces VITS de Piper, sin el paquete `piper-tts` ni sus dependencias de fonemas.
- Va fijado a `sherpa-onnx 1.13.8` (`<2`): la serie 2.0.x no fonemizaba con los paquetes `vits-piper` actuales ("no frontend available").

Licencias: el servidor es independiente de la app (Apache-2.0). `espeak-ng-data` incluido con la voz es GPL-3.0; al ser un programa aparte que solo lo lee, no afecta a la licencia de la app.

## Instalación

Requisitos: `uv` (Python 3.12 o superior; uv instala el intérprete si falta).

```bash
cd server
uv sync
scripts/download_voice.sh      # descarga la voz y verifica sha256 (models/ no se versiona)
uv run zafiro-server doctor    # comprueba modelo, motor y tiempos
uv run zafiro-server serve     # 127.0.0.1:8765
```

El token se genera solo en el primer `serve` (o `token`) y se guarda en `~/.config/zafiro-server/token` (directorio 0700, archivo 0600). Para verlo, solo tú: `uv run zafiro-server token`. Nunca se escribe en logs.

Opciones de `serve`: `--host`, `--port`, `--voice`, `--threads` (hilos por síntesis; por defecto CPU/concurrencia), `--concurrency` (por defecto 2), `--rate-limit` (por defecto 60/min). Por defecto solo escucha en 127.0.0.1.

Pruebas: `uv run pytest` (la prueba con el modelo real se omite si no está descargado).

## Rendimiento medido (este portátil)

Intel x86_64, 8 hilos, solo CPU, `doctor` con 4 hilos por síntesis, voz es_MX-ald-medium, sherpa-onnx 1.13.8. RTF = tiempo de síntesis / duración del audio (menor es mejor; menos de 1 es más rápido que tiempo real).

| Texto | Primer audio | Total | Audio | RTF |
|---|---|---|---|---|
| 1 frase (22 caracteres) | 298 ms | 298 ms | 1,54 s | 0,19 |
| 3 frases (89 caracteres) | 263 ms | 1110 ms | 7,31 s | 0,15 |

Medido también de extremo a extremo con curl contra el servidor real en 127.0.0.1: 1 frase, 69 556 bytes en 0,40 s; 3 frases, 326 020 bytes en 1,17 s (primer PCM a los ~260 ms según el log). Dos síntesis concurrentes de una frase tardaron 0,67 y 0,77 s.

## Servicio systemd de usuario

Copia y ajusta `WorkingDirectory` (ruta absoluta de `server/` en tu máquina, con `%h` = tu home) y, si hace falta, la ruta de `uv`:

```bash
mkdir -p ~/.config/systemd/user
cp zafiro-server.service ~/.config/systemd/user/
$EDITOR ~/.config/systemd/user/zafiro-server.service
systemctl --user daemon-reload
systemctl --user enable --now zafiro-server
journalctl --user -u zafiro-server -f
```

Para que arranque sin sesión abierta: `loginctl enable-linger $USER`. Este repositorio no activa ni arranca nada por ti.

## Raspberry Pi

El código no cambia. Instala `uv`, clona el repositorio, `uv sync` (descarga la rueda aarch64 de sherpa-onnx) y `scripts/download_voice.sh`; el resto es igual (mismo servicio systemd). Se espera menos velocidad que en el portátil; el RTF real en la Pi 5 está por medir con `uv run zafiro-server doctor`. Si el RTF fuera cercano a 1, baja `--concurrency` a 1 y `--threads` a 4.

## Tailscale

Tailscale no está instalado ni lo instala este proyecto. Cuando lo uses: averigua la IP de la interfaz (`tailscale ip -4`, o `ip -4 addr show tailscale0`) y escucha solo ahí: `uv run zafiro-server serve --host 100.x.y.z`. En el teléfono, URL `http://100.x.y.z:8765` más el token. No expongas el servidor a internet, no abras puertos en el router ni uses `0.0.0.0`; no hay TLS propio, el cifrado lo da el túnel de Tailscale. Si el servicio arranca antes que `tailscale0`, ajusta `After=` en la unidad (por ejemplo `tailscaled.service`).

## Seguridad en resumen

Token obligatorio en `/v1/*` (comparación en tiempo constante), límite por minuto, bind a loopback por defecto, sin CORS, sin registrar el texto (solo longitud y tiempos), sin documentación OpenAPI expuesta. `/health` es público y solo muestra versión, nombres de voces y frecuencia de muestreo.

## Qué falta

TLS propio, varios tokens o dispositivos, WebSocket, reconocimiento de voz y el cliente Android. Los intentos con token incorrecto no tienen limitador propio: usa solo una red de confianza.
