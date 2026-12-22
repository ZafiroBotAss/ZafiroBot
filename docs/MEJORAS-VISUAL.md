# Mejoras visuales de Zafiro (22 dic 2026)

Pistas para Claude Code. Salen de un video de la app 1.31.0 en el Redmi (miré solo fotogramas sueltos, no el movimiento seguido ni el audio) y de la maqueta "Zafiro: propuesta visual" que DREMARC tiene en Claude. Solo cubre lo visual. La voz (palabra de activación, solo su voz) y WhatsApp van en otros documentos.

Reglas de siempre: una rama y un PR por punto, nada directo a `main`, sin publicar versión, explicar cada cambio en palabras simples y probar en el Redmi.

Rutas cortas: todo cuelga de `app/src/main/java/com/dremarc/zafiro/`.

## Idea general
- Mantener la paleta Arena (`ui/theme/ContrastMath.kt` > `ArenaHex`) y las fuentes Newsreader + Inter. No hace falta otra paleta: el problema es que hay demasiadas cosas a la vez y movimientos de más.
- Una sola acción principal por pantalla. Lo que ya está en la barra de pestañas no se repite en la pantalla.
- Animaciones cortas y sin rebote. Nada de vidrio borroso encima del contenido.

## 1. Barra de pestañas (`ui/navigation/ArenaTabBar.kt`)
- Hoy: la pestaña activa es un círculo terracota que sobresale de la barra y salta con un resorte (`Spring.DampingRatioLowBouncy`). Se ve "muy subido".
- Propuesta (como el boceto de Canva "Zafiro · Plantilla Arena"): la activa es una pastilla plana dentro de la barra, fondo `Arena.accentSoft`, icono y texto `Arena.accentText`. Sin sombra extra, sin salirse de los 64 dp.
- Movimiento: cambiar el resorte por `tween(Motion.Short, easing = Motion.Standard)` o `spring(dampingRatio = 1f)`.
- Pista: busca dónde se dibuja el indicador con `offset` y su tamaño; que use `fillMaxHeight()` dentro del `BarInset` y no un tamaño mayor que la barra.

## 2. Transiciones entre pantallas (`ui/navigation/AppNavHost.kt`, líneas ~143-151)
- Hoy: la nueva entra deslizando y aparece (280 ms) mientras la vieja se desvanece (180 ms). En el video se ven las dos pantallas encima, como fantasma, sobre todo al ir a Radar.
- Propuesta: entre pestañas, solo `fadeIn(tween(150))` / `fadeOut(tween(90))`, sin deslizar. Para pantallas que se abren encima (Ajustes > una sección), deslizar un poco más corto (≈200 ms) y que la de atrás no se desvanezca a la vez.
- Revisa también el "pequeño delay" del chat que él notó: mide cuánto tarda en aparecer el contenido al tocar Chat (transición más carga). Si la lista de mensajes se arma al entrar, mostrar la pantalla primero y cargar después.

## 3. Encabezado con vidrio (`ui/common/Components.kt` > `ScreenColumn` y `AcrylicTopBar`)
- Hoy: volver y el título van en pastillas acrílicas flotantes con `haze`. El texto pasa por debajo y al deslizar se ve borroso o encimado (Radar, Ajustes, Uso, Memoria, Pendientes, Mods, Extensiones, Mensajes de voz).
- Propuesta: encabezado sólido de toda la anchura, fondo `Arena.background`, línea fina abajo (`Arena.border`), flecha 44 dp, título Newsreader 24 sp y, si hace falta, una línea chica debajo (fecha o estado). El contenido empieza debajo, no por detrás.
- Pista: si quieres conservar algo de profundidad, que la línea de abajo aparezca solo cuando se deslizó (`scrollState.value > 0`). Quitar `haze` aquí ahorra trabajo a la GPU.

## 4. Inicio (`ui/home/HomeScreen.kt`, `ui/home/HomeLayout.kt`, `ui/chat/HomeContent.kt`)
- Hoy: "Hablar con Zafiro" y "Escribir un mensaje" son dos botones grandes que compiten. "Más cosas" vuelve a mostrar Radar y Terminal, que ya están en las pestañas.
- Propuesta:
  - Arriba: logo chico + "Z4firo", saludo y "¿Qué resolvemos hoy?".
  - Protagonista: un panel arena con un botón redondo de voz de 96 dp (terracota, micrófono blanco) con un anillo suave, "Toca para hablar" y debajo "o di «Zafiro»" (mostrar esa línea solo si la palabra de activación está encendida).
  - Una fila "Hoy: nada pendiente · Ver todo" (o el primer pendiente) en vez de la tarjeta alta.
  - Atajos solo de lo que no está en las pestañas: WhatsApp y Uso, en dos tarjetas lado a lado.
  - Escribir queda como caja abajo, encima de las pestañas, como en el boceto de Canva.
- Compactar: quitar "Más cosas" y las "Ideas rápidas" largas de Inicio; las ideas pueden ir como sugerencias en el chat vacío.

## 5. Chat (`ui/chat/ChatScreen.kt`, `ui/chat/components/Composer.kt`, `ui/chat/components/MessageBubble.kt`, `overlay/OrbOverlayService.kt`)
- Hoy:
  - El aviso "Escuchando… Callar" flota encima del título. Parece venir de la burbuja flotante (`OrbOverlayService`, que tiene su propio "Callar").
  - Hay dos botones de voz en la caja (onda = asistente, micrófono = dictar). No se entiende la diferencia.
  - La pantalla vacía tiene un pez muy chico en medio de mucho espacio.
- Propuesta:
  - Cuando la app está abierta, no mostrar la burbuja flotante; el estado "Escuchando…" se dibuja dentro de la caja de escribir: borde terracota, punto que late, ondas y botón "Callar" de 44 dp.
  - Un solo botón de voz en la caja. La otra función, en un menú largo o en el botón "+".
  - Mensajes del usuario en burbuja terracota (`Arena.accentFilled`, texto blanco). Respuestas de Zafiro sin burbuja, texto normal con la etiqueta "Zafiro" chiquita encima y, si aplica, botones-pastilla de acción debajo.
  - Pantalla vacía: el pez a 40 dp, "Empieza una conversación" y 3 sugerencias en pastillas.

## 6. Radar (`ui/radar/RadarScreen.kt`)
- Hoy: el título flota (punto 3), el botón "Revisar pendientes" es enorme y naranja, cada pendiente muestra 3-4 líneas de texto y todas las tarjetas se ven iguales.
- Propuesta:
  - Encabezado sólido "Radar" con "Lun 21 dic · revisado 13:14" debajo y botón de actualizar a la derecha.
  - Clima y dólar en una sola tarjeta de una fila.
  - Título de sección "Pendientes · 4" con un botón secundario chico "Revisar de nuevo" (borde, no relleno).
  - Cada pendiente como tarjeta corta: título 15 sp en negrita, una línea de resumen con `maxLines = 1` y `TextOverflow.Ellipsis`, etiqueta de la fuente ("Gmail") y a la derecha "Recordarme" y "Descartar" como botones de texto. Tocar la tarjeta abre el detalle completo.
  - "Aviso diario" se mueve a Ajustes > Asistente (ya existe la sección); en Radar, como mucho, una línea "Aviso a las 07:00".
- Nota: él dijo "tipo target" para el Radar; por cómo lo dijo y por el boceto de Canva lo entendí como "tipo tarjeta". Confírmalo con él antes de dibujar una animación de radar circular.

## 7. Terminal (`ui/terminal/TerminalScreen.kt`, `ui/terminal/ExtraKeysBar.kt`)
- Hoy: fondo blanco con el texto casi blanco: no se lee nada. Además la barra de pestañas queda visible y quita espacio.
- Propuesta: siempre oscura, aunque la app esté en tema claro.
  - Envolver la pantalla en un tema oscuro propio (`MaterialTheme(colorScheme = DarkColors)` o colores fijos): fondo `#0E0E10`, barra superior `#17171A`, texto `#E8E8EA`, "Herramientas de IA" en terracota clara `#F0A27E`.
  - En la `factory` del `TerminalView`: `setBackgroundColor(0xFF0E0E10.toInt())`. Revisa que la paleta del emulador use blanco como color de letra por defecto y negro de fondo (en termux está en `TextStyle.COLOR_INDEX_FOREGROUND` / `COLOR_INDEX_BACKGROUND` de la sesión). Si la letra sigue clara sobre claro, el problema es que el fondo de la vista es transparente y deja ver el `Scaffold` claro.
  - Fuente mono a 13 sp (ya está `TERMINAL_TEXT_SP`).
  - Teclas extra: fondo `#17171A`, teclas `#26262B` con texto claro, 40 dp de alto, en dos filas (ESC TAB CTRL ← ↑ ↓ → / - | ~ Pegar Abrir enlace).
  - Ocultar la barra de pestañas en la Terminal (pantalla completa con flecha de volver).
- Contraste: comprobar con `Contrast.ratio` que el texto pasa 4,5:1.

## 8. Peces de carga (`ui/anim/PiscesMotion.kt`, `ui/anim/PiscesLoader.kt`)
- Él pidió: que giren todos hacia el otro lado y que cada pez se vaya y desaparezca.
- Giro al revés: en Compose `rotate` positivo es horario. En `PiscesLoader` basta con usar `rotate(-pose.rotation * RAD_TO_DEG, Offset.Zero)`. Ojo con `PiscesMotionTest` y con `AssistantOrb.kt` si usa la misma pose.
- Que se vayan y desaparezcan: añadir `alpha` a `PiscesPose` y cambiar el tramo de separación:
  - Fotogramas 0-112: giro (ahora antihorario), juntos.
  - 112-180: cada pez se aleja en diagonal hasta ~110 unidades (hoy `SPLIT_DISTANCE = 52`) y `alpha` baja de 1 a 0.
  - 180-210: invisibles, vuelven al centro.
  - 210-264: reaparecen en el centro con `alpha` 0 → 1 y una escala de 0,6 a 1.
  - Al dibujar: `drawPath(path, color.copy(alpha = pose.alpha))`.
- La maqueta "Peces" de la propuesta muestra este movimiento en vivo.
- Respetar `LocalReduceMotion` como ya se hace.

## 9. Animaciones en general
- `ThinkingIndicator`: el latido de 1,1 s está bien; que el texto cambie sin saltos de ancho (`animateContentSize` corto o ancho mínimo).
- Quitar rebotes (`LowBouncy`) en toda la app; usar `Motion.settle()` (sin rebote) o `tween` cortos de `Tokens.kt`.
- Ninguna animación infinita en pantallas que no están cargando nada.

## 10. Compactar para que no se vea pesado
- Inicio: quitar duplicados (punto 4).
- Ajustes: ya está por categorías; dentro de cada categoría mostrar primero 3-4 opciones y el resto en "Más opciones" (ya existe en Asistente, repetir el patrón).
- Radar: textos cortos y detalle al tocar (punto 6).
- Chat: un solo botón de voz (punto 5).
- Quitar el vidrio `haze` de los encabezados (punto 3): menos efectos, menos trabajo del teléfono.

## Cómo comprobar
- `./gradlew assembleDebug` y pruebas en verde.
- En el Redmi: grabar la pantalla pasando por Inicio, Chat, Radar, Terminal y Ajustes, y comparar con la maqueta.
- Con "Eliminar animaciones" activado en Opciones de desarrollador, todo debe verse quieto y completo.
