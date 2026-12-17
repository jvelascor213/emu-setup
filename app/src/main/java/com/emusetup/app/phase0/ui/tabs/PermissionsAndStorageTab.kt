package com.emusetup.app.phase0.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.phase0.ui.Phase0UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionsAndStorageTab(
    state: Phase0UiState,
    onRequestManageStorage: () -> Unit,
    onRunDirectProbe: () -> Unit,
    onRunSharedProbe: () -> Unit,
    onLaunchSafProbe: (String?) -> Unit
) {
    val firstInstalledPkg = state.installedEmulators
        .firstOrNull { it.installed }?.packageName
        ?: "dev.eden.eden_emulator"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.perm_storage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.perm_storage_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Estado: " + if (state.permissions.manageExternalStorageGranted) {
                            stringResource(R.string.perm_granted)
                        } else {
                            stringResource(R.string.perm_denied)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.permissions.manageExternalStorageGranted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                    if (!state.permissions.manageExternalStorageGranted) {
                        Button(onClick = onRequestManageStorage) {
                            Text(stringResource(R.string.btn_grant_storage))
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.probe_android_data_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onRunDirectProbe) {
                            Text(stringResource(R.string.btn_run_direct_probe))
                        }
                        OutlinedButton(onClick = { onLaunchSafProbe(null) }) {
                            Text(stringResource(R.string.btn_run_saf_root_probe))
                        }
                        OutlinedButton(onClick = { onLaunchSafProbe(firstInstalledPkg) }) {
                            Text(stringResource(R.string.btn_run_saf_pkg_probe, firstInstalledPkg))
                        }
                        OutlinedButton(onClick = onRunSharedProbe) {
                            Text(stringResource(R.string.btn_run_shared_probe))
                        }
                    }
                }
            }
        }

        if (state.directStorageProbes.isNotEmpty()) {
            item {
                Text(
                    text = "Resultados directos (Android/data)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            items(state.directStorageProbes) { p ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(p.targetPath, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "perm=${p.manageExternalStorageGranted} | exists=${p.exists} | canRead=${p.canRead} | canWrite=${p.canWrite} | listNull=${p.listFilesReturnedNull} (n=${p.listFilesCount}) | createOk=${p.createFileSucceeded}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        p.errorType?.let {
                            Text(
                                "Error: $it — ${p.errorMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        if (state.safProbes.isNotEmpty()) {
            item {
                Text(
                    text = "Resultados SAF (ACTION_OPEN_DOCUMENT_TREE)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            items(state.safProbes) { s ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${s.requestedInitialPath} -> ${s.outcome}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        s.returnedTreeUri?.let {
                            Text("URI: $it", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                        }
                        s.errorMessage?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (state.sharedStorageProbes.isNotEmpty()) {
            item {
                Text(
                    text = "Escritura en almacenamiento compartido (fuera de Android/data)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            items(state.sharedStorageProbes) { p ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(p.targetPath, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "createFileSucceeded=${p.createFileSucceeded} | err=${p.errorType ?: "ninguno"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.probe_volumes_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(state.storageVolumes) { vol ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${vol.description} (${if (vol.isPrimary) "Principal" else if (vol.isRemovable) "Extraíble/microSD" else "Secundario"})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Ruta: ${vol.directoryPath ?: "null"} | UUID: ${vol.uuid ?: "null"} | Estado: ${vol.state}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    val freeGb = vol.availableBytes?.let { "%.2f GB".format(it / 1_073_741_824.0) } ?: "?"
                    val totalGb = vol.totalBytes?.let { "%.2f GB".format(it / 1_073_741_824.0) } ?: "?"
                    Text(
                        text = "Espacio: $freeGb libres de $totalGb | canWrite=${vol.canWriteRoot} | emulado=${vol.isEmulated}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (vol.detectedKnownDirs.isNotEmpty()) {
                        Text(
                            text = "Carpetas existentes: ${vol.detectedKnownDirs.joinToString()}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
