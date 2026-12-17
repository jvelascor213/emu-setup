# Checklist E2E en Dispositivo Real (AYN Thor / Android 13+)

Esta guía valida de extremo a extremo la aplicación **Emu Setup v1.0.0** en hardware físico sin Shizuku, sin ADB y sin root.

---

## 0. Preparación
- [ ] Instalar `app-debug.apk` (o release firmado) en el dispositivo y abrir **Emu Setup**.
- [ ] **Prueba de modo limitado (RF-01):** Antes de conceder permisos, comprobar que aparece el banner amarillo de modo limitado y que las 8 pestañas navegan con el D-pad/stick sin errores ni cierres.
- [ ] Conceder `MANAGE_EXTERNAL_STORAGE` y `REQUEST_INSTALL_PACKAGES` desde la pestaña **Inicio**.

---

## 1. Detección de perfil y manifiesto (RF-02, RF-03, RF-13)
- [ ] En **Inicio**, verificar que el manifiesto embebido se cargó y validó su firma **Ed25519**.
- [ ] En la **AYN Thor**, confirmar que detecta perfil `ayn_thor` (`dual=true`) y permite cambiar manualmente la confirmación *"¿Tu dispositivo tiene dos pantallas físicas?"*.
- [ ] En la pestaña **Emuladores**, comprobar que los 8 emuladores principales muestran su estado instalado/no instalado, proveedor y nivel (`AUTO`, `ASISTIDO` o `MANUAL`).

---

## 2. Carpetas, microSD y Backups (RF-07, RF-12)
- [ ] En **Carpetas y Backups**, elegir almacenamiento interno o microSD (`StorageManager`).
- [ ] Pulsar **"Crear / Verificar estructura Emulation/"** dos veces seguidas:
  - [ ] 1.ª ejecución: crea todas las subcarpetas (`roms/`, `bios/`, `saves/`, `states/`, `switch/{updates,dlc,keys,firmware}`, `wiiu/{updates,dlc}`, `drivers/`, `configs/`, `backups/`, `logs/`).
  - [ ] 2.ª ejecución: reporta `0` carpetas nuevas y respeta cualquier archivo de usuario ya existente.
- [ ] Si usas microSD, extraerla/desmontarla y pulsar actualizar: confirmar aviso de volumen removido sin corrupción.

---

## 3. Mandos en caliente (RF-10)
- [ ] En **Mandos**, verificar que aparece `Odin Controller` como **Jugador 1 (P1)** con `VID=0x2020`, `PID=0x0111` y ejes `Z/RZ`, `BRAKE/GAS`.
- [ ] (Si hay 2.º mando Bluetooth/USB disponible) Conectar el 2.º mando y confirmar evento *hot-plug* en vivo, slot **P2** y botón **"Usar como P1"**. Desconectar y confirmar reasignación limpia.

---

## 4. Configuración por niveles y Resumen (RF-08, RF-09)
- [ ] En **Configurar y Resumen**, pulsar **"Aplicar configuración por niveles"** dos veces seguidas:
  - [ ] 1.ª ejecución:
    - [ ] **Azahar (`AUTO`):** escribe y verifica `/storage/emulated/0/Azahar/config/config.ini` (con layout dual en Thor y corrección `PA-06`: `axis:22` y `axis:14`).
    - [ ] **RetroArch (`ASISTIDO` + `.opt` compartidos):** escribe los 8 `.opt` en `/storage/emulated/0/RetroArch/config/` y deja `retroarch.cfg` listo en `Emulation/configs/retroarch/`.
    - [ ] **Eden / Cemu (`ASISTIDO`):** genera `config.ini` (Eden), `settings.xml` + `controller0.xml` (y `controller1.xml` si hay P2) en `Emulation/configs/<emu>/` con pasos numerados y botón **Abrir**.
    - [ ] **melonDS Nightly / NetherSX2 (`MANUAL`):** muestra *"Abre <emulador> y configúrala manualmente"* con valores y rutas copiables.
  - [ ] 2.ª ejecución: crea backups con marca de tiempo en `Emulation/backups/` antes de sobrescribir.
- [ ] Probar **"Restaurar"** un backup desde **Carpetas y Backups** y confirmar verificación SHA-256.

---

## 5. Verificación por emulador (abriendo cada app)
- [ ] **Azahar:** abrir app → comprobar que lee la configuración de controles y layout dual en pantalla secundaria.
- [ ] **RetroArch:** abrir app → *Archivo de configuración > Cargar configuración* → seleccionar `Emulation/configs/retroarch/retroarch.cfg` → comprobar que ve los cores y rutas.
- [ ] **Eden / Peanuts / Banana:** abrir app → comprobar que puede elegir carpeta de ROMs `Emulation/roms/switch` y drivers desde `Emulation/drivers/`.
- [ ] **Cemu Dual Screen:** abrir app → comprobar que puede elegir carpeta de ROMs `Emulation/roms/wiiu`.
- [ ] **NetherSX2:** abrir app → apuntar BIOS a `Emulation/bios/ps2` y ROMs a `Emulation/roms/ps2`.
- [ ] **melonDS Nightly:** abrir app → apuntar BIOS a `Emulation/bios/nds` y ROMs a `Emulation/roms/nds`.

---

## 6. Verificador de BIOS / Firmware / Keys (RF-11)
- [ ] En **BIOS / Keys**, pulsar **"Escanear raíz Emulation/ (solo lectura)"**.
- [ ] Comprobar que clasifica correctamente los archivos presentes (`Correcto` / `Versión alternativa válida` / `Falta` / `Hash incorrecto`).
- [ ] Comprobar que las entradas en carpetas privadas de Eden/Cemu/NetherSX2 indican explícitamente **"No verificable desde fuera de la app"**.
- [ ] Exportar el registro desde **Registro** (`emu_setup_logs.txt`) y verificar que **NO** contiene ningún contenido de keys, tokens, seriales ni UUID de microSD.

---

## 7. Script de verificación post-ejecución (opcional en PC)
Al conectar la microSD o copiar la carpeta `Emulation/` al PC, ejecutar:

```powershell
.\tools\verify_emulation_tree.ps1 -EmulationRoot "D:\Emulation"
```
