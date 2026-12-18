# Guía de usuario de Z4firo (Zafiro)

Esta guía es para ti, que acabas de instalar la app. No hace falta saber de programación.

## 1. Qué es y qué necesitas

Z4firo es un asistente personal para Android. Charlas con una IA, y la app puede resumir tus mensajes de WhatsApp, revisar tu Google y recordarte cosas.

Lo que usa por dentro es **Claude Code**, un programa de Claude que corre dentro de un Linux que la app instala en tu teléfono.

Necesitas:

- Un teléfono Android 8 o superior con procesador **arm64** (casi todos los de los últimos años).
- **Wi-Fi** para la primera instalación (la descarga es grande).
- Una **cuenta de Claude** (para iniciar sesión en Claude Code). Las funciones de Claude dependen de tu plan.

## 2. Primer arranque

1. Abre la app y toca el menú (☰).
2. Entra en **Terminal**.
3. Verás "Linux no está instalado". Conéctate a Wi-Fi y pulsa **Instalar Linux**.
4. Espera. La app descarga Ubuntu y luego instala Claude Code con su instalador oficial.
5. Cuando termine tendrás una pantalla de comandos. Escribe `claude` y pulsa Enter.
6. Claude te mostrará un enlace para iniciar sesión. Ábrelo, entra con tu cuenta de Claude y vuelve a la app.
7. Vuelve al chat y escribe tu primer mensaje.

**Por qué tarda minutos y gasta datos:** se descarga un sistema Linux completo y Claude Code. Es una sola vez. No uses datos móviles si tu plan es limitado.

**Si la descarga falla:** pulsa **Reintentar**. Si Android pide un permiso, actívalo, vuelve y pulsa **Instalar**; tus datos se conservan.

**Enlaces cortados en la terminal:** si un enlace se ve cortado, pulsa `c` y vuelve a tocar "Abrir enlace".

**Ya funciona:** si el shell se cierra, verás "El shell ha terminado." y el botón **Reiniciar**.

## 3. Chatear

El chat está en la pantalla principal. Escribe en el campo "Pregunta a Z4firo…" y pulsa la flecha para enviar. Mientras responde, el botón cambia a "Detener respuesta".

### Elegir modelo

Junto al campo de texto hay un selector. Toca **Elegir modelo**. Opciones:

- **Automático**: usa tus IA gratis si las activaste; si no, Claude.
- **Haiku 5.5**: rápido y ligero.
- **Sonnet 5.5**: equilibrado para el día a día.
- **Opus 5.5**: para tareas complejas.
- **Fable 5.2**: el más capaz; gasta más de tu límite.
- En "Otras IA" aparecen los proveedores a los que les pusiste clave (sección 4).

El botón **Ver uso** abre la pantalla de consumo.

### Conversaciones

- Abre el menú (☰) para ver tus **Conversaciones**.
- **Nuevo chat** empieza una conversación limpia.
- **Buscar chats** filtra por texto.
- En los tres puntos ("Más opciones") de un chat puedes **Renombrar** o **Eliminar**.
- Mantén pulsado un chat para elegir varios y borrarlos juntos.

### Adjuntar y herramientas

Toca el botón **+** ("Adjuntar y herramientas"):

- **Galería**, **Cámara** y **Archivo** para adjuntar imagen, PDF o texto.
- **Crear imagen** (ver más abajo).
- Interruptores: **Búsqueda web**, **Mi Google** y **Extensiones**.

### Voz

- El micrófono ("Dictar por voz") escribe lo que dices. Pulsa de nuevo para detener.
- La app también puede leer respuestas en voz alta.

### Imágenes con /imagine

Escribe `/imagine` y una descripción, por ejemplo `/imagine un zafiro brillante`. También sirve el botón **Crear imagen**. Las imágenes las genera **Pollinations**, un servicio independiente de Anthropic.

## 4. Ajustes → Integración API's

Aquí puedes usar otras IA además de Claude para charlas sencillas.

### Qué es una API key

Una **API key** (clave) es como una contraseña que te da un proveedor de IA para que una app use su servicio a tu nombre. Se la pides al proveedor, la copias y la pegas en Z4firo. **Guárdala en secreto.**

### Obtener una clave

En cada proveedor, el botón **Obtener clave en …** abre su página. Necesitas crear una cuenta allí.

| Proveedor | Costo | Página de claves |
|---|---|---|
| Groq | plan gratis | https://console.groq.com/keys |
| Gemini | plan gratis | https://aistudio.google.com/apikey |
| NVIDIA | plan gratis | https://build.nvidia.com/settings/api-keys |
| OpenRouter | plan gratis | https://openrouter.ai/settings/keys |
| Grok (xAI) | **de pago** (cada respuesta consume tu saldo) | https://console.x.ai/team/default/api-keys |

Cuidado: **Groq** (con q) y **Grok** (con k, de xAI) son empresas distintas.

### Pegar la clave

1. Ve a **Ajustes → Integración API's**.
2. Abre el proveedor (toca su nombre).
3. Pega la clave en "Clave de …". El ojo (**Mostrar** / **Ocultar**) deja ver lo que pegaste.
4. Pulsa **Guardar**.

El proveedor pasa a decir **Con clave**.

### Varias claves por proveedor

1. En el proveedor, pulsa **Añadir otra clave** y pega la segunda.
2. Repite si quieres más. **Quitar clave** borra una.
3. Pulsa **Guardar**.

Con varias claves, si una da error de autenticación, se queda sin saldo o llega a su límite de peticiones, Zafiro **pasa a la siguiente sola**. El proveedor mostrará "N claves".

### Campo "Modelo"

Cada proveedor trae un modelo por defecto (se ve en gris). Si dejas el campo **Modelo** vacío, se usa ese. Si escribes otro, tiene que ser **exactamente** el nombre que muestra el proveedor.

### Cómo se usan

- Solo para charlas sencillas. Con Mi Google, búsqueda web, imágenes o PDF se usa Claude.
- En **Automático** solo se usan los gratis, en este orden: Groq, Gemini, NVIDIA y OpenRouter (los que tengan clave). Si uno falla, prueba el siguiente y al final Claude.
- **Grok** responde solo si lo eliges a mano como modelo.

### Seguridad

- Las claves se guardan **cifradas en tu teléfono**. No están en el código de la app ni se suben a ningún repositorio.
- Los chats con datos de Google **nunca** van a estas IA.
- Los planes gratis pueden usar lo que envías para mejorar sus modelos. **No envíes datos privados ni sensibles** con ellos.
- "Pasar estas claves a la Terminal" está **apagado** por defecto. Si lo enciendes, los programas de la Terminal podrán leer tus claves. La clave de Anthropic nunca se pasa.

### Ajustes → Claude

Ahí hay una clave de Anthropic **opcional**. Vacía, el chat usa Claude Code de la Terminal. También puedes cambiar el modelo, la personalidad (prompt del sistema) y, en "Apariencia y chat", el tema y la búsqueda web por defecto.

## 5. Terminal → Herramientas de IA

En **Terminal** pulsa **Herramientas de IA**. Puedes instalar:

- **OpenCode** (comando `opencode`)
- **Gemini CLI** (comando `gemini`)
- **Codex CLI** (comando `codex`)
- **Qwen Code** (comando `qwen`)

Pulsa **Instalar** y espera ("Instalando… puede tardar varios minutos"). Usa Wi-Fi. Cuando termina, la tarjeta dice "Escribe: …" con el comando; el botón pasa a **Actualizar**. Cada herramienta tiene sus propias condiciones y costes.

Para que usen tus claves, enciende "Pasar estas claves a la Terminal" en Integración API's, guarda y usa **Reiniciar terminal**.

No encontré un editor T-Code en esta versión, así que no se describe aquí.

## 6. Otras pantallas

Se abren desde el menú (☰).

### Radar
Resumen del día para tu ciudad: clima, dólar y próximo feriado. Cambia la ciudad con **Cambiar ciudad**. También tiene:

- **Aviso diario**: elige la hora (**Hora**). Pulsa **Activar notificaciones** si hace falta.
- **Pendientes de Google**: **Revisar pendientes** (solo lectura, usa tu plan de Claude). Cada pendiente se puede **Recordarme** o **Descartar**.
- **Recordatorios**: **Nuevo recordatorio**, con opciones "En 1 hora", "A las 08:00" o "Elegir fecha y hora".

### WhatsApp
Lee tus mensajes **desde las notificaciones** (WhatsApp no te da otra forma). Para eso:

1. Entra a WhatsApp y enciende **Leer mensajes de las notificaciones**.
2. Pulsa **Dar acceso a notificaciones** y activa Z4firo en la lista de Android.
3. Los mensajes aparecen cuando WhatsApp muestra una notificación.
4. **Resumir mensajes** hace un resumen. **Redactar con Claude** escribe una respuesta.
5. Los mensajes no se guardan en el teléfono ni van a IA gratis. Solo van a Claude cuando pulsas Resumir o Redactar.

**Regla de oro: nada se envía sin tu confirmación.** Si pides un mensaje desde el chat, aparece una tarjeta "Mensaje de WhatsApp" que puedes editar. Si el contacto tiene una notificación activa, se responde desde ella tras confirmar con **Enviar**. Si no, **Abrir WhatsApp** lo prepara y tú pulsas enviar allí.

### Mi Google
Actívalo con el interruptor **Mi Google** del botón **+**. Lee tu Gmail, Calendar y Drive con los conectores de tu cuenta de Claude. **Solo lectura**: no envía ni borra nada. No funciona junto a Extensiones.

### Uso
Muestra los tokens (trozos de texto que cuenta la IA) de hoy, 7 y 30 días y por modelo, y los límites de tu plan de Claude. **Borrar historial de uso** borra solo las cifras, no tus chats.

### Extensiones
- **Skills**: instrucciones que Claude aplica cuando vienen al caso. Solo texto; no ejecutan programas. Puedes crear una (**Nueva skill**) o **Importar SKILL.md**.
- **Servidores MCP**: conectan Claude con otros servicios en internet. **Añadir servidor**, luego **Conectar y ver herramientas** y marca a mano las que quieras permitir.

Para usarlas, activa **Extensiones** en el botón **+** del chat. Un chat con extensiones se queda en Claude: sus datos no van a IA gratis.

## 7. Copia de seguridad e idioma

**Ajustes → Copia de seguridad**

- **Exportar copia**: guarda conversaciones, ajustes y recordatorios en un archivo JSON.
- **Restaurar copia**: la recupera.
- No incluye claves, sesión de Claude, imágenes ni Linux. El archivo **no va cifrado**: guárdalo en un lugar seguro.

**Ajustes → Idioma · Language**

El español viene incluido. Los demás idiomas se descargan al elegirlos (**Actualizar lista** busca nuevos).

**Ajustes → Almacenamiento** muestra el espacio usado y deja **Vaciar caché**.

## 8. Si algo falla

| Problema | Qué hacer |
|---|---|
| El chat "no responde" con otra IA | Revisa que la clave sea válida en la página del proveedor (usa **Obtener clave en …**). Comprueba el nombre del modelo y que haya internet. Con varias claves, añade otra. |
| Gemini da error de modelo | El campo **Modelo** debe ser exactamente el nombre que lista Gemini. Si dudas, déjalo vacío para usar el por defecto. |
| Terminal atascada en la instalación | Verifica que tengas Wi-Fi y espacio. Pulsa **Reintentar**. Si Android pide un permiso, actívalo y pulsa **Instalar** de nuevo. |
| No puedo activar el acceso a notificaciones (Xiaomi / MIUI) | Android bloquea el interruptor ("ajustes restringidos"). En la pantalla de WhatsApp pulsa **Información de la app**, abre el menú de los tres puntos y permite los ajustes restringidos. Luego vuelve a **Dar acceso a notificaciones**. (Los pasos exactos varían por versión de MIUI; sin verificar) |
| Se corta con la pantalla apagada | Desactiva la optimización de batería para Z4firo en los ajustes de Android. (Ruta exacta según tu marca; sin verificar) |
| Quiero la última versión | **Ajustes → Actualización y acerca de → Buscar actualización**. Verás "Novedades de esta versión". |
| Las notificaciones del Radar no llegan | Pulsa **Activar notificaciones** en Radar y revisa la batería. |

## 9. Privacidad

- La app **no lee ni guarda** tus credenciales de Claude. Claude Code se usa sin modificar.
- Tus claves de otros proveedores se guardan **cifradas** en el teléfono.
- Tus conversaciones y recordatorios se guardan **solo en el teléfono**.
- Los datos de Google y los mensajes de WhatsApp **no van** a las IA gratis.
- Las imágenes de `/imagine` pasan por Pollinations.
- Clima, dólar y feriados se piden a servicios gratis (Open-Meteo, exchangerate-api y Nager.Date).
- Las copias de seguridad no van cifradas.
