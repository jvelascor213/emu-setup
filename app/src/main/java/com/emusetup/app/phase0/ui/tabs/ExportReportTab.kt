package com.emusetup.app.phase0.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.BuildConfig
import com.emusetup.app.R
import com.emusetup.app.phase0.export.Phase0ReportExporter
import com.emusetup.app.phase0.model.Phase0Report
import com.emusetup.app.phase0.ui.Phase0UiState
import java.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportReportTab(
    state: Phase0UiState,
    onRedactSdUuidChange: (Boolean) -> Unit,
    onSaveJsonReport: () -> Unit,
    onShareJsonReport: () -> Unit,
    onCopyMarkdownSummary: () -> Unit
) {
    val previewMarkdown = remember(state) {
        val snapshot = Phase0Report(
            generatedAtIso = Instant.now().toString(),
            appVersionName = BuildConfig.VERSION_NAME,
            sanitizedSdUuid = state.redactSdUuidOnExport,
            deviceBuild = state.deviceBuild,
            permissions = state.permissions,
            storageVolumes = state.storageVolumes,
            directStorageProbes = state.directStorageProbes,
            safProbes = state.safProbes,
            sharedStorageProbes = state.sharedStorageProbes,
            dummyAppStatus = state.dummyAppStatus,
            packageInstallerEvents = state.packageInstallerEvents,
            displays = state.displays,
            displayHeuristic = state.displayHeuristic,
            userDualScreenConfirmation = state.userDualScreenConfirmation,
            displayHotplugEvents = state.displayHotplugEvents,
            inputDevices = state.inputDevices,
            inputHotplugEvents = state.inputHotplugEvents,
            liveInputSamples = state.liveInputSamples,
            installedEmulators = state.installedEmulators,
            capabilityMatrix = state.capabilityMatrix
        )
        Phase0ReportExporter.toMarkdownSummary(snapshot, state.redactSdUuidOnExport)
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.export_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.export_sanitize_label),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.redactSdUuidOnExport,
                            onCheckedChange = onRedactSdUuidChange
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onSaveJsonReport) {
                            Text(stringResource(R.string.btn_save_json))
                        }
                        OutlinedButton(onClick = onShareJsonReport) {
                            Text(stringResource(R.string.btn_share_json))
                        }
                        OutlinedButton(onClick = onCopyMarkdownSummary) {
                            Text(stringResource(R.string.btn_copy_summary))
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Vista previa del resumen",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = previewMarkdown,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
