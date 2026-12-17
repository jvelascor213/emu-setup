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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.phase0.probe.PackageInstallerProbe
import com.emusetup.app.phase0.ui.Phase0UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PackageInstallerTab(
    state: Phase0UiState,
    onRequestInstallPackages: () -> Unit,
    onInstallDummyAsset: (assetPath: String, operationLabel: String) -> Unit,
    onConfirmUninstallDummy: () -> Unit
) {
    var showUninstallConfirm by remember { mutableStateOf(false) }

    if (showUninstallConfirm) {
        AlertDialog(
            onDismissRequest = { showUninstallConfirm = false },
            title = { Text(stringResource(R.string.uninstall_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.uninstall_dialog_body,
                        state.dummyAppStatus.displayName,
                        state.dummyAppStatus.packageName
                    )
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showUninstallConfirm = false
                        onConfirmUninstallDummy()
                    }
                ) {
                    Text(stringResource(R.string.btn_confirm_uninstall))
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirm = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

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
                        text = stringResource(R.string.perm_install_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.perm_install_desc),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Estado: " + if (state.permissions.requestInstallPackagesGranted) {
                            stringResource(R.string.perm_granted)
                        } else {
                            stringResource(R.string.perm_denied)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.permissions.requestInstallPackagesGranted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                    if (!state.permissions.requestInstallPackagesGranted) {
                        Button(onClick = onRequestInstallPackages) {
                            Text(stringResource(R.string.btn_grant_install))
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
                        text = stringResource(R.string.probe_installer_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val dummy = state.dummyAppStatus
                    Text(
                        text = "Paquete de prueba: ${dummy.packageName}\n" +
                            "Instalado: ${dummy.installed} | Versión: ${dummy.versionName ?: "-"} (code=${dummy.versionCode ?: "-"})\n" +
                            "Cert SHA-256: ${dummy.signingCertSha256.firstOrNull()?.take(24)?.plus("...") ?: "no instalado"}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )

                    if (state.installInProgress) {
                        LinearProgressIndicator(
                            progress = { state.installProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !state.installInProgress,
                            onClick = {
                                onInstallDummyAsset(
                                    PackageInstallerProbe.ASSET_V1_SAME_SIG,
                                    "INSTALL_V1_SIG_A"
                                )
                            }
                        ) {
                            Text(stringResource(R.string.btn_install_v1))
                        }
                        Button(
                            enabled = !state.installInProgress,
                            onClick = {
                                onInstallDummyAsset(
                                    PackageInstallerProbe.ASSET_V2_SAME_SIG,
                                    "UPDATE_V2_SAME_SIG_A"
                                )
                            }
                        ) {
                            Text(stringResource(R.string.btn_update_v2_same))
                        }
                        OutlinedButton(
                            enabled = !state.installInProgress,
                            onClick = {
                                onInstallDummyAsset(
                                    PackageInstallerProbe.ASSET_V2_DIFF_SIG,
                                    "CONFLICT_V2_DIFF_SIG_B"
                                )
                            }
                        ) {
                            Text(stringResource(R.string.btn_update_v2_diff))
                        }
                        OutlinedButton(
                            enabled = dummy.installed && !state.installInProgress,
                            onClick = { showUninstallConfirm = true }
                        ) {
                            Text(stringResource(R.string.btn_uninstall_dummy))
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Registro de eventos PackageInstaller (${state.packageInstallerEvents.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        items(state.packageInstallerEvents) { ev ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "[${ev.operation}] ${ev.statusName} (code=${ev.statusCode})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall
                    )
                    ev.statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                    ev.apkSha256?.let {
                        Text(
                            "APK SHA-256: ${it.take(24)}...",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
