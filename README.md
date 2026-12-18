# Z4firo

[**Descargar el APK**](https://github.com/ZafiroBotAss/ZafiroBot/releases/latest/download/Z4firo.apk) · [Todas las versiones](https://github.com/ZafiroBotAss/ZafiroBot/releases)

Asistente personal para Android (Kotlin, Jetpack Compose, Material 3). Usa **Claude Code** dentro de un Linux que corre en la propia app, con tu cuenta de Claude. No necesita API key.

Guía para usuarios: [docs/GUIA-USUARIO.md](docs/GUIA-USUARIO.md)

## Características

- **Terminal**: Ubuntu (proot) descargable desde la app, con Claude Code instalado mediante su instalador oficial. Botón para instalar OpenCode, Gemini CLI, Codex CLI y Qwen Code, y opción (apagada por defecto) para pasarles tus claves.
- **Selector de modelo** junto al campo de texto (Fable 5.2, Opus 5.5, Sonnet 5.5, Haiku 5.5, automático u otra IA) y pantalla **Uso** con tokens por respuesta, de hoy, 7 y 30 días y por modelo, y límites de tu plan de Claude.
- **Extensiones**: skills (instrucciones en `SKILL.md`) y servidores **MCP** remotos en el chat. Cada herramienta MCP se marca a mano; los tokens se guardan cifrados. No se combinan con Mi Google. Un chat con servidores MCP sigue en Claude: sus datos no van a IA gratis.
- **Chat** con Claude, con historial, adjuntos (imagen, PDF, texto), búsqueda web, dictado y lectura en voz alta.
- **Diseño** negro AMOLED con barras acrílicas. Mantén pulsado un chat del menú para borrar varias conversaciones.
- **Mensajes de WhatsApp desde el chat**: pide uno y aparece una tarjeta editable. Si el contacto tiene una notificación activa, se responde desde ella tras confirmar; si no, se abre WhatsApp y lo envías allí.
- **Mi Google**: lectura de Gmail, Calendar y Drive con los conectores de tu cuenta de Claude. Solo lectura.
- **Radar**: resumen del día (clima, dólar, feriados), pendientes, recordatorios y aviso diario.
- **WhatsApp** (opcional): lee los mensajes de las notificaciones, los resume y redacta respuestas con Claude. No se guardan en el teléfono ni van a IA gratis; nada se envía sin tu confirmación.
- **Integración API's** (opcional): Groq, Gemini, NVIDIA y OpenRouter (planes gratis) y Grok de xAI (de pago) para chat simple, con tus claves; puedes añadir varias por proveedor y Zafiro pasa a la siguiente sola si una da error de autenticación, saldo o límite de peticiones. En Automático solo se usan los gratis; Grok responde si lo eliges. Groq y Grok son empresas distintas. Los datos de Google nunca se envían a estos servicios.
- Imágenes con `/imagine <descripción>`, mediante **Pollinations** (servicio independiente de Anthropic).
- Copia de seguridad en JSON (sin claves), idiomas descargables (inglés, portugués, francés) y actualizador interno.

## T-Code en la Terminal

En **Terminal → Herramientas de IA** aparece la tarjeta **T-Code** (editor de código para terminal) con estos botones:

- **Instalar** (o **Actualizar**, si ya está): copia el binario de la app al Ubuntu, en `/usr/local/bin/tcode`, y verifica su SHA-256 antes de dejarlo.
- **Abrir** (solo cuando está instalado): escribe `tcode` y Enter en la sesión de terminal activa. Si hay otro programa en primer plano, el texto le llega a él.

El binario es un build estático arm64 de T-CODE (rama `termux` de tcode-rs, commit `59863db`), incluido en `app/src/main/assets/linux/arm64/tcode` (4,6 MB). SHA-256: `060c983401863251aa5e182ae5406726990ff9af3cb04ea80f4626c52f196118`.

**Estado:** sin compilar (la PC de desarrollo no tiene Android SDK) y sin probar como APK en un teléfono. El binario suelto se ejecutó a mano con adb dentro del Ubuntu de la app y funcionó.

## Instalar

1. Descarga `Z4firo.apk` y permite instalar apps de esa fuente. Requiere Android 8 o superior y procesador `arm64-v8a`.
2. Abre el menú (☰) → **Terminal** e instala Linux.
3. En la terminal ejecuta `claude` e inicia sesión con tu cuenta.
4. Vuelve al chat y escribe.

Opcional: en **Ajustes → Claude** puedes poner una API key de Anthropic; el chat usará la API en lugar de Claude Code (salvo en Mi Google).

Las siguientes versiones se instalan desde **Ajustes → Actualización y acerca de**.

## Privacidad

- La app no lee ni guarda las credenciales de Claude. Claude Code se usa sin modificar.
- Las claves que pegues se guardan cifradas en el dispositivo (`EncryptedSharedPreferences`).
- Conversaciones y recordatorios se guardan en el teléfono.

## Compilar

Requisitos: JDK 17, Android SDK (plataforma 35 y build-tools) y `ANDROID_HOME` apuntando al SDK.

```bash
./gradlew assembleDebug testDebugUnitTest
```

En Windows usa `gradlew.bat`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. Un APK firmado con otra clave no se instala encima del publicado.

`targetSdk = 28` es intencional: permite ejecutar los binarios descargados.

## Arquitectura

```
com.dremarc.zafiro
├── data/     Room, ajustes cifrados, Linux (proot), Claude Code, IA gratis, Radar, copias, actualizador
├── domain/   modelos, interfaces y enrutado del chat
├── i18n/     textos y paquetes de idioma
└── ui/       Compose: chat, terminal, radar, ajustes
```

Las dependencias se crean a mano en `AppContainer`. Las versiones están en `gradle/libs.versions.toml`. Los paquetes de idioma están en `lang/`.

## Límites

- Máximo 5 adjuntos por mensaje. PDF hasta 20 MB, texto hasta 512 KB.
- Los adjuntos se envían solo en el turno en que se añaden.
- El uso del chat y del Radar consume tu plan de Claude (o tu API key).

## Créditos

Imágenes, logos, fuentes y bibliotecas: [docs/licenses/CREDITOS-IMAGENES.md](docs/licenses/CREDITOS-IMAGENES.md).
