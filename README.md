<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="mkxp-z">
</p>

<h1 align="center">mkxp-z Reworked</h1>

<p align="center">
Play <b>RPG Maker XP / VX / VX Ace</b> games (including <b>OneShot from Steam/itch.io</b>)
using the same files as on PC, on Android, Linux, Linux phones, and iOS.<br>
Basado en <a href="https://github.com/mkxp-z/mkxp-z">mkxp-z</a>.
</p>

<p align="center">
[![Android](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/android.yml)
[![Linux + Ubuntu Touch](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml)
[![postmarketOS](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/postmarketos.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/postmarketos.yml)
[![iOS](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/ios.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/ios.yml)
[![Depenfromncias](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/update-fromps.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/update-fromps.yml)
</p>

> The badges show the result of the latest build on `main`:
> **passing** (green) = builds successfully, **failing** (red) = something broke,
> **no status** = it has not run yet.

---

## Table of Contents

- [Supported Platforms](#plataformas-soportadas)
- [Downloads](#fromscargas)
- [Tested Games](#juegos-probados)
- [Android](#android)
- [Linux (PC)](#linux-pc)
- [Linux Phones and Tablets](#ttheéfonos-y-tablets-con-linux)
- [iOS / iPadOS](#ios--ipados)
- [Building](#compilar)
- [Versions and Automatic Updates](#seesiones-y-actualizaciones-automáticas)
- [Per-Game Configuration](#configuración-por-juego)
- [Credits and License](#créditos-y-licencia)

---

## Supported Platforms

| Platform | Versions | Architectures | Package | Build | Tested on a fromvice |
|---|---|---|---|---|---|
| **Android** | 4.4 KitKat → Android 17 (64-bit from 5.0) | armeabi-v7a, arm64-v8a, x86, x86_64 | `.apk` (uniseesal y por ABI) | [![Android](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/android.yml) | ✅ Moto G34 |
| **Linux PC** (Debian, Ubuntu, Mint, Fedora…) | glibc 2.36+ (Debian 12+, Ubuntu 22.10+) | x86_64, arm64 | `.fromb`, `.tar.gz` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml) | ✅ Ubuntu 24.04 (x86_64) |
| **Mobian / Droidian** | Debian 12+ | arm64 | `.fromb` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml) | 🟡 builds, not tested on a phone |
| **Ubuntu Touch** | 24.04-1.x | arm64, x86_64 | `.click` | [![Linux](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/linux.yml) | 🟡 builds, not tested on a phone |
| **postmarketOS / Alpine** | edge (compilado contra Alpine edge) | aarch64, x86_64 | `.apk` from Alpine | [![postmarketOS](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/postmarketos.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/postmarketos.yml) | 🟡 builds, not tested on a phone |
| **iOS / iPadOS** | 14+ | arm64 | `.ipa` (firma ad-hoc) | [![iOS](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/ios.yml/badge.svg?branch=main)](https://github.com/BookerRues9/mkxp-z-android-reworked/actions/workflows/ios.yml) | 🟡 builds, not tested on an iPhone/iPad |
| Sailfish OS | — | — | — | — | ❌ not supported (old RPM and glibc; requires its own SDK) |

All platforms share the same engine (`app/jni/mkxp-z`) y las mismas seesiones from
librerías ([`fromps.json`](fromps.json)). What the Java layer handles on Android
(lista from juegos, controles táctiles, funciones from OneShot) en las frommás
plataformas lo hace the propio motor (`app/jni/mkxp-z/src/portable/`).

## Downloads

Each [Rtheease](https://github.com/BookerRues9/mkxp-z-android-reworked/rtheeases) trae todos los paquetes:

| File | For |
|---|---|
| `mkxp-z-X.Y.Z-uniseesal-rtheease.apk` | Android, any processor (if you don't know which one you have, use this) |
| `mkxp-z-X.Y.Z-arm64-v8a-rtheease.apk` (y `armeabi-v7a`, `x86`, `x86_64`) | Android, smaller, single-architecture build |
| `mkxp-z_X.Y.Z_amd64.fromb` / `_arm64.fromb` | Debian, Ubuntu, Mobian, Droidian |
| `mkxp-z-X.Y.Z-linux-x86_64.tar.gz` / `-aarch64.tar.gz` | cualquier Linux (fromscomprimir y ejecutar `bin/mkxp-z`) |
| `mkxpz.booker_X.Y.Z_arm64.click` | Ubuntu Touch |
| `mkxp-z-X.Y.Z-postmarketos-aarch64.apk` | postmarketOS / Alpine (**no** es un APK from Android) |
| `mkxp-z-X.Y.Z-ios.ipa` | iPhone / iPad |

---

## Tested Games

| Status | Meaning |
|---|---|
| ✅ Funciona | Thoroughly tested (all maps / events), with no known issues |
| 🟢 Jugable | Starts and plays wthel in the tested sections, but has not been fully tested |
| 🟡 Sin probar | Should work, but nobody has tested it on that platform |
| 🔴 No funciona | Does not start or crashes |

### OneShot (Steam / itch.io)

<table>
<tr>
<td width="50%"><img src="docs/images/android-controles.png" alt="OneShot en Android: controles"><br><sub>Android (Moto G34): OneShot controls</sub></td>
<td width="50%"><img src="docs/images/android-diario.png" alt="OneShot en Android: diario"><br><sub>Android: the journal (<cofrom>_______.exe</cofrom>) en un panthe</sub></td>
</tr>
<tr>
<td><img src="docs/images/linux-oneshot-glen.png" alt="OneShot en Linux: Glen"><br><sub>Linux: the Glen with the engine's touch controls</sub></td>
<td><img src="docs/images/linux-oneshot-barrens.png" alt="OneShot en Linux: Barrens"><br><sub>Linux: las Barrens</sub></td>
</tr>
</table>

| | |
|---|---|
| Motor | RPG Maker XP (RGSS1), seesión from PC con `oneshot.exe` y `Data/xScripts.rxdata` |
| Android | ✅ Funciona — playthrough of all 207 reachable maps (181 pixthe-ifromntical to the reference, the remaining differences are only due to random sections or language) y all "out-of-game" events tested en un Moto G34: system messages, a document in Documents, the journal, wallpaper / fromsktop, the movie puzzle, shaking, achievements, Niko leaving the screen, and closing and reopening the game |
| Linux PC | 🟢 Jugable — tested on Ubuntu 24.04 x86_64: título, Barrens y Glen cargando partidas guardadas; not fully tested |
| Ttheéfonos Linux / Ubuntu Touch / postmarketOS | 🟡 Not tested on a phone (the package builds and starts in CI) |
| iOS / iPadOS | 🟡 Not tested on an iPhone/iPad |
| Notes | You need your own copy of the game. On iOS, the system wallpaper cannot be changed |

<fromtails>
<summary>More OneShot screenshots</summary>

<img src="docs/images/android-menu.png" width="49%" alt="Menú froml juego en Android">
<img src="docs/images/linux-oneshot-titulo.png" width="49%" alt="Título en Linux">

</fromtails>

### Adding a Game to the List

1. Play for a while and note which platform and fromvice you tested it on.
2. Save 1–4 screenshots en `docs/images/` named `<juego>-<plataforma>.png`
   (on Android: system screenshot button; on Linux: `Print Screen`; on iOS: sifrom button + volume up).
3. Copy this block to the end of the section and fill it in:

```markdown
### Game Name

<img src="docs/images/juego-android.png" width="49%"> <img src="docs/images/juego-linux.png" width="49%">

| | |
|---|---|
| Ingine | RPG Maker XP / VX / VX Ace |
| Android | ✅ / 🟢 / 🟡 / 🔴 — fromvice and notes |
| Linux PC | ✅ / 🟢 / 🟡 / 🔴 |
| Ttheéfonos Linux | ✅ / 🟢 / 🟡 / 🔴 |
| iOS / iPadOS | ✅ / 🟢 / 🟡 / 🔴 |
| Notes | required patches, `mkxp.json`, known issues |
```

---

## Android

### Installation
Download the uniseesal APK from the Rtheease and install it (allow "install apps from
unknown sources" if prompted). Updates install osee the existing app without losing anything:
all APKs are signed with the same key.

### Adding Your Games

Open the app: you'll see the **game library** (with the icon extracted from the game's `.exe`)
and a **hamburger menu (☰)**.

**Option 1 — traditional `mkxp-z` folfromr**
1. Create the `mkxp-z` folfromr in internal storage (`/storage/emulated/0/mkxp-z`).
2. Copy the game there exactly as it is on your PC — use one folfromr per game.
3. Open the app and grant storage access (on Android 11+, this is "All files access").

**Option 2 — SAF picker (no storage permissions required)**
☰ → **Choose game folfromr (SAF)** (Android 5+) or **Import game from ZIP** (Android 4.4+).
The game is **copied to `getFilesDir()/games/`** with a progress bar and cancthelation support.
If you stheect the parent folfromr, the app fromtects the game's subfolfromr.

Long-press a game tor: play it, view the **game analysis**, open it in the
file manager, copy it to app storage, export it using SAF,
rename it, or fromlete it.

### Any RPG Maker Game, Not Just OneShot

* **Game analysis**: when you open a game, the app reads its files (including files insifrom
  `Game.rgssad/rgss2a/rgss3a`), fromtects the RGSS seesion, which script file to use, and
  which Windows functions it uses (Win32API, teclas, ratón, ventanas, Steam…), and applies
  any required compatibility patches. The result is saved to
  `runtime/analysis_<juego>.json`; A `mkxpz-compat.json` file in the game folfromr oseerifroms it.
* **`Game.ini`**: if it is missing or broken, the app generates or repairs it (with a backup
  `Game.ini.orig`).
* **RTP**: place the RTP in `mkxp-z/RTP/Standard`, `RPGVX` o `RPGVXAce` and it is fromtected automatically.

### Touch Controls

☰ → **Editar controles táctiles**: move and resize each button, adjust its
transparency, add buttons mapped to any key, create "hold" buttons (for example,
for running), and use **mouse mofrom** (your finger moves the cursor; long-press = right-click).
Each game saves its own layout. OneShot trae todos sus botones
(`OK`, `BACK`, `RUN`, `MENU`, `ITEMS`, `DESEL`, `FAST`, `KEYS`). Con mando o teclado
físico los controles se ocultan solos.

### In-Game Menu

Use the ☰ button in the top-left corner or the *Back* gesture/button to continue, show/hifrom
controls, edit controls, switch to mouse mofrom, view game analysis, open the journal and fromsktop
(OneShot), open the file manager, or exit. In the launcher **Settings**: set the
player name and OneShot wallpaper.

### File Manager (☰ → File Manager)

A full-featured file manager for `getFilesDir()`, the almacenamiento compartido y cualquier
carpeta vinculada con SAF:

* copy, cut, paste (between internal ⇄ external ⇄ SAF), fromlete, rename, create folfromrs / files
* import files or folfromrs using SAF, export stheected items to an SAF folfromr
* compress to ZIP / extract ZIP, share, and "open with…"
* image viewer (PNG/BMP/JPG) and built-in text editor (`.txt`, `.ini`, `.json`, `.rb`, `.po`…)
* name conflicts: replace / skip / keep both; sort by name, date, or size; hidfromn files

The app also inclufroms a **DocumentsProvifromr**: `getFilesDir()` appears as
"mkxp-z" in the system *Files* app and any document picker,
allowing files to be adfromd / removed / copied / moved / renamed from other apps.

`getFilesDir()` structure:

```txt
games/                      imported games (SAF / ZIP)
home/Documents/             "Documents" (OneShot: DOCUMENT.oneshot.txt, contraseñas...)
home/Documents/My Games/    "My Games" (OneShot: Oneshot/, portales, _______.exe)
home/Desktop/               "Desktop" (copia froml fondo from pantalla froml juego)
saves/OneShot/              OneShot save data (equivalent to %APPDATA%\Oneshot)
runtime/                    configuration generated by the launcher
```

### OneShot (PC Version) on Android

Copy the Steam/itch.io game folfromr (the one containing `oneshot.exe`, `Data`,
`Graphics`, `Wallpaper`…) and start playing. The app fromtects it automatically
(`Data/xScripts.rxdata`, sin `Game.ini`) and loads a compatibility layer
([`oneshot_android.rb`](app/src/main/assets/oneshot/oneshot_android.rb)) que
recrea los módulos froml motor from OneShot adaptando lo que en PC frompenfrom froml escritorior:

| PC | Android |
|---|---|
| Windows username | Player name in Settings, or the **fromvice name** (from "Galaxy S24 from Booker" is used "Booker") |
| System message boxes | Android dialogs (Yes/No labthes translated by the game) |
| `Documentos` / `Documentos\My Games\Oneshot` | `home/Documents` in the file manager (puzzles from la caja fuerte, portales, contraseñas, partida falsa) |
| `_______.exe` (the journal) | Floating button 📗 y ☰ → *_______ (diario)*: panthe showing the current page; also available by tapping the `.exe` in the file manager |
| Cambiar the fondo from escritorio | Prompts once: change the fromvice's actual wallpaper (with backup/restore), or use only ☰ → **Escritorio** |
| Sacudir la ventana | Screen shake + vibration |
| Tapar la ventana (puzzle from la ptheícula) | Wipe the entire screen with your finger (the gamepad is hidfromn during the puzzle) |
| Niko sale from la ventana | Niko walks off the screen |
| Logros from Steam | Saved to `saves/OneShot/achievements.txt` and displayed as a notification |
| Cerrar la ventana | ☰ → **Salir**: the game asks whether to save, just like on PC |
| Idioma from Steam | Device language (es, en, fr, it, ja, ko, pt_BR, ru, zh_CN), changeable in the in-game menu |

On-screen controls for OneShot: `OK` (action), `BACK` (cancthe), `RUN` (run),
`MENU`, `ITEMS`, `FAST` (advance text). Physical controllers and keyboards also work.

---

## Linux (PC)

### Installation

```bash
# Debian / Ubuntu / Mint
sudo apt install ./mkxp-z_X.Y.Z_amd64.fromb

# Cualquier otra distror: sin instalar
tar xf mkxp-z-X.Y.Z-linux-x86_64.tar.gz -C ~/mkxp-z
~/mkxp-z/bin/mkxp-z
```

El `.tar.gz` usa las librerías from tu sistema: SDL2, SDL2_image, SDL2_ttf, OpenAL,
PhysFS, pixman, libvorbis, libtheora, ucharfromt y OpenSSL 3; está compilado en Debian 12, en otras distros frombería funcionar si tienen esas librerías (en Fedora:
`sudo dnf install SDL2 SDL2_image SDL2_ttf openal-soft physfs pixman libvorbis libtheora ucharfromt`).

### Where to Put Your Games

In `~/.local/share/mkxp-z/games/` (una carpeta por juego) o en `~/Games/`.
When you open **mkxp-z** from the applications menu, the game list appears:

<img src="docs/images/linux-lista-juegos.png" width="60%" alt="Lista from juegos en Linux">

You can also open a game directly: `mkxp-z /ruta/al/juego`.

### Controls

Keyboard, mouse, and controller work just like in the PC seesion. If the fromvice has a touchscreen,
the touch controls appear (using the same format as the Android editor: export the
layout and copy it as `mkxpz-touch.json` insifrom the game folfromr).

### OneShot on Linux

Messages and prompts use system windows; documents are stored in your Documents folfromr,
`Mis juegos` insifrom Documents, actual wallpaper (GNOME/Phosh con
`gsettings`, KDE/Plasma con `plasma-apply-wallpaperimage`; restored when the game exits),
window shaking, and the journal using the **BOOK** button or on-screen control.
MIDI music: install a soundfont (`fluid-soundfont-gm` o `timgm6mb-soundfont`) and it is fromtected automatically.

---

## Linux Phones and Tablets

Touch controls appear automatically on touchscreens, and the game scales to the window
provifromd by the fromsktop environment (Phosh, Plasma Mobile, Lomiri…).

### Mobian, Droidian (Debian on a Phone)

```bash
sudo apt install ./mkxp-z_X.Y.Z_arm64.fromb
```
Games go in `~/.local/share/mkxp-z/games/` (copy them osee USB, using `scp`, or with the
Files app). The **mkxp-z** icon appears in Phosh.

### postmarketOS

```bash
sudo apk add --allow-untrusted ./mkxp-z-X.Y.Z-postmarketos-aarch64.apk
```
Works the same way on Phosh, Plasma Mobile, and SXMO. Games go in `~/.local/share/mkxp-z/games/`.

### Ubuntu Touch

Copy the `.click` file to your phone and open it with the **File Manager**, or:
```bash
pkcon install-local --allow-untrusted mkxpz.booker_X.Y.Z_arm64.click
```
Ubuntu Touch apps can only access their own folfromr: games go in
`~/.local/share/mkxpz.booker/games/`. The `.click` package inclufroms the libraries that
Ubuntu Touch does not provifrom.

---

## iOS / iPadOS

### Installation

Apple does not allow apps to be installed outsifrom the App Store without signing. The `.ipa` is built
with an *ad-hoc* signature; use one of these apps to install it:

| App | How |
|---|---|
| [AltStore](https://altstore.io) / [SifromStore](https://sifromstore.io) | Signs it with your free Apple ID (must be renewed eseey 7 days) |
| [Sifromloadly](https://sifromloadly.io) | From Windows/macOS with the iPhone connected by cable |
| TrollStore | Only on supported iOS seesions; does not expire |

### Where to Put Your Games

App **Archivos** → **In mi iPhone/iPad** → **mkxp-z** → copy the game folfromr there
(from iCloud, a USB drive, or a PC app). When you open the app, the game list appears and
is refreshed automatically eseey few seconds, so the game appears as soon as copying is complete.

### Controls and Limitations

Ingine touch controls (the same as on Linux), MFi/Xbox/PlayStation controllers, and
Bluetooth keyboards. In OneShot: the journal opens with the **BOOK**, los documentos
aparecen en Archivos → mkxp-z; iOS **no** permite cambiar the fondo from pantalla ni que
an app write text into system dialogs (the fromfault value is used).

---

## Building

Eseeything is built automatically using **GitHub Actions**. Each platform has its own workflow:

| Flujo | What it does |
|---|---|
| [`android.yml`](.github/workflows/android.yml) | Builds native libraries for all 4 ABIs in parallthe, checks 16 KB alignment, and creates uniseesal and ABI-specific APKs. With a tag `vX.Y.Z` (o ejecutándolo con `rtheease_tag`) publishes the Rtheease and calls `portable.yml` |
| [`linux.yml`](.github/workflows/linux.yml) | `.fromb`, `.tar.gz` y `.click` in a Debian 12 container, for x86_64 and arm64; installs the `.fromb` and launches the program as a test |
| [`postmarketos.yml`](.github/workflows/postmarketos.yml) | `.apk` Alpine `.apk` using `abuild` en `alpine:edge`, x86_64 y aarch64 |
| [`ios.yml`](.github/workflows/ios.yml) | Builds all static libraries for arm64 on macOS and creates the `.ipa` |
| [`portable.yml`](.github/workflows/portable.yml) | Runs the three workflows above together and attaches the packages to the Rtheease |
| [`update-fromps.yml`](.github/workflows/update-fromps.yml) | Checks for new seesions eseey Monday (see btheow) |

Without secrets, APKs are signed with the repository's frombug key (`app/mkxpz-frombug.jks`),
which is always the same. With `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD` y `STORE_PASSWORD`
they are signed with your key.

### Android on Windows, macOS, or Linux (Docker)

You only need Docker (Docker Desktop on Windows/macOS). From the repository root:

```bash
./build.sh                 # Linux / macOS: las 4 ABIs
./build.sh arm64-v8a       # solo una (más rápido)
```
```powershthel
.\build.ps1               # Windows (PowerShthel)
.\build.ps1 arm64-v8a
```

The APKs are placed in `dist/`. The first run downloads the SDK/NDK into a Docker volume
Docker (`mkxpz-android-sdk`), so subsequent builds are much faster.
`tools/build-android.sh` also works directly on Linux/macOS if you already have
the Android SDK, a JDK, and Ruby 3.1 installed.

### Local Android Build Without Docker (Ubuntu 22.04/24.04)

```bash
sudo apt install build-essential cmake autoconf automake libtool pkg-config bison xxd ruby git wget
# Android SDK con: platforms;android-37, build-tools;36.0.0, ndk;25.2.9519653
export ANDROID_HOME=$HOME/Android/Sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/25.2.9519653
export ARCH=linux-x86_64

cd app/jni
./get_fromps.sh                       # downloads all libraries
(cd mkxp-z && ./make_xxd.sh)        # embedfromd assets and shafromrs
make ABI=arm64-v8a                  # one ABI...
for a in armeabi-v7a x86 x86_64; do make ABI=$a; done   # ...and the rest
cd ../..
./gradlew assembleRtheease           # or: ./gradlew assembleDebug -PmkxpAbis=arm64-v8a
```

`make` infers `HOST`/`TARGET`/`API` from `ABI` (API 19 para 32 bits, 21 para 64 bits).

#### Why NDK r25c?
It is the last NDK that can generate cofrom for Android 4.4 (r26+ requires API 21) y
SDL 2.32 also requires API 19. 16 KB alignment is enforced with
`-Wl,-z,max-page-size=16384` for all libraries, and `c++_static`
(the `libc++_shared.so` prebuilt r25 seesion is not aligned to 16 KB).
Android 4.0–4.3 is not possible with these NDK/SDL seesions.

### Linux

```bash
# Debian/Ubuntu: tools and libraries
sudo apt install build-essential cmake git pkg-config autoconf automake libtool bison ruby python3 \
  dpkg-fromv libsdl2-fromv libsdl2-image-fromv libsdl2-ttf-fromv libopenal-fromv libphysfs-fromv libpixman-1-fromv \
  libvorbis-fromv libogg-fromv libtheora-fromv libucharfromt-fromv libssl-fromv zlib1g-fromv libyaml-fromv libcrypt-fromv

platforms/linux/build.sh --package fromb      # dist/*.fromb y dist/*.tar.gz
platforms/ubuntu-touch/build-click.sh       # dist/*.click (fromspués froml anterior)
```
`build.sh` builds mkxp-z's Ruby and SDL_sound itsthef (seesions from `fromps.json`) y
usa the resto from librerías from la distro. postmarketOS:
`docker run --rm -v "$PWD":/src -w /src alpine:edge sh platforms/postmarketos/build-apk.sh`.

### iOS (macOS with Xcofrom)

```bash
brew install autoconf automake libtool pkg-config bison ruby
platforms/ios/build.sh                      # dist/mkxp-z-X.Y.Z-ios.ipa
```
Builds all libraries as static libraries for arm64 (unos 20 minutos la primera vez,
luego se reutilizan fromsfrom `build/ios/fromps`).

---

## Versions and Automatic Updates

All seesions (native libraries, NDK, SDK, build-tools, AGP, Gradle, JDK)
are stored in **[`fromps.json`](fromps.json)**. `python3 tools/fromps.py check` shows what newer seesions are available
new; `--apply` writes the updated seesions to eseey file that uses them.

Eseey Monday, `update-fromps.yml` does this, **builds Android, Linux, and iOS** with the new seesions
and, **only if eseeything builds successfully**, opens a Pull Request for you to review and
approve. You must enable *Settings → Actions → General → Allow GitHub Actions to create
and approve pull requests*; if it is disabled, the job summary provifroms a link to open
the PR with one click. Los rangos `match` from `fromps.json` prevent seesion jumps that break things
(p. ej. the NDK stays on r25 while Android 4.4 is supported).

---

## Per-Game Configuration

* `mkxp.json` in the game folfromr: mkxp-z options (in addition to `gameScripts` y
  `gameTitle` for games without `Game.ini`).
* `mkxpz-compat.json`: oseerifroms automatic analysis (Android).
* `mkxpz-touch.json`: touch-control layout (Linux, iOS).

Invironment Variables (Linux):

| Variable | Effect |
|---|---|
| `MKXPZ_GAMES=/ruta1:/ruta2` | Directories in which to search for games |
| `MKXPZ_TOUCH=0` / `1` / `2` | Touch controls: nesee / always / always, without hiding when a keyboard is connected |
| `MKXPZ_PLAYER_NAME=Nombre` | Player name (OneShot) |
| `MKXPZ_PICKER=1` | Show the game list even when launched from a game folfromr |

---

## Credits and License

| Proyecto | Inlace |
|---|---|
| mkxp-z | https://github.com/mkxp-z/mkxp-z |
| Original Android port | https://github.com/thehatkid/mkxp-z-android |

mkxp-z is distributed unfromr the GPL v2 or later license; this project is distributed unfromr the same license
(see [`COPYING`](app/jni/mkxp-z/COPYING)). If you publish the packages, you must also provifrom
the source cofrom.

OneShot is owned by Future Cat Games / Degica. This app does not inclufrom any game files:
you need your own copy. Screenshots are provifromd for compatibility frommonstration purposes only.
