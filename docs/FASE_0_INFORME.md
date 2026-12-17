# Informe Final de FASE 0 — Viabilidad (Sin Shizuku, Sin ADB, Sin Root)

> **Estado de FASE 0:** **COMPLETADA con evidencia real capturada en la AYN Thor física** (2 volcados JSON exportados desde la app de Fase 0: `2026-12-17T01:27:56Z` y `2026-12-17T01:54:18Z`) y **20/20 pruebas unitarias pasando en JVM**. **Detenido en espera de tu aprobación explícita para iniciar la FASE 1.**

---

## 1. Artefactos compilados y verificación local

| Artefacto | Ruta | Tamaño | SHA-256 |
|---|---|---|---|
| **APK principal Fase 0 (rev. 2)** | `app/build/outputs/apk/debug/app-debug.apk` | 56.25 MB (debug, incluye 3 APKs embebidos) | `5eba2d8d2cc4a5f9e50e408cb36f9cc0b3d6dd9fe6732d766090403143911024` |
| Dummy v1 (firma A) | `app/src/main/assets/probe/probe-dummy-v1.apk` | 2.03 MB | `8d761702b294ebe51c42ba7095919f4b58ea5dc2fcff77a88291845fc4a79e1d` |
| Dummy v2 (misma firma A) | `app/src/main/assets/probe/probe-dummy-v2-same-sig.apk` | 2.03 MB | `635f6a4e1e8ea390fceaa845d4d8226f30fca377dd1eb4665d6f75c323fb4700` |
| Dummy v2 (firma distinta B) | `app/src/main/assets/probe/probe-dummy-v2-diff-sig.apk` | 2.03 MB | `89b16c84c003ee16c48de81ccb51ae164ed84dc94b0d75f9e49331fb9d566fa8` |

### Pruebas unitarias (`./gradlew :app:testDebugUnitTest`)
**20 ejecutadas, 20 exitosas, 0 fallos, 0 errores, 0 omitidas:**
- `DisplayHeuristicTest` (9/9) — incluye el fixture real de la AYN Thor y rechazo de monitores HDMI/Miracast/EDID distinto.
- `CapabilityTierDerivationTest` (4/4) — derivación estricta de `PENDING_VALIDATION`, `AUTO`, `ASISTIDO`, `MANUAL`.
- `PackageConflictDetectionTest` (4/4) — instalación limpia, actualización misma firma, firma distinta y conflicto `info.cemu.cemu`.
- `ReportSanitizerTest` (2/2) — redacción de tokens, seriales, `device_name`, rutas de usuario y UUID de microSD.
- `Phase0ReportSerializationTest` (1/1) — ida y vuelta JSON verificando redacción en `uuid` y `mediaStoreVolumeName`.

---

## 2. Qué funcionó y qué no (evidencia real en AYN Thor, Android 13, SDK 33)

### (a) Acceso a `/sdcard/Android/data` y almacenamiento compartido
- **SAF (`ACTION_OPEN_DOCUMENT_TREE`):** **BLOQUEADO** por el sistema (`CANCELLED_OR_BLOCKED_BY_SYSTEM`) tanto en `primary:Android/data` como en `primary:Android/data/io.github.lime3ds.android`. Confirma el límite de Android 13 sobre SAF.
- **Almacenamiento compartido fuera de `Android/data` (`MANAGE_EXTERNAL_STORAGE`):** **FUNCIONÓ** lectura y escritura tanto en almacenamiento interno (`/storage/emulated/0/Emulation/_phase0_probe`) como en la microSD (`/storage/[REDACTED_SD_UUID]/Emulation/_phase0_probe`).
- **Hallazgo específico del firmware de AYN Thor (`MANAGE_EXTERNAL_STORAGE` directo vía `File` API):** en esta ROM Android 13 de AYN (patch `2024-01-01`), las `File` APIs estándar **sí pudieron** listar y escribir en `/storage/emulated/0/Android/data/<pkg>/files` para los 7 emuladores que crean esa carpeta (`azahar`, `banana`, `eden`, `nethersx2`, `peanuts`, `retroarch`, `cemu`). `me.magnum.melonds.nightly/files` devolvió `ENOENT` (no existe; usa `/data/data`).
  - **Consecuencia de diseño:** como Emu Setup es genérico para **cualquier Android 13+** (donde AOSP/Pixel/Samsung/AVD bloquean `Android/data` incluso con `MANAGE_EXTERNAL_STORAGE`), la arquitectura **no** asume escritura en `Android/data` y clasifica por defecto esos emuladores como `ASISTIDO` o `MANUAL`. Queda abierta `PA-10` para que decidas si mantenerlo estrictamente en almacenamiento compartido o habilitar degradación progresiva cuando el SO lo permita.

### (b) `PackageInstaller` (flujo completo verificado en hardware real)
Tras corregir el bug inicial (`assets.openFd()` sobre `.apk` comprimido → reemplazado por streaming `assets.open()` a staging temporal en `cacheDir`), los 5 escenarios funcionaron exactamente según lo esperado:

| Operación | Resultado real en AYN Thor | Código / Mensaje del sistema |
|---|---|---|
| `INSTALL_V1_SIG_A` | **Éxito** (`STATUS_SUCCESS`, code 0) | `INSTALL_SUCCEEDED: Session installed` |
| `UPDATE_V2_SAME_SIG_A` | **Éxito** (`STATUS_SUCCESS`, code 0) | `INSTALL_SUCCEEDED: Session installed` |
| `CONFLICT_V2_DIFF_SIG_B` (sobre v2 firma A) | **Conflicto detectado** (`STATUS_FAILURE_CONFLICT`, code 5) | `INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package com.emusetup.probedummy signatures do not match newer version; ignoring!` |
| `UNINSTALL_DUMMY` (tras diálogo de pérdida de datos) | **Éxito** (`STATUS_SUCCESS`, code 0) | `DELETE_SUCCEEDED: DELETE_SUCCEEDED` |
| Cancelación por usuario (`CONFLICT_V2_DIFF_SIG_B` tras desinstalar) | **Abortado limpiamente** (`STATUS_FAILURE_ABORTED`, code 3) | `INSTALL_FAILED_ABORTED: User rejected permissions` |

### (c) Señales de pantalla (`DisplayManager`, `Build.*`) y mandos (`InputDevice`)
- **`Build.*` capturado:** `manufacturer="AYN"`, `brand="qti"`, `model="AYN Thor"`, `device="kalama"`, `product="kalama"`, `hardware="qcom"`, `board="kalama"`, `androidRelease="13"`, `sdkInt=33`, `securityPatch="2024-01-01"`, `supportedAbis=["arm64-v8a", "armeabi-v7a", "armeabi"]`.
- **Pantallas físicas detectadas:**
  - `displayId=0` `"Pantalla integrada"`: `1080x1920 @ 120.0Hz`, `dpi=369`, `flags=131 [FLAG_SUPPORTS_PROTECTED_BUFFERS, FLAG_SECURE]`, `inPresentationCategory=false`, `DeviceProductInfo={pnp="QCM", productId="1", sink=UNKNOWN}`.
  - `displayId=4` `"Screen-2"`: `1080x1240 @ 120.0Hz`, `dpi=320/369`, `flags=139 [FLAG_SUPPORTS_PROTECTED_BUFFERS, FLAG_SECURE, FLAG_PRESENTATION]`, `inPresentationCategory=true`, `DeviceProductInfo={pnp="QCM", productId="1", sink=UNKNOWN}`.
  - Se verificaron también eventos en caliente `displayHotplugEvents` (`CHANGED` en display 0 y 4) e `inputHotplugEvents` (`fts_ts`, `fts_ts_3`, `ODIN Station Virtual Mouse`).
- **Heurística de detección Dual Screen (RF-02) verificada en vivo:**
  - Sin código específico de AYN, la captura #2 clasificó automáticamente la Thor como **`DUAL_PHYSICAL_LIKELY` (`confidence=MEDIUM`)** porque `Display #4 ('Screen-2')` comparte EDID interno del SoC (`QCM/1`, `sink=UNKNOWN`) con la pantalla principal y posee `FLAG_SECURE + FLAG_SUPPORTS_PROTECTED_BUFFERS`, mientras rechaza monitores HDMI/Miracast/EDID distinto (`SINGLE_WITH_EXTERNAL_DISPLAY` / `AMBIGUOUS_NEEDS_CONFIRMATION`).
  - Al añadir el perfil `ayn_thor` del manifiesto en Fase 1, la confianza sube a **`HIGH`**, manteniendo **siempre** la confirmación/corrección manual del usuario.
- **Mando integrado (`InputDevice`):**
  - Un único gamepad: `id=10`, `name="Odin Controller"`, `vendorId=8224 (0x2020)`, `productId=273 (0x0111)`, `descriptor="8e1073ea5832500672194344d81498833991c43c"`, `isExternal=true`, `vibratorCount=0`.
  - Coincide 100% con `<uuid>` en `cemu/controller0.xml` y con `guid:00000000000001110000000000002020` en `eden/config.ini`.
  - Ejes y botones validados en vivo: Stick izq `AXIS_X(0)`/`AXIS_Y(1)`, stick der `AXIS_Z(11)`/`AXIS_RZ(14)`, D-pad `AXIS_HAT_X(15)`/`AXIS_HAT_Y(16)` + `KEYCODE_DPAD_* (19-22)`, L1/R1 `102/103`, L2/R2 `104/105` + `AXIS_BRAKE(23)`/`AXIS_GAS(22)`. Esto explica y resuelve `PA-06` (en el `config.ini` clonado de Azahar se habían guardado `code:22` y `code:14` en vez de `axis:22` y `axis:14`).

### (d) Volúmenes de almacenamiento (`StorageManager`) y sanitización
- Interno: `/storage/emulated/0` (`234.8 GB` totales, `168.1 GB` libres, `canWriteRoot=true`).
- microSD (`"Thor"`, extraíble): `/storage/[REDACTED_SD_UUID]` (`512.7 GB` totales, `200.2 GB` libres, `canWriteRoot=true`).
- Sanitización confirmada en captura #2: tanto `uuid`, `mediaStoreVolumeName` como `directoryPath` se exportaron redactados como `[REDACTED_SD_UUID]`.

---

## 3. Matriz de Capacidades consolidada y `config_tier` propuesto (con evidencia)

> **Criterio de clasificación:** se aplica estrictamente el límite genérico de Android 13+ (sin asumir acceso a `Android/data` en otros dispositivos). Los 8 certificados `signingCertSha256` reales capturados en la Thor ya están integrados en [`manifest.example.json`](file:///e:/Antigravity/emusetting/docs/manifest.example.json).

| Emulador | Paquete | Versión capturada en Thor | Cert SHA-256 (prefijo) | Evidencia observada (Capturas #1 y #2) | `config_tier` propuesto (Android 13+ genérico) |
|---|---|---|---|---|---|
| **Azahar (3DS)** | `io.github.lime3ds.android` | `2127.1.1-googleplay` (`34557457`) | `14fe5a54d2c1cf16...` | Carpeta compartida observada: `/sdcard/Azahar/config/config.ini` + `gpu_drivers/`; permite carpeta de datos en compartido (`YES`), importar config (`YES`), drivers GPU (`YES`), ROMs configurables (`YES`). | **`AUTO`** *(escribe en `/sdcard/Azahar/config/config.ini` y `gpu_drivers/`; indicar elegir esa carpeta al primer arranque)* |
| **RetroArch 64-bit** | `com.retroarch.aarch64` | `1.22.1_GIT` (`1763226224`) | `d7a5eab30902c9b2...` | `/sdcard/RetroArch` existe en compartido (`.opt` de cores); `retroarch.cfg` vive en `Android/data/com.retroarch.aarch64/files/retroarch.cfg`; soporta cargar config (`YES`) y rutas compartidas/microSD (`YES`). | **`AUTO` (`.opt`) + `ASISTIDO` (`retroarch.cfg`)** *(escribe `.opt` en `/sdcard/RetroArch/config/` y genera `retroarch.cfg` listo en `Emulation/configs/retroarch/` con pasos de *Cargar configuración*)* |
| **Eden (Switch)** | `dev.eden.eden_emulator` | `768c84e` (`31952184`) | `7fca26483b2d1b3d...` | Datos en `Android/data/dev.eden.eden_emulator/files` (`keys`, `nand`, `sdmc`, `config`); permite instalar drivers Turnip desde almacenamiento compartido (`YES`) y carpetas de ROMs configurables (`YES`). Importación directa de `config.ini` quedó `UNKNOWN`. | **`ASISTIDO`** *(deja drivers Turnip en `Emulation/drivers/` y `config.ini` de referencia en `Emulation/configs/eden/` con pasos numerados; keys/firmware en carpeta privada = "no verificable desde fuera de la app")* |
| **Cemu Dual Screen** | `info.cemu.cemu` | `0.5.2` (`52`) | `1df05531a7f863a0...` | Datos en `Android/data/info.cemu.cemu/files` (`mlc01`, `controllerProfiles`, `shaderCache`); permite instalar Custom Drivers desde compartido (`YES`) y rutas de ROMs (`YES`). Comparte `packageId` con Cemu oficial. | **`ASISTIDO`** *(deja Turnip T28 en `Emulation/drivers/`, `settings.xml`/`controller0.xml` y Graphic Packs en `Emulation/configs/cemu/` con pasos guiados; sin afirmar configuración automática de XML si `Android/data` está bloqueado)* |
| **Peanuts Native** | `dev.nxnative.android.peanuts` | `0.2.2.1` (`200201`) | `91e91c79fa67c0e0...` | Datos en `Android/data/dev.nxnative.android.peanuts/files` (`packs`, `saves`, `logs`); permite instalar drivers GPU desde compartido (`YES`) y rutas de ROMs (`YES`). | **`ASISTIDO`** *(deja drivers en `Emulation/drivers/` y packs `.dsmod.zip` en `Emulation/configs/peanuts/packs/` con instrucciones; no escribe `installed.json` falso)* |
| **Banana Native** | `dev.bananative.android` | `0.3.54` (`41`) | `ad232b1c519e8f14...` | Datos en `Android/data/dev.bananative.android/files` (`packs`, `saves`, `logs`); permite instalar drivers GPU desde compartido (`YES`) y rutas de ROMs (`YES`). | **`ASISTIDO`** *(deja drivers en `Emulation/drivers/` + guía de rutas de ROMs/keys/firmware; config gestionada dentro de la app)* |
| **melonDS Nightly** | `me.magnum.melonds.nightly` | `Beta 1.10.0 (dabf96c) GH` (`35`) | `0493bb8749289f03...` | `Android/data/me.magnum.melonds.nightly/files` devolvió `ENOENT` (confirma preferencias en `/data/data`). Acepta rutas de ROMs/BIOS en compartido (`YES`). *(Nota: no usa drivers AdrenoTools Turnip).* | **`MANUAL`** *(muestra rutas copiables `Emulation/roms/nds` y `Emulation/bios/nds` + pasos de layout dual screen)* |
| **NetherSX2 (PS2)** | `xyz.aethersx2.android` | `v2.2n-4248` (`15269`) | `9bf3772a94603282...` | `Android/data/xyz.aethersx2.android/files` contiene `bios`, `memcards`, `sstates`, pero `PCSX2.ini` vive en almacenamiento privado. Acepta rutas de ROMs y BIOS en compartido (`YES`). | **`MANUAL`** *(muestra ruta exacta `Emulation/bios/ps2` y `Emulation/roms/ps2` con botón copiar + nota de *Ajustes → Transferir datos*)* |
| **WatermelonDS** *(opc.)* | `me.magnum.melonds` | *No instalada en la Thor* | *Pendiente* | No instalada en la Thor de referencia (`tested=false`). Declarado honestamente como no probado en hardware. | **`MANUAL` (`PENDING_VALIDATION`)** |

---

## 4. Limitaciones declaradas honestamente en Fase 0
- **Hardware único físico:** las pruebas en dispositivo real se realizaron exclusivamente en la AYN Thor (Android 13, microSD presente). Dispositivos *single screen* y escenarios con monitor HDMI externo o sin microSD quedan cubiertos por fixtures unitarios en Fase 0 y AVD en fases siguientes.
- **`WatermelonDS`:** no estaba instalada en la Thor; su certificado y comportamiento exacto permanecen marcados como pendientes.
- **Importación directa de `config.ini`/`settings.xml` dentro de Eden/Cemu/Peanuts:** en la captura #2 quedaron marcados como `UNKNOWN` (`supportsConfigImportFromSharedStorage`), mientras que la instalación de drivers GPU desde compartido sí quedó confirmada (`YES`). Por prudencia, para esos emuladores nunca declararemos "configurado automáticamente" salvo que se apruebe la Opción B de `PA-10` y la escritura sea verificada.

---

## 5. Criterio de salida hacia FASE 1 (requiere tu aprobación)
Fase 0 cumplió todos sus objetivos `(a)–(e)` con evidencia real y pruebas pasando. Para comenzar **FASE 1** (manifiesto firmado Ed25519, proveedores GitHub/Forgejo/Buildbot, descargador reanudable con verificación SHA-256 + cert, instalador `PackageInstaller`, Room, detección de dispositivo con fixtures), solo necesito:
1. Tu aprobación para iniciar **FASE 1**.
2. Tus preferencias sobre las 3 decisiones abiertas clave en [`PREGUNTAS_ABIERTAS.md`](file:///e:/Antigravity/emusetting/docs/PREGUNTAS_ABIERTAS.md): **`PA-03`** (dueño canónico de Banana Native), **`PA-04`** (variantes single screen) y **`PA-10`** (¿estrictamente almacenamiento compartido o degradación progresiva cuando un OEM permite `File` en `Android/data`?).
