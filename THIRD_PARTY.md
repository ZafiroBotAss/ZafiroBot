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
- Claude, Groq, Gemini, NVIDIA, OpenRouter, Grok y Telegram son servicios de sus dueños; se usan con tus propias cuentas.


## Servidor MCP (`mcp/zafiro-mcp`, no va en el APK)

Declara licencia MIT en su `package.json`. npm descarga sus dependencias, todas MIT: `@modelcontextprotocol/sdk`, `zod`, `express` y `express-rate-limit`.
