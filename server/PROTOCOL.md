# Protocolo del servidor de voz de Zafiro (v1)

Solo síntesis de voz (TTS). Todo va sobre HTTP/1.1; la URL base la configura el usuario (por ejemplo `http://100.x.y.z:8765`). Los textos de error son JSON `{"error": "..."}`.

## GET /health

Sin autenticación. No revela nada sensible.

```json
{"status": "ok", "version": "0.1.0", "voices": ["es_MX-ald-medium"], "sample_rate": 22050}
```

`sample_rate` es el de la voz por defecto. Úsalo para comprobar que la URL responde.

## POST /v1/tts

Cabeceras de la petición:

- `Authorization: Bearer <token>` (obligatoria)
- `Content-Type: application/json`

Cuerpo:

| Campo | Tipo | Obligatorio | Notas |
|---|---|---|---|
| `text` | cadena | sí | No vacío, máximo 2000 caracteres (tras recortar espacios) |
| `voice` | cadena | no | Nombre de una voz de `/health`; por defecto la primera |
| `speed` | número | no | 0.5 a 2.0, por defecto 1.0 (mayor = más rápido) |

Respuesta 200, cuerpo en `Transfer-Encoding: chunked`:

- `Content-Type: audio/L16; rate=22050; channels=1`
- `X-Sample-Rate: 22050` (Hz; es la fuente de verdad para configurar el `AudioTrack`)
- `X-Sentences: N` (frases en que se dividió el texto)
- Cuerpo: PCM crudo de 16 bits con signo, mono, little-endian, sin cabecera WAV.

El servidor divide el texto en frases (los números como `3,5` o `10:30` y abreviaturas como `Sr.` no se parten), sintetiza cada una en orden y envía su PCM en cuanto está lista. Los chunks HTTP no coinciden necesariamente con fronteras de frase ni de muestra: el cliente debe acumular bytes y entregar a `AudioTrack` en múltiplos de 2 bytes (si llega un byte impar, retenerlo hasta el siguiente). La cabecera de respuesta llega de inmediato; el primer audio llega tras sintetizar la primera frase.

Fin de audio = fin del cuerpo. Si la síntesis falla a mitad, el servidor cierra la conexión y el cliente verá un cuerpo truncado (error de lectura de chunked).

### Errores

| Código | Causa |
|---|---|
| 400 | JSON inválido, `text` ausente/vacío/sin contenido hablable, `speed` fuera de rango, `voice` desconocida |
| 401 | Token ausente o incorrecto (cabecera `WWW-Authenticate: Bearer`) |
| 413 | `text` de más de 2000 caracteres, o cuerpo mayor de 16 KiB |
| 429 | Límite por minuto superado (60 por defecto); `Retry-After: 60` |
| 503 | No hay voces instaladas |

Orden de comprobación: token, límite de ritmo, formato del cuerpo.

## Cancelación

Para cancelar, el cliente cierra la conexión (cancelar la llamada OkHttp, por ejemplo). El servidor deja de sintetizar las frases restantes; solo termina la frase que ya estaba en curso (centenares de ms como mucho).

## Concurrencia y límites

- Máximo 2 síntesis simultáneas (configurable); las demás esperan en cola.
- Límite de 60 solicitudes por minuto por token (configurable).
- Recomendación para el cliente: pedir el texto completo de una respuesta en una sola petición y reproducir mientras llega.

## Ejemplo con curl

```bash
curl -N -X POST http://127.0.0.1:8765/v1/tts \
  -H "Authorization: Bearer $(uv run zafiro-server token)" \
  -H "Content-Type: application/json" \
  -d '{"text": "Hola, soy Zafiro. Son las 10:30."}' \
  | aplay -q -t raw -f S16_LE -r 22050 -c 1
```

## Seguridad

El token se genera en el primer arranque y vive en `~/.config/zafiro-server/token` (0600). Se envía solo en la cabecera `Authorization`. El servidor escucha por defecto en 127.0.0.1; sin TLS propio, por lo que fuera de localhost debe ir por una red cifrada (por ejemplo Tailscale). No hay CORS. El servidor no registra el texto recibido, solo su longitud y tiempos.
