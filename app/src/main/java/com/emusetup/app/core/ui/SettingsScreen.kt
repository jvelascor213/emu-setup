package com.emusetup.app.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emusetup.app.BuildConfig
import com.emusetup.app.R
import com.emusetup.app.core.update.SelfUpdateCheckResult
import com.emusetup.app.core.update.SelfUpdateReleaseInfo

internal object EmuPalette {
    val BgCanvas = Color(0xFF0B0E14)
    val RailBg = Color(0xFF0F131A)
    val CardBg = Color(0xFF121720)
    val InnerPanelBg = Color(0xFF0B0F16)
    val PillBg = Color(0xFF171E29)
    val SecondaryButtonBg = Color(0xFF192435)
    val BorderSubtle = Color(0xFF1E2735)
    val BorderStrong = Color(0xFF2B384C)
    val AccentBlue = Color(0xFF9AC5FF)
    val AccentBlueDarkText = Color(0xFF081B33)
    val AccentSelectedBg = Color(0xFF213654)
    val BadgeGreenBg = Color(0xFF122B20)
    val BadgeGreenText = Color(0xFF6EE7B7)
    val BadgeAmberBg = Color(0xFF2C2210)
    val BadgeAmberText = Color(0xFFFBBF24)
    val BadgeErrorBg = Color(0xFF2D1619)
    val BadgeErrorText = Color(0xFFF87171)
    val TextPrimary = Color(0xFFF3F6FC)
    val TextSecondary = Color(0xFF94A3B8)
}

/**
 * Pantalla de Configuración con menú lateral izquierdo:
 * - Developer (arriba): pestañas Registro y Diagnóstico F0.
 * - About (debajo): pestaña Versión con información de la app y Actualización de Emu Setup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: CoreUiState,
    onClose: () -> Unit,
    onExportLogs: () -> Unit,
    onSelfUpdateUrlChange: (String) -> Unit,
    onAllowBetaSelfUpdatesChange: (Boolean) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onRequestInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit,
    phase0Content: @Composable () -> Unit
) {
    BackHandler(onBack = onClose)

    // 0 = Developer, 1 = About
    var selectedMenu by rememberSaveable { mutableIntStateOf(0) }
    // Dentro de Developer: 0 = Registro, 1 = Diagnóstico F0
    var developerTab by rememberSaveable { mutableIntStateOf(0) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(EmuPalette.BgCanvas)
    ) {
        // Menú lateral de Configuración
        Column(
            modifier = Modifier
                .width(176.dp)
                .fillMaxHeight()
                .background(EmuPalette.RailBg)
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmuPalette.PillBg,
                    border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = EmuPalette.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
            }

            HorizontalDivider(color = EmuPalette.BorderSubtle)
            Spacer(Modifier.height(4.dp))

            SettingsSidebarItem(
                label = stringResource(R.string.settings_developer),
                subtitle = "Registro · Diagnóstico",
                icon = EmuIcons.Code,
                selected = selectedMenu == 0,
                onClick = { selectedMenu = 0 }
            )

            SettingsSidebarItem(
                label = stringResource(R.string.settings_about),
                subtitle = "Versión · Updates",
                icon = Icons.Default.Info,
                selected = selectedMenu == 1,
                onClick = { selectedMenu = 1 }
            )
        }

        VerticalDivider(color = EmuPalette.BorderSubtle)

        // Contenido derecho
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            if (selectedMenu == 0) {
                Text(
                    text = stringResource(R.string.settings_developer),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Spacer(Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DarkFilterPill(
                        label = stringResource(R.string.nav_logs),
                        selected = developerTab == 0,
                        onClick = { developerTab = 0 }
                    )
                    DarkFilterPill(
                        label = stringResource(R.string.nav_diagnostics),
                        selected = developerTab == 1,
                        onClick = { developerTab = 1 }
                    )
                }

                Spacer(Modifier.height(12.dp))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (developerTab == 0) {
                        SettingsOperationLogsContent(state = state, onExportLogs = onExportLogs)
                    } else {
                        phase0Content()
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.settings_about),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Spacer(Modifier.height(10.dp))

                // Pestaña de Versión dentro de About
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkFilterPill(
                        label = stringResource(R.string.settings_about_version_tab),
                        selected = true,
                        onClick = {}
                    )
                }

                Spacer(Modifier.height(14.dp))

                AboutVersionTabContent(
                    state = state,
                    onSelfUpdateUrlChange = onSelfUpdateUrlChange,
                    onAllowBetaSelfUpdatesChange = onAllowBetaSelfUpdatesChange,
                    onCheckSelfUpdate = onCheckSelfUpdate,
                    onRequestInstallSelfUpdate = onRequestInstallSelfUpdate
                )
            }
        }
    }
}

@Composable
private fun SettingsSidebarItem(
    label: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) EmuPalette.AccentSelectedBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, EmuPalette.AccentBlue.copy(alpha = 0.35f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) EmuPalette.AccentBlue else EmuPalette.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) EmuPalette.TextPrimary else EmuPalette.TextSecondary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmuPalette.TextSecondary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutVersionTabContent(
    state: CoreUiState,
    onSelfUpdateUrlChange: (String) -> Unit,
    onAllowBetaSelfUpdatesChange: (Boolean) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onRequestInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmuPalette.CardBg,
                border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(EmuPalette.AccentBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "E",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmuPalette.AccentBlueDarkText
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                text = "Versión ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium,
                                color = EmuPalette.AccentBlue
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaPill("Sin Shizuku")
                        MetaPill("Sin ADB")
                        MetaPill("Sin root")
                        MetaPill("Android 13+")
                    }
                    Text(
                        text = "Aplicación genérica para handhelds de emulación (1 o 2 pantallas físicas). No incluye, descarga ni enlaza BIOS, firmware, keys ni ROMs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = EmuPalette.CardBg,
                border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Actualización de Emu Setup (GitHub Releases)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmuPalette.TextPrimary
                    )
                    Text(
                        text = "Distribución fuera de Google Play: verifica SHA-256 y certificado coincidente antes de abrir PackageInstaller.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
                    )
                    OutlinedTextField(
                        value = state.selfUpdateRepoUrlInput,
                        onValueChange = onSelfUpdateUrlChange,
                        label = { Text("URL HTTPS de GitHub Releases API") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.self_update_beta_label),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                stringResource(R.string.self_update_beta_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextSecondary
                            )
                        }
                        Switch(
                            checked = state.allowBetaSelfUpdates,
                            onCheckedChange = onAllowBetaSelfUpdatesChange
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckSelfUpdate,
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmuPalette.SecondaryButtonBg,
                                contentColor = EmuPalette.TextPrimary
                            )
                        ) {
                            Text("Comprobar actualización")
                        }
                        val avail = state.selfUpdateCheck as? SelfUpdateCheckResult.UpdateAvailable
                        if (avail != null) {
                            Button(
                                onClick = { onRequestInstallSelfUpdate(avail.release) },
                                enabled = !state.isBusy,
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmuPalette.AccentBlue,
                                    contentColor = EmuPalette.AccentBlueDarkText
                                )
                            ) {
                                Text("Instalar ${avail.release.tagName}", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    when (val res = state.selfUpdateCheck) {
                        is SelfUpdateCheckResult.UpToDate -> Text(
                            "Al día: v${res.currentVersion} (último release ${res.latestTag}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.BadgeGreenText
                        )
                        is SelfUpdateCheckResult.UpdateAvailable -> Text(
                            "Disponible ${res.release.tagName}${if (res.release.isPrerelease) " [BETA / PRE-RELEASE]" else ""} (${res.release.apkName})${if (res.release.isMajorIncompatible) " — CAMBIO MAYOR" else ""}:\n${res.release.releaseNotesSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.release.isMajorIncompatible) EmuPalette.BadgeErrorText else EmuPalette.AccentBlue
                        )
                        is SelfUpdateCheckResult.PrivateOrNoPublicRelease -> Text(
                            res.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.BadgeAmberText
                        )
                        is SelfUpdateCheckResult.Error -> Text(
                            res.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.BadgeErrorText
                        )
                        null -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsOperationLogsContent(
    state: CoreUiState,
    onExportLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Button(
                    onClick = onExportLogs,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmuPalette.AccentBlue,
                        contentColor = EmuPalette.AccentBlueDarkText
                    )
                ) {
                    Text("Exportar registro", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        items(state.operationLogs, key = { it.id }) { log ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = EmuPalette.CardBg,
                border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "${log.timestampIso} [${log.level}] (${log.category})${log.emulatorId?.let { " [$it]" } ?: ""}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (log.level) {
                            "ERROR" -> EmuPalette.BadgeErrorText
                            "WARN" -> EmuPalette.BadgeAmberText
                            "SUCCESS" -> EmuPalette.BadgeGreenText
                            else -> EmuPalette.AccentBlue
                        }
                    )
                    Text(log.message, style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextPrimary)
                }
            }
        }
    }
}

@Composable
internal fun DarkFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (selected) EmuPalette.AccentSelectedBg else EmuPalette.PillBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) EmuPalette.AccentBlue.copy(alpha = 0.55f) else EmuPalette.BorderSubtle
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color(0xFFD8E9FF) else EmuPalette.TextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun MetaPill(
    text: String,
    monospace: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = EmuPalette.PillBg,
        border = BorderStroke(1.dp, EmuPalette.BorderSubtle)
    ) {
        Text(
            text = text,
            fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            style = MaterialTheme.typography.labelSmall,
            color = EmuPalette.TextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
