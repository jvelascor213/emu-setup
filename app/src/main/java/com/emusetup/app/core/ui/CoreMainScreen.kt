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
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VersionCompatibilityStatus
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
    onExportLogs: () -> Unit,
    phase0Content: @Composable () -> Unit
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    val sections = listOf(
        stringResource(R.string.nav_home),
        stringResource(R.string.nav_emulators),
        stringResource(R.string.nav_logs),
        stringResource(R.string.nav_diagnostics)
    )

    var pendingUninstall by remember { mutableStateOf<Pair<String, String>?>(null) }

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

            if (selectedSection == 3) {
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
                    onDualConfirmChange = onDualConfirmChange
                )
                1 -> EmulatorsCatalogSection(
                    state = state,
                    onAzaharGooglePlayChange = onAzaharGooglePlayChange,
                    onIncludeOptionalChange = onIncludeOptionalChange,
                    onResolveRelease = onResolveRelease,
                    onEnqueueDownload = onEnqueueDownload,
                    onInstallVerifiedApk = onInstallVerifiedApk,
                    onRequestUninstall = { emuId, pkgId -> pendingUninstall = emuId to pkgId },
                    onLaunchEmulator = onLaunchEmulator
                )
                2 -> OperationLogsSection(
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
    onDualConfirmChange: (TriState) -> Unit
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
                                Button(onClick = { onEnqueueDownload(row.entry.id) }) {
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
