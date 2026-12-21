# Software de terceros

El APK incluye en `app/src/main/assets/linux/arm64/` binarios sin modificar, extraídos de los paquetes aarch64 de Termux (packages.termux.dev).

| Binario | Versión | Licencia | Código fuente |
|---|---|---|---|
| proot, loader | 5.1.107.102 | GPL-2.0 | https://github.com/termux/proot |
| libtalloc.so.2 | 2.5.0 | GPL-3.0 según Termux | https://www.samba.org/ftp/talloc/ |
| libandroid-shmem.so | 0.7 | BSD | https://github.com/termux/libandroid-shmem |

Recetas de compilación: https://github.com/termux/termux-packages (`packages/proot`, `packages/libtalloc`, `packages/libandroid-shmem`).
Textos de las licencias GPL: `docs/licenses/`.

Librerías `terminal-emulator` y `terminal-view` de termux-app v0.118.3: Apache 2.0.

Tipografías incluidas en `app/src/main/res/font/`, bajo SIL Open Font License 1.1: Manrope (`docs/licenses/OFL-Manrope.txt`), Inter, Copyright 2016 The Inter Project Authors, https://github.com/rsms/inter (`docs/licenses/OFL-Inter.txt`) y Newsreader, Copyright 2020 The Newsreader Project Authors, https://github.com/productiontype/Newsreader (`docs/licenses/OFL-Newsreader.txt`).

## Catálogo de proveedores y logos

`app/src/main/assets/ai_catalog.json` es un recorte de [models.dev](https://models.dev) (licencia MIT, Copyright (c) 2025 models.dev), generado con `scripts/generar_catalogo_ia.py`.

Los trazados de `app/src/main/res/drawable/logo_*.xml` (Claude, Groq, Gemini, NVIDIA, OpenRouter, Grok, OpenAI, Mistral, DeepSeek y Cerebras) vienen de [lobe-icons](https://github.com/lobehub/lobe-icons) (licencia MIT, Copyright (c) 2023 LobeHub), convertidos a vectores de Android.

La licencia MIT de ambos:

> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:
>
> The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
>
> THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

Los logos son marcas registradas de sus dueños, se usan solo para identificar cada servicio y **no** están cubiertos por la licencia de Zafiro. Z4firo no está afiliada a ninguna de esas empresas.

Ubuntu y Claude Code no se incluyen: la app los descarga en el teléfono desde sus fuentes oficiales.

## Bibliotecas compiladas en la app

| Biblioteca | Licencia | Proyecto |
|---|---|---|
| AndroidX y Jetpack Compose (Core, Activity, Compose, Material 3, Material Icons, Lifecycle, Navigation, Room, WorkManager, Security Crypto, ExifInterface) | Apache 2.0 | https://developer.android.com/jetpack |
| Kotlin, kotlinx.coroutines y kotlinx.serialization | Apache 2.0 | https://github.com/JetBrains/kotlin |
| OkHttp | Apache 2.0 | https://github.com/square/okhttp |
| Haze | Apache 2.0 | https://github.com/chrisbanes/haze |
| terminal-emulator y terminal-view (termux-app) | Apache 2.0 | https://github.com/termux/termux-app |

JUnit (EPL 1.0) se usa solo en las pruebas y no va en el APK.

## Programas y servicios compatibles, no incluidos

- [llama.cpp](https://github.com/ggml-org/llama.cpp) (MIT): el proveedor «Local» se conecta a un `llama-server` que instalas tú.
- Claude, Groq, Gemini, NVIDIA, OpenRouter, Grok, OpenAI, Mistral, DeepSeek, Cerebras, los demás proveedores del catálogo y Telegram son servicios de sus dueños; se usan con tus propias cuentas.
- Voz en la nube opcional: [Gemini API](https://ai.google.dev/gemini-api/terms) y [ElevenLabs](https://elevenlabs.io/terms-of-use), con tu clave y sujetos a sus condiciones. No se incluye código ni audio suyo.


## Complemento de voz local (aparte, no va en el APK de Zafiro)

En **Mods → Mods recomendados** puedes instalar una app de voz sin conexión. Zafiro la descarga de la publicación oficial, comprueba tamaño, SHA-256, paquete y firma, y Android pide tu confirmación. Zafiro no enlaza su código ni lo redistribuye: le pide leer texto mediante la interfaz de voz de Android.

| Componente | Licencia | Fuente |
|---|---|---|
| Motor TTS sherpa-onnx 2.0.3 (`com.k2fsa.sherpa.onnx.tts.engine`) | Apache 2.0 | https://github.com/k2-fsa/sherpa-onnx |
| Voz Piper es_MX «claude» high | apache-2.0 según su ficha | https://huggingface.co/rhasspy/piper-voices/tree/main/es/es_MX/claude/high |
| espeak-ng (incluido en esa app para la fonetización) | GPL-3.0 | https://github.com/espeak-ng/espeak-ng |

Esa app aparte incluye espeak-ng, de licencia GPL-3.0, además de ONNX Runtime (MIT).

## Servidor MCP (`mcp/zafiro-mcp`, no va en el APK)

Declara licencia MIT en su `package.json`. npm descarga sus dependencias, todas MIT: `@modelcontextprotocol/sdk`, `zod`, `express` y `express-rate-limit`.
