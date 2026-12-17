# Preguntas Abiertas e Hipótesis a Validar — Cierre de FASE 0

> Regla aplicada: ningún dato no verificado (URLs, hashes, fingerprints, claves de config, IDs de mando ni comportamientos de Android/emuladores) ha sido inventado. Todo lo pendiente queda registrado aquí.

## A. Hipótesis de Android 13+ a confirmar empíricamente en la AYN Thor (con el APK de Fase 0)

- **HV-01 (Acceso a `Android/data` con `MANAGE_EXTERNAL_STORAGE` y SAF) — CAPTURADO EN THOR:**
  - **SAF (`ACTION_OPEN_DOCUMENT_TREE`):** bloqueado por el sistema (`CANCELLED_OR_BLOCKED_BY_SYSTEM` tanto en `primary:Android/data` como en `primary:Android/data/io.github.lime3ds.android`).
  - **`MANAGE_EXTERNAL_STORAGE` (directo `File` API) en la ROM de AYN Thor (Android 13, patch `2024-01-01`):** **SÍ permitió** `canRead=true`, `canWrite=true`, `listFiles` y creación/borrado de archivo de prueba en los 7 emuladores con carpeta en `Android/data/.../files` (`azahar`, `banana`, `eden`, `nethersx2`, `peanuts`, `retroarch`, `cemu`), mientras `me.magnum.melonds.nightly/files` devolvió `ENOENT` (usa `/data/data`).
  - **Impacto:** esto es una relajación específica del firmware de AYN; en Android 13+ estricto (AOSP/Pixel/Samsung/AVD) sigue bloqueado. Ver nueva `PA-10`.
- **HV-02 (`PackageInstaller` con confirmación por APK) — VALIDADO EN THOR:** ejecutados los 5 escenarios con éxito: `INSTALL_V1_SIG_A` (`STATUS_SUCCESS`), `UPDATE_V2_SAME_SIG_A` (`STATUS_SUCCESS`), `CONFLICT_V2_DIFF_SIG_B` (`STATUS_FAILURE_CONFLICT` — `INSTALL_FAILED_UPDATE_INCOMPATIBLE`), `UNINSTALL_DUMMY` (`STATUS_SUCCESS` — `DELETE_SUCCEEDED`) y cancelación de usuario (`STATUS_FAILURE_ABORTED`).
- **HV-03 (Señales de pantalla física dual en la Thor) — VALIDADO:**
  - `Build`: `manufacturer="AYN"`, `brand="qti"`, `model="AYN Thor"`, `device="kalama"`, `hardware="qcom"`, `sdkInt=33`.
  - Display #0: `"Pantalla integrada"` (`1080x1920@120Hz`, `dpi=369`, `flags=131 [FLAG_SUPPORTS_PROTECTED_BUFFERS, FLAG_SECURE]`, `inPresentationCategory=false`, `DeviceProductInfo={pnp="QCM", productId="1", connectionToSinkType=UNKNOWN}`).
  - Display #4: `"Screen-2"` (`1080x1240@120Hz`, `dpi=369`, `flags=139 [+FLAG_PRESENTATION]`, `inPresentationCategory=true`, **mismo** `DeviceProductInfo={pnp="QCM", productId="1", connectionToSinkType=UNKNOWN}`).
  - Heurística recalibrada genéricamente (y cubierta con fixture real en `DisplayHeuristicTest`).
- **HV-04 (Mando integrado "Odin Controller" en la Thor) — VALIDADO:**
  - Un solo `InputDevice` gamepad (`id=10`, `name="Odin Controller"`, `vendorId=8224 (0x2020)`, `productId=273 (0x0111)`, `descriptor="8e1073ea5832500672194344d81498833991c43c"`, `isExternal=true`, `vibratorCount=0`).
  - Coincide 100% con `<uuid>` en `cemu/controller0.xml` y con `guid:00000000000001110000000000002020` en `eden/config.ini`.
  - Ejes confirmados: `AXIS_X (0)`, `AXIS_Y (1)`, `AXIS_Z (11)`, `AXIS_RZ (14)`, `AXIS_HAT_X (15)`, `AXIS_HAT_Y (16)`, `AXIS_GAS (22, R2)`, `AXIS_BRAKE (23, L2)`. D-pad y L2/R2 emiten tanto `KEYCODE_*` como ejes analógicos/hat.

## B. Estado de `config_tier` por emulador (tras Capturas #1 y #2 en AYN Thor)

- **HV-05 a HV-12 — EVALUADOS EN THOR (excepto WatermelonDS, no instalada):**
  - **Azahar (`2127.1.1-googleplay`)**: confirmado **`AUTO`** (`/sdcard/Azahar/config/config.ini` + `gpu_drivers/`).
  - **RetroArch (`1.22.1_GIT`)**: confirmado **`AUTO` (`.opt` en `/sdcard/RetroArch/config/`) + `ASISTIDO` (`retroarch.cfg` vía Cargar configuración)**.
  - **Eden (`768c84e`), Cemu Dual Screen (`0.5.2`), Peanuts (`0.2.2.1`), Banana (`0.3.54`)**: confirmados **`ASISTIDO`** (drivers Turnip desde `Emulation/drivers/` + rutas ROMs en compartido; datos internos en `Android/data`). *Sub-pregunta abierta*: confirmar si Eden/Cemu tienen importación directa de `config.ini`/`settings.xml` en su UI cuando `Android/data` está bloqueado en otros Android 13+.
  - **melonDS Nightly (`Beta 1.10.0`) y NetherSX2 (`v2.2n-4248`)**: confirmados **`MANUAL`** (rutas ROMs/BIOS configurables en compartido/microSD; preferencias en privado).
  - **WatermelonDS (`me.magnum.melonds`)**: **no probada en hardware** (no instalada en la Thor); queda como `MANUAL` (`PENDING_VALIDATION`).

## C. Preguntas Abiertas descubiertas al auditar los archivos de referencia (`ayn-thor-setup`)

- **PA-01 (Fingerprints SHA-256 de certificados y hashes de APKs/drivers) — PARCIALMENTE RESUELTO:** Los 8 `signingCertSha256` reales de la Thor ya fueron capturados (incluidos en `manifest.example.json`); nota: en la Thor está instalada `azahar 2127.1.1-googleplay` (no `vanilla`), `eden 768c84e`, `peanuts 0.2.2.1` y `retroarch 1.22.1_GIT`. Faltan los SHA-256 de los archivos APK/ZIP fijados (y el cert de `azahar vanilla` y `watermelonds`) al fijar las versiones en Fase 1.
- **PA-02 (Clave pública/privada Ed25519 para firmar el manifiesto en Fase 1)**: ¿Dónde se alojará el manifiesto remoto (p. ej. GitHub Releases / repo propio de Emu Setup) y prefieres generar un par de claves Ed25519 de desarrollo en Fase 1 y rotar la privada al publicar en GitHub?
- **PA-03 (Inconsistencia de dueño en Banana Native) — RESUELTO:** unificado por decisión del usuario en `https://git.eden-emu.dev/Wick3dPhant0m/BananaNative/releases` (`repo = "Wick3dPhant0m/BananaNative"`, `api_url = "https://git.eden-emu.dev/api/v1/repos/Wick3dPhant0m/BananaNative/releases?limit=10"`).
- **PA-04 (Variantes para single screen) — RESUELTO PARA FASE 1:** conservadas como `NO_SEPARATE_VARIANT` sin inventar alternativas para `cemu`, `melonds`, `peanuts`, `banana` y `watermelonds`.
- **PA-05 (Noveno core de RetroArch sin `.opt`)**: `apps.json` lista 9 cores en `retroarch_cores` (incluyendo `snes9x_libretro_android.so`), pero `configs/retroarch/config/` solo contiene 8 archivos `.opt` (no existe `Snes9x/Snes9x.opt`). ¿Es intencional dejar Snes9x con valores por defecto del core?
- **PA-06 (Mapeos atípicos en `configs/azahar/config/config.ini`) — RESUELTO POR CAPTURA:** Confirmado con `liveInputSamples`: en el Odin Controller, `R2` emite `AXIS_GAS (22)` y el stick derecho vertical emite `AXIS_RZ (14)`. El `config.ini` clonado del prototipo había guardado erróneamente `code:22` y `code:14` en lugar de `axis:22,threshold:0.5,direction:1` y `axis:14,threshold:0.5,direction:-1/+1`. En Fase 2/4 corregiremos la plantilla de Azahar (y lo documentaremos en el golden test).
- **PA-07 (`retroarch.cfg` línea 57 `bundle_assets_src_path`)**: Contiene una ruta de instalación única por dispositivo (`/data/app/~~.../base.apk`). En Fase 2 debemos excluirla o dejarla gestionada por RetroArch al generar la plantilla para no romper instalaciones en otros dispositivos.
- **PA-08 (Tag móvil `nightly-release` de melonDS)**: `rafaelvcaetano/melonDS-android` publica sobrescribiendo el tag `nightly-release`, lo que invalida un SHA-256 fijo cada noche si se descarga de ese tag móvil. En Fase 1 debemos decidir si: (a) verificar únicamente `signing_cert_sha256` cuando una entrada se marque explícitamente como canal rolling nightly (con aviso al usuario), o (b) fijar un release versionado inmutable.
- **PA-09 (Carpeta `Emulation/configs/` vs carpetas nativas compartidas)**: Para Azahar (`/sdcard/Azahar`) y RetroArch (`/sdcard/RetroArch/config`), ¿escribimos directamente en las rutas nativas que ya esperan por defecto (`/sdcard/Azahar` y `/sdcard/RetroArch/config`), o también espejo en `Emulation/configs/<emulador>/`? Se decidirá en cuanto la Matriz de Capacidades de Fase 0 confirme qué rutas acepta cada emulador.
- **PA-10 (Política ante OEMs que relajan `Android/data` con `MANAGE_EXTERNAL_STORAGE`) — RESUELTO:** elegida **Opción A** (estrictamente portátil en almacenamiento compartido; `AUTO`/`ASISTIDO`/`MANUAL` idéntico en todo Android 13+, sin depender de relajaciones OEM).
- **PA-11 (Hashes SHA-256 fijados de APKs/drivers en el manifiesto):** `ApkVerificationPolicy` exige obligatoriamente `expected_sha256` y `signing_cert_sha256` antes de instalar (RF-04). Actualmente los 8 `signing_cert_sha256` reales ya están fijados, mientras que los `expected_sha256` de cada archivo APK/ZIP están en `null` (por regla de no inventar hashes) y se completarán al publicar la primera versión oficial firmada del manifiesto descargando y verificando los binarios reales.
- **PA-12 (Repositorio GitHub privado vs público para manifiesto remoto y autoactualización):** un repositorio **privado** sirve perfecto para alojar el código fuente y desarrollo; sin embargo, cuando en Fase 6 activemos la descarga del manifiesto remoto firmado y los GitHub Releases para autoactualización sin credenciales dentro de la app, esos assets deberán publicarse en un release público (o repositorio separado público solo para releases/manifiesto).
