# Documento de Arquitectura — Emu Setup

## 1. Visión y alcance
**Emu Setup** es una aplicación Android (Kotlin + Jetpack Compose, `minSdk 33`, `targetSdk 34`) para consolas portátiles (*handhelds*) Android 13+ (`arm64-v8a`), tanto de una como de dos pantallas físicas. El dispositivo de referencia inicial es la **AYN Thor**, modelada exclusivamente como un perfil declarativo dentro del manifiesto JSON (sin lógica específica hardcodeada en el código).

La app:
- Descarga e instala emuladores desde sus releases públicos verificando SHA-256 y certificado de firma.
- Crea y mantiene la estructura normalizada `Emulation/` en almacenamiento interno o microSD.
- Aplica configuraciones únicamente dentro de los límites públicos de Android 13+ mediante tres niveles (`AUTO`, `ASISTIDO`, `MANUAL`) definidos por el manifiesto con evidencia real.
- Verifica de solo lectura qué BIOS, firmware y keys faltan en la raíz compartida, declarando explícitamente como **"no verificable desde fuera de la app"** todo aquello que viva en carpetas privadas de cada emulador.
- **Nunca** incluye, descarga ni enlaza BIOS, firmware, keys ni ROMs. **Nunca** usa Shizuku, ADB ni root.

---

## 2. Decisiones de arquitectura (con alternativas)

| # | Decisión (elección y razón) |
|---|---|
| D-01 | **`compileSdk = 34`, `targetSdk = 34`, `minSdk = 33`** frente a `targetSdk 35`: cumple el requisito (`34 o 35`) y compila directamente contra la plataforma `android-34` instalada sin introducir cambios de edge-to-edge obligatorios de SDK 35 en Fase 0. |
| D-02 | **Módulo auxiliar `:probe-dummy-app` empaquetado en `assets/probe/`** frente a descargar APKs externos en Fase 0: permite probar `PackageInstaller` (instalación v1, actualización v2 misma firma, conflicto firma distinta y desinstalación) sin red ni dependencias externas. |
| D-03 | **Diferir Hilt, Room y WorkManager a Fase 1** frente a incluirlos en Fase 0: mantiene la app de diagnóstico de Fase 0 mínima, rápida de compilar y auditable; el stack objetivo completo (Kotlin, Compose, Coroutines/Flow, Hilt, WorkManager, Room) se activa en Fase 1. |
| D-04 | **`kotlinx.serialization` JSON** frente a Moshi/Gson: multiplataforma/Kotlin-first, tipado estricto en compilación sin reflexión y soporte nativo para esquemas versionados de manifiesto y reportes. |
| D-05 | **Tink `Ed25519Verify` (RFC 8032) sobre firma separada `.sig` de los bytes UTF-8 de `manifest.json`** frente a firma embebida/RSA-PSS: puro Java sin dependencias nativas ni diferencias entre OEMs, evita deriva de canonicalización JSON y permite auditar `manifest.json` en texto plano. |
| D-06 | **Serializadores dedicados por formato (INI/Qt-INI, XML, RetroArch CFG/OPT, JSON)** frente a sustitución de texto por regex: evita corrupción de escapes (ej. secciones `[Data%20Storage]` de Eden o comillas de RetroArch) y permite pruebas *golden file* y validación de esquema. |
| D-07 | **Permiso `QUERY_ALL_PACKAGES` + `<queries>` explícitos** frente a solo `<queries>` estático: al distribuirse fuera de Google Play (GitHub Releases), permite detectar nuevos emuladores añadidos por el manifiesto remoto sin recompilar la app. |
| D-08 | **Distribución propia por GitHub Releases + `PackageInstaller`** frente a Play Store o F-Droid: requisito cerrado del producto y compatible con `MANAGE_EXTERNAL_STORAGE` y `REQUEST_INSTALL_PACKAGES` sin restricciones de Play. |
| D-09 | **Política estricta de almacenamiento compartido (PA-10 Opción A)** frente a degradación progresiva a `Android/data` en OEMs permisivos: garantiza comportamiento idéntico y reproducible en cualquier Android 13+ sin depender de relajaciones del firmware de AYN. |
| D-10 | **Separar `ControllerProfileAnalyzer` y `EmulatorBindingGenerators` puros en JVM del listener `ControllerManager` (`InputManager.InputDeviceListener`)** frente a acoplar el mapeo a `InputDevice` de Android: permite probar 1/2 mandos, hot-plug y ejes reales (`AXIS_Z/RZ` vs `AXIS_RX/RY`, `AXIS_BRAKE/GAS` vs `LTRIGGER/RTRIGGER` y fallback digital) en tests unitarios rápidos y corregir `PA-06` en Azahar sin depender de hardware. |
| D-11 | **Validación sintáctica en streaming (sin retener ni emitir valores) para `prod.keys`/`title.keys`/`keys.txt`/`aes_keys.txt` + catálogo citado de `libretro-database/dat/System.dat` para BIOS binarias** frente a hashear archivos de keys o leerlos a strings completos: cumple RF-11 sin hashes propietarios inventados y garantiza cero fuga de claves a UI, logs o excepciones. |
| D-12 | **Autoactualización vía GitHub Releases exigiendo `.sha256`/`SHA256SUMS.txt` + coincidencia exacta con el certificado de firma instalado de la propia app + margen de espacio libre de 16 MB** frente a descargar `latest.apk` sin comprobación: evita ataques *supply-chain*, bloquea instalaciones incompatibles sin aviso (RF-14) y previene estado corrupto por disco lleno. |
| D-13 | **Eliminar el manifiesto remoto firmado Ed25519 (Tink) y desbloquear descargas directas desde el catálogo embebido (`requirePinnedHashes = false`)** por decisión explícita del usuario: evita tener que alojar/firmar manifiestos externos o fijar hashes manualmente para descargar emuladores, manteniendo validación de HTTPS, archivo APK válido, `packageId` esperado y certificado de firma cuando existe fingerprint conocido. |
| D-14 | **Gestor de Saves con 3 destinos (`Carpeta local aparte ordenada`, `Google Drive vía SAF usando la sesión ya abierta del dispositivo` y `Compartir Android`)** frente a exigir Google Cloud Console OAuth: permite que cualquier usuario exporte e importe partidas (por juego, emulador o todos) hacia su Google Drive sin configurar proyectos ni credenciales en la nube, garantizando integridad SHA-256, protección contra Zip Slip/`Android/data` y respaldo previo automático antes de sobrescribir. |

---

## 3. Límites de Android 13+ que gobiernan el diseño

1. **Aislamiento de almacenamiento privado**: ni `MANAGE_EXTERNAL_STORAGE` ni SAF (`ACTION_OPEN_DOCUMENT_TREE`) permiten leer o escribir `/sdcard/Android/data/<otro paquete>` ni `/data/data/<otro paquete>` (sujeto a verificación empírica en Fase 0). Consecuencia: ninguna operación intenta escribir ahí; el nivel `config_tier` separa lo alcanzable (`AUTO`), lo importable por el usuario (`ASISTIDO`) y lo puramente manual (`MANUAL`).
2. **Instalación interactiva**: `PackageInstaller` exige confirmación del usuario por cada APK y falla ante conflicto de firma o `packageId` compartido (`info.cemu.cemu`).
3. **Desinstalación destructiva**: desinstalar una app borra sus datos privados sin posibilidad de respaldo desde Emu Setup; siempre se bloquea detrás de un diálogo de advertencia explícito.
4. **Raíz normalizada fuera de `Android/data`**: requiere `MANAGE_EXTERNAL_STORAGE`; si se deniega, la app sigue operando en modo limitado (consulta, diagnósticos, instrucciones y descargas dentro de su almacenamiento permitido).
5. **Verificador de BIOS de solo lectura**: solo inspecciona la raíz `Emulation/` elegida; archivos importados dentro de carpetas privadas de emuladores (ej. `prod.keys`/firmware instalados en Eden) se muestran explícitamente como **"no verificable desde fuera de la app"**.

---

## 4. Arquitectura lógica por capas

```mermaid
flowchart TD
    UI["Capa UI (Jetpack Compose · D-pad / Dual Screen)"] --> VM["ViewModels & StateFlow"]
    VM --> ORCH["Orquestador de Flujo (Reanudable · WorkManager en F1+)"]
    ORCH --> MAN["Gestor de Manifiesto (Ed25519 + Fallback Embebido)"]
    ORCH --> DEV["Detector de Dispositivo (DisplayManager + InputManager + Confirmación Usuario)"]
    ORCH --> PROV["Proveedores de Releases (GitHub · Forgejo · Buildbot)"]
    ORCH --> DL["Descargador Reanudable + Verificador SHA-256 & Cert"]
    ORCH --> INST["Instalador PackageInstaller + Detector Conflictos"]
    ORCH --> FS["Gestor Emulation/ (StorageManager + Backups)"]
    ORCH --> CFG["Motor de Plantillas + Serializadores (INI/XML/CFG/JSON)"]
    ORCH --> BIOS["Verificador BIOS/Keys (Solo lectura · Sin loguear keys)"]
    ORCH --> LOG["Registro de Operaciones Sanitizado + Room DB (F1+)"]
```

---

## 5. Estructura de paquetes (evolutiva F0 → F6)

- `com.emusetup.app.phase0.*` *(implementado en Fase 0)*:
  - `model`: esquemas serializables del reporte de viabilidad y matriz de capacidades.
  - `probe`: `StorageAccessProbe`, `StorageVolumeProbe`, `PackageInstallerProbe`, `DisplaySignalProbe`, `InputDeviceProbe`, `InstalledEmulatorProbe`.
  - `matrix`: `CapabilityMatrixStore`, `CapabilityTierRules`, `CapabilityMatrixDefaults`.
  - `export`: `ReportSanitizer`, `Phase0ReportExporter`.
  - `ui`: `Phase0ViewModel`, `Phase0Screen` y 5 pestañas navegables con mando.
- `com.emusetup.app.core.*` *(Fase 1–6)*:
  - `manifest`: verificación Ed25519, caché local, fallback embebido, resolución de perfiles y compatibilidad de versiones.
  - `providers`: interfaz `ReleaseProvider` + `GitHubReleaseProvider`, `ForgejoReleaseProvider`, `RetroArchBuildbotProvider` (con filtrado estricto de `prerelease == false` salvo opt-in en manifiesto).
  - `download`: descargas HTTP Range reanudables (solo HTTPS), verificación SHA-256 y certificado APK (`PackageManager.getPackageArchiveInfo` / `GET_SIGNING_CERTIFICATES`) antes de abrir sesión `PackageInstaller`.
  - `storage`: creación idempotente de `Emulation/`, selección interno/microSD vía `StorageManager`, manejo de microSD extraída/cambio de UUID, backups con timestamp en `Emulation/backups/`.
  - `config`: motor de plantillas (`{{ROMS_ROOT}}`, `{{BIOS_DIR}}`, `{{SD_UUID}}`, `{{CONTROLLER_*}}`), serializadores (`IniSerializer`, `QtIniSerializer`, `XmlSerializer`, `RetroArchCfgSerializer`, `JsonSerializer`), validación de esquema y aplicación por `config_tier`.
  - `input`: perfilado de mandos en caliente (`InputManager.InputDeviceListener`) y mapeo a formato de cada emulador aplicable.
  - `bios`: catálogo de hashes conocidos (fuentes públicas citadas: `libretro-database/metadat/system.dat`, Redump) y escáner de solo lectura.
  - `data`: Room (estado de operaciones reanudables, historial de instalaciones, backups, auditoría sanitizada).

---

## 6. Extensibilidad (sin tocar el flujo principal)

Agregar un **nuevo emulador** o un **nuevo perfil de dispositivo** requiere únicamente:
1. Entrada en el manifiesto JSON firmado (perfil de dispositivo o emulador con proveedor, versión fijada, SHA-256, `signing_cert_sha256`, `config_tier` y evidencia).
2. Plantilla parametrizada (si el nivel es `AUTO` o `ASISTIDO`) o lista `manual_values` (si es `MANUAL`).
3. Reutilización de un serializador existente (INI/Qt-INI/XML/CFG/JSON) o registro de uno nuevo en el mapa de serializadores.

---

## 7. Seguridad, privacidad y robustez
- **Solo HTTPS** para manifiesto, APIs de releases y descargas; nunca ejecutar código descargado dentro de la app.
- **Sanitización obligatoria** en logs, reportes y plantillas: elimina `eden_token`, `citra_token`, `network_token`, `cheevos_token`, `serial_battery`, `serial_unit`, `device_name`, rutas con usuario de host y UUID de microSD en exportaciones públicas.
- **Sin telemetría**; nunca leer, copiar, mostrar ni loguear el contenido de `prod.keys`, `title.keys` ni `keys.txt` (en Fase 5 el verificador valida presencia/estructura sintáctica en memoria sin emitir fragmentos de claves a logs ni UI).
- **Reanudabilidad**: cada operación de Fase 1+ registra estado transaccional en Room para recuperarse limpiamente ante corte de red, batería baja, disco lleno o extracción de microSD.
