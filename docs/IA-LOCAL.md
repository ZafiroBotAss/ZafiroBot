# IA local con llama.cpp (proveedor "Local")

## Opción nativa (sin Terminal)

Ajustes → IA y claves → «IA en el teléfono (Qwen)» baja el motor oficial de llama.cpp (b13665) y el modelo, comprueba sus SHA-256 y arranca el servidor solo cuando se usa (127.0.0.1, puerto libre, clave aleatoria). Mientras está encendida sustituye al servidor manual descrito abajo.

> **Sin probar.** Estos pasos no se han ejecutado en un teléfono. Las órdenes vienen de la documentación pública de llama.cpp. Pueden fallar por la versión de Ubuntu, la memoria o el tiempo de compilación.

Zafiro llama a `llama-server` en `http://127.0.0.1:8080/v1` (API compatible con OpenAI). La conversación no sale del teléfono.

## 1. Instalar llama.cpp en la Terminal

La Terminal de Zafiro es Ubuntu 26.04 arm64 bajo proot (`app/src/main/java/com/dremarc/zafiro/data/linux/LinuxSources.kt`). Dentro de Ubuntu:

```bash
apt update && apt install -y git cmake build-essential libcurl4-openssl-dev
git clone --depth 1 https://github.com/ggml-org/llama.cpp ~/llama.cpp
cd ~/llama.cpp
cmake -B build
cmake --build build --config Release -j 4 -t llama-server
```

La compilación puede tardar mucho en un teléfono. El binario queda en `~/llama.cpp/build/bin/llama-server`.

## 2. Modelo

Gemma 3 1B en cuantización Q4_K_M, de `ggml-org/gemma-3-1b-it-GGUF`. Pesa unos 806 MB (algo menos de 1 GB).

No hace falta bajarlo a mano: `llama-server` lo descarga la primera vez con `-hf` (paso 3). Si prefieres el archivo `.gguf` directo, está en la pestaña "Files and versions" de esa página de Hugging Face.

## 3. Arrancar el servidor

```bash
~/llama.cpp/build/bin/llama-server \
  -hf ggml-org/gemma-3-1b-it-GGUF:Q4_K_M \
  --host 127.0.0.1 --port 8080 \
  --api-key CAMBIA_ESTA_CLAVE
```

- `--host 127.0.0.1`: solo acepta conexiones desde el propio teléfono. No uses `0.0.0.0`.
- `--api-key`: la clave que luego pones en Zafiro. Cámbiala por una tuya.

Deja esa sesión de Terminal abierta. Si la cierras, el servidor se para.

## 4. Conectar Zafiro

1. Ajustes → Otras IA → activa "Usar otras IA para chat simple".
2. Abre **Local**. En la clave pon exactamente el valor de `--api-key`. Sin clave, Zafiro no usa Local.
3. Modelo: déjalo vacío. Por defecto envía `gemma-3-1b-it`; con un solo modelo cargado, llama-server no debería depender de ese nombre (sin probar).
4. Pulsa "Probar conexión". Debe salir OK con la clave.
5. Para usar solo Local, elígelo en el selector de modelo del chat (**Elegir modelo**). Aparece activo solo cuando tiene clave. En Automático, Local se prueba después de Groq, Gemini, NVIDIA y OpenRouter, y antes de las IA añadidas con **Usar en Automático**.

## Notas

- Local no aparece en OpenCode: OpenCode no tiene ese proveedor.
- En Automático, si Local no empieza a responder en 40 segundos, Zafiro pasa a la siguiente IA.
- Si activas "Pasar estas claves a la Terminal", Zafiro define `LLAMA_API_KEY`. llama-server la lee como `--api-key` cuando no pasas el flag (según la documentación de llama.cpp; sin probar).
- Un modelo de 1B responde peor que las IA de la nube. Sirve para chats sencillos.
