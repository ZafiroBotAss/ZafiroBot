# Diseño de Zafiro

Objetivo: interfaz limpia, con profundidad y movimiento fluido, cercana a la app oficial de Claude. Negro AMOLED con acento naranja dorado. Identidad (Z4firo, zafiro dorado) intacta.

## Principios
1. Calma: mucho espacio, pocas líneas; la jerarquía la dan tamaño, peso y contraste.
2. Profundidad suave: superficies tonales con degradado y borde de luz arriba; el desenfoque (Haze) solo en barras y paneles fijos, nunca por elemento de una lista.
3. El dorado es escaso: acciones principales, mensajes propios, iconos y halos discretos.
4. Respuesta inmediata: todo lo pulsable reacciona al tocar (muelle), sin esperar al soltar.
5. Movimiento con sentido: aparece, se asienta, indica estado. Nunca decorativo en bucle.
6. Accesible: texto >= 4.5:1, áreas táctiles >= 48 dp, descripciones de contenido, respeta "escala de animación" a 0.

## Color (ui/theme/Theme.kt)
- Fondo/superficie `#000000`; contenedores `#0D0D0F` a `#242428` (5 niveles).
- Texto `#F5F2EC` (sobre negro 18:1), secundario `#BDB8AF` (>= 10:1), acento `#FFA51F`, sobre dorado `#1A0E00`.
- `GoldGradient`: `#FF8A00`, `#FFB22E`, `#FFD875`.
- Halo: `Glow.gold` con alpha `soft` 0.14 / `strong` 0.32.

## Forma y elevación (ui/theme/Tokens.kt)
- Radios: chip 12, control 16, tarjeta 24, hoja 32 dp. Espaciado en múltiplos de 4 (`Spacing`, hasta `xxl` 32).
- Elevación por tono y borde, no por sombra: `glassStroke()` (1 dp, 16% a 4% de alpha).
- Desenfoque: `acrylic()` 26 dp, tinte 64%; sin Android 12 cae a velo 95%.

## Tipografía
Fraunces (títulos, lectura) y Manrope (interfaz). Tracking negativo en títulos grandes, interlineado generoso en cuerpo.

## Movimiento (`Motion`)
- Duraciones: Instant 90, Short 160, Medium 280, Long 420 ms.
- Curvas: Standard (0.2,0,0,1), Decelerate para entradas, Accelerate para salidas.
- Muelles: `press()` (amortiguación 0.7) al pulsar; `settle()` (1.0) para asentarse sin rebote.
- Reducir movimiento: `LocalReduceMotion` (escala de animación = 0) cambia muelles y deslizamientos por fundidos cortos.

## Componentes (ui/common/Glass.kt, Components.kt)
- `GlassCard(haze?, onClick?)`: tarjeta de cristal; `SectionCard` la usa.
- `GlowButton(text, onClick, icon?)`: botón dorado con halo y muelle.
- `PillChip(label, selected, onClick)`: pastilla seleccionable de 48 dp.
- `SectionHeader(text)`: título de sección en versalitas.
- `GlassSheet(onDismiss) { }`: hoja inferior con esquinas de 32 dp.
- `Modifier.pressScale(source)`, `Modifier.goldGlow()`, `glassStroke()`.
- Chat: botón de envío con crecimiento y halo animados, mensajes con `animateItem`, inicio con entrada suave, cajón con esquinas redondeadas y fichas con muelle.

## Rendimiento
Halo y escala en fase de dibujo (`graphicsLayer`/`drawBehind`), sin recomponer; `remember` para fuentes de interacción; Haze solo en barras y composer.
