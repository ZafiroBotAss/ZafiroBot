# Diseño de Zafiro

Objetivo: que toda la app parezca dibujada a lápiz en una hoja de cuaderno, como el juego Muxgara. Dos hojas, negra y blanca, que se eligen en Ajustes > Avanzado > Hoja. El azul zafiro marca lo activo y lo que se pulsa.

## Principios
1. Calma: mucho espacio y pocas líneas; la jerarquía la dan el tamaño de la letra y la fuerza del trazo.
2. Todo sobre la hoja: cajas, rayas y círculos a lápiz, un poco torcidos; sin sombras, degradados ni pastillas.
3. El azul es escaso: acción principal, pestaña activa, interruptores encendidos e iconos.
4. Respuesta inmediata: todo lo pulsable reacciona al tocar, sin esperar al soltar.
5. Accesible: texto de 4.5:1 o más en las dos hojas (`ArenaContrastTest`), áreas táctiles de 48 dp o más, descripciones de contenido y respeto a la escala de animación y de letra del sistema.
6. La Terminal es siempre negra, también con la hoja blanca.

## Color (ui/theme/Paper.kt, ContrastMath.kt)
- `LocalPaper` da la hoja actual: `BlackPaper` (`NightHex`) o `WhitePaper` (`ArenaHex`). `Arena` son atajos a esos mismos colores.
- Hoja negra `#0D0E0F`, trazo `#F0EEE1`, azul `#7FAEFF`. Hoja blanca: ver `ArenaHex`.
- `faint` y `rule` son solo para trazos, nunca para texto.

## Forma (ui/common/Pencil.kt, PencilGeometry.kt)
- `paperSheet()`: fondo cuadriculado. `pencilBox()`, `pencilCircle()`, `pencilUnderline()` y `HorizontalDivider()`: trazos a mano.
- La misma `seed` dibuja siempre la misma línea, así nada tiembla al recomponer. Cambia la semilla para que dos cajas vecinas no salgan iguales.
- `TornPaperShape`: borde de hoja arrancada, para el panel de voz, la tarjeta sobre otras apps y las hojas inferiores.
- Espaciado sobre rejilla de 8 dp (`Spacing`: 4, 8, 12, 16, 24, 32).

## Tipografía
Gochi Hand para títulos y marca, Patrick Hand para lo demás (las dos OFL). Un solo peso: no uses negrita, saldría inventada. Todo en `sp`.

## Iconos (res/drawable/ic_z_*, ui/common/ZIcons.kt)
- Monolínea propios: viewBox 24, trazo 1.75, extremos y uniones redondos, sin relleno; se tiñen con el tema (acento zafiro, o `onSurfaceVariant` en barras).
- Los servicios con marca usan su logo (`res/drawable/logo_*`, trazados de lobe-icons; ver `docs/licenses/CREDITOS-IMAGENES.md`): Claude, Gemini, Groq, NVIDIA, OpenRouter, Grok, OpenAI, Mistral, DeepSeek y Cerebras. Local, OpenCode y Auto usan glifos propios (`ic_z_local`, `ic_z_opencode`, `ic_z_auto`). Las IA del catálogo y las añadidas a mano muestran su inicial.
- `EngineLogo` los muestra en una ficha redondeada. Acceso en Compose: `ZIcons.Send`, etc. (`@Composable`, devuelven `ImageVector`; en un `enum` usar una lambda).
- Icono de la app: gema de zafiro en contorno sobre `#05070D`, con capa monocroma.

## Peces (ui/anim/GuppyGeometry.kt, PiscesMotion.kt, GuppyDrawing.kt)
- Dos guppys a lápiz, uno azul y otro del color del trazo, en círculo como el yin y yang: cara corta, cola corta y abierta en abanico, pocas líneas y sin escamas. Cerca uno del otro, sin tocarse (`GuppyGeometryTest`).
- `PiscesLoader`: al cargar, el lápiz los traza, nadan y dan una vuelta al revés del reloj cada 6 s mientras el trazo se redibuja. Con `animating = false` quedan quietos.
- `AssistantOrb`: los mismos peces como cara del asistente. Dan vueltas al escuchar y pensar; al hablar laten; en rojo si hay error.
- Bajo `DETAIL_RADIUS` se dibuja solo el contorno, la aleta del lomo y el ojo. Tamaño mínimo: 36 dp.

## Movimiento (`Motion`)
- Duraciones: Instant 90, Short 160, Medium 280, Long 420 ms.
- Curvas: Standard (0.2,0,0,1), Decelerate para entradas, Accelerate para salidas.
- Muelles: `press()` (amortiguación 0.7) al pulsar; `settle()` (1.0) para asentarse sin rebote.
- Reducir movimiento: `LocalReduceMotion` (escala de animación = 0) cambia muelles y deslizamientos por fundidos cortos.

## Componentes (ui/common/PencilControls.kt, Glass.kt, Components.kt)
- `Button`, `OutlinedButton`, `FilledTonalButton`, `Switch`, `HorizontalDivider` y `Scaffold` tienen el mismo nombre que los de Material 3: impórtalos de `ui.common`, no de `material3`.
- `GlassCard` y `SectionCard`: recuadro a lápiz. `GlowButton`: botón principal con icono. `PillChip`: opción seleccionable.
- `PencilTopBar` y `AcrylicTopBar`: título centrado y subrayado. `PencilBack`: flechas de volver.
- `GlassSheet`: hoja inferior arrancada. `PencilWave`: tu voz en rayas. `PencilRadar`: radar con un pez chico por aviso.

## Rendimiento
Los trazos se calculan una vez por tamaño (`drawWithCache`) y el grano del papel es una textura por color. Escala y ondas se leen en la fase de dibujo, sin recomponer.
