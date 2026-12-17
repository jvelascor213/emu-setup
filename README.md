# Emu Setup (Android 13+ · Kotlin / Jetpack Compose)

Aplicación Android genérica para *handhelds* de emulación (1 o 2 pantallas físicas; dispositivo de referencia: **AYN Thor**, modelado como un perfil más del manifiesto).

- **Sin Shizuku, sin ADB y sin root.** Solo APIs públicas de Android y permisos concedidos en pantalla.
- **No incluye, descarga ni enlaza BIOS, firmware, keys ni ROMs.**
- Catálogo embebido directo (sin manifiesto firmado externo ni bloqueos), proveedores **GitHub**, **Forgejo** y **RetroArch Buildbot**, descarga reanudable HTTPS, verificación de integridad de APK/`packageId` (y certificado cuando aplica) y configuración por niveles (`AUTO`, `ASISTIDO`, `MANUAL`) con evidencia real.

## Estado por fases

- [x] **FASE 0:** App de diagnóstico de viabilidad y captura real en AYN Thor ([Informe](docs/FASE_0_INFORME.md)).
- [x] **FASE 1:** Núcleo (Hilt, Room, WorkManager, Ed25519, proveedores GitHub/Forgejo/Buildbot, descargador reanudable, verificación, `PackageInstaller`, registro sanitizado, detección con fixtures, 40/40 pruebas).
- [x] **FASE 2:** Estructura `Emulation/` (`StorageManager`, idempotente, manejo de microSD extraída/cambio UUID), motor de plantillas, 5 serializadores (INI, Qt-INI, XML, RetroArch CFG/OPT, JSON), validador de esquema, *golden files* y backups con timestamp/restauración.
- [x] **FASE 3:** Aplicación estricta por niveles (`AUTO` → `ASISTIDO` → `MANUAL`) gobernada por manifiesto, layouts de pantalla externa (RF-09) y pantalla de resumen final con botones copiar/abrir.
- [x] **FASE 4:** Mandos (`InputManager` hot-plug, pestaña **Mandos** con selección P1/P2 y generadores de bindings dinámicos para Azahar, Eden, Cemu y RetroArch con corrección `PA-06`).
- [x] **FASE 5:** Verificador de BIOS/firmware/keys de solo lectura (7 sistemas mínimos, hashes citados de `libretro-database/dat/System.dat` y `docs.libretro.com`, validación sintáctica de keys con cero fuga a logs/UI y etiqueta explícita `"no verificable desde fuera de la app"` para rutas privadas).
- [x] **FASE 6:** Endurecimiento (comprobación de espacio libre en disco, avisos RF-14 de actualizaciones incompatibles), autoactualización propia por GitHub Releases (`SHA-256` + certificado coincidente + `PackageInstaller` + canal Beta opcional), pruebas de instrumentación (Room + Compose), checklist E2E en dispositivo y script de verificación de solo lectura.
- [x] **v1.1.0:** Rediseño visual oscuro estilo *handheld* (rail lateral, vista **Cuadrícula / Lista detallada**, ventana **Configuración** con **Developer** y **About → Versión**) y nueva sección **Saves** (exportar/importar por juego, emulador o todos hacia carpeta local ordenada, Google Drive vía sesión nativa Android SAF o Compartir).

## Compilación y pruebas locales

Requisitos: JDK 17/21 y Android SDK (`platforms;android-34`).

```powershell
# Compilar APK debug, APK de instrumentación y ejecutar todas las pruebas unitarias y MockWebServer
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest

# Verificar estructura Emulation/ generada (solo lectura en PC)
.\tools\verify_emulation_tree.ps1 -EmulationRoot "D:\Emulation"
```

## Documentación

- [Arquitectura y decisiones](docs/ARQUITECTURA.md)
- [Informe de Fase 0 (evidencia real AYN Thor)](docs/FASE_0_INFORME.md)
- [Esquema JSON del manifiesto](docs/manifest.schema.json) y [ejemplo](docs/manifest.example.json)
- [Matriz de trazabilidad RF → Pruebas](docs/MATRIZ_RF_PRUEBAS.md)
- [Checklist E2E en dispositivo real](docs/CHECKLIST_E2E_DISPOSITIVO.md)
- [Script de verificación de solo lectura](tools/verify_emulation_tree.ps1)
- [Preguntas abiertas](docs/PREGUNTAS_ABIERTAS.md)
