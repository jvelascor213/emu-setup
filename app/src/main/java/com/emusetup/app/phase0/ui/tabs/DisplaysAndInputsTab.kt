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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.ui.Phase0UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplaysAndInputsTab(
    state: Phase0UiState,
    onDualConfirmChange: (TriState) -> Unit
) {
    val gamepads = state.inputDevices.filter { it.isGamepadOrJoystick }
    val otherInputs = state.inputDevices.filterNot { it.isGamepadOrJoystick }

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
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.probe_displays_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val b = state.deviceBuild
                    Text(
                        text = "Build: ${b.manufacturer} / ${b.brand} / ${b.model} (device=${b.device}, product=${b.product}, hw=${b.hardware}, board=${b.board})\n" +
                            "Android ${b.androidRelease} (SDK ${b.sdkInt}, patch ${b.securityPatch}) | ABIs: ${b.supportedAbis.joinToString()}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "Heurística: ${state.displayHeuristic.classification} (confianza=${state.displayHeuristic.confidence})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    state.displayHeuristic.reasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = stringResource(R.string.dual_confirm_question),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.userDualScreenConfirmation == TriState.YES,
                            onClick = { onDualConfirmChange(TriState.YES) },
                            label = { Text(stringResource(R.string.dual_confirm_yes)) }
                        )
                        FilterChip(
                            selected = state.userDualScreenConfirmation == TriState.NO,
                            onClick = { onDualConfirmChange(TriState.NO) },
                            label = { Text(stringResource(R.string.dual_confirm_no)) }
                        )
                        FilterChip(
                            selected = state.userDualScreenConfirmation == TriState.UNKNOWN,
                            onClick = { onDualConfirmChange(TriState.UNKNOWN) },
                            label = { Text(stringResource(R.string.dual_confirm_unset)) }
                        )
                    }
                }
            }
        }

        items(state.displays) { d ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Display #${d.displayId} — ${d.name}",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${d.activeMode.physicalWidth}x${d.activeMode.physicalHeight} @ ${"%.1f".format(d.activeMode.refreshRate)} Hz | dpi=${d.densityDpi} | rot=${d.rotation} | ${d.stateLabel}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "PresentationCat=${d.inPresentationCategory} | Flags(${d.flags})=${d.decodedFlags.joinToString()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val pInfo = d.deviceProductInfo
                    Text(
                        text = if (pInfo != null) {
                            "DeviceProductInfo: sink=${pInfo.connectionToSinkLabel} (${pInfo.connectionToSinkType}), pnp=${pInfo.manufacturerPnpId}, prod=${pInfo.productId}, name=${pInfo.name}"
                        } else {
                            "DeviceProductInfo: null"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        item {
            Text(
                text = "${stringResource(R.string.probe_inputs_title)} — Gamepads/Joysticks (${gamepads.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(gamepads) { g ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "#${g.id} ${g.name} (ctrl=${g.controllerNumber})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "VID=0x${g.vendorId.toString(16).padStart(4, '0')} PID=0x${g.productId.toString(16).padStart(4, '0')} | external=${g.isExternal} | virtual=${g.isVirtual} | vibrators=${g.vibratorCount}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "Descriptor: ${g.descriptor}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        text = "Sources: ${g.decodedSources.joinToString()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val axes = g.motionRanges.map { "${it.axisName}(${it.axis})" }.distinct()
                    Text(
                        text = "Ejes (${axes.size}): ${axes.joinToString()}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Captura en vivo de botones y ejes (${state.liveInputSamples.size})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = stringResource(R.string.live_input_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    state.liveInputSamples.take(8).forEach { s ->
                        Text(
                            text = "${s.eventKind} ${s.label} (${s.codeOrAxis}) val=${"%.2f".format(s.value)} — ${s.deviceName}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Otros InputDevice detectados (${otherInputs.size}) — incluidos en el JSON exportado",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
