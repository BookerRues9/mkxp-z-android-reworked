<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="mkxp-z">
</p>

<h1 align="center">mkxp-z Reworked</h1>

<p align="center">
Juega juegos de <b>RPG Maker XP / VX / VX Ace</b> (incluido <b>OneShot de Steam/itch.io</b>)
con los mismos archivos que en PC, en Android, Linux, teléfonos Linux e iOS.<br>
Basado en <a href="https://github.com/mkxp-z/mkxp-z">mkxp-z</a>.
</p>

<p align="center">
[![Android](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/android.yml)
[![Linux + Ubuntu Touch](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml)
[![postmarketOS](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/postmarketos.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/postmarketos.yml)
[![iOS](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/ios.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/ios.yml)
[![Dependencias](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/update-deps.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/update-deps.yml)
</p>

> Las insignias muestran el resultado de la última compilación en `main`:
> **passing** (verde) = compila bien, **failing** (rojo) = algo se rompió,
> **no status** = todavía no se ha ejecutado. Como el repositorio es privado,
> solo se ven con una sesión de GitHub que tenga acceso al repo.

---

## Contenido

- [Plataformas soportadas](#plataformas-soportadas)
- [Descargas](#descargas)
- [Juegos probados](#juegos-probados)
- [Android](#android)
- [Linux (PC)](#linux-pc)
- [Teléfonos y tablets con Linux](#teléfonos-y-tablets-con-linux)
- [iOS / iPadOS](#ios--ipados)
- [Compilar](#compilar)
- [Versiones y actualizaciones automáticas](#versiones-y-actualizaciones-automáticas)
- [Configuración por juego](#configuración-por-juego)
- [Créditos y licencia](#créditos-y-licencia)

---

## Plataformas soportadas

| Plataforma | Versiones | Arquitecturas | Paquete | Compilación | Probado en un dispositivo |
|---|---|---|---|---|---|
| **Android** | 4.4 KitKat → Android 17 (64 bits desde 5.0) | armeabi-v7a, arm64-v8a, x86, x86_64 | `.apk` (universal y por ABI) | [![Android](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/android.yml) | ✅ Moto G34 |
| **Linux PC** (Debian, Ubuntu, Mint, Fedora…) | glibc 2.36+ (Debian 12+, Ubuntu 22.10+) | x86_64, arm64 | `.deb`, `.tar.gz` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml) | ✅ Ubuntu 24.04 (x86_64) |
| **Mobian / Droidian** | Debian 12+ | arm64 | `.deb` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml) | 🟡 compila, sin probar en teléfono |
| **Ubuntu Touch** | 24.04-1.x | arm64, x86_64 | `.click` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/linux.yml) | 🟡 compila, sin probar en teléfono |
| **postmarketOS / Alpine** | edge (compilado contra Alpine edge) | aarch64, x86_64 | `.apk` de Alpine | [![postmarketOS](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/postmarketos.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/postmarketos.yml) | 🟡 compila, sin probar en teléfono |
| **iOS / iPadOS** | 14+ | arm64 | `.ipa` (firma ad-hoc) | [![iOS](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/ios.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-private/actions/workflows/ios.yml) | 🟡 compila, sin probar en iPhone/iPad |
| Sailfish OS | — | — | — | — | ❌ no soportado (RPM y glibc antiguo; necesita su SDK) |

Todas comparten el mismo motor (`app/jni/mkxp-z`) y las mismas versiones de
librerías ([`deps.json`](deps.json)). Lo que en Android hace la parte Java
(lista de juegos, controles táctiles, funciones de OneShot) en las demás
plataformas lo hace el propio motor (`app/jni/mkxp-z/src/portable/`).

## Descargas

Cada [Release](https://github.com/BookerRues9/mkxp-z-android-private/releases) trae todos los paquetes:

| Archivo | Para |
|---|---|
| `mkxp-z-X.Y.Z-universal-release.apk` | Android, cualquier procesador (si no sabes cuál, este) |
| `mkxp-z-X.Y.Z-arm64-v8a-release.apk` (y `armeabi-v7a`, `x86`, `x86_64`) | Android, más pequeño, un solo procesador |
| `mkxp-z_X.Y.Z_amd64.deb` / `_arm64.deb` | Debian, Ubuntu, Mobian, Droidian |
| `mkxp-z-X.Y.Z-linux-x86_64.tar.gz` / `-aarch64.tar.gz` | cualquier Linux (descomprimir y ejecutar `bin/mkxp-z`) |
| `mkxpz.booker_X.Y.Z_arm64.click` | Ubuntu Touch |
| `mkxp-z-X.Y.Z-postmarketos-aarch64.apk` | postmarketOS / Alpine (**no** es un APK de Android) |
| `mkxp-z-X.Y.Z-ios.ipa` | iPhone / iPad |

---

## Juegos probados

| Estado | Significado |
|---|---|
| ✅ Funciona | Probado a fondo (todos los mapas / eventos), sin problemas conocidos |
| 🟢 Jugable | Arranca y se juega bien en lo probado, pero no se ha probado entero |
| 🟡 Sin probar | Debería funcionar, pero nadie lo ha comprobado en esa plataforma |
| 🔴 No funciona | No arranca o se bloquea |

### OneShot (Steam / itch.io)

<table>
<tr>
<td width="50%"><img src="docs/images/android-controles.png" alt="OneShot en Android: controles"><br><sub>Android (Moto G34): controles de OneShot</sub></td>
<td width="50%"><img src="docs/images/android-diario.png" alt="OneShot en Android: diario"><br><sub>Android: el diario (<code>_______.exe</code>) en un panel</sub></td>
</tr>
<tr>
<td><img src="docs/images/linux-oneshot-glen.png" alt="OneShot en Linux: Glen"><br><sub>Linux: el Glen con los controles táctiles del motor</sub></td>
<td><img src="docs/images/linux-oneshot-barrens.png" alt="OneShot en Linux: Barrens"><br><sub>Linux: las Barrens</sub></td>
</tr>
</table>

| | |
|---|---|
| Motor | RPG Maker XP (RGSS1), versión de PC con `oneshot.exe` y `Data/xScripts.rxdata` |
| Android | ✅ Funciona — recorrido de los 207 mapas alcanzables (181 idénticos píxel a píxel al de referencia, el resto solo cambian por partes aleatorias o el idioma) y todos los eventos "fuera del juego" comprobados en un Moto G34: mensajes del sistema, documento en Documentos, diario, fondo de pantalla / escritorio, puzzle de la película, sacudida, logros, Niko saliendo de la pantalla, cerrar y volver a abrir el juego |
| Linux PC | 🟢 Jugable — probado en Ubuntu 24.04 x86_64: título, Barrens y Glen cargando partidas guardadas; sin recorrido completo |
| Teléfonos Linux / Ubuntu Touch / postmarketOS | 🟡 Sin probar en un teléfono (el paquete compila y arranca en CI) |
| iOS / iPadOS | 🟡 Sin probar en un iPhone/iPad |
| Notas | Necesitas tu propia copia del juego. En iOS no se puede cambiar el fondo de pantalla del sistema |

<details>
<summary>Más capturas de OneShot</summary>

<img src="docs/images/android-menu.png" width="49%" alt="Menú del juego en Android">
<img src="docs/images/linux-oneshot-titulo.png" width="49%" alt="Título en Linux">

</details>

### Añadir un juego a la lista

1. Juega un rato y anota en qué plataforma y dispositivo lo probaste.
2. Guarda 1–4 capturas en `docs/images/` con el nombre `<juego>-<plataforma>.png`
   (en Android: botón de captura del sistema; en Linux: `Impr Pant`; en iOS: botón lateral + subir volumen).
3. Copia este bloque al final de la sección y rellénalo:

```markdown
### Nombre del juego

<img src="docs/images/juego-android.png" width="49%"> <img src="docs/images/juego-linux.png" width="49%">

| | |
|---|---|
| Motor | RPG Maker XP / VX / VX Ace |
| Android | ✅ / 🟢 / 🟡 / 🔴 — dispositivo y notas |
| Linux PC | ✅ / 🟢 / 🟡 / 🔴 |
| Teléfonos Linux | ✅ / 🟢 / 🟡 / 🔴 |
| iOS / iPadOS | ✅ / 🟢 / 🟡 / 🔴 |
| Notas | parches necesarios, `mkxp.json`, problemas conocidos |
```

---

## Android

### Instalar
Descarga el APK universal del Release e instálalo (permite "instalar apps de origen
desconocido" si lo pide). Las actualizaciones se instalan encima sin perder nada:
todos los APK se firman con la misma clave.

### Cómo poner tus juegos

Abre la app: verás la **biblioteca de juegos** (con el icono sacado del `.exe` del juego)
y un **menú hamburguesa (☰)**.

**Opción 1 — carpeta tradicional `mkxp-z`**
1. Crea la carpeta `mkxp-z` en el almacenamiento interno (`/storage/emulated/0/mkxp-z`).
2. Copia ahí el juego tal cual viene de tu PC — o una carpeta por juego.
3. Abre la app y concede el acceso al almacenamiento (en Android 11+ es "Acceso a todos los archivos").

**Opción 2 — selector SAF (sin permisos de almacenamiento)**
☰ → **Elegir carpeta del juego (SAF)** (Android 5+) o **Importar juego desde ZIP** (Android 4.4+).
El juego se **copia a `getFilesDir()/games/`** con barra de progreso y cancelación.
Si eliges la carpeta "padre", la app detecta la subcarpeta del juego.

Mantén pulsado un juego para: jugar, ver el **análisis del juego**, abrirlo en el
administrador de archivos, copiarlo al almacenamiento de la app, exportarlo con SAF,
renombrarlo o eliminarlo.

### Cualquier juego de RPG Maker, no solo OneShot

* **Análisis del juego**: al abrir un juego la app lee sus archivos (también dentro de
  `Game.rgssad/rgss2a/rgss3a`), detecta la versión de RGSS, qué archivo de scripts usar y
  qué funciones de Windows usa (Win32API, teclas, ratón, ventanas, Steam…), y aplica
  los parches de compatibilidad que hagan falta. El resultado se guarda en
  `runtime/analysis_<juego>.json`; un `mkxpz-compat.json` en la carpeta del juego lo sustituye.
* **`Game.ini`**: si falta o está roto, la app lo genera o lo arregla (con copia
  `Game.ini.orig`).
* **RTP**: pon el RTP en `mkxp-z/RTP/Standard`, `RPGVX` o `RPGVXAce` y se usa solo.

### Controles táctiles

☰ → **Editar controles táctiles**: mover y cambiar el tamaño de cada botón, la
transparencia, añadir botones con cualquier tecla, botones de "mantener" (por ejemplo
correr) y **modo ratón** (el dedo mueve el cursor; mantener pulsado = clic derecho).
Cada juego guarda su propio diseño. OneShot trae todos sus botones
(`OK`, `BACK`, `RUN`, `MENU`, `ITEMS`, `DESEL`, `FAST`, `KEYS`). Con mando o teclado
físico los controles se ocultan solos.

### Menú dentro del juego

Botón ☰ arriba a la izquierda o gesto/botón *Atrás*: continuar, mostrar/ocultar
controles, editar controles, modo ratón, análisis del juego, diario y escritorio
(OneShot), administrador de archivos y salir. En **Ajustes** del launcher: nombre del
jugador y fondo de pantalla de OneShot.

### Administrador de archivos (☰ → Administrador de archivos)

Un gestor completo para `getFilesDir()`, el almacenamiento compartido y cualquier
carpeta vinculada con SAF:

* copiar, cortar, pegar (entre interno ⇄ externo ⇄ SAF), eliminar, renombrar, nueva carpeta / archivo
* importar archivos o carpetas con SAF, exportar selección a una carpeta SAF
* comprimir en ZIP / extraer ZIP, compartir, "abrir con…"
* visor de imágenes (PNG/BMP/JPG) y editor de texto integrado (`.txt`, `.ini`, `.json`, `.rb`, `.po`…)
* conflictos de nombres: reemplazar / omitir / conservar ambos; ordenar por nombre, fecha o tamaño; archivos ocultos

Además la app incluye un **DocumentsProvider**: `getFilesDir()` aparece como
"mkxp-z" en la app *Archivos* del sistema y en cualquier selector de documentos,
para agregar / quitar / copiar / mover / renombrar archivos desde otras apps.

Estructura de `getFilesDir()`:

```txt
games/                      juegos importados (SAF / ZIP)
home/Documents/             "Documentos" (OneShot: DOCUMENT.oneshot.txt, contraseñas...)
home/Documents/My Games/    "Mis juegos" (OneShot: Oneshot/, portales, _______.exe)
home/Desktop/               "Escritorio" (copia del fondo de pantalla del juego)
saves/OneShot/              partida de OneShot (equivalente a %APPDATA%\Oneshot)
runtime/                    configuración generada por el launcher
```

### OneShot (versión de PC) en Android

Copia la carpeta del juego de Steam/itch.io (la que tiene `oneshot.exe`, `Data`,
`Graphics`, `Wallpaper`…) y juega. La app lo detecta automáticamente
(`Data/xScripts.rxdata`, sin `Game.ini`) y carga una capa de compatibilidad
([`oneshot_android.rb`](app/src/main/assets/oneshot/oneshot_android.rb)) que
recrea los módulos del motor de OneShot adaptando lo que en PC depende del escritorio:

| PC | Android |
|---|---|
| Nombre de usuario de Windows | Nombre del jugador en Ajustes, o el **nombre del dispositivo** (de "Galaxy S24 de Booker" se usa "Booker") |
| Cuadros de mensaje del sistema | Diálogos de Android (Sí/No traducidos por el juego) |
| `Documentos` / `Documentos\My Games\Oneshot` | `home/Documents` en el administrador de archivos (puzzles de la caja fuerte, portales, contraseñas, partida falsa) |
| `_______.exe` (el diario) | Botón flotante 📗 y ☰ → *_______ (diario)*: panel con la página actual; también al tocar el `.exe` en el gestor |
| Cambiar el fondo de escritorio | Pregunta una vez: cambiar el fondo real del dispositivo (con copia/restauración) o solo ☰ → **Escritorio** |
| Sacudir la ventana | Sacudida de la pantalla + vibración |
| Tapar la ventana (puzzle de la película) | Limpiar toda la pantalla con el dedo (el gamepad se oculta durante el puzzle) |
| Niko sale de la ventana | Niko sale caminando de la pantalla |
| Logros de Steam | Se guardan en `saves/OneShot/achievements.txt` y se muestran como aviso |
| Cerrar la ventana | ☰ → **Salir**: el juego pregunta si guardar, como en PC |
| Idioma de Steam | Idioma del dispositivo (es, en, fr, it, ja, ko, pt_BR, ru, zh_CN), cambiable en el menú del juego |

Controles en pantalla para OneShot: `OK` (acción), `BACK` (cancelar), `RUN` (correr),
`MENU`, `ITEMS`, `FAST` (avanzar texto). También funcionan mandos y teclados físicos.

---

## Linux (PC)

### Instalar

```bash
# Debian / Ubuntu / Mint
sudo apt install ./mkxp-z_X.Y.Z_amd64.deb

# Cualquier otra distro: sin instalar
tar xf mkxp-z-X.Y.Z-linux-x86_64.tar.gz -C ~/mkxp-z
~/mkxp-z/bin/mkxp-z
```

El `.tar.gz` usa las librerías de tu sistema: SDL2, SDL2_image, SDL2_ttf, OpenAL,
PhysFS, pixman, libvorbis, libtheora, uchardet y OpenSSL 3; está compilado en Debian 12, en otras distros debería funcionar si tienen esas librerías (en Fedora:
`sudo dnf install SDL2 SDL2_image SDL2_ttf openal-soft physfs pixman libvorbis libtheora uchardet`).

### Dónde van los juegos

En `~/.local/share/mkxp-z/games/` (una carpeta por juego) o en `~/Games/`.
Al abrir **mkxp-z** desde el menú de aplicaciones aparece la lista de juegos:

<img src="docs/images/linux-lista-juegos.png" width="60%" alt="Lista de juegos en Linux">

También puedes abrir un juego directamente: `mkxp-z /ruta/al/juego`.

### Controles

Teclado, ratón y mando como en la versión de PC. Si el equipo tiene pantalla táctil
aparecen los controles táctiles (mismo formato que el editor de Android: exporta el
diseño y cópialo como `mkxpz-touch.json` dentro de la carpeta del juego).

### OneShot en Linux

Mensajes y preguntas con ventanas del sistema, documentos en tu carpeta Documentos,
`Mis juegos` dentro de Documentos, fondo de pantalla real (GNOME/Phosh con
`gsettings`, KDE/Plasma con `plasma-apply-wallpaperimage`; se restaura al terminar),
sacudir la ventana, y el diario con el botón **BOOK** o en pantalla.
Música MIDI: instala un soundfont (`fluid-soundfont-gm` o `timgm6mb-soundfont`) y se usa solo.

---

## Teléfonos y tablets con Linux

Los controles táctiles salen solos en pantallas táctiles y el juego se escala a la ventana
que le dé el entorno (Phosh, Plasma Mobile, Lomiri…).

### Mobian, Droidian (Debian en el teléfono)

```bash
sudo apt install ./mkxp-z_X.Y.Z_arm64.deb
```
Los juegos van en `~/.local/share/mkxp-z/games/` (cópialos por USB, `scp` o la app
de Archivos). El icono **mkxp-z** aparece en Phosh.

### postmarketOS

```bash
sudo apk add --allow-untrusted ./mkxp-z-X.Y.Z-postmarketos-aarch64.apk
```
Funciona igual en Phosh, Plasma Mobile y SXMO. Juegos en `~/.local/share/mkxp-z/games/`.

### Ubuntu Touch

Copia el `.click` al teléfono y ábrelo con el **Administrador de archivos**, o:
```bash
pkcon install-local --allow-untrusted mkxpz.booker_X.Y.Z_arm64.click
```
Las apps de Ubuntu Touch solo ven su propia carpeta: los juegos van en
`~/.local/share/mkxpz.booker/games/`. El `.click` lleva dentro las librerías que
Ubuntu Touch no trae.

---

## iOS / iPadOS

### Instalar

Apple no permite instalar apps fuera de la App Store sin firmarlas. El `.ipa` sale
con firma *ad-hoc*; usa una de estas apps para instalarlo:

| App | Cómo |
|---|---|
| [AltStore](https://altstore.io) / [SideStore](https://sidestore.io) | La firma con tu Apple ID gratuito (hay que renovarla cada 7 días) |
| [Sideloadly](https://sideloadly.io) | Desde Windows/macOS con el iPhone conectado por cable |
| TrollStore | Solo en las versiones de iOS compatibles; no caduca |

### Dónde van los juegos

App **Archivos** → **En mi iPhone/iPad** → **mkxp-z** → copia ahí la carpeta del juego
(desde iCloud, un USB o la app de un PC). Al abrir la app aparece la lista de juegos y
se vuelve a leer sola cada pocos segundos, así que el juego aparece en cuanto termina de copiarse.

### Controles y límites

Controles táctiles del motor (los mismos de Linux), mandos MFi/Xbox/PlayStation y
teclados Bluetooth. En OneShot: el diario sale con el botón **BOOK**, los documentos
aparecen en Archivos → mkxp-z; iOS **no** permite cambiar el fondo de pantalla ni que
una app escriba texto en ventanas del sistema (se usa el valor por defecto).

---

## Compilar

Todo se compila solo en **GitHub Actions**. Cada plataforma tiene su flujo:

| Flujo | Qué hace |
|---|---|
| [`android.yml`](.github/workflows/android.yml) | Librerías nativas de las 4 ABIs en paralelo, verifica la alineación de 16 KB, APK universal y por ABI. Con un tag `vX.Y.Z` (o ejecutándolo con `release_tag`) publica el Release y llama a `portable.yml` |
| [`linux.yml`](.github/workflows/linux.yml) | `.deb`, `.tar.gz` y `.click` en un contenedor Debian 12, x86_64 y arm64; instala el `.deb` y arranca el programa como prueba |
| [`postmarketos.yml`](.github/workflows/postmarketos.yml) | `.apk` de Alpine con `abuild` en `alpine:edge`, x86_64 y aarch64 |
| [`ios.yml`](.github/workflows/ios.yml) | Todas las librerías estáticas para arm64 en macOS y el `.ipa` |
| [`portable.yml`](.github/workflows/portable.yml) | Los tres anteriores juntos y adjunta los paquetes al Release |
| [`update-deps.yml`](.github/workflows/update-deps.yml) | Busca versiones nuevas cada lunes (ver abajo) |

Sin secretos, los APK salen firmados con la clave de debug del repo (`app/mkxpz-debug.jks`),
siempre la misma. Con `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD` y `STORE_PASSWORD`
se firman con tu clave.

### Android desde Windows, macOS o Linux (Docker)

Solo hace falta Docker (Docker Desktop en Windows/macOS). Desde la raíz del repo:

```bash
./build.sh                 # Linux / macOS: las 4 ABIs
./build.sh arm64-v8a       # solo una (más rápido)
```
```powershell
.\build.ps1               # Windows (PowerShell)
.\build.ps1 arm64-v8a
```

Los APK quedan en `dist/`. La primera vez descarga el SDK/NDK en un volumen de
Docker (`mkxpz-android-sdk`), así que las siguientes son mucho más rápidas.
`tools/build-android.sh` también funciona directamente en Linux/macOS si ya
tienes el Android SDK, un JDK y Ruby 3.1.

### Android en local, sin Docker (Ubuntu 22.04/24.04)

```bash
sudo apt install build-essential cmake autoconf automake libtool pkg-config bison xxd ruby git wget
# Android SDK con: platforms;android-37, build-tools;36.0.0, ndk;25.2.9519653
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/25.2.9519653
export ARCH=linux-x86_64

cd app/jni
./get_deps.sh                       # descarga todas las librerías
(cd mkxp-z && ./make_xxd.sh)        # assets y shaders embebidos
make ABI=arm64-v8a                  # una ABI...
for a in armeabi-v7a x86 x86_64; do make ABI=$a; done   # ...y el resto
cd ../..
./gradlew assembleRelease           # o: ./gradlew assembleDebug -PmkxpAbis=arm64-v8a
```

`make` deduce `HOST`/`TARGET`/`API` de `ABI` (API 19 para 32 bits, 21 para 64 bits).

#### ¿Por qué NDK r25c?
Es el último NDK que puede generar código para Android 4.4 (r26+ exige API 21) y
SDL 2.32 también requiere API 19. La alineación de 16 KB se fuerza con
`-Wl,-z,max-page-size=16384` en todas las librerías y se usa `c++_static`
(el `libc++_shared.so` precompilado de r25 no está alineado a 16 KB).
Android 4.0–4.3 no es posible con estas versiones de NDK/SDL.

### Linux

```bash
# Debian/Ubuntu: herramientas y librerías
sudo apt install build-essential cmake git pkg-config autoconf automake libtool bison ruby python3 \
  dpkg-dev libsdl2-dev libsdl2-image-dev libsdl2-ttf-dev libopenal-dev libphysfs-dev libpixman-1-dev \
  libvorbis-dev libogg-dev libtheora-dev libuchardet-dev libssl-dev zlib1g-dev libyaml-dev libcrypt-dev

platforms/linux/build.sh --package deb      # dist/*.deb y dist/*.tar.gz
platforms/ubuntu-touch/build-click.sh       # dist/*.click (después del anterior)
```
`build.sh` compila él mismo el Ruby de mkxp-z y SDL_sound (versiones de `deps.json`) y
usa el resto de librerías de la distro. postmarketOS:
`docker run --rm -v "$PWD":/src -w /src alpine:edge sh platforms/postmarketos/build-apk.sh`.

### iOS (macOS con Xcode)

```bash
brew install autoconf automake libtool pkg-config bison ruby
platforms/ios/build.sh                      # dist/mkxp-z-X.Y.Z-ios.ipa
```
Compila todas las librerías como estáticas para arm64 (unos 20 minutos la primera vez,
luego se reutilizan desde `build/ios/deps`).

---

## Versiones y actualizaciones automáticas

Todas las versiones (librerías nativas, NDK, SDK, build-tools, AGP, Gradle, JDK)
están en **[`deps.json`](deps.json)**. `python3 tools/deps.py check` muestra qué hay más
nuevo; `--apply` lo escribe en todos los archivos que lo usan.

Cada lunes `update-deps.yml` hace eso, **compila Android, Linux e iOS** con las versiones
nuevas y, **solo si todo compila**, abre un Pull Request para que lo revises y lo
aceptes. Requiere activar *Settings → Actions → General → Allow GitHub Actions to create
and approve pull requests*; si está apagado, el resumen del job deja el enlace para abrir
el PR con un clic. Los rangos `match` de `deps.json` evitan saltos que rompen algo
(p. ej. el NDK se queda en r25 mientras se soporte Android 4.4).

---

## Configuración por juego

* `mkxp.json` en la carpeta del juego: opciones de mkxp-z (además de `gameScripts` y
  `gameTitle` para juegos sin `Game.ini`).
* `mkxpz-compat.json`: sustituye al análisis automático (Android).
* `mkxpz-touch.json`: diseño de los controles táctiles (Linux, iOS).

Variables de entorno (Linux):

| Variable | Efecto |
|---|---|
| `MKXPZ_GAMES=/ruta1:/ruta2` | Carpetas donde buscar juegos |
| `MKXPZ_TOUCH=0` / `1` / `2` | Controles táctiles: nunca / siempre / siempre, sin ocultarse con el teclado |
| `MKXPZ_PLAYER_NAME=Nombre` | Nombre del jugador (OneShot) |
| `MKXPZ_PICKER=1` | Mostrar la lista aunque se abra desde la carpeta de un juego |

---

## Créditos y licencia

| Proyecto | Enlace |
|---|---|
| mkxp-z | https://github.com/mkxp-z/mkxp-z |
| Port original para Android | https://github.com/thehatkid/mkxp-z-android |

mkxp-z se distribuye bajo la licencia GPL v2 o posterior; este proyecto también
(ver [`COPYING`](app/jni/mkxp-z/COPYING)). Si publicas los paquetes, tienes que ofrecer
también el código fuente.

OneShot es de Future Cat Games / Degica. Esta app no incluye ningún archivo del juego:
necesitas tu propia copia. Las capturas de pantalla son solo para mostrar la compatibilidad.
