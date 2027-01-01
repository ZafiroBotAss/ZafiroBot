# Guía de usuario de Zafiro

Esta guía es para ti, que acabas de instalar la app. No hace falta saber de programación. Si aún no la instalaste o solo vienes a probarla, empieza por el [README](../README.md).

Abajo hay cinco pestañas: **Inicio, Chat, Radar, Terminal y Ajustes**. Los nombres de esta guía son los de la versión 1.34.0.

## 1. Qué es y qué necesitas

Zafiro es un asistente personal para Android. Charlas con una IA, y la app puede resumir tus mensajes de WhatsApp, revisar tu Google y recordarte cosas.

Lo que usa por dentro es **Claude Code**, un programa de Claude que corre dentro de un Linux que la app instala en tu teléfono.

Necesitas:

- Un teléfono Android 8 o superior con procesador **arm64** (casi todos los de los últimos años).
- **Wi-Fi** para la primera instalación (la descarga es grande).
- Para que responda Claude, una **cuenta de Claude con plan de pago**: el plan gratis no incluye Claude Code. Sin ella puedes usar otra IA (sección 4) o la IA dentro del teléfono (**Ajustes → IA y claves → IA en el teléfono (Qwen)**).

## 2. Primer arranque

Estos pasos son para usar Claude. Si vas a usar otra IA, pasa a la sección 4.

1. Abre la app.
2. Toca la pestaña **Terminal**.
3. Verás "Linux no está instalado". Conéctate a Wi-Fi y pulsa **Instalar Linux**.
4. Espera. La app descarga Ubuntu y luego instala Claude Code con su instalador oficial.
5. Cuando termine tendrás una pantalla de comandos. Escribe `claude` y pulsa Enter.
6. Claude te mostrará un enlace para iniciar sesión. Toca **ABRIR ENLACE** en la barra de teclas, entra con tu cuenta de Claude y vuelve a la app.
7. Vuelve al chat y escribe tu primer mensaje.

**Por qué tarda minutos y gasta datos:** se descarga un sistema Linux completo y Claude Code. Es una sola vez. No uses datos móviles si tu plan es limitado.

**Si la descarga falla:** pulsa **Reintentar**. Si Android pide un permiso, actívalo, vuelve y pulsa **Instalar**; tus datos se conservan.

**Enlaces cortados en la terminal:** si un enlace se ve cortado, pulsa `c` y vuelve a tocar "Abrir enlace".

**Ya funciona:** si el shell se cierra, verás "El shell ha terminado." y el botón **Reiniciar**.

## 3. Chatear

El chat está en la pantalla principal. Escribe en el campo "Pregunta a Zafiro…" y pulsa la flecha para enviar. Mientras responde, el botón cambia a "Detener respuesta".

### Elegir modelo

Junto al campo de texto hay un selector. Toca **Elegir modelo**. Opciones:

- **Automático**: usa tus IA gratis si las activaste; si no, Claude.
- **Haiku 5.5**: rápido y ligero.
- **Sonnet 5.5**: equilibrado para el día a día.
- **Opus 5.5**: para tareas complejas.
- **Fable 5.2**: el más capaz; gasta más de tu límite.
- Debajo aparecen las IA de **Otras IA** (sección 4). Las que no tienen clave salen apagadas.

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

- El micrófono ("Dictar por voz") escribe lo que dices, con el reconocedor de voz de tu teléfono. Pulsa de nuevo para detener.
- El botón de onda junto al campo de texto abre el **Asistente de voz**: toca los peces y habla. Responde preguntas y conversa, y puede hacer cosas del teléfono: abrir apps, poner alarmas o temporizadores, buscar en la web, llamar o enviar mensajes.
- Una frase puede pedir hasta 3 cosas, y se hacen en orden. Las **llamadas** y los **mensajes** piden tu confirmación antes de ejecutarse.
- El asistente recuerda el hilo de la conversación de voz durante unos minutos. Ese contexto solo está en memoria: se borra al cerrar el panel o tras 5 minutos sin hablar.
- Las preguntas las responde una IA: una con clave (sección 4) o Claude. Si no hay ninguna IA disponible, Zafiro te lo dice.
- Voz y velocidad: **Ajustes → Voz y micrófono → Voz de las respuestas**. Elige una voz de la lista, pulsa **Escuchar muestra** y ajusta la velocidad. **Solo voces sin conexión** evita las voces en línea, que envían el texto a Google.
- La app también puede leer respuestas en voz alta (botón **Leer en voz alta** de cada respuesta).

### Imágenes con /imagine

Escribe `/imagine` y una descripción, por ejemplo `/imagine un zafiro brillante`. También sirve el botón **Crear imagen**. Las imágenes las genera **Pollinations**, un servicio independiente de Anthropic.

## 4. Ajustes → IA y claves → Otras IA

Aquí puedes usar otras IA además de Claude para charlas sencillas.

### Qué es una API key

Una **API key** (clave) es como una contraseña que te da un proveedor de IA para que una app use su servicio a tu nombre. Se la pides al proveedor, la copias y la pegas en Zafiro. **Guárdala en secreto.**

### Obtener una clave

En cada proveedor, el botón **Obtener clave en …** abre su página. Necesitas crear una cuenta allí.

| Proveedor | Costo | Página de claves |
|---|---|---|
| Groq | plan gratis | https://console.groq.com/keys |
| Gemini | plan gratis | https://aistudio.google.com/apikey |
| NVIDIA | plan gratis | https://build.nvidia.com/settings/api-keys |
| OpenRouter | plan gratis | https://openrouter.ai/settings/keys |
| Grok (xAI) | **de pago** (cada respuesta consume tu saldo) | https://console.x.ai/team/default/api-keys |
| OpenAI | de pago | https://platform.openai.com/api-keys |
| Mistral | de pago | https://console.mistral.ai/api-keys |
| DeepSeek | de pago | https://platform.deepseek.com/api_keys |
| Cerebras | de pago | https://cloud.cerebras.ai |
| Local | sin página: lo instalas tú en el teléfono | ver [IA-LOCAL.md](IA-LOCAL.md) |

Cuidado: **Groq** (con q) y **Grok** (con k, de xAI) son empresas distintas. Para Local no hay botón **Obtener clave**: su clave es la que pusiste en `--api-key`.

### Pegar la clave

1. Ve a **Ajustes → IA y claves → Otras IA** y enciende **Usar otras IA para chat simple**.
2. Abre el proveedor (toca su nombre).
3. Pega la clave en "Clave de …". El ojo (**Mostrar** / **Ocultar**) deja ver lo que pegaste.
4. Pulsa **Guardar**.

El proveedor pasa a decir **Con clave**.

### Varias claves por proveedor

1. En el proveedor, pulsa **Añadir otra clave** y pega la segunda.
2. Repite si quieres más. **Quitar clave** borra una.
3. Pulsa **Guardar**.

Con varias claves, si una da error de autenticación, se queda sin saldo o llega a su límite de peticiones, Zafiro **pasa a la siguiente sola**. El proveedor mostrará "N claves".

### Añadir otra IA

Al final de **Otras IA**, pulsa **Añadir otra IA**:

1. Escribe en **Buscar proveedor**. La lista sale de un catálogo de proveedores compatibles con OpenAI (tomado de models.dev). Si el tuyo no está, elige **Personalizada**.
2. Con un proveedor del catálogo solo escribes el **Modelo** y la **API key**. Con **Personalizada** escribes también el **Nombre** y la **URL base** (https; http solo para 127.0.0.1).
3. Antes de guardar, la app muestra a qué servidor irán tu clave y tus mensajes. Pulsa **Añadir** y después **Guardar**.

Cada IA añadida tiene **Usar en Automático**, apagado por defecto. Si lo activas, Automático la usa después de las gratis. Como no se sabe si cobra, puede consumir tu saldo. **Borrar esta IA** la quita.

### Campo "Modelo"

Cada proveedor trae un modelo por defecto (se ve en gris). Si dejas el campo **Modelo** vacío, se usa ese. Si escribes otro, tiene que ser **exactamente** el nombre que muestra el proveedor.

### Cómo se usan

- Solo para charlas sencillas. Con Mi Google, búsqueda web, imágenes o PDF se usa Claude.
- Con el interruptor **Usar otras IA para chat simple** apagado, Automático usa solo Claude.
- En **Automático** se usan las gratis que tengan clave, en este orden: Groq, Gemini, NVIDIA y OpenRouter. Después van **Local** (si lo tienes) y las IA añadidas con **Usar en Automático**. Si una falla, prueba la siguiente y al final Claude.
- **Grok, OpenAI, Mistral, DeepSeek y Cerebras** son de pago: solo responden si los eliges en el selector de modelo.
- Si eliges una IA a mano y falla, verás el error. No responde otra IA en su lugar.
- Tras un fallo, Automático salta esa IA un rato: 15 segundos si no hay conexión; 1 minuto si hay error del servidor o límite de peticiones (o lo que indique el proveedor, hasta una hora); 5 minutos si la clave, el saldo o el permiso no sirven. Si Claude tampoco responde, se prueban igualmente las que estaban en pausa. Si eliges esa IA a mano, siempre se prueba.

### Seguridad

- Las claves se guardan **cifradas en tu teléfono**. No están en el código de la app ni se suben a ningún repositorio.
- Los chats con datos de Google **nunca** van a estas IA.
- **Local** responde desde tu teléfono: su conversación no sale de él.
- Los planes gratis pueden usar lo que envías para mejorar sus modelos. **No envíes datos privados ni sensibles** con ellos.
- "Pasar estas claves a la Terminal" está **apagado** por defecto. Si lo enciendes, los programas de la Terminal podrán leer tus claves. La clave de Anthropic nunca se pasa.

### Ajustes → IA y claves → Claude Code

Ahí hay una clave de Anthropic **opcional**. Vacía, el chat usa Claude Code de la Terminal. También puedes cambiar la personalidad (prompt del sistema). El modelo está en **IA y claves → Modelo**, y el tema y la búsqueda web por defecto, en **IA y claves → Más opciones → Apariencia y chat**.

## 5. Terminal → Herramientas de IA

En **Terminal** pulsa **Herramientas de IA**. Puedes instalar:

- **OpenCode** (comando `opencode`)
- **Gemini CLI** (comando `gemini`)
- **Codex CLI** (comando `codex`)
- **Qwen Code** (comando `qwen`)

Pulsa **Instalar** y espera ("Instalando… puede tardar varios minutos"). Usa Wi-Fi. Cuando termina, la tarjeta dice "Escribe: …" con el comando; el botón pasa a **Actualizar**. Cada herramienta tiene sus propias condiciones y costes.

Para que usen tus claves, enciende "Pasar estas claves a la Terminal" en Otras IA, guarda y usa **Reiniciar terminal**.

También está **T-Code**, un editor de código para la terminal que ya viene en la app. Más detalle en [DETALLES.md](DETALLES.md#t-code-en-la-terminal).

## 6. Otras pantallas

Dónde está cada una:

- **Radar**: en su pestaña.
- **WhatsApp** y **Uso**: en **Inicio → Más cosas**.
- **Memoria**: en **Ajustes → Asistente y «Zafiro» → Memoria**.
- **Mi Google**: en el botón **+** del chat.
- **Extensiones**: en **Ajustes → Conexiones y apps → Extensiones**.

### Radar
Resumen del día para tu ciudad: clima, dólar y próximo feriado. Cambia la ciudad con **Cambiar ciudad**. También tiene:

- **Aviso diario**: elige la hora (**Hora**). Pulsa **Activar notificaciones** si hace falta.
- **Pendientes de Google**: **Revisar pendientes** (solo lectura, usa tu plan de Claude). Cada pendiente se puede **Recordarme** o **Descartar**.
- **Recordatorios**: **Nuevo recordatorio**, con opciones "En 1 hora", "A las 08:00" o "Elegir fecha y hora".

### WhatsApp
Lee tus mensajes **desde las notificaciones** (WhatsApp no te da otra forma). Para eso:

1. Entra a WhatsApp y enciende **Leer mensajes de las notificaciones**.
2. Pulsa **Dar acceso a notificaciones** y activa Zafiro en la lista de Android.
3. Los mensajes aparecen cuando WhatsApp muestra una notificación.
4. **Resumir mensajes** hace un resumen. **Redactar con Claude** escribe una respuesta.
5. Los mensajes no se guardan en el teléfono ni van a IA gratis. Solo van a Claude cuando pulsas Resumir o Redactar.

**Regla de oro: nada se envía sin tu confirmación.** Si pides un mensaje desde el chat, aparece una tarjeta "Mensaje de WhatsApp" que puedes editar. Si el contacto tiene una notificación activa, se responde desde ella tras confirmar con **Enviar**. Si no, **Abrir WhatsApp** lo prepara y tú pulsas enviar allí.

### Memoria
**Ajustes → Asistente y «Zafiro» → Memoria**.

- **Usar memoria** está activado por defecto. Para guardar algo, escribe en el chat «recuerda que…» seguido de lo que quieras recordar. Zafiro lo usa en los chats siguientes cuando viene al caso.
- Cada recuerdo se puede **Fijar** (quedan arriba en la lista) o **Borrar**. El campo de búsqueda filtra la lista. Si un recuerdo parece una instrucción dirigida a la IA, queda en cuarentena hasta que pulses **Aprobar**.
- **Carpeta de Obsidian** (opcional): pulsa **Elegir carpeta** y escoge una carpeta de tu bóveda. Zafiro solo escribe dentro de `Zafiro/`:
  - una nota por chat, en `Zafiro/Historial`, al terminar cada respuesta;
  - tus recuerdos, en `Zafiro/Memoria`;
  - tareas y recordatorios, en `Zafiro/Pendientes.md`, que se sincronizan en los dos sentidos.
- **Sincronizar ahora** fuerza la sincronización. **Quitar** deja de usar la carpeta. El resto de tus notas no se modifica.
- **Leer mis notas** (apagado por defecto) indexa una subcarpeta de tus notas como datos, no como instrucciones. Escribe su nombre en **Subcarpeta a leer**.

### Mi Google
Actívalo con el interruptor **Mi Google** del botón **+**. Lee tu Gmail, Calendar y Drive con los conectores de tu cuenta de Claude. **Solo lectura**: no envía ni borra nada. No funciona junto a Extensiones.

### Uso
Muestra los tokens (trozos de texto que cuenta la IA) de hoy, 7 y 30 días y por modelo, y los límites de tu plan de Claude. **Borrar historial de uso** borra solo las cifras, no tus chats.

### Extensiones
- **Skills**: instrucciones que Claude aplica cuando vienen al caso. Solo texto; no ejecutan programas. Puedes crear una (**Nueva skill**) o **Importar SKILL.md**.
- **Servidores MCP**: conectan Claude con otros servicios en internet. **Añadir servidor**, luego **Conectar y ver herramientas** y marca a mano las que quieras permitir.

Para usarlas, activa **Extensiones** en el botón **+** del chat. Un chat con extensiones se queda en Claude: sus datos no van a IA gratis.

## 7. Copia de seguridad e idioma

**Ajustes → Avanzado → Copia de seguridad**

- **Exportar copia**: guarda conversaciones, ajustes y recordatorios en un archivo JSON.
- **Restaurar copia**: la recupera.
- No incluye claves, sesión de Claude, memoria, carpeta de Obsidian, imágenes ni Linux. El archivo **no va cifrado**: guárdalo en un lugar seguro.

**Ajustes → Avanzado → Idioma · Language**

El español viene incluido. Los demás idiomas se descargan al elegirlos (**Actualizar lista** busca nuevos).

**Ajustes → Avanzado → Más opciones → Almacenamiento** muestra el espacio usado y deja **Vaciar caché**.

## 8. Si algo falla

| Problema | Qué hacer |
|---|---|
| El chat "no responde" con otra IA | Revisa que la clave sea válida en la página del proveedor (usa **Obtener clave en …**). Comprueba el nombre del modelo y que haya internet. Con varias claves, añade otra. |
| Gemini da error de modelo | El campo **Modelo** debe ser exactamente el nombre que lista Gemini. Si dudas, déjalo vacío para usar el por defecto. |
| Automático no usa una IA que tiene clave | Tras un fallo se salta un rato. Elígela a mano en el selector de modelo para probarla siempre. |
| Local no responde | Comprueba que `llama-server` siga en marcha en la Terminal y que la clave sea la de `--api-key`. Mira [IA-LOCAL.md](IA-LOCAL.md). La primera respuesta puede tardar. |
| Terminal atascada en la instalación | Verifica que tengas Wi-Fi y espacio. Pulsa **Reintentar**. Si Android pide un permiso, actívalo y pulsa **Instalar** de nuevo. |
| No puedo activar el acceso a notificaciones (Xiaomi / MIUI) | Android bloquea el interruptor ("ajustes restringidos"). En la pantalla de WhatsApp pulsa **Información de la app**, abre el menú de los tres puntos y permite los ajustes restringidos. Luego vuelve a **Dar acceso a notificaciones**. (Los pasos exactos varían por versión de MIUI; sin verificar) |
| Se corta con la pantalla apagada | Desactiva la optimización de batería para Zafiro en los ajustes de Android. (Ruta exacta según tu marca; sin verificar) |
| Quiero la última versión | **Ajustes → Avanzado → Actualizaciones → Buscar actualización**. Verás "Novedades de esta versión". |
| Las notificaciones del Radar no llegan | Pulsa **Activar notificaciones** en Radar y revisa la batería. |

## 9. Privacidad

- La app **no lee ni guarda** tus credenciales de Claude. Claude Code se usa sin modificar.
- Tus claves de otros proveedores se guardan **cifradas** en el teléfono.
- Tus conversaciones y recordatorios se guardan en el teléfono. Si eliges una carpeta de Obsidian, las conversaciones, la memoria y Pendientes también se escriben ahí (ver Memoria).
- Los datos de Google y los mensajes de WhatsApp **no van** a las IA gratis.
- Los recuerdos relevantes para una pregunta viajan con ella a la IA que responda, también a las gratis. Antes de guardar un recuerdo, la app intenta ocultar contraseñas, claves y números de tarjeta.
- Las voces «en línea» envían a Google el texto que se lee. Con «Solo voces sin conexión» no sale del teléfono.
- Las imágenes de `/imagine` pasan por Pollinations.
- Clima, dólar y feriados se piden a servicios gratis (Open-Meteo, exchangerate-api y Nager.Date).
- Las copias de seguridad no van cifradas.
