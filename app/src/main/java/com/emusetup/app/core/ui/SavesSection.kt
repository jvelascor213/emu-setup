package com.emusetup.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.core.saves.EmulatorSaveGroup
import com.emusetup.app.core.saves.LocalSaveBackupItem
import com.emusetup.app.core.saves.SaveAccessMode
import com.emusetup.app.core.saves.SaveBackupScope
import com.emusetup.app.core.storage.StorageRootStatus
import com.emusetup.app.phase0.model.StorageVolumeRecord

/**
 * Sección dedicada de gestión de Saves:
 * - Exportar por Juego | Emulador | Todos en carpetas ordenadas.
 * - Destinos: Carpeta local aparte (SAF o Emulation/saves_backups/EmuSetup_Saves),
 *   Google Drive usando la sesión abierta del dispositivo (SAF), o Compartir de Android.
 * - Importar desde Google Drive o archivo local con verificación SHA-256 y respaldo previo automático.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavesManagerSection(
    state: CoreUiState,
    onSelectVolume: (StorageVolumeRecord) -> Unit,
    onRefreshSaves: () -> Unit,
    onEnsureOrderedSaveFolders: () -> Unit,
    onPickCustomSaveDir: () -> Unit,
    onClearCustomSaveDir: () -> Unit,
    onExportLocal: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onExportToDrive: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onShareZip: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onImportFromPicker: () -> Unit,
    onImportLocalBackup: (LocalSaveBackupItem) -> Unit,
    onShareLocalBackup: (LocalSaveBackupItem) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    var selectedEmulatorFilter by rememberSaveable { mutableStateOf("all") }
    var pendingLocalRestore by remember { mutableStateOf<LocalSaveBackupItem?>(null) }

    pendingLocalRestore?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingLocalRestore = null },
            title = { Text("Confirmar importación de saves") },
            text = {
                Text(
                    "Se verificará el SHA-256 de '${item.displayName}' y se restaurarán sus archivos de guardado. " +
                        "Cualquier save existente será respaldado automáticamente antes en Emulation/backups/saves/."
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingLocalRestore = null
                    onImportLocalBackup(item)
                }) { Text("Importar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingLocalRestore = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    val report = state.saveScanReport
    val groups = report?.groups.orEmpty()
    val filteredGroups = remember(groups, selectedEmulatorFilter) {
        groups.filter { selectedEmulatorFilter == "all" || it.emulatorId == selectedEmulatorFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Guía clara paso a paso + Selector directo de raíz + Botones principales
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmuPalette.CardBg,
                border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Gestor de Saves (Juego · Emulador · Todos)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmuPalette.TextPrimary
                    )

                    // Guía clara y concisa de pasos y botones
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "¿Cómo funciona?",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = EmuPalette.AccentBlue
                            )
                            Text(
                                "1. Elige tu raíz de almacenamiento (Interno o microSD) justo abajo.\n" +
                                    "2. Pulsa \"Escanear saves\" para detectar tus partidas (Azahar, RetroArch, melonDS y carpetas compartidas Emulation/saves/).\n" +
                                    "3. Exporta por Todos, por Emulador o por Juego eligiendo el destino:\n" +
                                    "   • Local: guarda el ZIP en carpetas ordenadas (Emulation/saves_backups/EmuSetup_Saves/ y en tu directorio aparte si elegiste uno).\n" +
                                    "   • Google Drive: abre el selector de Android con tu sesión de Drive ya iniciada; elige carpeta y pulsa Guardar.\n" +
                                    "   • Compartir: envía el ZIP mediante el menú de Android (Drive, Telegram, Nearby Share, LocalSend, etc.).\n" +
                                    "4. Para restaurar, usa \"Importar ZIP (Google Drive / Local)\" o \"Importar\" en un backup local. Antes de sobrescribir se valida el SHA-256 y se crea copia de seguridad automática.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmuPalette.TextSecondary
                            )
                        }
                    }

                    // Paso 1 integrado aquí mismo: Selector de raíz de almacenamiento (Interno / microSD)
                    val eval = state.storageEvaluation
                    val rootReady = eval?.status == StorageRootStatus.READY
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (rootReady) EmuPalette.InnerPanelBg else EmuPalette.BadgeAmberBg,
                        border = BorderStroke(
                            1.dp,
                            if (rootReady) EmuPalette.BorderSubtle else EmuPalette.BadgeAmberText.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (rootReady) {
                                    "Paso 1 · Raíz activa: ${eval?.emulationRootDir?.absolutePath ?: "Emulation/"}"
                                } else {
                                    "Paso 1 · Selecciona dónde guardar/buscar Emulation/ (requerido antes de escanear):"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (rootReady) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText
                            )
                            val volumes = state.availableVolumes.filter { it.directoryPath != null }
                            if (volumes.isEmpty()) {
                                Text(
                                    "No se detectan volúmenes accesibles. Concede primero el permiso de almacenamiento (MANAGE_EXTERNAL_STORAGE) en Inicio.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmuPalette.BadgeAmberText
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    volumes.forEach { vol ->
                                        val selected = eval?.savedChoice?.volumeRootPath == vol.directoryPath
                                        val freeGb = vol.availableBytes?.let { "%.1f GB libres".format(it / 1_073_741_824.0) } ?: ""
                                        DarkFilterPill(
                                            label = "${vol.description} (${if (vol.isPrimary) "Interno" else "microSD"} · $freeGb)",
                                            selected = selected,
                                            onClick = { onSelectVolume(vol) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Paso 2 y botones principales con explicación clara
                    Text(
                        "Paso 2 · Acciones principales",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EmuPalette.TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRefreshSaves,
                            enabled = !state.isBusy && rootReady,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmuPalette.AccentBlue,
                                contentColor = EmuPalette.AccentBlueDarkText
                            )
                        ) {
                            Text("Escanear saves", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onEnsureOrderedSaveFolders,
                            enabled = !state.isBusy && rootReady,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmuPalette.SecondaryButtonBg,
                                contentColor = EmuPalette.TextPrimary
                            )
                        ) {
                            Text("Crear carpetas ordenadas")
                        }
                        OutlinedButton(
                            onClick = onImportFromPicker,
                            enabled = !state.isBusy && rootReady,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, EmuPalette.BadgeGreenText.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmuPalette.BadgeGreenBg,
                                contentColor = EmuPalette.BadgeGreenText
                            )
                        ) {
                            Text("Importar ZIP (Google Drive / Local)")
                        }
                    }
                    Text(
                        "• \"Escanear saves\": busca partidas en los emuladores.\n" +
                            "• \"Crear carpetas ordenadas\": prepara las subcarpetas por emulador en Emulation/saves/ y Emulation/saves_backups/.\n" +
                            "• \"Importar ZIP\": abre Google Drive o tu almacenamiento para restaurar un respaldo.",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmuPalette.TextSecondary
                    )

                    // Directorio local aparte (opcional)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Directorio local aparte (opcional):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                text = if (state.customSaveBackupDirUri != null) {
                                    "Activo: copia ordenada en Emulation/saves_backups/EmuSetup_Saves + espejo en tu directorio aparte."
                                } else {
                                    "Por defecto: Emulation/saves_backups/EmuSetup_Saves/<emulador>/<juego>/. Pulsa abajo si además quieres copiarlos a otra carpeta o microSD."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextSecondary
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = onPickCustomSaveDir,
                                    shape = RoundedCornerShape(20.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                                ) {
                                    Text("Elegir directorio aparte")
                                }
                                if (state.customSaveBackupDirUri != null) {
                                    TextButton(onClick = onClearCustomSaveDir) {
                                        Text("Usar solo por defecto")
                                    }
                                }
                            }
                        }
                    }

                    // Respaldo completo (TODOS)
                    if (report != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetaPill("${report.totalGames} juego(s)")
                            MetaPill("${report.totalFiles} archivo(s)")
                            MetaPill(formatBytes(report.totalBytes), monospace = true)
                        }
                        if (report.totalFiles > 0) {
                            Text(
                                "Respaldar TODOS los saves detectados:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onExportLocal(SaveBackupScope.ALL, null, null) },
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmuPalette.AccentBlue,
                                        contentColor = EmuPalette.AccentBlueDarkText
                                    )
                                ) { Text("Todos → Local", fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(
                                    onClick = { onExportToDrive(SaveBackupScope.ALL, null, null) },
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EmuPalette.SecondaryButtonBg,
                                        contentColor = EmuPalette.TextPrimary
                                    )
                                ) { Text("Todos → Google Drive") }
                                OutlinedButton(
                                    onClick = { onShareZip(SaveBackupScope.ALL, null, null) },
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                                ) { Text("Todos → Compartir") }
                            }
                        }
                    }
                }
            }
        }

        // 2. Filtros por emulador
        if (groups.isNotEmpty()) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DarkFilterPill("Todos", selected = selectedEmulatorFilter == "all", onClick = { selectedEmulatorFilter = "all" })
                    groups.forEach { g ->
                        DarkFilterPill(
                            label = "${g.emulatorId} (${g.games.size})",
                            selected = selectedEmulatorFilter == g.emulatorId,
                            onClick = { selectedEmulatorFilter = g.emulatorId }
                        )
                    }
                }
            }
        }

        // 3. Grupos por emulador + lista de juegos detectados
        if (report == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = EmuPalette.CardBg,
                    border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Pulsa \"Escanear saves\" para detectar tus partidas por emulador y por juego en almacenamiento compartido.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredGroups, key = { it.emulatorId }) { group ->
                EmulatorSaveGroupCard(
                    group = group,
                    isBusy = state.isBusy,
                    onExportLocal = onExportLocal,
                    onExportToDrive = onExportToDrive,
                    onShareZip = onShareZip,
                    onLaunchEmulator = onLaunchEmulator
                )
            }
        }

        // 4. Backups locales recientes
        if (state.localSaveBackups.isNotEmpty()) {
            item {
                Text(
                    "Backups locales en EmuSetup_Saves (${state.localSaveBackups.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
            }
            items(state.localSaveBackups, key = { it.file.absolutePath }) { backup ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = EmuPalette.CardBg,
                    border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                backup.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                "${backup.relativePath} · ${formatBytes(backup.sizeBytes)}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { pendingLocalRestore = backup },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text("Importar") }
                            OutlinedButton(
                                onClick = { onShareLocalBackup(backup) },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text("Compartir") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorSaveGroupCard(
    group: EmulatorSaveGroup,
    isBusy: Boolean,
    onExportLocal: (SaveBackupScope, String?, String?) -> Unit,
    onExportToDrive: (SaveBackupScope, String?, String?) -> Unit,
    onShareZip: (SaveBackupScope, String?, String?) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    val isDirect = group.accessMode == SaveAccessMode.DIRECT_SHARED
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = EmuPalette.CardBg,
        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        group.emulatorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmuPalette.TextPrimary
                    )
                    Text(
                        "${group.games.size} juego(s) · ${group.totalFiles} archivo(s) · ${formatBytes(group.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmuPalette.TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isDirect) EmuPalette.BadgeGreenBg else EmuPalette.BadgeAmberBg,
                    border = BorderStroke(
                        1.dp,
                        (if (isDirect) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText).copy(alpha = 0.3f)
                    )
                ) {
                    Text(
                        text = if (isDirect) "Acceso directo" else "Asistido (Android/data)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDirect) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            group.stagingHint?.let { hint ->
                Text(hint, style = MaterialTheme.typography.bodySmall, color = EmuPalette.BadgeAmberText)
            }

            // Acciones a nivel EMULADOR
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (group.totalFiles > 0) {
                    Button(
                        onClick = { onExportLocal(SaveBackupScope.BY_EMULATOR, group.emulatorId, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmuPalette.AccentBlue,
                            contentColor = EmuPalette.AccentBlueDarkText
                        )
                    ) { Text("Emulador → Local", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        onClick = { onExportToDrive(SaveBackupScope.BY_EMULATOR, group.emulatorId, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = EmuPalette.SecondaryButtonBg,
                            contentColor = EmuPalette.TextPrimary
                        )
                    ) { Text("Emulador → Drive") }
                    OutlinedButton(
                        onClick = { onShareZip(SaveBackupScope.BY_EMULATOR, group.emulatorId, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) { Text("Compartir") }
                }
                if (!isDirect && group.packageId != null) {
                    OutlinedButton(
                        onClick = { onLaunchEmulator(group.packageId) },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) { Text("Abrir emulador") }
                }
            }

            // Lista POR JUEGO dentro del emulador
            group.games.forEach { game ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmuPalette.InnerPanelBg,
                    border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                game.gameTitle,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${game.files.size} arch · ${formatBytes(game.totalBytes)}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextSecondary
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onExportLocal(SaveBackupScope.BY_GAME, group.emulatorId, game.id) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text("Local", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { onExportToDrive(SaveBackupScope.BY_GAME, group.emulatorId, game.id) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text("Google Drive", style = MaterialTheme.typography.labelSmall) }
                            OutlinedButton(
                                onClick = { onShareZip(SaveBackupScope.BY_GAME, group.emulatorId, game.id) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text("Compartir", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.2f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
