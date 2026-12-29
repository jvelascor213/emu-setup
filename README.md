# Emu Setup

<div align="center">

**An Android 13+ emulation setup manager for single- and dual-screen gaming handhelds.**

[![Platform](https://img.shields.io/badge/platform-Android%2013%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Latest Release](https://img.shields.io/github/v/release/jvelascor213/emu-setup?label=release&color=9AC5FF)](https://github.com/jvelascor213/emu-setup/releases/latest)
[![No Root](https://img.shields.io/badge/root%20%7C%20ADB%20%7C%20Shizuku-not%20required-122B20)](#android-13-privacy--platform-boundaries)

[Download Latest APK](https://github.com/jvelascor213/emu-setup/releases/latest) · [About](#about) · [Features](#features) · [Installation](#installation) · [Step-by-Step Guide](#step-by-step-guide) · **[Leer en Español](#-emu-setup-español)**

</div>

---

## About

**Emu Setup** is a dedicated setup and maintenance utility for Android 13+ retro gaming handhelds — built from the ground up for both **single-screen** and **dual-screen** devices (with the **AYN Thor** modeled as a declarative reference profile alongside generic single/dual profiles).

Instead of hunting down emulator forks across GitHub and Forgejo, creating dozens of folders by hand, or risking broken config files, Emu Setup guides you through preparing your entire handheld from scratch using **only public Android APIs and on-screen user permissions**:

- **No Shizuku, no ADB (local or wireless), and no root required.**
- **Zero copyrighted files:** Emu Setup **never** includes, downloads, hosts, or links BIOS, firmware, encryption keys, or ROMs.
- **Honest configuration tiers:** Every emulator explicitly declares what Android allows (`AUTO`, `ASSISTED`, or `MANUAL`) with real on-device evidence — never claiming something was configured when Android restricts private app storage.
- **Bilingual interface:** Full **English** and **Español** support switchable directly inside **Settings → Application**.

---

## Features

### Device Detection & Emulator Catalog

- **Single & dual-screen awareness:** Detects built-in secondary displays via `DisplayManager` (ignoring external HDMI/Miracast monitors) and always lets you confirm or override whether your handheld has 1 or 2 physical screens.
- **Multi-provider direct downloads:** Resolves public releases across **GitHub Releases**, **Forgejo** (`git.eden-emu.dev`), and **RetroArch Buildbot** with resumable HTTPS downloads and disk-space checks.
- **APK integrity & safety checks:** Validates APK structure, exact `packageId`, optional SHA-256/certificate fingerprints, blocks accidental version downgrades, and warns before uninstalling conflicting packages (such as official Cemu vs. Cemu Dual Screen sharing `info.cemu.cemu`).
- **Grid & Detailed List views:** Switch between a clean 2-column handheld card grid and an expanded technical list view, filter by *All / Installed / Update available*, search by name or system, and launch installed emulators directly.

### Storage Tree, Templates & Configuration Tiers

- **Normalized `Emulation/` folder structure:** Creates an idempotent directory tree on **Internal storage** or **microSD** (`roms/<system>`, `bios/<system>`, `saves`, `states`, `switch/{updates,dlc,keys,firmware}`, `wiiu/{updates,dlc}`, `drivers`, `configs/<emulator>`, `backups`, `logs`) without ever overwriting existing user files.
- **microSD safety:** Remembers your chosen volume via `StorageManager` and detects removed cards or UUID changes cleanly.
- **Three-tier configuration engine:**
  - **`AUTO`:** Writes and verifies shared-storage configs automatically (e.g., Azahar `config.ini` and RetroArch `.opt` overrides).
  - **`ASSISTED`:** Generates ready-to-import configs in `Emulation/configs/<emulator>/`, displays numbered steps, and provides a button to open the emulator.
  - **`MANUAL`:** Explains Android's private-folder boundary and provides exact values and paths with one-tap **Copy** buttons.
- **Timestamped config backups:** Automatically backs up any shared-storage config before overwriting and allows SHA-256-verified restores.

### Controllers, BIOS Verification & Saves Manager

- **Hot-plug controller detection:** Monitors built-in handheld controls and USB/Bluetooth gamepads via `InputManager`, supports Player 1 / Player 2 slot assignment, and generates emulator bindings dynamically.
- **Read-only BIOS / Firmware / Keys verifier:** Checks your own files placed in shared storage against publicly cited hashes (`libretro-database/dat/System.dat` and official docs) for **PSX, PS2, Nintendo DS, GBA, Switch, Wii U, and 3DS**. Never displays, logs, or uploads key contents, and clearly flags private emulator folders as *not verifiable from outside the app*.
- **Saves Manager (Per emulator or All):**
  - Scans detected save files across emulators and creates ordered save folders on demand.
  - Exports **by emulator** or **all saves at once** into timestamped ZIP archives with SHA-256 verification.
  - Supports **Local organized storage** (`Emulation/saves_backups/EmuSetup_Saves/` + optional extra SAF folder), **native Google Drive upload/restore** via Android's system file picker (using your existing signed-in Google account with zero cloud setup), and **Android Share Sheet**.
  - Creates an automatic safety backup in `Emulation/backups/saves/` before overwriting any save on restore.

### Built-in Guide, Language Selector & Self-Updater

- **Interactive Step-by-Step Guide:** Accessible straight from **Home**, detailing the exact 8-step setup workflow with one-tap shortcuts to every tab.
- **In-app Language Switcher:** Toggle between **Español** and **English** at any time under **Settings → Application**, synced with Android 13+ per-app language preferences.
- **GitHub Releases Self-Updater:** Checks for new releases under **Settings → About → Version**, verifies `SHA256SUMS.txt` and matching signing certificate before calling `PackageInstaller`, and includes an optional **Beta channel** toggle for pre-releases.

---

## Supported Emulators & Configuration Tiers

| Emulator | Systems | Provider | Config Tier | Notes |
| --- | --- | --- | --- | --- |
| **Azahar** | Nintendo 3DS | GitHub (`azahar-emu/azahar`) | `AUTO` | Vanilla (`org.azahar_emu.azahar`) or Google Play (`io.github.lime3ds.android`) |
| **RetroArch (64-bit)** | PSX, NES, SNES, GB/GBC/GBA, Arcade | Buildbot (`libretro/RetroArch`) | `AUTO` (`.opt`) + `ASSISTED` (`.cfg`) | Core `.opt` files applied directly; `retroarch.cfg` staged for import |
| **Eden** | Nintendo Switch | Forgejo (`eden-emu/eden`) | `ASSISTED` | Configs & controller bindings staged for import |
| **Banana Native** | Nintendo Switch | Forgejo (`Wick3dPhant0m/BananaNative`) | `ASSISTED` | Staged config + Turnip drivers in `Emulation/drivers/` |
| **Peanuts Native** | Nintendo Switch | GitHub (`igawa6/peanuts-native`) | `ASSISTED` | Companion dual-screen assets staged in shared storage |
| **Cemu (Dual Screen)** | Nintendo Wii U | GitHub (`SapphireRhodonite/Cemu`) | `ASSISTED` | Shares `info.cemu.cemu` with official Cemu (conflict warning included) |
| **melonDS Nightly** | Nintendo DS | GitHub (`rafaelvcaetano/melonDS-android`) | `MANUAL` | Settings live in private storage; copyable ROM/BIOS paths provided |
| **NetherSX2** | PlayStation 2 | GitHub (`Trixarian/NetherSX2-patch`) | `MANUAL` | Settings live in private storage; copyable `Emulation/bios/ps2` path provided |
| **WatermelonDS** *(Optional)* | Nintendo DS | GitHub (`SapphireRhodonite/WatermelonDS`) | `MANUAL` | Hidden unless *Optional* filter is enabled |

---

## Installation

### Manual Installation (Recommended)

1. Download the latest `emu-setup-vX.Y.Z.apk` from [GitHub Releases](https://github.com/jvelascor213/emu-setup/releases/latest).
2. On your Android 13+ handheld, allow **Install unknown apps** for your browser or file manager if prompted.
3. Open the downloaded APK and install **Emu Setup**.
4. *(Optional)* Switch the app language to **English** right away by tapping the top-right **Settings (gear)** icon → **Application** → **English**.

### Building from Source (Developers)

Requirements: **JDK 17 or 21** and **Android SDK (`platforms;android-34`)**.

```powershell
# Run all JVM unit tests and build debug + androidTest APKs
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest

# Read-only PC verification of a generated Emulation/ folder tree
.\tools\verify_emulation_tree.ps1 -EmulationRoot "D:\Emulation"
```

---

## Step-by-Step Guide

Follow the left navigation rail from top to bottom. You can also open this interactive checklist with direct shortcuts at any time by tapping **View step-by-step guide** on the **Home** screen.

### Step 1 · Home (Permissions & Display Profile)
1. Open **Emu Setup** (lands on **Home** by default).
2. Tap **Grant file access** to allow `MANAGE_EXTERNAL_STORAGE` (needed to create `Emulation/` outside `Android/data`).
3. Tap **Grant install permission** to allow `REQUEST_INSTALL_PACKAGES` (needed for Android's `PackageInstaller` prompts).
   - *Note:* If you decline either permission, the app still runs cleanly in **limited mode** so you can browse the catalog and guides.
4. Under **Step 2 · Handheld type and displays**, check the detected device profile and confirm whether your handheld has **2 physical screens** or **1 screen** (or leave **Detect automatically**).

### Step 2 · Folders (Choose Storage & Build Emulation Tree)
1. Go to the **Folders** tab.
2. Select **Internal** storage or your **microSD** card.
3. Tap **Create emulation folders** to generate the complete `Emulation/` directory hierarchy safely (existing user files are never deleted or overwritten).
4. *(Optional)* Tap **Stage configuration files** to preview validated templates or inspect/restore previous config backups under `Emulation/backups/`.

### Step 3 · Emulators (Download & Install)
1. Go to the **Emulators** tab.
2. Use the search bar, status filters (*All*, *Installed*, *Update available*), or the **Grid / List** view toggle to browse emulators matching your device profile.
   - Toggle **Azahar Google Play** if you prefer the Play Store package variant (`io.github.lime3ds.android`).
   - Toggle **Optional** to include optional entries such as WatermelonDS.
3. Tap **Download** (or **Download update**) on each emulator you want.
4. Once downloaded and verified, tap **Install APK** and confirm Android's system installation dialog.
   - After installation succeeds, the button cleanly turns into **Reinstall / Repair** (only shown if a cached APK exists) and **Download** hides until a newer release is available.
   - Use **Check update** at any time to query the latest upstream release.

### Step 4 · Controllers (Verify Gamepads)
1. Go to the **Controllers** tab.
2. Confirm your built-in handheld controls (or any connected Bluetooth/USB gamepad) appear in the list.
3. If you connect two controllers, tap **Set as P1** on the controller you want as Player 1.
4. Tap **Scan controllers again** if you paired a gamepad after opening the app.

### Step 5 · Configure (Apply Tiered Settings & Bindings)
1. Go to the **Configure** tab and tap **Apply configurations now**.
2. Review the summary card for each emulator:
   - **Configured automatically (`AUTO`):** Already written and verified in shared storage.
   - **Config ready to import (`ASSISTED`):** Follow the numbered on-screen steps and tap **Open** to import the staged file inside the emulator.
   - **Manual configuration required (`MANUAL`):** Tap **Copy** next to each exact path/value, tap **Open**, and paste it inside the emulator's settings.
3. Check the **External display** note on each card for dual-screen layout guidance.

**Turnip drivers (optional).** If you already have a ZIP in `Emulation/drivers/`, check that it supports your Adreno GPU. In emulators with a custom driver option, import it without extracting it. If the game runs worse, switch back to your previous driver. To follow several creators and keep their ZIPs separate, you can use [Driver Driver](https://github.com/chosen-man/driver-driver).

### Step 6 · BIOS / Keys (Verify Before Playing)
1. Copy your legally obtained ROMs into `Emulation/roms/<system>/` and your own BIOS/firmware/key files into the folders shown by the app (`Emulation/bios/<system>/`, `Emulation/switch/keys/`, etc.).
2. Go to the **BIOS / Keys** tab and tap **Check my files**.
3. Filter by system (`PSX`, `PS2`, `NDS`, `GBA`, `Switch`, `Wii U`, `3DS`) to verify every required file is marked **Valid** (or **Valid alternative version**).
4. Use **Copy path** on any missing item to see the exact destination folder. Files stored privately inside an emulator are explicitly labeled **Not verifiable from outside the app**.

### Step 7 · Saves (Back Up & Restore Game Saves)
1. Go to the **Saves** tab.
2. Under **Step 1**, confirm or select your storage root (**Internal** or **microSD**).
3. Tap **Scan my saves** to detect save files per emulator (or **Create save folders** to initialize organized folders).
4. Choose your backup scope and destination:
   - **All saves at once:** Tap **Back up all locally**, **Upload all to Google Drive**, or **Share all**.
   - **Single emulator:** Tap **Save locally**, **Upload to Google Drive**, or **Share** on that emulator's card.
   - *How Google Drive works:* Tapping **Upload to Google Drive** opens Android's native system picker using your existing Google Drive account — pick any folder in Drive and tap **Save** (no Google Cloud Console setup needed).
   - *(Optional)* Choose an **Extra local backup folder** if you want a second automatic local copy.
5. To restore saves later, tap **Restore from ZIP (Drive / Local)** or tap **Restore** on any saved local backup. Emu Setup verifies SHA-256 integrity and automatically saves a safety backup in `Emulation/backups/saves/` before overwriting anything.

### Step 8 · Settings (Language, Updates & Developer Tools)
Tap the **gear icon** in the top-right corner at any time:
- **Application → Language:** Switch instantly between **Español** and **English**.
- **Developer → Logs / Diagnostics F0:** View or export sanitized operation logs (with tokens, serials, and microSD UUIDs redacted) and run hardware/storage diagnostics.
- **About → Version:** View the installed version, toggle the **Beta option** for GitHub pre-releases, and tap **Check for updates** to self-update directly via GitHub Releases.

---

## Android 13+ Privacy & Platform Boundaries

- **No access to `/sdcard/Android/data/<other-app>` or `/data/data`:** Android 13 blocks standard apps from reading or writing other apps' private folders even with `MANAGE_EXTERNAL_STORAGE` or SAF. Emu Setup respects this strictly and never tries to bypass it.
- **No telemetry & zero key leakage:** Nothing is sent to third-party analytics; key files are never logged or printed.
- **Uninstall warnings:** Because Android erases private data when uninstalling an app, Emu Setup always warns you explicitly and requires confirmation before opening the system uninstall prompt.

---

## Resources & Documentation

- [Latest Release (APK & SHA256SUMS.txt)](https://github.com/jvelascor213/emu-setup/releases/latest)
- [Architecture & Decisions (`docs/ARQUITECTURA.md`)](docs/ARQUITECTURA.md)
- [Phase 0 Real Hardware Report — AYN Thor (`docs/FASE_0_INFORME.md`)](docs/FASE_0_INFORME.md)
- [Catalog Schema (`docs/manifest.schema.json`)](docs/manifest.schema.json) & [Example (`docs/manifest.example.json`)](docs/manifest.example.json)
- [Requirements-to-Tests Matrix (`docs/MATRIZ_RF_PRUEBAS.md`)](docs/MATRIZ_RF_PRUEBAS.md)
- [On-Device E2E Checklist (`docs/CHECKLIST_E2E_DISPOSITIVO.md`)](docs/CHECKLIST_E2E_DISPOSITIVO.md)
- [Open Questions (`docs/PREGUNTAS_ABIERTAS.md`)](docs/PREGUNTAS_ABIERTAS.md)

---
---

# 🇪🇸 Emu Setup (Español)

<div align="center">

**Gestor de instalación y configuración de emuladores para consolas portátiles Android 13+ de 1 o 2 pantallas.**

[Descargar último APK](https://github.com/jvelascor213/emu-setup/releases/latest) · [Acerca de](#acerca-de) · [Características](#características) · [Instalación](#instalación) · [Guía paso a paso](#guía-paso-a-paso) · **[Back to English](#emu-setup)**

</div>

---

## Acerca de

**Emu Setup** es una aplicación de configuración y mantenimiento para *handhelds* de emulación con **Android 13+**, diseñada desde cero tanto para consolas de **una sola pantalla** como de **doble pantalla física** (con la **AYN Thor** modelada como un perfil de referencia más junto a perfiles genéricos de 1 y 2 pantallas).

En lugar de buscar manualmente cada fork de emulador en GitHub y Forgejo, crear decenas de carpetas a mano o arriesgarte a romper tus configuraciones, Emu Setup te guía paso a paso usando **únicamente APIs públicas de Android y permisos concedidos en pantalla**:

- **Sin Shizuku, sin ADB (ni local ni inalámbrico) y sin root.**
- **Sin material con derechos de autor:** Emu Setup **nunca** incluye, descarga, aloja ni enlaza BIOS, firmware, keys ni ROMs.
- **Niveles honestos de configuración:** Cada emulador declara exactamente qué permite Android (`AUTO`, `ASISTIDO` o `MANUAL`) con evidencia real en dispositivo — nunca marca como "configurado" algo que Android impide modificar.
- **Interfaz bilingüe:** Soporte completo en **Español** e **English** seleccionable directamente en **Configuración → Aplicación**.

---

## Características

### Detección de consola y catálogo de emuladores

- **Detección de 1 o 2 pantallas físicas:** Inspecciona pantallas integradas mediante `DisplayManager` (sin confundir monitores HDMI/Miracast externos con doble pantalla física) y siempre te permite confirmar o corregir el resultado.
- **Descarga directa multi-proveedor:** Consulta releases públicos en **GitHub Releases**, **Forgejo** (`git.eden-emu.dev`) y **RetroArch Buildbot** con descargas HTTPS reanudables y comprobación de espacio libre en disco.
- **Verificación de integridad y seguridad de APKs:** Valida la estructura del APK, el `packageId` exacto y hashes/certificados cuando aplica; bloquea *downgrades* accidentales y avisa antes de desinstalar paquetes con conflicto de firma o ID compartido (como Cemu oficial vs. Cemu Dual Screen con `info.cemu.cemu`).
- **Vista Cuadrícula y Lista detallada:** Alterna entre tarjetas en cuadrícula de 2 columnas o vista de lista técnica detallada, filtra por *Todos / Instalados / Con actualización*, busca por nombre o sistema y abre cualquier emulador instalado desde la misma tarjeta.

### Árbol de carpetas, plantillas y configuración por niveles

- **Estructura normalizada `Emulation/`:** Crea una estructura idempotente en **Memoria interna** o **tarjeta microSD** (`roms/<sistema>`, `bios/<sistema>`, `saves`, `states`, `switch/{updates,dlc,keys,firmware}`, `wiiu/{updates,dlc}`, `drivers`, `configs/<emulador>`, `backups`, `logs`) sin pisar ni borrar archivos existentes del usuario.
- **Control de microSD:** Recuerda el volumen elegido mediante `StorageManager` y maneja de forma segura la extracción de la tarjeta o un cambio de UUID.
- **Motor de configuración en tres niveles:**
  - **`AUTO`:** Escribe y verifica automáticamente configuraciones en almacenamiento compartido (por ejemplo, `config.ini` de Azahar y archivos `.opt` de RetroArch).
  - **`ASISTIDO`:** Genera los archivos listos para importar en `Emulation/configs/<emulador>/`, muestra pasos numerados y ofrece un botón para abrir el emulador.
  - **`MANUAL`:** Explica el límite privado de Android y muestra los valores y rutas exactas con botones **Copiar** de un toque.
- **Copias de seguridad con marca de tiempo:** Respalda automáticamente cualquier archivo compartido antes de sobrescribirlo y permite restaurarlo verificando su SHA-256.

### Mandos, verificador de BIOS y gestor de Saves

- **Detección hot-plug de mandos:** Detecta el control integrado y mandos Bluetooth/USB vía `InputManager`, permite elegir Jugador 1 / Jugador 2 y genera bindings dinámicos para los emuladores soportados.
- **Verificador de BIOS / Firmware / Keys (solo lectura):** Comprueba tus archivos en almacenamiento compartido contra hashes públicos citados (`libretro-database/dat/System.dat` y documentación oficial) para **PSX, PS2, Nintendo DS, GBA, Switch, Wii U y 3DS**. Nunca muestra, loguea ni sube el contenido de keys, y etiqueta explícitamente las carpetas privadas como *No verificable desde fuera de la app*.
- **Gestor de Saves (Por emulador o Todo):**
  - Escanea tus partidas detectadas por emulador y crea carpetas de saves ordenadas cuando lo necesites.
  - Exporta **por emulador** o **todas las partidas juntas** en archivos ZIP con fecha y verificación SHA-256.
  - Soporta **carpeta local ordenada** (`Emulation/saves_backups/EmuSetup_Saves/` + carpeta local extra opcional), **subida/restauración nativa con Google Drive** mediante el selector de archivos de Android (usando tu cuenta de Google ya abierta, sin configurar Google Cloud Console) y **Compartir de Android**.
  - Crea automáticamente una copia de seguridad en `Emulation/backups/saves/` antes de sobrescribir cualquier partida al restaurar.

### Guía integrada, selector de idioma y autoactualizador

- **Guía interactiva paso a paso:** Disponible desde **Inicio**, con los 8 pasos recomendados y botones de acceso directo a cada sección.
- **Selector de idioma integrado:** Cambia entre **Español** e **English** en cualquier momento desde **Configuración → Aplicación**, sincronizado con el idioma por app de Android 13+.
- **Autoactualización por GitHub Releases:** Comprueba nuevas versiones en **Configuración → About → Versión**, verifica `SHA256SUMS.txt` y certificado coincidente antes de abrir `PackageInstaller`, e incluye una **Opción Beta** opcional para pre-releases.

---

## Emuladores soportados y niveles de configuración

| Emulador | Sistemas | Proveedor | Nivel de config | Notas |
| --- | --- | --- | --- | --- |
| **Azahar** | Nintendo 3DS | GitHub (`azahar-emu/azahar`) | `AUTO` | Vanilla (`org.azahar_emu.azahar`) o Google Play (`io.github.lime3ds.android`) |
| **RetroArch (64-bit)** | PSX, NES, SNES, GB/GBC/GBA, Arcade | Buildbot (`libretro/RetroArch`) | `AUTO` (`.opt`) + `ASISTIDO` (`.cfg`) | Los `.opt` de cores se escriben directo; `retroarch.cfg` queda listo para cargar |
| **Eden** | Nintendo Switch | Forgejo (`eden-emu/eden`) | `ASISTIDO` | Configuraciones y bindings listos para importar |
| **Banana Native** | Nintendo Switch | Forgejo (`Wick3dPhant0m/BananaNative`) | `ASISTIDO` | Config preparada + drivers Turnip en `Emulation/drivers/` |
| **Peanuts Native** | Nintendo Switch | GitHub (`igawa6/peanuts-native`) | `ASISTIDO` | Packs dual-screen preparados en almacenamiento compartido |
| **Cemu (Dual Screen)** | Nintendo Wii U | GitHub (`SapphireRhodonite/Cemu`) | `ASISTIDO` | Comparte `info.cemu.cemu` con Cemu oficial (incluye aviso de conflicto) |
| **melonDS Nightly** | Nintendo DS | GitHub (`rafaelvcaetano/melonDS-android`) | `MANUAL` | Guarda ajustes en carpeta privada; se dan rutas copiables de ROMs/BIOS |
| **NetherSX2** | PlayStation 2 | GitHub (`Trixarian/NetherSX2-patch`) | `MANUAL` | Guarda ajustes en carpeta privada; se da ruta copiable `Emulation/bios/ps2` |
| **WatermelonDS** *(Opcional)* | Nintendo DS | GitHub (`SapphireRhodonite/WatermelonDS`) | `MANUAL` | Oculto hasta activar el filtro *Opcionales* |

---

## Instalación

### Instalación manual (recomendada)

1. Descarga el último archivo `emu-setup-vX.Y.Z.apk` desde [GitHub Releases](https://github.com/jvelascor213/emu-setup/releases/latest).
2. En tu consola Android 13+, habilita **Instalar apps desconocidas** para tu navegador o gestor de archivos si el sistema lo solicita.
3. Abre el APK descargado e instala **Emu Setup**.
4. *(Opcional)* Puedes cambiar el idioma entre **Español** e **English** en cualquier momento desde el icono del **engrane (Configuración)** arriba a la derecha → **Aplicación**.

### Compilación desde código fuente (desarrolladores)

Requisitos: **JDK 17 o 21** y **Android SDK (`platforms;android-34`)**.

```powershell
# Ejecutar pruebas unitarias JVM y compilar APKs debug + androidTest
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest

# Verificar estructura Emulation/ generada (solo lectura en PC)
.\tools\verify_emulation_tree.ps1 -EmulationRoot "D:\Emulation"
```

---

## Guía paso a paso

Sigue el menú lateral izquierdo de arriba hacia abajo. También puedes abrir esta guía interactiva con accesos directos en cualquier momento tocando **Ver guía paso a paso** en la pantalla **Inicio**.

### Paso 1 · Inicio (Permisos y perfil de pantalla)
1. Abre **Emu Setup** (inicia directamente en **Inicio**).
2. Toca **Activar permiso de archivos** (`MANAGE_EXTERNAL_STORAGE`) para permitir crear la estructura `Emulation/` fuera de `Android/data`.
3. Toca **Activar permiso para instalar** (`REQUEST_INSTALL_PACKAGES`) para instalar los APKs de emuladores mediante el diálogo del sistema.
   - *Nota:* Si deniegas algún permiso, la app sigue funcionando en **modo limitado** sin errores para consultar la guía e instrucciones.
4. En **Paso 2 · Tipo de consola y pantallas**, revisa el perfil detectado y confirma si tu consola tiene **2 pantallas físicas** o **1 sola pantalla** (o deja **Detectar automáticamente**).

### Paso 2 · Carpetas (Elegir memoria y crear estructura)
1. Ve a la pestaña **Carpetas**.
2. Selecciona **Interno** o tu tarjeta **microSD**.
3. Pulsa **Crear carpetas de emulación** para generar la estructura `Emulation/` completa de forma segura (nunca borra ni sobrescribe archivos tuyos).
4. *(Opcional)* Pulsa **Preparar archivos de configuración** o consulta y restaura copias de seguridad previas en `Emulation/backups/`.

### Paso 3 · Emuladores (Descargar e instalar)
1. Ve a la pestaña **Emuladores**.
2. Usa el buscador, los filtros (*Todos*, *Instalados*, *Con actualización*) o el selector **Cuadrícula / Lista** para explorar los emuladores disponibles para tu perfil.
   - Activa **Azahar Google Play** si prefieres la variante de Play Store (`io.github.lime3ds.android`).
   - Activa **Opcionales** para mostrar emuladores opcionales como WatermelonDS.
3. Toca **Descargar** (o **Descargar actualización**) en los emuladores que necesites.
4. Una vez descargado y verificado el APK, toca **Instalar APK** y confirma en pantalla.
   - Tras completar la instalación, el botón cambia a **Reinstalar / Reparar** y **Descargar** se oculta hasta que salga una versión más reciente.
   - Usa **Buscar actualización** en cualquier tarjeta para comprobar si hay un release nuevo.

### Paso 4 · Mandos (Comprobar controles)
1. Ve a la pestaña **Mandos**.
2. Verifica que tu control integrado o mando Bluetooth/USB aparezca conectado.
3. Si conectas 2 mandos, pulsa **Usar como P1** en el que prefieras como Jugador 1.
4. Usa **Buscar controles de nuevo** si conectaste un mando después de abrir la app.

### Paso 5 · Configurar (Aplicar ajustes y controles)
1. Ve a la pestaña **Configurar** y pulsa **Aplicar configuraciones ahora**.
2. Revisa la tarjeta resumen de cada emulador:
   - **Configurado automáticamente (`AUTO`):** Ya escrito y verificado en almacenamiento compartido.
   - **Config lista para importar (`ASISTIDO`):** Sigue los pasos numerados en pantalla y pulsa **Abrir** para cargar el archivo desde el emulador.
   - **Requiere configuración manual (`MANUAL`):** Usa el botón **Copiar** junto a cada ruta/valor, pulsa **Abrir** y pégalo en los ajustes del emulador.
3. Revisa la nota de **Pantalla externa** en cada tarjeta para los ajustes de doble pantalla.

**Drivers Turnip (opcional).** Si ya tienes un ZIP en `Emulation/drivers/`, comprueba que sea compatible con tu GPU Adreno. En los emuladores que lo permitan, impórtalo sin descomprimirlo. Si el juego va peor, vuelve al driver anterior. Para seguir a varios autores y guardar los ZIP por separado, puedes usar [Driver Driver](https://github.com/chosen-man/driver-driver).

### Paso 6 · BIOS / Keys (Verificar antes de jugar)
1. Copia tus ROMs legales en `Emulation/roms/<sistema>/` y tus propios archivos de BIOS, firmware o keys en las rutas indicadas (`Emulation/bios/<sistema>/`, `Emulation/switch/keys/`, etc.).
2. Ve a la pestaña **BIOS / Keys** y pulsa **Revisar mis archivos**.
3. Filtra por sistema (`PSX`, `PS2`, `NDS`, `GBA`, `Switch`, `Wii U`, `3DS`) y comprueba que los archivos obligatorios figuren como **Correcto** (o **Versión alternativa válida**).
4. Usa **Copiar ruta** en cualquier archivo faltante para saber exactamente dónde colocarlo. Lo que un emulador guarda en su carpeta privada aparece explícitamente como **No verificable desde fuera de la app**.

### Paso 7 · Saves (Respaldar y restaurar partidas)
1. Ve a la pestaña **Saves**.
2. En el **Paso 1**, confirma o selecciona tu almacenamiento (**Interno** o **microSD**).
3. Pulsa **Buscar mis partidas** para detectar los saves por emulador (o **Crear carpetas de saves** para inicializarlas).
4. Elige el alcance y destino del respaldo:
   - **Todas tus partidas juntas:** Pulsa **Respaldar todo en Local**, **Subir todo a Google Drive** o **Compartir todo**.
   - **Un solo emulador:** Pulsa **Guardar en Local**, **Subir a Google Drive** o **Compartir** dentro de la tarjeta de ese emulador.
   - *Cómo funciona Google Drive:* Al pulsar **Subir a Google Drive** se abre el selector nativo de Android usando tu cuenta de Drive ya iniciada; elige la carpeta y pulsa **Guardar** (sin Google Cloud Console).
   - *(Opcional)* Elige una **Carpeta local extra** si quieres conservar una segunda copia local automática.
5. Para recuperar partidas después, pulsa **Restaurar desde ZIP (Drive / Local)** o **Restaurar** en cualquier respaldo local guardado. Emu Setup verifica la integridad SHA-256 y crea una copia de seguridad automática en `Emulation/backups/saves/` antes de sobrescribir nada.

### Paso 8 · Configuración (Idioma, actualizaciones y soporte)
Toca el **icono del engrane** arriba a la derecha en cualquier momento:
- **Aplicación → Idioma:** Cambia al instante entre **Español** y **English**.
- **Developer → Registro / Diagnóstico F0:** Consulta o exporta registros sanitizados (sin tokens, seriales ni UUIDs de microSD) y ejecuta pruebas de diagnóstico.
- **About → Versión:** Consulta la versión instalada, activa la **Opción Beta** para pre-releases de GitHub y pulsa **Comprobar actualización** para actualizar Emu Setup desde GitHub Releases.

---

## Límites de Android 13+ y privacidad

- **Sin acceso a `/sdcard/Android/data/<otra-app>` ni a `/data/data`:** Android 13 bloquea la lectura y escritura de carpetas privadas de otras apps incluso con `MANAGE_EXTERNAL_STORAGE` o SAF. Emu Setup respeta este límite estrictamente y nunca intenta evadirlo.
- **Sin telemetría ni fuga de keys:** No se envía telemetría externa; los archivos de keys nunca se muestran ni se registran en logs.
- **Advertencia antes de desinstalar:** Como desinstalar una app borra sus datos privados sin posibilidad de respaldo desde fuera, Emu Setup siempre advierte explícitamente y exige confirmación antes de abrir el diálogo del sistema.

---

## Recursos y documentación

- [Último Release (APK y SHA256SUMS.txt)](https://github.com/jvelascor213/emu-setup/releases/latest)
- [Arquitectura y decisiones (`docs/ARQUITECTURA.md`)](docs/ARQUITECTURA.md)
- [Informe de Fase 0 — evidencia real AYN Thor (`docs/FASE_0_INFORME.md`)](docs/FASE_0_INFORME.md)
- [Esquema JSON del catálogo (`docs/manifest.schema.json`)](docs/manifest.schema.json) y [ejemplo (`docs/manifest.example.json`)](docs/manifest.example.json)
- [Matriz de trazabilidad RF → Pruebas (`docs/MATRIZ_RF_PRUEBAS.md`)](docs/MATRIZ_RF_PRUEBAS.md)
- [Checklist E2E en dispositivo real (`docs/CHECKLIST_E2E_DISPOSITIVO.md`)](docs/CHECKLIST_E2E_DISPOSITIVO.md)
- [Preguntas abiertas (`docs/PREGUNTAS_ABIERTAS.md`)](docs/PREGUNTAS_ABIERTAS.md)
