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
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.core.saves.EmulatorSaveGroup
import com.emusetup.app.core.saves.LocalSaveBackupItem
import com.emusetup.app.core.saves.SaveAccessMode
import com.emusetup.app.core.saves.SaveBackupScope
import com.emusetup.app.core.storage.StorageRootStatus
import com.emusetup.app.phase0.model.StorageVolumeRecord

/**
 * Sección de gestión de partidas guardadas (Saves):
 * - Exportar únicamente Por emulador o Todo en carpetas ordenadas.
 * - Destinos: Carpeta local aparte, Google Drive (sesión abierta vía Android) o Compartir.
 * - Importar desde Google Drive o archivo local con verificación de integridad y copia de seguridad previa.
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
            title = { Text(stringResource(R.string.saves_dialog_restore_title)) },
            text = { Text(stringResource(R.string.saves_dialog_restore_body, item.displayName)) },
            confirmButton = {
                Button(onClick = {
                    pendingLocalRestore = null
                    onImportLocalBackup(item)
                }) { Text(stringResource(R.string.common_restore)) }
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
        // 1. Guía sencilla + Selector de almacenamiento + Acciones principales
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmuPalette.CardBg,
                border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.saves_header_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmuPalette.TextPrimary
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(R.string.saves_how_it_works_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = EmuPalette.AccentBlue
                            )
                            Text(
                                stringResource(R.string.saves_how_it_works_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = EmuPalette.TextSecondary
                            )
                        }
                    }

                    // Paso 1: Elegir almacenamiento aquí mismo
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
                                    stringResource(R.string.saves_step1_selected, eval?.emulationRootDir?.absolutePath ?: "Emulation/")
                                } else {
                                    stringResource(R.string.saves_step1_choose)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (rootReady) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText
                            )
                            val volumes = state.availableVolumes.filter { it.directoryPath != null }
                            if (volumes.isEmpty()) {
                                Text(
                                    stringResource(R.string.saves_step1_need_perm),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmuPalette.BadgeAmberText
                                )
                            } else {
                                val internalLabel = stringResource(R.string.common_internal)
                                val microSdLabel = stringResource(R.string.common_microsd)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    volumes.forEach { vol ->
                                        val selected = eval?.savedChoice?.volumeRootPath == vol.directoryPath
                                        val freeGb = vol.availableBytes?.let {
                                            stringResource(R.string.common_free_gb, it / 1_073_741_824.0)
                                        } ?: ""
                                        DarkFilterPill(
                                            label = "${vol.description} (${if (vol.isPrimary) internalLabel else microSdLabel} · $freeGb)",
                                            selected = selected,
                                            onClick = { onSelectVolume(vol) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Paso 2: Botones principales
                    Text(
                        stringResource(R.string.saves_step2_title),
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
                            Text(stringResource(R.string.saves_btn_scan), fontWeight = FontWeight.SemiBold)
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
                            Text(stringResource(R.string.saves_btn_create_dirs))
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
                            Text(stringResource(R.string.saves_btn_restore_zip))
                        }
                    }

                    // Carpeta adicional opcional
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(R.string.saves_extra_dir_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                text = if (state.customSaveBackupDirUri != null) {
                                    stringResource(R.string.saves_extra_dir_active)
                                } else {
                                    stringResource(R.string.saves_extra_dir_default)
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
                                    Text(stringResource(R.string.saves_btn_pick_extra_dir))
                                }
                                if (state.customSaveBackupDirUri != null) {
                                    TextButton(onClick = onClearCustomSaveDir) {
                                        Text(stringResource(R.string.saves_btn_clear_extra_dir))
                                    }
                                }
                            }
                        }
                    }

                    // Paso 3: Respaldar TODO en 1 toque
                    if (report != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetaPill(stringResource(R.string.saves_pill_emulators_with_saves, report.groups.count { it.totalFiles > 0 }))
                            MetaPill(stringResource(R.string.saves_pill_files_count, report.totalFiles))
                            MetaPill(formatBytes(report.totalBytes), monospace = true)
                        }
                        if (report.totalFiles > 0) {
                            Text(
                                stringResource(R.string.saves_step3_title),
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
                                ) { Text(stringResource(R.string.saves_btn_backup_all_local), fontWeight = FontWeight.SemiBold) }
                                OutlinedButton(
                                    onClick = { onExportToDrive(SaveBackupScope.ALL, null, null) },
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EmuPalette.SecondaryButtonBg,
                                        contentColor = EmuPalette.TextPrimary
                                    )
                                ) { Text(stringResource(R.string.saves_btn_backup_all_drive)) }
                                OutlinedButton(
                                    onClick = { onShareZip(SaveBackupScope.ALL, null, null) },
                                    enabled = !state.isBusy,
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                                ) { Text(stringResource(R.string.saves_btn_share_all)) }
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
                    DarkFilterPill(
                        label = stringResource(R.string.common_all),
                        selected = selectedEmulatorFilter == "all",
                        onClick = { selectedEmulatorFilter = "all" }
                    )
                    groups.forEach { g ->
                        DarkFilterPill(
                            label = "${g.emulatorId} (${g.totalFiles})",
                            selected = selectedEmulatorFilter == g.emulatorId,
                            onClick = { selectedEmulatorFilter = g.emulatorId }
                        )
                    }
                }
            }
        }

        // 3. Tarjetas por emulador (sin botones por juego)
        if (report == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = EmuPalette.CardBg,
                    border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.saves_empty_hint),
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

        // 4. Respaldos locales guardados
        if (state.localSaveBackups.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.saves_local_backups_title, state.localSaveBackups.size),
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
                            ) { Text(stringResource(R.string.common_restore)) }
                            OutlinedButton(
                                onClick = { onShareLocalBackup(backup) },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                            ) { Text(stringResource(R.string.common_share)) }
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
                        if (group.totalFiles > 0) {
                            stringResource(R.string.saves_group_files_meta, group.totalFiles, formatBytes(group.totalBytes))
                        } else {
                            stringResource(R.string.saves_group_no_files)
                        },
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
                        text = if (isDirect) stringResource(R.string.saves_badge_direct) else stringResource(R.string.saves_badge_manual_export),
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
                    ) { Text(stringResource(R.string.saves_btn_save_local), fontWeight = FontWeight.SemiBold) }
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
                    ) { Text(stringResource(R.string.saves_btn_upload_drive)) }
                    OutlinedButton(
                        onClick = { onShareZip(SaveBackupScope.BY_EMULATOR, group.emulatorId, null) },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) { Text(stringResource(R.string.common_share)) }
                }
                if (!isDirect && group.packageId != null) {
                    OutlinedButton(
                        onClick = { onLaunchEmulator(group.packageId) },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) { Text(stringResource(R.string.btn_open_emulator)) }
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
