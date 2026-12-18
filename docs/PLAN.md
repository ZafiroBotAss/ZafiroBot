# Z4firo: terminal con Claude Code dentro de la app

Meta: pestaña Terminal en Z4firo con Ubuntu (proot) y Claude Code. Sin Termux y sin API key.

## Fases
1. (ahora) Terminal + Linux descargable + `claude --version` en el teléfono. Arreglo de la caja de texto.
2. Chat y voz usan Claude Code (`claude -p --output-format stream-json`).
3. Gmail, Calendar y Drive con conectores de Claude, con confirmación.
4. Radar, recordatorios, avisos.
5. WhatsApp mediante notificaciones: leer, resumir y responder solo con confirmación (1.10.0).

## Reglas
- Claude Code sin modificar, instalado con su instalador oficial. La app nunca lee, guarda ni envía tokens o credenciales de Claude.
- `targetSdk = 28` (necesario para ejecutar binarios descargados). Solo `arm64-v8a`.
- Descargas por HTTPS con SHA-256 verificado cuando la fuente lo publique.
- Kotlin + Compose. Textos de interfaz en español. Comentarios cortos.
- Sin secretos en el repo (es público).

## Contrato
`data/linux/LinuxEnvironment.kt` (ya escrito, no cambiar sin avisar).

## Reparto de archivos (no tocar lo ajeno)
| Rol | Archivos |
|---|---|
| Terminal | `ui/terminal/**`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `settings.gradle.kts`, `AndroidManifest.xml`, `proguard-rules.pro`, `AppNavHost.kt`, `AppContainer.kt`, `ConversationDrawer.kt`, `ChatScreen.kt` |
| Motor Linux | `data/linux/**`, `app/src/main/assets/**`, `app/src/test/**` |
| UI | `ui/chat/components/Composer.kt` |
| QA | solo lectura, build y teléfono |

Agentes en paralelo: no ejecutar Gradle, no hacer commit, no tocar el teléfono. La integración y el build van después.

## Éxito de fase 1
- `assembleDebug` compila.
- Drawer > Terminal abre, instala Linux con progreso y deja un shell usable.
- `claude --version` responde dentro de la terminal.
- Caja de texto del chat ancha y sin quedar bajo la barra de gestos.

## T-Code (rama `integracion-tcode`)
- Tarjeta en Terminal → Herramientas de IA con Instalar, Actualizar y Abrir. Detalle en el README.
- Pendiente: compilar el APK en la PC con Windows, probarlo en el teléfono y decidir si la rama pasa a `feature/terminal`.
