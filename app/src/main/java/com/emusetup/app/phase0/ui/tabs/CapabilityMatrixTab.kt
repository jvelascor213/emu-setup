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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.phase0.model.CapabilityMatrixEntry
import com.emusetup.app.phase0.model.ConfigLocation
import com.emusetup.app.phase0.model.ConfigTier
import com.emusetup.app.phase0.model.InstalledPackageRecord
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.ui.Phase0UiState

@Composable
fun CapabilityMatrixTab(
    state: Phase0UiState,
    onUpdateEntry: (CapabilityMatrixEntry) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.matrix_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.matrix_intro),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        items(state.capabilityMatrix, key = { it.emulatorId }) { entry ->
            val pkg = state.installedEmulators.firstOrNull { it.id == entry.emulatorId }
            EmulatorCapabilityCard(
                entry = entry,
                pkg = pkg,
                onUpdate = onUpdateEntry,
                onLaunchEmulator = onLaunchEmulator
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorCapabilityCard(
    entry: CapabilityMatrixEntry,
    pkg: InstalledPackageRecord?,
    onUpdate: (CapabilityMatrixEntry) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    var expanded by rememberSaveable(entry.emulatorId) { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.emulatorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${entry.packageName} · " + if (pkg?.installed == true) {
                            "${stringResource(R.string.emulator_installed)} v${pkg.versionName ?: "?"}"
                        } else {
                            stringResource(R.string.emulator_not_installed)
                        },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    pkg?.signingCertSha256?.firstOrNull()?.let { cert ->
                        Text(
                            text = "Cert SHA-256: ${cert.take(20)}...",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = "Hipótesis: ${entry.hypothesisTier} | Sugerido: ${entry.suggestedTier} | Confirmado: ${entry.confirmedTier}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Ocultar" else "Evaluar")
                }
            }

            if (expanded) {
                if (pkg?.installed == true) {
                    Button(onClick = { onLaunchEmulator(entry.packageName) }) {
                        Text(stringResource(R.string.btn_open_emulator))
                    }
                }

                Text(
                    text = "Procedimiento manual guiado:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                entry.testChecklistSteps.forEach { step ->
                    Text(step, style = MaterialTheme.typography.bodySmall)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = entry.tested,
                        onCheckedChange = { onUpdate(entry.copy(tested = it)) }
                    )
                    Text("Prueba completada en hardware real", style = MaterialTheme.typography.bodySmall)
                }

                Text("¿Dónde guarda su config principal?", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConfigLocation.entries.forEach { loc ->
                        FilterChip(
                            selected = entry.configLocation == loc,
                            onClick = { onUpdate(entry.copy(configLocation = loc, tested = true)) },
                            label = { Text(loc.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                TriStateSelector(
                    label = "¿Permite elegir carpeta de datos en almacenamiento compartido?",
                    value = entry.supportsCustomDataDirInSharedStorage,
                    onChange = { onUpdate(entry.copy(supportsCustomDataDirInSharedStorage = it, tested = true)) }
                )

                TriStateSelector(
                    label = "¿Permite importar/cargar config desde almacenamiento compartido?",
                    value = entry.supportsConfigImportFromSharedStorage,
                    onChange = { onUpdate(entry.copy(supportsConfigImportFromSharedStorage = it, tested = true)) }
                )

                TriStateSelector(
                    label = "¿Permite instalar drivers Turnip desde Emulation/drivers/?",
                    value = entry.supportsGpuDriverInstallFromSharedStorage,
                    onChange = { onUpdate(entry.copy(supportsGpuDriverInstallFromSharedStorage = it, tested = true)) }
                )

                TriStateSelector(
                    label = "¿Respeta rutas de ROMs/BIOS en almacenamiento compartido/microSD?",
                    value = entry.respectsConfigurableRomBiosPaths,
                    onChange = { onUpdate(entry.copy(respectsConfigurableRomBiosPaths = it, tested = true)) }
                )

                Text("Nivel config_tier confirmado:", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConfigTier.entries.forEach { tier ->
                        FilterChip(
                            selected = entry.confirmedTier == tier,
                            onClick = { onUpdate(entry.copy(confirmedTier = tier, tested = true)) },
                            label = { Text(tier.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = entry.observedConfigPaths,
                    onValueChange = { onUpdate(entry.copy(observedConfigPaths = it)) },
                    label = { Text("Rutas observadas (ej. /sdcard/Azahar/config/config.ini)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = entry.notes,
                    onValueChange = { onUpdate(entry.copy(notes = it)) },
                    label = { Text("Notas / pasos exactos observados en el emulador") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriStateSelector(
    label: String,
    value: TriState,
    onChange: (TriState) -> Unit
) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TriState.entries.forEach { option ->
            FilterChip(
                selected = value == option,
                onClick = { onChange(option) },
                label = { Text(option.name, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}
