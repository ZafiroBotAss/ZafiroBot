# Créditos de imágenes, logos y fuentes

## Iconos de motores y de la interfaz (`res/drawable/ic_z_*.xml`)

Desde la 1.17 la app ya no incluye los logos PNG de terceros (`engine_*.png`, del paquete `@lobehub/icons-static-png`); se borraron. Los motores y la interfaz usan iconos monolínea vectoriales dibujados para Zafiro (`ic_z_*.xml`), sin copiar logotipos de marca. Los nombres Claude, Gemini, Groq, NVIDIA, OpenRouter y Grok son marcas de sus dueños y se citan solo para identificar el servicio; Z4firo no está afiliada a ninguna de esas empresas.

## Fotos (`res/drawable-nodpi/photo_*.webp`), CC0

| Archivo | Original | Autor | Cambios |
|---|---|---|---|
| `photo_hero` | [Inclusions inside heat-treated sapphire](https://commons.wikimedia.org/wiki/File:Inclusions_inside_heat-treated_sapphire.jpg) | Unbreaking | Recorte, color, silueta de gema y facetas dibujadas |
| `photo_radar` | [Horizon sun](https://stocksnap.io/photo/horizon-sun-KOR3PHALPR) | Free Nature Stock | Reducida |
| `photo_chat` | [Flickr 28445824705](https://www.flickr.com/photos/136594255@N06/28445824705) | lisafree54 | Teñida de negro a oro |
| `photo_usage` | [Flickr 14411447439](https://www.flickr.com/photos/60174743@N02/14411447439) | dr-scott | Reducida |
| `photo_terminal` | [Etched circuit board after cleaning](https://commons.wikimedia.org/w/index.php?curid=113714933) | Tinux | Recorte y brillo |
| `photo_voice` | Generada por código para Zafiro (ondas de sonido en neón zafiro) | Proyecto Zafiro | Original, sin fuente externa |

Las fotos doradas heredadas se giran a azul zafiro al dibujarlas (`ui/common/Hue.kt`), sin tocar los archivos; `photo_voice` ya es zafiro y no se gira.

Las licencias de Wikimedia se comprobaron en la API de Commons; las de Flickr y StockSnap vienen de los metadatos de Openverse.

## Fuentes (`res/font/`), SIL OFL 1.1

- [Manrope](https://github.com/google/fonts/tree/main/ofl/manrope): `OFL-Manrope.txt`.

## Desenfoque

[Haze](https://github.com/chrisbanes/haze) 1.1.1, Apache 2.0.
