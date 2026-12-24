# Zafiro

Zafiro es un asistente personal para teléfonos Android. Le escribes o le hablas, y responde preguntas, abre apps, pone alarmas y te recuerda cosas.

**[⬇️ Descargar Zafiro](https://github.com/ZafiroBotAss/ZafiroBot/releases/latest/download/Z4firo.apk)** (versión 1.34.0, unos 25 MB)

¿Vienes a probarla? Sigue los pasos en orden. No necesitas saber de programación.

> **Está en pruebas.** Algunas funciones pueden fallar, y tu ayuda sirve justo para encontrarlas. Mientras la pruebas, no escribas contraseñas ni datos privados.

## Qué necesitas

- Un teléfono con **Android 8 o más nuevo** y procesador de 64 bits (arm64), como casi todos los de los últimos años. En iPhone no funciona.
- **Wi-Fi**, porque algunas descargas son grandes.

## 1. Instala la app

1. Abre esta página en tu teléfono y toca **Descargar Zafiro**, arriba.
2. Abre el archivo `Z4firo.apk` que se descargó.
3. Si Android te pide permiso para instalar apps desde tu navegador, actívalo y vuelve atrás.
4. Toca **Instalar** y abre Zafiro.

Android puede avisarte de que no conoce la app, porque no está en Play Store. Si la descargaste desde esta página, busca **Más detalles** y luego **Instalar de todas formas** (el texto cambia según el teléfono). No hace falta apagar Play Protect.

## 2. Dale permiso al micrófono

Abajo verás cinco pestañas: **Inicio, Chat, Radar, Terminal y Ajustes**.

1. Toca **Ajustes**.
2. En la tarjeta **Para empezar**, busca **Micrófono** y toca **Dar permiso**.

Los otros permisos de esa tarjeta son opcionales. Para esta prueba, deja apagada la **Accesibilidad**.

## 3. Elige quién responde

Zafiro necesita una IA para contestar en el chat. Elige **una** opción. Si no sabes cuál, usa la A.

### A. IA dentro del teléfono (la más fácil)

Es gratis, no pide cuenta y funciona sin internet. A cambio, es pequeña: **se equivoca a menudo e inventa datos**.

1. Entra en **Ajustes → IA y claves → IA en el teléfono (Qwen)**.
2. Con Wi-Fi, toca **Descargar**. Baja unos 620 MB y necesita unos 1,2 GB libres. Deja la app abierta hasta que termine.
3. Toca **Usar para responder el chat**.

### B. Groq (responde mejor)

Tiene plan gratis, pero pide crear una cuenta y necesita internet.

1. Entra en **Ajustes → IA y claves → Otras IA**.
2. Enciende **Usar otras IA para chat simple**.
3. Toca **Groq** y luego **Obtener clave en Groq**. Se abre su página: crea tu cuenta, crea una clave y cópiala.
4. Vuelve a Zafiro, pégala en **Clave de Groq** y toca **Probar conexión**.
5. Baja hasta el final y toca **Guardar**.

La clave es como una contraseña: no se la pases a nadie.

### C. Claude (solo si ya pagas un plan)

El plan gratis de Claude no sirve para esto. Los pasos están en la [guía de usuario](docs/GUIA-USUARIO.md#2-primer-arranque).

## 4. Qué probar

Prueba esto en orden y anota el número de lo que falle.

1. **Chat:** en la pestaña **Chat**, escribe «explícame qué es la gravedad en dos líneas».
2. **Abrir una app:** en el chat, escribe «abre YouTube».
3. **Voz:** en **Inicio**, toca **Hablar con Zafiro** y di «pon un temporizador de 5 minutos».
4. **Recordatorio:** otra vez por voz, di «recuérdame comprar pan en 2 horas». Debe aparecer en **Ajustes → Asistente y «Zafiro» → Pendientes**.
5. **Memoria:** en el chat, escribe «recuerda que me gusta el café». Debe aparecer en **Ajustes → Asistente y «Zafiro» → Memoria**.
6. **Radar:** en la pestaña **Radar**, toca **Cambiar ciudad** y mira si salen el clima, el dólar y el próximo feriado.
7. **WhatsApp:** avisa antes a la persona. Luego escribe en el chat «manda un mensaje a Ana diciéndole que es una prueba», con el nombre de tu contacto. Zafiro te pide confirmar y deja el mensaje escrito en WhatsApp. **Tú tocas Enviar.**

La primera vez que uses la voz, Zafiro te pedirá ver tus contactos. Lo necesita para encontrar a quién llamar o escribir.

> **Ojo con WhatsApp:** en esta versión, si activas la **Accesibilidad**, Zafiro puede tocar **Enviar** por su cuenta después de que confirmes. Por eso conviene dejarla apagada. El arreglo ya está en el código y llegará con la próxima versión.

## 5. Qué sigue siendo experimental

Hasta ahora, en un teléfono real solo consta como probado esto:

- el chat con la IA dentro del teléfono (opción A, el modelo 0.8B);
- que Zafiro aprenda cosas que cuentas de ti, como «prefiero respuestas cortas».

**Lo demás ya está en la app, pero falta confirmarlo en un teléfono.** Si algo de la lista no funciona, no es culpa tuya: avísanos.

## 6. Cómo avisar de una falla

Tienes dos formas:

- **Por mensaje**, a la persona que te pasó este enlace.
- **En GitHub**, en [Problemas (Issues)](https://github.com/ZafiroBotAss/ZafiroBot/issues), con el botón **New issue**. Pide cuenta de GitHub y **cualquiera puede leerlo**.

Copia esto y complétalo:

```text
Teléfono y versión de Android:
Versión de Zafiro:
Qué IA uso (A, B o C):
Qué hice:
Qué esperaba:
Qué pasó:
```

La versión de Zafiro está en **Ajustes → Avanzado → Actualizaciones**. Una captura ayuda mucho, pero tapa antes nombres, números, mensajes y claves.

## Si algo no funciona

| Qué pasa | Qué hacer |
|---|---|
| No se instala | Comprueba que tengas Android 8 o más nuevo. Si ya tenías otra copia de Zafiro que no venía de aquí, desinstálala primero (se borra lo que guardaste en ella). |
| El chat no responde | Repasa el paso 3. En la opción B, usa **Probar conexión** y no olvides **Guardar**. |
| La descarga de la IA se corta | Vuelve a tocar **Descargar** con Wi-Fi y deja la app abierta. La descarga del modelo empieza de nuevo. |
| No te oye | Revisa el permiso del micrófono. El reconocimiento de voz suele depender de la app de Google: comprueba que esté instalada y activa. |
| Quieres actualizar | **Ajustes → Avanzado → Actualizaciones → Buscar actualización**. |
| Quieres quitarla | Desinstálala como cualquier otra app. |

## Tus datos

- Tus chats y recordatorios se guardan en tu teléfono, y las claves se guardan cifradas.
- Con la **opción A**, lo que escribes en el chat no sale del teléfono.
- Con la **opción B o C**, lo que escribes se envía a esa IA, junto con los recuerdos que vengan al caso. Los planes gratis pueden usar lo que envías para mejorar sus modelos.

El detalle completo está en [Privacidad](docs/DETALLES.md#privacidad).

## Más información

- [Guía de usuario](docs/GUIA-USUARIO.md): todas las pantallas, paso a paso.
- [Detalle técnico y lista completa de funciones](docs/DETALLES.md): novedades, límites, arquitectura y cómo compilar.
- [Estado del proyecto](docs/ESTADO.md): qué está hecho, a medias o pendiente.
- [Todas las versiones](https://github.com/ZafiroBotAss/ZafiroBot/releases).

## Licencia y créditos

Apache 2.0, © 2026 dremarc. Ver [LICENSE](LICENSE) y [NOTICE](NOTICE).

El software de terceros conserva sus propias licencias: [THIRD_PARTY.md](THIRD_PARTY.md). Imágenes, logos y fuentes: [créditos de imágenes](docs/licenses/CREDITOS-IMAGENES.md). Proyectos que inspiraron a Zafiro: [créditos del ecosistema](docs/DETALLES.md#inspiración-y-créditos-del-ecosistema).
