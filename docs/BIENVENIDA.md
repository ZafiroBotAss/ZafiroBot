# Lista de bienvenida (borrador)

Rama `claude/bienvenida-borrador`. Sin unir a `main` y sin versión nueva: cada cosa espera el sí del dueño.

## Qué hace

Una persona que instala Zafiro por primera vez ve en **Inicio**, bajo el saludo, una lista corta «Primeros pasos»:

1. **Habla con Zafiro.** Se tacha cuando llega una respuesta de verdad (por el chat o por la voz), no al enviar.
2. **Mira el Radar.** Se tacha cuando el Radar ya muestra datos en pantalla, no al abrir la pestaña vacía.

Cuando las dos están hechas, la lista desaparece y no vuelve. Quien **actualiza** desde una versión anterior no la ve (se activa solo si `firstInstallTime == lastUpdateTime`).

## Dónde está cada cosa

| Pieza | Archivo |
|---|---|
| Tareas y estado (lógica pura, con pruebas) | `domain/welcome/WelcomeState.kt` |
| **Todos los textos** de la lista y de la guía | `domain/welcome/WelcomeTexts.kt` |
| **Instrucciones para Zafiro / Qwen** mientras la persona es nueva | `domain/welcome/WelcomeGuide.kt` |
| Guardado (preferencias `welcome`, sin secretos) | `data/welcome/WelcomeStore.kt` |
| Pantalla (solo texto y marcas, fácil de reestilizar) | `ui/home/WelcomeChecklist.kt` |

Enganches (una línea cada uno): `ChatViewModel` (respuesta guardada → `TALK`; añade `WelcomeGuide.rule` al prompt), `VoiceController.finish` (`onReplied`), `RadarScreen` (`onBriefingShown`), `HomeScreen` (parámetro `welcome`), `AppContainer` (`val welcome`).

## Para el chat principal (diseño y textos)

- Cambia los textos en `WelcomeTexts.kt`; si cambias una clave, cámbiala también en `lang/en.json`, `pt.json` y `fr.json` (lo exige `I18nTest`). Las marcas `✓` y `○` están en `WelcomeChecklist.kt`.
- La guía de la IA (`WelcomeGuide.TEMPLATE`) es un borrador. Es corta a propósito: Qwen local tiene muy poco espacio (`LocalPrompt.MAX_INPUT_CHARS`).
- La guía va a todas las IA del chat (Claude incluido) y solo mientras la lista está visible. La voz no la recibe todavía (usa su propia personalidad en `VoicePersona`).

## Para volver a ver la lista al probar

Desinstala la app y vuelve a instalarla (una instalación encima cuenta como actualización y no la muestra), o llama `container.welcome.restart()` desde código. No hay botón en Ajustes todavía.

## Sin probar en el teléfono

Todo. Compila y las pruebas unitarias pasan; la lista, el tachado, los dos enganches de «hecho» y la guía con Qwen real nunca se han visto en un teléfono.
