package com.emusetup.app.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.emusetup.app.core.bios.BiosCheckResult
import com.emusetup.app.core.bios.BiosCheckStatus
import com.emusetup.app.core.config.EmulatorExecutionStatus
import com.emusetup.app.core.config.EmulatorTierSummary
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VersionCompatibilityStatus
import com.emusetup.app.core.storage.BackupMetadata
import com.emusetup.app.core.storage.StorageRootStatus
import com.emusetup.app.core.update.SelfUpdateCheckResult
import com.emusetup.app.core.update.SelfUpdateReleaseInfo
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.model.TriState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoreMainScreen(
    state: CoreUiState,
    onRefresh: () -> Unit,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
    onRemoteManifestUrlChange: (String) -> Unit,
    onReloadManifestFromRemote: () -> Unit,
    onDualConfirmChange: (TriState) -> Unit,
    onAzaharGooglePlayChange: (Boolean) -> Unit,
    onIncludeOptionalChange: (Boolean) -> Unit,
    onResolveRelease: (emulatorId: String, checkLatest: Boolean) -> Unit,
    onEnqueueDownload: (emulatorId: String) -> Unit,
    onInstallVerifiedApk: (emulatorId: String) -> Unit,
    onConfirmUninstall: (emulatorId: String, packageId: String) -> Unit,
    onLaunchEmulator: (packageId: String) -> Unit,
    onSelectVolume: (StorageVolumeRecord) -> Unit,
    onBuildEmulationTree: () -> Unit,
    onGenerateStagedConfigs: () -> Unit,
    onApplyTieredConfiguration: () -> Unit,
    onRefreshControllers: () -> Unit,
    onSetPreferredPlayer1: (descriptor: String) -> Unit,
    onRunBiosVerification: () -> Unit,
    onSelfUpdateUrlChange: (String) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit,
    onCopyToClipboard: (label: String, text: String) -> Unit,
    onRestoreBackup: (BackupMetadata) -> Unit,
    onExportLogs: () -> Unit,
    phase0Content: @Composable () -> Unit
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    val sections = listOf(
        stringResource(R.string.nav_home),
        stringResource(R.string.nav_emulators),
        stringResource(R.string.nav_folders),
        stringResource(R.string.nav_controllers),
        stringResource(R.string.nav_summary),
        stringResource(R.string.nav_bios),
        stringResource(R.string.nav_logs),
        stringResource(R.string.nav_diagnostics)
    )

    var pendingUninstall by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupMetadata?>(null) }
    var pendingIncompatibleDownload by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingMajorSelfUpdate by remember { mutableStateOf<SelfUpdateReleaseInfo?>(null) }

    pendingIncompatibleDownload?.let { (emuId, warningText) ->
        AlertDialog(
            onDismissRequest = { pendingIncompatibleDownload = null },
            title = { Text("Actualización potencialmente incompatible (RF-14)") },
            text = { Text("$warningText\n\n¿Deseas descargar y verificar igualmente esta versión?") },
            confirmButton = {
                Button(onClick = {
                    pendingIncompatibleDownload = null
                    onEnqueueDownload(emuId)
                }) { Text("Continuar igualmente") }
            },
            dismissButton = {
                TextButton(onClick = { pendingIncompatibleDownload = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    pendingMajorSelfUpdate?.let { rel ->
        AlertDialog(
            onDismissRequest = { pendingMajorSelfUpdate = null },
            title = { Text("Cambio de versión mayor de Emu Setup (RF-14)") },
            text = {
                Text("La versión ${rel.tagName} introduce un cambio de versión mayor que puede cambiar el esquema de configuración. Se verificará SHA-256 y certificado antes de instalar.\n\n¿Deseas continuar?")
            },
            confirmButton = {
                Button(onClick = {
                    pendingMajorSelfUpdate = null
                    onInstallSelfUpdate(rel)
                }) { Text("Descargar e instalar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingMajorSelfUpdate = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    pendingRestore?.let { meta ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Confirmar restauración de backup") },
            text = {
                Text("Se restaurará ${meta.backupId} sobre ${meta.originalPath} verificando su SHA-256. Si el archivo actual difiere, se creará un respaldo previo automáticamente.")
            },
            confirmButton = {
                Button(onClick = {
                    pendingRestore = null
                    onRestoreBackup(meta)
                }) {
                    Text("Restaurar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    pendingUninstall?.let { (emuId, pkgId) ->
        AlertDialog(
            onDismissRequest = { pendingUninstall = null },
            title = { Text(stringResource(R.string.uninstall_dialog_title)) },
            text = { Text(stringResource(R.string.uninstall_dialog_body, emuId, pkgId)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        pendingUninstall = null
                        onConfirmUninstall(emuId, pkgId)
                    }
                ) {
                    Text(stringResource(R.string.btn_confirm_uninstall))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.core_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.btn_refresh))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(selectedTabIndex = selectedSection, edgePadding = 8.dp) {
                sections.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }

            if (selectedSection == 7) {
                phase0Content()
                return@Column
            }

            if (state.permissions.limitedModeActive) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Text(
                        text = stringResource(R.string.perm_limited_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            state.bannerMessage?.let { msg ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            when (selectedSection) {
                0 -> HomeWizardSection(
                    state = state,
                    onRequestManageStorage = onRequestManageStorage,
                    onRequestInstallPackages = onRequestInstallPackages,
                    onRemoteManifestUrlChange = onRemoteManifestUrlChange,
                    onReloadManifestFromRemote = onReloadManifestFromRemote,
                    onDualConfirmChange = onDualConfirmChange,
                    onSelfUpdateUrlChange = onSelfUpdateUrlChange,
                    onCheckSelfUpdate = onCheckSelfUpdate,
                    onRequestInstallSelfUpdate = { rel ->
                        if (rel.isMajorIncompatible) pendingMajorSelfUpdate = rel else onInstallSelfUpdate(rel)
                    }
                )
                1 -> EmulatorsCatalogSection(
                    state = state,
                    onAzaharGooglePlayChange = onAzaharGooglePlayChange,
                    onIncludeOptionalChange = onIncludeOptionalChange,
                    onResolveRelease = onResolveRelease,
                    onEnqueueDownload = onEnqueueDownload,
                    onRequestIncompatibleDownload = { emuId, warn -> pendingIncompatibleDownload = emuId to warn },
                    onInstallVerifiedApk = onInstallVerifiedApk,
                    onRequestUninstall = { emuId, pkgId -> pendingUninstall = emuId to pkgId },
                    onLaunchEmulator = onLaunchEmulator
                )
                2 -> FoldersTemplatesBackupsSection(
                    state = state,
                    onSelectVolume = onSelectVolume,
                    onBuildEmulationTree = onBuildEmulationTree,
                    onGenerateStagedConfigs = onGenerateStagedConfigs,
                    onRequestRestoreBackup = { pendingRestore = it }
                )
                3 -> ControllersSection(
                    state = state,
                    onRefreshControllers = onRefreshControllers,
                    onSetPreferredPlayer1 = onSetPreferredPlayer1,
                    onApplyBindingsNow = onApplyTieredConfiguration
                )
                4 -> TieredConfigSummarySection(
                    state = state,
                    onApplyTieredConfiguration = onApplyTieredConfiguration,
                    onLaunchEmulator = onLaunchEmulator,
                    onCopyToClipboard = onCopyToClipboard
                )
                5 -> BiosVerificationSection(
                    state = state,
                    onRunBiosVerification = onRunBiosVerification,
                    onCopyToClipboard = onCopyToClipboard
                )
                6 -> OperationLogsSection(
                    state = state,
                    onExportLogs = onExportLogs
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeWizardSection(
    state: CoreUiState,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
    onRemoteManifestUrlChange: (String) -> Unit,
    onReloadManifestFromRemote: () -> Unit,
    onDualConfirmChange: (TriState) -> Unit,
    onSelfUpdateUrlChange: (String) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onRequestInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("1. Permisos del sistema (RF-01)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Almacenamiento (MANAGE_EXTERNAL_STORAGE): ${if (state.permissions.manageExternalStorageGranted) "Concedido" else "Denegado"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Instalador (REQUEST_INSTALL_PACKAGES): ${if (state.permissions.requestInstallPackagesGranted) "Concedido" else "Denegado"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!state.permissions.manageExternalStorageGranted) {
                            Button(onClick = onRequestManageStorage) { Text(stringResource(R.string.btn_grant_storage)) }
                        }
                        if (!state.permissions.requestInstallPackagesGranted) {
                            Button(onClick = onRequestInstallPackages) { Text(stringResource(R.string.btn_grant_install)) }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("2. Perfil de dispositivo y pantalla (RF-02)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val p = state.resolvedProfile
                    if (p != null) {
                        Text(
                            "Perfil activo: ${p.profile.displayName} (${p.profile.id})",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(p.matchReason, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Heurística: ${p.heuristic.classification} (confianza=${p.heuristic.confidence})",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Text(stringResource(R.string.dual_confirm_question), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.userDualConfirmation == TriState.YES,
                            onClick = { onDualConfirmChange(TriState.YES) },
                            label = { Text(stringResource(R.string.dual_confirm_yes)) }
                        )
                        FilterChip(
                            selected = state.userDualConfirmation == TriState.NO,
                            onClick = { onDualConfirmChange(TriState.NO) },
                            label = { Text(stringResource(R.string.dual_confirm_no)) }
                        )
                        FilterChip(
                            selected = state.userDualConfirmation == TriState.UNKNOWN,
                            onClick = { onDualConfirmChange(TriState.UNKNOWN) },
                            label = { Text("Automático") }
                        )
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("3. Manifiesto firmado Ed25519 (RF-13)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val loaded = state.loadedManifest
                    if (loaded != null) {
                        Text(
                            "Versión: ${loaded.manifest.manifestVersion} | Origen: ${loaded.origin} | Clave: ${loaded.signatureKeyId}\n" +
                                "Emuladores: ${loaded.manifest.emulators.size} | Perfiles: ${loaded.manifest.deviceProfiles.size} | Drivers: ${loaded.manifest.drivers.size}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    state.manifestError?.let { err ->
                        Text("Error: $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = state.remoteManifestUrlInput,
                        onValueChange = onRemoteManifestUrlChange,
                        label = { Text("URL HTTPS de manifiesto remoto (opcional)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedButton(onClick = onReloadManifestFromRemote) {
                        Text("Verificar y recargar manifiesto")
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "4. Autoactualización de Emu Setup (GitHub Releases)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Distribución fuera de Google Play: verifica SHA-256 + certificado coincidente antes de abrir PackageInstaller.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.selfUpdateRepoUrlInput,
                        onValueChange = onSelfUpdateUrlChange,
                        label = { Text("URL HTTPS de GitHub Releases API") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCheckSelfUpdate, enabled = !state.isBusy) {
                            Text("Comprobar actualización")
                        }
                        val avail = state.selfUpdateCheck as? SelfUpdateCheckResult.UpdateAvailable
                        if (avail != null) {
                            Button(
                                onClick = { onRequestInstallSelfUpdate(avail.release) },
                                enabled = !state.isBusy
                            ) {
                                Text("Instalar ${avail.release.tagName}")
                            }
                        }
                    }
                    when (val res = state.selfUpdateCheck) {
                        is SelfUpdateCheckResult.UpToDate -> Text(
                            "Al día: v${res.currentVersion} (último release ${res.latestTag}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        is SelfUpdateCheckResult.UpdateAvailable -> Text(
                            "Disponible ${res.release.tagName} (${res.release.apkName})${if (res.release.isMajorIncompatible) " — CAMBIO MAYOR" else ""}:\n${res.release.releaseNotesSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.release.isMajorIncompatible) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        is SelfUpdateCheckResult.PrivateOrNoPublicRelease -> Text(
                            res.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        is SelfUpdateCheckResult.Error -> Text(
                            res.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        null -> Unit
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorsCatalogSection(
    state: CoreUiState,
    onAzaharGooglePlayChange: (Boolean) -> Unit,
    onIncludeOptionalChange: (Boolean) -> Unit,
    onResolveRelease: (String, Boolean) -> Unit,
    onEnqueueDownload: (String) -> Unit,
    onRequestIncompatibleDownload: (String, String) -> Unit,
    onInstallVerifiedApk: (String) -> Unit,
    onRequestUninstall: (String, String) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Azahar variante Google Play (en vez de Vanilla)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = state.useAzaharGooglePlay, onCheckedChange = onAzaharGooglePlayChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mostrar apps opcionales (WatermelonDS)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = state.includeOptionalEmulators, onCheckedChange = onIncludeOptionalChange)
                    }
                }
            }
        }

        items(state.catalogRows, key = { it.entry.id }) { row ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(row.entry.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Nivel: ${row.entry.configTier}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    when (val vr = row.variantResolution) {
                        is VariantResolution.NoVariantForProfile -> {
                            Text(
                                "Sin variante para el perfil actual: ${vr.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is VariantResolution.Selected -> {
                            val inst = row.installedRecord
                            Text(
                                text = "Paquete: ${vr.variant.packageId} | Variante: ${vr.variant.variantId}\n" +
                                    "Proveedor: ${vr.variant.source.provider} | Fijada: ${vr.variant.source.pinnedVersion}\n" +
                                    "Instalada: ${if (inst?.installed == true) "v${inst.versionName} (${inst.versionCode})" else "No instalada"}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall
                            )

                            row.versionCheck?.let { vc ->
                                if (vc.status == VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING) {
                                    Text(vc.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                } else {
                                    Text(vc.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            row.conflictEvaluation?.let { cf ->
                                if (cf.requiresUninstallConfirmation) {
                                    Text(cf.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }

                            row.resolvedDownloadUrl?.let { url ->
                                Text(
                                    "Release resuelto (${row.resolvedVersionTag}): $url",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }

                            row.persistedState?.lastMessage?.let { st ->
                                Text("Estado: ${row.persistedState.status} — $st", style = MaterialTheme.typography.bodySmall)
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(onClick = { onResolveRelease(row.entry.id, false) }) {
                                    Text("Resolver fijada")
                                }
                                OutlinedButton(onClick = { onResolveRelease(row.entry.id, true) }) {
                                    Text("Buscar nueva (API)")
                                }
                                Button(onClick = {
                                    val vc = row.versionCheck
                                    if (vc?.status == VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING) {
                                        onRequestIncompatibleDownload(row.entry.id, vc.message)
                                    } else {
                                        onEnqueueDownload(row.entry.id)
                                    }
                                }) {
                                    Text("Descargar y verificar")
                                }
                                if (row.persistedState?.status == "VERIFIED") {
                                    Button(onClick = { onInstallVerifiedApk(row.entry.id) }) {
                                        Text("Instalar APK")
                                    }
                                }
                                if (inst?.installed == true) {
                                    OutlinedButton(onClick = { onLaunchEmulator(vr.variant.packageId) }) {
                                        Text("Abrir")
                                    }
                                    if (row.conflictEvaluation?.requiresUninstallConfirmation == true) {
                                        OutlinedButton(onClick = { onRequestUninstall(row.entry.id, vr.variant.packageId) }) {
                                            Text("Desinstalar (conflicto)")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoldersTemplatesBackupsSection(
    state: CoreUiState,
    onSelectVolume: (StorageVolumeRecord) -> Unit,
    onBuildEmulationTree: () -> Unit,
    onGenerateStagedConfigs: () -> Unit,
    onRequestRestoreBackup: (BackupMetadata) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("1. Raíz de almacenamiento Emulation/ (RF-07)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val eval = state.storageEvaluation
                    if (eval != null) {
                        val color = when (eval.status) {
                            StorageRootStatus.READY -> MaterialTheme.colorScheme.secondary
                            StorageRootStatus.VOLUME_REMOVED, StorageRootStatus.VOLUME_UUID_CHANGED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.tertiary
                        }
                        Text("Estado: ${eval.status}", style = MaterialTheme.typography.labelMedium, color = color)
                        Text(eval.message, style = MaterialTheme.typography.bodySmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.availableVolumes.filter { it.directoryPath != null }.forEach { vol ->
                            val selected = state.storageEvaluation?.savedChoice?.volumeRootPath == vol.directoryPath
                            val freeGb = vol.availableBytes?.let { "%.1f GB libres".format(it / 1_073_741_824.0) } ?: ""
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVolume(vol) },
                                label = {
                                    Text("${vol.description} (${if (vol.isPrimary) "Interno" else "microSD"} · $freeGb)")
                                }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            enabled = state.storageEvaluation?.status == StorageRootStatus.READY,
                            onClick = onBuildEmulationTree
                        ) {
                            Text("Crear / Verificar estructura Emulation/")
                        }
                        Button(
                            enabled = state.storageEvaluation?.status == StorageRootStatus.READY,
                            onClick = onGenerateStagedConfigs
                        ) {
                            Text("Generar plantillas validadas")
                        }
                    }
                    state.lastTreeBuildResult?.let { tree ->
                        Text(
                            "Árbol: ${tree.createdDirs.size} creadas, ${tree.alreadyExistedDirs.size} existentes, ${tree.failedDirs.size} errores.",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        if (state.lastGeneratedConfigs.isNotEmpty()) {
            item {
                Text(
                    "2. Plantillas generadas y validadas (${state.lastGeneratedConfigs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            items(state.lastGeneratedConfigs) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "${item.emulatorId} · ${item.relativePath} (${item.schemaVersion})",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (item.succeeded) {
                            Text(
                                "OK${if (item.backupCreated != null) " · Backup creado: ${item.backupCreated.backupId}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        } else {
                            Text(
                                "Error: ${item.errors.joinToString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("3. Backups con marca de tiempo (RF-12)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.backup_private_limit_notice), style = MaterialTheme.typography.bodySmall)
                    Text("Backups detectados en Emulation/backups/: ${state.backups.size}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        items(state.backups, key = { it.backupId }) { backup ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(backup.backupId, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Origen: ${backup.originalPath}\nSHA-256: ${backup.sha256.take(16)}...",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    OutlinedButton(onClick = { onRequestRestoreBackup(backup) }) {
                        Text("Restaurar")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControllersSection(
    state: CoreUiState,
    onRefreshControllers: () -> Unit,
    onSetPreferredPlayer1: (String) -> Unit,
    onApplyBindingsNow: () -> Unit
) {
    val cState = state.controllerState
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Mandos detectados (RF-10 · conexión en caliente)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Conectados: ${cState.connectedGamepads.size} mando(s). Al conectar o desconectar un mando Bluetooth/USB la lista se actualiza automáticamente y puedes generar bindings para Azahar (AUTO), Eden, Cemu y RetroArch (ASISTIDO).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onRefreshControllers) {
                            Text("Reescanear mandos")
                        }
                        Button(
                            enabled = cState.player1 != null,
                            onClick = onApplyBindingsNow
                        ) {
                            Text("Aplicar bindings a configs")
                        }
                    }
                }
            }
        }

        if (cState.connectedGamepads.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No se detecta ningún mando gamepad/joystick activo en este momento. Conecta uno para generar bindings.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        items(cState.connectedGamepads, key = { "${it.deviceId}_${it.descriptor}" }) { pad ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Jugador ${pad.slotIndex + 1} · ${pad.name}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (pad.slotIndex == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        )
                        if (pad.slotIndex > 0) {
                            OutlinedButton(onClick = { onSetPreferredPlayer1(pad.descriptor) }) {
                                Text("Usar como P1")
                            }
                        }
                    }
                    Text(
                        "VID=0x${pad.vendorId.toString(16).padStart(4, '0')} PID=0x${pad.productId.toString(16).padStart(4, '0')} | external=${pad.isExternal}\n" +
                            "Descriptor: ${pad.descriptor}\n" +
                            "Eden GUID: ${pad.edenGuid}\n" +
                            "Ejes: L=(${pad.axes.leftX},${pad.axes.leftY}) R=(${pad.axes.rightX},${pad.axes.rightY}) Hat=(${pad.axes.hatX},${pad.axes.hatY}) Triggers=(L=${pad.axes.leftTriggerAxis},R=${pad.axes.rightTriggerAxis})",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        if (cState.hotplugEvents.isNotEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Eventos hot-plug recientes (${cState.hotplugEvents.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        cState.hotplugEvents.take(8).forEach { ev ->
                            Text(
                                "${ev.timestampIso} [${ev.eventType}] #${ev.deviceId} ${ev.deviceName ?: ""}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TieredConfigSummarySection(
    state: CoreUiState,
    onApplyTieredConfiguration: () -> Unit,
    onLaunchEmulator: (String) -> Unit,
    onCopyToClipboard: (String, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Configuración por niveles (AUTO → ASISTIDO → MANUAL)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Aplica primero los emuladores AUTO en almacenamiento compartido, luego prepara los archivos y pasos de los ASISTIDO en Emulation/configs/, y muestra las rutas y valores exactos para los MANUAL. Nunca declara configurado lo que no pudo escribir y verificar.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = onApplyTieredConfiguration) {
                        Text("Ejecutar configuración y generar resumen")
                    }
                    state.lastTieredReport?.let { rep ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Instalados: ${rep.installedCount}/${rep.entries.size}", style = MaterialTheme.typography.labelMedium)
                            Text("AUTO: ${rep.autoConfiguredCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            Text("ASISTIDO: ${rep.assistedReadyCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text("MANUAL: ${rep.manualRequiredCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
            }
        }

        val report = state.lastTieredReport
        if (report != null) {
            items(report.entries, key = { it.emulatorId }) { item ->
                TieredEmulatorSummaryCard(
                    item = item,
                    onLaunchEmulator = onLaunchEmulator,
                    onCopyToClipboard = onCopyToClipboard
                )
            }
        }
    }
}

@Composable
private fun TieredEmulatorSummaryCard(
    item: EmulatorTierSummary,
    onLaunchEmulator: (String) -> Unit,
    onCopyToClipboard: (String, String) -> Unit
) {
    val badgeText = when (item.executionStatus) {
        EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY -> "Configurado automáticamente"
        EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY -> "AUTO (.opt) + Lista para importar"
        EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT -> "Config lista para importar"
        EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED -> "Requiere configuración manual"
        EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE -> "Sin variante para este perfil"
        EmulatorExecutionStatus.SKIPPED_LIMITED_MODE -> "Omitido (modo limitado)"
        EmulatorExecutionStatus.FAILED -> "Error (no configurado)"
    }
    val badgeColor = when (item.executionStatus) {
        EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY -> MaterialTheme.colorScheme.secondary
        EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY,
        EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT -> MaterialTheme.colorScheme.primary
        EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED,
        EmulatorExecutionStatus.SKIPPED_LIMITED_MODE -> MaterialTheme.colorScheme.tertiary
        EmulatorExecutionStatus.FAILED -> MaterialTheme.colorScheme.error
        EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.emulatorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${if (item.installed) "Instalado (v${item.installedVersionName ?: "?"})" else "No instalado"} · Nivel manifiesto: ${item.manifestTier}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (item.installed && item.packageId != null) {
                    OutlinedButton(onClick = { onLaunchEmulator(item.packageId) }) {
                        Text(stringResource(R.string.btn_open_emulator))
                    }
                }
            }

            Text(badgeText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = badgeColor)
            Text(item.headline, style = MaterialTheme.typography.bodySmall)

            if (item.verifiedWrittenFiles.isNotEmpty()) {
                Text(
                    "Archivos escritos y verificados (${item.verifiedWrittenFiles.size}):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                item.verifiedWrittenFiles.take(4).forEach { path ->
                    Text("• $path", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                }
                if (item.verifiedWrittenFiles.size > 4) {
                    Text("• ... (+${item.verifiedWrittenFiles.size - 4} archivos más)", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (item.backupsCreated.isNotEmpty()) {
                Text(
                    "Backups creados en Emulation/backups/: ${item.backupsCreated.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (item.assistedSteps.isNotEmpty()) {
                Text("Pasos para importar:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                item.assistedSteps.forEach { step ->
                    Text(step, style = MaterialTheme.typography.bodySmall)
                }
            }

            if (item.manualValues.isNotEmpty()) {
                Text("Valores y rutas exactas:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                item.manualValues.forEach { mv ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mv.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text(mv.value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { onCopyToClipboard(mv.label, mv.value) }) {
                            Text("Copiar")
                        }
                    }
                }
            }

            Text(
                "Pantalla externa (RF-09): ${item.layoutPlan.summary}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            item.layoutPlan.manualInstructions.forEach { instr ->
                Text("  - $instr", style = MaterialTheme.typography.labelSmall)
            }

            item.privateDataNotice?.let { notice ->
                Text(notice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }

            if (item.errors.isNotEmpty()) {
                item.errors.forEach { err ->
                    Text("Error: $err", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BiosVerificationSection(
    state: CoreUiState,
    onRunBiosVerification: () -> Unit,
    onCopyToClipboard: (label: String, text: String) -> Unit
) {
    var selectedSystem by rememberSaveable { mutableStateOf("all") }
    val systemFilters = listOf(
        "all" to "Todos",
        "psx" to "PSX",
        "ps2" to "PS2",
        "nds" to "NDS",
        "gba" to "GBA",
        "switch" to "Switch",
        "wiiu" to "Wii U",
        "3ds" to "3DS"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Verificador de BIOS, firmware y keys (RF-11)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        stringResource(R.string.bios_privacy_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRunBiosVerification,
                        enabled = !state.isBusy
                    ) {
                        Text("Escanear raíz Emulation/ (solo lectura)")
                    }
                    state.biosReport?.let { rep ->
                        Text(
                            "Resumen: ${rep.validCount} correctos · ${rep.missingRequiredCount} faltantes obligatorios · " +
                                "${rep.mismatchCount} hash/formato incorrecto · ${rep.unverifiableCount} no verificables (privado)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                systemFilters.forEach { (id, label) ->
                    FilterChip(
                        selected = selectedSystem == id,
                        onClick = { selectedSystem = id },
                        label = { Text(label) }
                    )
                }
            }
        }

        val itemsList = state.biosReport?.results
            ?.filter { selectedSystem == "all" || it.systemId == selectedSystem }
            .orEmpty()

        if (state.biosReport == null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Pulsa \"Escanear raíz Emulation/\" para comparar nombres, tamaños y hashes (MD5/SHA-1/SHA-256) contra la base de datos de fuentes públicas citadas.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            items(itemsList, key = { it.entryId }) { item ->
                BiosResultCard(item = item, onCopyToClipboard = onCopyToClipboard)
            }
        }
    }
}

@Composable
private fun BiosResultCard(
    item: BiosCheckResult,
    onCopyToClipboard: (label: String, text: String) -> Unit
) {
    val badgeColor = when (item.status) {
        BiosCheckStatus.VALID_PRIMARY,
        BiosCheckStatus.VALID_ALTERNATIVE -> MaterialTheme.colorScheme.secondary
        BiosCheckStatus.MISSING -> if (item.required) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
        BiosCheckStatus.HASH_MISMATCH -> MaterialTheme.colorScheme.error
        BiosCheckStatus.UNVERIFIABLE_PRIVATE -> MaterialTheme.colorScheme.tertiary
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${item.systemDisplayName} · ${item.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    item.statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }
            Text(
                if (item.required) "Obligatorio" else "Opcional",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(item.detail, style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ruta destino:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        item.expectedPlacementPath,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                TextButton(onClick = { onCopyToClipboard(item.displayName, item.expectedPlacementPath) }) {
                    Text("Copiar ruta")
                }
            }
            Text(
                "Fuente: ${item.sourceCitation}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OperationLogsSection(
    state: CoreUiState,
    onExportLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Registro sanitizado (${state.operationLogs.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = onExportLogs) {
                    Text("Exportar registro")
                }
            }
        }
        items(state.operationLogs, key = { it.id }) { log ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        "${log.timestampIso} [${log.level}] (${log.category})${log.emulatorId?.let { " [$it]" } ?: ""}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (log.level) {
                            "ERROR" -> MaterialTheme.colorScheme.error
                            "WARN" -> MaterialTheme.colorScheme.tertiary
                            "SUCCESS" -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    Text(log.message, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
