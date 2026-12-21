# Diseño de Zafiro

Objetivo: asistente oscuro y futurista con acentos neón. Casi negro azulado, zafiro eléctrico como acento principal, cian y violeta de apoyo. Identidad (Z4firo, zafiro) intacta.

## Principios
1. Calma: mucho espacio, pocas líneas; la jerarquía la dan tamaño, peso y contraste.
2. Contorno neón: tarjetas planas con filo de 1 dp (zafiro a cian) y halo suave; sin sombras ni tarjetas blandas. El desenfoque (Haze) solo en barras y paneles fijos, nunca por elemento de una lista.
3. El neón es escaso: acciones principales, mensajes propios, iconos y halos discretos.
4. Respuesta inmediata: todo lo pulsable reacciona al tocar (muelle), sin esperar al soltar.
5. Movimiento con sentido, nunca decorativo en bucle.
6. Accesible: texto >= 4.5:1, áreas táctiles >= 48 dp, descripciones de contenido, respeta "escala de animación" a 0 y la escala de fuente del sistema.

## Color (ui/theme/Theme.kt)
- Fondo `#05070D`; contenedores `#0A0F1B`, `#0E1525`, `#141D32`, `#1C2742`.
- Texto `#E8EEFC` (sobre fondo ~17:1), secundario `#A9B6D3` (~9:1).
- Primario zafiro eléctrico `#4D8DFF` (~6.5:1), secundario cian `#22D3EE`, terciario violeta `#A78BFA`; texto sobre primario `#020A1F`.
- `SapphireGradient` (alias `GoldGradient`): `#3F7DFF`, `#4D8DFF`, `#22D3EE`; texto encima `OnSapphire` (alias `OnGold`).
- Halo: `Glow.neon` (alias `Glow.gold`) con alpha `soft` 0.16 / `strong` 0.40; `Modifier.goldGlow()` (halo neón) es ahora un halo neón (el nombre se conserva por compatibilidad).
- Las fotos doradas de inicio se giran de tono a azul al dibujar (`SapphireHueShift`).

## Forma y elevación (ui/theme/Tokens.kt)
- Radios: chip 14, control 16, tarjeta 18, hoja 20 dp. Espaciado sobre rejilla de 8 dp (`Spacing`: 4, 8, 12, 16, 24, 32).
- Elevación por tono y contorno: `glassStroke()` (1 dp, zafiro 55% a cian 18%).
- Desenfoque: `acrylic()` 26 dp, tinte azul oscuro 64%; sin Android 12 cae a velo 95%.

## Tipografía
Manrope (sans geométrica, OFL) para todo; se retiró Fraunces. Títulos en SemiBold con tracking negativo, cuerpo 14 a 16 sp con interlineado generoso. Todo en `sp`, escala con el sistema.

## Iconos (res/drawable/ic_z_*, ui/common/ZIcons.kt)
- Monolínea propios: viewBox 24, trazo 1.75, extremos y uniones redondos, sin relleno; se tiñen con el tema (acento zafiro, o `onSurfaceVariant` en barras).
- Los servicios con marca usan su logo (`res/drawable/logo_*`, trazados de lobe-icons; ver `docs/licenses/CREDITOS-IMAGENES.md`): Claude, Gemini, Groq, NVIDIA, OpenRouter, Grok, OpenAI, Mistral, DeepSeek y Cerebras. Local, OpenCode y Auto usan glifos propios (`ic_z_local`, `ic_z_opencode`, `ic_z_auto`). Las IA del catálogo y las añadidas a mano muestran su inicial.
- `EngineLogo` los muestra en una ficha redondeada con contorno neón. Acceso en Compose: `ZIcons.Send`, etc. (`@Composable`, devuelven `ImageVector`; en un `enum` usar una lambda).
- Icono de la app: gema de zafiro en contorno sobre `#05070D`, con capa monocroma.

## Movimiento (`Motion`)
- Duraciones: Instant 90, Short 160, Medium 280, Long 420 ms.
- Curvas: Standard (0.2,0,0,1), Decelerate para entradas, Accelerate para salidas.
- Muelles: `press()` (amortiguación 0.7) al pulsar; `settle()` (1.0) para asentarse sin rebote.
- Reducir movimiento: `LocalReduceMotion` (escala de animación = 0) cambia muelles y deslizamientos por fundidos cortos.

## Componentes (ui/common/Glass.kt, Components.kt)
- `GlassCard(haze?, onClick?)`: tarjeta de cristal; `SectionCard` la usa.
- `GlowButton(text, onClick, icon?)`: botón zafiro neón con halo y muelle.
- `PillChip(label, selected, onClick)`: pastilla seleccionable de 48 dp.
- `SectionHeader(text)`: título de sección en versalitas.
- `GlassSheet(onDismiss) { }`: hoja inferior con esquinas de 20 dp.
- `Modifier.pressScale(source)`, `Modifier.goldGlow()` (halo neón), `glassStroke()`.
- Chat: botón de envío con crecimiento y halo animados, mensajes con `animateItem`, inicio con entrada suave, cajón con esquinas redondeadas y fichas con muelle.

## Rendimiento
Halo y escala en fase de dibujo (`graphicsLayer`/`drawBehind`), sin recomponer; `remember` para fuentes de interacción; Haze solo en barras y composer.
