# Software de terceros

El APK incluye en `app/src/main/assets/linux/arm64/` binarios sin modificar, extraídos de los paquetes aarch64 de Termux (packages.termux.dev).

| Binario | Versión | Licencia | Código fuente |
|---|---|---|---|
| proot, loader | 5.1.107.102 | GPL-2.0 | https://github.com/termux/proot |
| libtalloc.so.2 | 2.5.0 | GPL-3.0 según Termux | https://www.samba.org/ftp/talloc/ |
| libandroid-shmem.so | 0.7 | BSD | https://github.com/termux/libandroid-shmem |

Recetas de compilación: https://github.com/termux/termux-packages (`packages/proot`, `packages/libtalloc`, `packages/libandroid-shmem`).
Textos de las licencias GPL: `docs/licenses/`.

Librerías `terminal-emulator` y `terminal-view` de termux-app v0.118.3: Apache 2.0.

Tipografías incluidas en `app/src/main/res/font/`, bajo SIL Open Font License 1.1: Manrope (`docs/licenses/OFL-Manrope.txt`), Inter, Copyright 2016 The Inter Project Authors, https://github.com/rsms/inter (`docs/licenses/OFL-Inter.txt`) y Newsreader, Copyright 2020 The Newsreader Project Authors, https://github.com/productiontype/Newsreader (`docs/licenses/OFL-Newsreader.txt`).

Ubuntu y Claude Code no se incluyen: la app los descarga en el teléfono desde sus fuentes oficiales.
