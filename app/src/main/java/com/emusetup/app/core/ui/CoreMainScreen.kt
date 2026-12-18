package com.emusetup.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emusetup.app.BuildConfig
import com.emusetup.app.R
import com.emusetup.app.core.bios.BiosCheckResult
import com.emusetup.app.core.bios.BiosCheckStatus
import com.emusetup.app.core.config.EmulatorExecutionStatus
import com.emusetup.app.core.config.EmulatorTierSummary
import com.emusetup.app.core.i18n.AppLanguage
import com.emusetup.app.core.i18n.ProvideAppLanguage
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VersionCompatibilityStatus
import com.emusetup.app.core.saves.LocalSaveBackupItem
import com.emusetup.app.core.saves.SaveBackupScope
import com.emusetup.app.core.storage.BackupMetadata
import com.emusetup.app.core.storage.StorageRootStatus
import com.emusetup.app.core.update.SelfUpdateReleaseInfo
import com.emusetup.app.phase0.model.StorageVolumeRecord
import com.emusetup.app.phase0.model.TriState

private data class NavRailDestination(
    val label: String,
    val title: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoreMainScreen(
    state: CoreUiState,
    onRefresh: () -> Unit,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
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
    onRefreshSaves: () -> Unit,
    onEnsureOrderedSaveFolders: () -> Unit,
    onPickCustomSaveDir: () -> Unit,
    onClearCustomSaveDir: () -> Unit,
    onExportSavesLocal: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onExportSavesToDrive: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onShareSavesZip: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onImportSavesFromPicker: () -> Unit,
    onImportLocalSaveBackup: (LocalSaveBackupItem) -> Unit,
    onShareLocalSaveBackup: (LocalSaveBackupItem) -> Unit,
    onSelfUpdateUrlChange: (String) -> Unit,
    onAllowBetaSelfUpdatesChange: (Boolean) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit,
    onCopyToClipboard: (label: String, text: String) -> Unit,
    onRestoreBackup: (BackupMetadata) -> Unit,
    onExportLogs: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit = {},
    phase0Content: @Composable () -> Unit
) {
    ProvideAppLanguage(language = state.appLanguage) {
        CoreMainScreenContent(
            state = state,
            onRefresh = onRefresh,
            onRequestManageStorage = onRequestManageStorage,
            onRequestInstallPackages = onRequestInstallPackages,
            onDualConfirmChange = onDualConfirmChange,
            onAzaharGooglePlayChange = onAzaharGooglePlayChange,
            onIncludeOptionalChange = onIncludeOptionalChange,
            onResolveRelease = onResolveRelease,
            onEnqueueDownload = onEnqueueDownload,
            onInstallVerifiedApk = onInstallVerifiedApk,
            onConfirmUninstall = onConfirmUninstall,
            onLaunchEmulator = onLaunchEmulator,
            onSelectVolume = onSelectVolume,
            onBuildEmulationTree = onBuildEmulationTree,
            onGenerateStagedConfigs = onGenerateStagedConfigs,
            onApplyTieredConfiguration = onApplyTieredConfiguration,
            onRefreshControllers = onRefreshControllers,
            onSetPreferredPlayer1 = onSetPreferredPlayer1,
            onRunBiosVerification = onRunBiosVerification,
            onRefreshSaves = onRefreshSaves,
            onEnsureOrderedSaveFolders = onEnsureOrderedSaveFolders,
            onPickCustomSaveDir = onPickCustomSaveDir,
            onClearCustomSaveDir = onClearCustomSaveDir,
            onExportSavesLocal = onExportSavesLocal,
            onExportSavesToDrive = onExportSavesToDrive,
            onShareSavesZip = onShareSavesZip,
            onImportSavesFromPicker = onImportSavesFromPicker,
            onImportLocalSaveBackup = onImportLocalSaveBackup,
            onShareLocalSaveBackup = onShareLocalSaveBackup,
            onSelfUpdateUrlChange = onSelfUpdateUrlChange,
            onAllowBetaSelfUpdatesChange = onAllowBetaSelfUpdatesChange,
            onCheckSelfUpdate = onCheckSelfUpdate,
            onInstallSelfUpdate = onInstallSelfUpdate,
            onCopyToClipboard = onCopyToClipboard,
            onRestoreBackup = onRestoreBackup,
            onExportLogs = onExportLogs,
            onLanguageChange = onLanguageChange,
            phase0Content = phase0Content
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoreMainScreenContent(
    state: CoreUiState,
    onRefresh: () -> Unit,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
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
    onRefreshSaves: () -> Unit,
    onEnsureOrderedSaveFolders: () -> Unit,
    onPickCustomSaveDir: () -> Unit,
    onClearCustomSaveDir: () -> Unit,
    onExportSavesLocal: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onExportSavesToDrive: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onShareSavesZip: (scope: SaveBackupScope, emulatorId: String?, gameId: String?) -> Unit,
    onImportSavesFromPicker: () -> Unit,
    onImportLocalSaveBackup: (LocalSaveBackupItem) -> Unit,
    onShareLocalSaveBackup: (LocalSaveBackupItem) -> Unit,
    onSelfUpdateUrlChange: (String) -> Unit,
    onAllowBetaSelfUpdatesChange: (Boolean) -> Unit,
    onCheckSelfUpdate: () -> Unit,
    onInstallSelfUpdate: (SelfUpdateReleaseInfo) -> Unit,
    onCopyToClipboard: (label: String, text: String) -> Unit,
    onRestoreBackup: (BackupMetadata) -> Unit,
    onExportLogs: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    phase0Content: @Composable () -> Unit
) {
    // Orden lógico de uso: 0 Inicio, 1 Carpetas, 2 Emuladores, 3 Mandos, 4 Configurar, 5 BIOS / Keys, 6 Saves
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showQuickGuide by rememberSaveable { mutableStateOf(false) }

    val destinations = listOf(
        NavRailDestination(stringResource(R.string.nav_home), stringResource(R.string.nav_home), EmuIcons.Home),
        NavRailDestination(stringResource(R.string.nav_folders_short), stringResource(R.string.nav_folders), EmuIcons.Folder),
        NavRailDestination(stringResource(R.string.nav_emulators), stringResource(R.string.nav_emulators), EmuIcons.Cpu),
        NavRailDestination(stringResource(R.string.nav_controllers), stringResource(R.string.nav_controllers), EmuIcons.Gamepad),
        NavRailDestination(stringResource(R.string.nav_summary_short), stringResource(R.string.nav_summary), EmuIcons.Sliders),
        NavRailDestination(stringResource(R.string.nav_bios), stringResource(R.string.nav_bios), EmuIcons.Key),
        NavRailDestination(stringResource(R.string.nav_saves), stringResource(R.string.nav_saves), EmuIcons.SaveDisk)
    )

    var pendingUninstall by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingRestore by remember { mutableStateOf<BackupMetadata?>(null) }
    var pendingIncompatibleDownload by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingMajorSelfUpdate by remember { mutableStateOf<SelfUpdateReleaseInfo?>(null) }

    pendingIncompatibleDownload?.let { (emuId, warningText) ->
        AlertDialog(
            onDismissRequest = { pendingIncompatibleDownload = null },
            title = { Text(stringResource(R.string.dialog_incompatible_title)) },
            text = { Text(stringResource(R.string.dialog_incompatible_body, warningText)) },
            confirmButton = {
                Button(onClick = {
                    pendingIncompatibleDownload = null
                    onEnqueueDownload(emuId)
                }) { Text(stringResource(R.string.dialog_continue_anyway)) }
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
            title = { Text(stringResource(R.string.dialog_major_update_title)) },
            text = { Text(stringResource(R.string.dialog_major_update_body, rel.tagName)) },
            confirmButton = {
                Button(onClick = {
                    pendingMajorSelfUpdate = null
                    onInstallSelfUpdate(rel)
                }) { Text(stringResource(R.string.dialog_download_and_install)) }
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
            title = { Text(stringResource(R.string.dialog_restore_backup_title)) },
            text = { Text(stringResource(R.string.dialog_restore_backup_body, meta.backupId, meta.originalPath)) },
            confirmButton = {
                Button(onClick = {
                    pendingRestore = null
                    onRestoreBackup(meta)
                }) { Text(stringResource(R.string.common_restore)) }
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
                ) { Text(stringResource(R.string.btn_confirm_uninstall)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingUninstall = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showQuickGuide) {
        QuickGuideDialog(
            onDismiss = { showQuickGuide = false },
            onNavigateToTab = { tabIdx -> selectedSection = tabIdx },
            onOpenSettings = { showSettings = true }
        )
    }

    if (showSettings) {
        SettingsScreen(
            state = state,
            onClose = { showSettings = false },
            onLanguageChange = onLanguageChange,
            onExportLogs = onExportLogs,
            onSelfUpdateUrlChange = onSelfUpdateUrlChange,
            onAllowBetaSelfUpdatesChange = onAllowBetaSelfUpdatesChange,
            onCheckSelfUpdate = onCheckSelfUpdate,
            onRequestInstallSelfUpdate = { rel ->
                if (rel.isMajorIncompatible) pendingMajorSelfUpdate = rel else onInstallSelfUpdate(rel)
            },
            phase0Content = phase0Content
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(EmuPalette.BgCanvas)
    ) {
        // Rail lateral izquierdo inspirado en la maqueta
        Column(
            modifier = Modifier
                .width(82.dp)
                .fillMaxHeight()
                .background(EmuPalette.RailBg)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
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

            Spacer(Modifier.height(6.dp))

            destinations.forEachIndexed { idx, dest ->
                val selected = selectedSection == idx
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { selectedSection = idx }
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(if (selected) EmuPalette.AccentSelectedBg else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.label,
                            tint = if (selected) EmuPalette.AccentBlue else EmuPalette.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = dest.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) EmuPalette.TextPrimary else EmuPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        VerticalDivider(color = EmuPalette.BorderSubtle)

        // Área principal de contenido
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Cabecera superior con título, badges y botones flotantes Refresh + Engrane (Configuración)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = destinations[selectedSection].title,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmuPalette.TextPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaPill("v${BuildConfig.VERSION_NAME}", monospace = true)
                        MetaPill(stringResource(R.string.badge_direct_download))
                        MetaPill(
                            if (state.allowBetaSelfUpdates) {
                                stringResource(R.string.badge_beta_active)
                            } else {
                                stringResource(R.string.badge_beta_optional)
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FloatingTopCircleButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.btn_refresh),
                        onClick = onRefresh
                    )
                    FloatingTopCircleButton(
                        icon = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        onClick = { showSettings = true }
                    )
                }
            }

            if (state.permissions.limitedModeActive) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmuPalette.BadgeAmberBg,
                    border = BorderStroke(1.dp, EmuPalette.BadgeAmberText.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.perm_limited_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.BadgeAmberText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            state.bannerMessage?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EmuPalette.AccentSelectedBg.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, EmuPalette.AccentBlue.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedSection) {
                    0 -> HomeWizardSection(
                        state = state,
                        onOpenGuide = { showQuickGuide = true },
                        onNavigateToTab = { tabIdx -> selectedSection = tabIdx },
                        onRequestManageStorage = onRequestManageStorage,
                        onRequestInstallPackages = onRequestInstallPackages,
                        onDualConfirmChange = onDualConfirmChange
                    )
                    1 -> FoldersTemplatesBackupsSection(
                        state = state,
                        onSelectVolume = onSelectVolume,
                        onBuildEmulationTree = onBuildEmulationTree,
                        onGenerateStagedConfigs = onGenerateStagedConfigs,
                        onRequestRestoreBackup = { pendingRestore = it }
                    )
                    2 -> EmulatorsCatalogSection(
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
                    6 -> SavesManagerSection(
                        state = state,
                        onSelectVolume = onSelectVolume,
                        onRefreshSaves = onRefreshSaves,
                        onEnsureOrderedSaveFolders = onEnsureOrderedSaveFolders,
                        onPickCustomSaveDir = onPickCustomSaveDir,
                        onClearCustomSaveDir = onClearCustomSaveDir,
                        onExportLocal = onExportSavesLocal,
                        onExportToDrive = onExportSavesToDrive,
                        onShareZip = onShareSavesZip,
                        onImportFromPicker = onImportSavesFromPicker,
                        onImportLocalBackup = onImportLocalSaveBackup,
                        onShareLocalBackup = onShareLocalSaveBackup,
                        onLaunchEmulator = onLaunchEmulator
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingTopCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = EmuPalette.CardBg,
        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
        shadowElevation = 4.dp,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = EmuPalette.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DarkSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = EmuPalette.CardBg,
        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeWizardSection(
    state: CoreUiState,
    onOpenGuide: () -> Unit,
    onNavigateToTab: (Int) -> Unit,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
    onDualConfirmChange: (TriState) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkSectionCard {
                Text(
                    stringResource(R.string.home_welcome_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Text(
                    stringResource(R.string.home_welcome_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onOpenGuide,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmuPalette.AccentBlue,
                            contentColor = EmuPalette.AccentBlueDarkText
                        )
                    ) {
                        Text(stringResource(R.string.btn_open_quick_guide), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onNavigateToTab(1) },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = EmuPalette.SecondaryButtonBg,
                            contentColor = EmuPalette.TextPrimary
                        )
                    ) { Text(stringResource(R.string.home_shortcut_folders)) }
                    OutlinedButton(
                        onClick = { onNavigateToTab(2) },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = EmuPalette.SecondaryButtonBg,
                            contentColor = EmuPalette.TextPrimary
                        )
                    ) { Text(stringResource(R.string.home_shortcut_emulators)) }
                }
            }
        }

        item {
            DarkSectionCard {
                Text(stringResource(R.string.home_step1_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                Text(
                    stringResource(R.string.home_step1_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                val activeLabel = stringResource(R.string.home_perm_active)
                val pendingLabel = stringResource(R.string.home_perm_pending)
                Text(
                    stringResource(R.string.home_perm_files_status, if (state.permissions.manageExternalStorageGranted) activeLabel else pendingLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.permissions.manageExternalStorageGranted) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText
                )
                Text(
                    stringResource(R.string.home_perm_install_status, if (state.permissions.requestInstallPackagesGranted) activeLabel else pendingLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.permissions.requestInstallPackagesGranted) EmuPalette.BadgeGreenText else EmuPalette.BadgeAmberText
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRequestManageStorage,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmuPalette.AccentBlue, contentColor = EmuPalette.AccentBlueDarkText)
                    ) {
                        Text(stringResource(R.string.btn_grant_storage), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onRequestInstallPackages,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = EmuPalette.SecondaryButtonBg, contentColor = EmuPalette.TextPrimary)
                    ) {
                        Text(stringResource(R.string.btn_grant_install))
                    }
                }
            }
        }

        item {
            DarkSectionCard {
                Text(stringResource(R.string.home_step2_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                val p = state.resolvedProfile
                if (p != null) {
                    Text(
                        stringResource(R.string.home_detected_console, p.profile.displayName),
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmuPalette.AccentBlue
                    )
                    Text(
                        stringResource(R.string.home_detected_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
                    )
                }
                Text(stringResource(R.string.dual_confirm_question), style = MaterialTheme.typography.labelMedium, color = EmuPalette.TextPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkFilterPill(
                        label = stringResource(R.string.dual_confirm_yes),
                        selected = state.userDualConfirmation == TriState.YES,
                        onClick = { onDualConfirmChange(TriState.YES) }
                    )
                    DarkFilterPill(
                        label = stringResource(R.string.dual_confirm_no),
                        selected = state.userDualConfirmation == TriState.NO,
                        onClick = { onDualConfirmChange(TriState.NO) }
                    )
                    DarkFilterPill(
                        label = stringResource(R.string.home_detect_auto),
                        selected = state.userDualConfirmation == TriState.UNKNOWN,
                        onClick = { onDualConfirmChange(TriState.UNKNOWN) }
                    )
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
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // 0 = Todos, 1 = Instalados, 2 = Con actualización
    var filterMode by rememberSaveable { mutableIntStateOf(0) }
    // true = Cuadrícula (actual por defecto), false = Lista detallada
    var isGridView by rememberSaveable { mutableStateOf(true) }

    val filteredRows = remember(state.catalogRows, searchQuery, filterMode) {
        state.catalogRows.filter { row ->
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                row.entry.name.contains(q, ignoreCase = true) ||
                row.entry.systemIds.any { it.contains(q, ignoreCase = true) } ||
                ((row.variantResolution as? VariantResolution.Selected)?.variant?.packageId?.contains(q, ignoreCase = true) == true)

            val isInstalled = row.installedRecord?.installed == true
            val hasUpdate = isInstalled && row.showDownloadButton
            val matchesFilter = when (filterMode) {
                1 -> isInstalled
                2 -> hasUpdate
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        val chunkedRows = remember(filteredRows, columns) { filteredRows.chunked(columns) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.emulators_search_placeholder), color = EmuPalette.TextSecondary) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = EmuPalette.TextSecondary)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = EmuPalette.CardBg,
                            unfocusedContainerColor = EmuPalette.CardBg,
                            focusedBorderColor = EmuPalette.AccentBlue.copy(alpha = 0.6f),
                            unfocusedBorderColor = EmuPalette.BorderSubtle,
                            focusedTextColor = EmuPalette.TextPrimary,
                            unfocusedTextColor = EmuPalette.TextPrimary
                        ),
                        modifier = Modifier.width(240.dp)
                    )
                    DarkFilterPill(stringResource(R.string.common_all), selected = filterMode == 0, onClick = { filterMode = 0 })
                    DarkFilterPill(stringResource(R.string.emulators_filter_installed), selected = filterMode == 1, onClick = { filterMode = 1 })
                    DarkFilterPill(stringResource(R.string.emulators_filter_updates), selected = filterMode == 2, onClick = { filterMode = 2 })
                    DarkFilterPill(
                        label = stringResource(R.string.emulators_filter_azahar_play),
                        selected = state.useAzaharGooglePlay,
                        onClick = { onAzaharGooglePlayChange(!state.useAzaharGooglePlay) }
                    )
                    DarkFilterPill(
                        label = stringResource(R.string.emulators_filter_optional),
                        selected = state.includeOptionalEmulators,
                        onClick = { onIncludeOptionalChange(!state.includeOptionalEmulators) }
                    )
                    // Selector de vista: Cuadrícula vs Lista detallada
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = EmuPalette.PillBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ViewModeSegmentButton(
                                label = stringResource(R.string.emulators_view_grid),
                                icon = EmuIcons.Grid,
                                selected = isGridView,
                                onClick = { isGridView = true }
                            )
                            ViewModeSegmentButton(
                                label = stringResource(R.string.emulators_view_list),
                                icon = EmuIcons.ListView,
                                selected = !isGridView,
                                onClick = { isGridView = false }
                            )
                        }
                    }
                }
            }

            if (filteredRows.isEmpty()) {
                item {
                    DarkSectionCard {
                        Text(
                            stringResource(R.string.emulators_empty_filter),
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmuPalette.TextSecondary
                        )
                    }
                }
            } else if (isGridView) {
                items(chunkedRows) { rowPair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        rowPair.forEach { row ->
                            EmulatorShowcaseCard(
                                row = row,
                                modifier = Modifier.weight(1f),
                                onResolveRelease = onResolveRelease,
                                onEnqueueDownload = onEnqueueDownload,
                                onRequestIncompatibleDownload = onRequestIncompatibleDownload,
                                onInstallVerifiedApk = onInstallVerifiedApk,
                                onRequestUninstall = onRequestUninstall,
                                onLaunchEmulator = onLaunchEmulator
                            )
                        }
                        if (rowPair.size < columns) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(filteredRows, key = { it.entry.id }) { row ->
                    EmulatorDetailedListCard(
                        row = row,
                        onResolveRelease = onResolveRelease,
                        onEnqueueDownload = onEnqueueDownload,
                        onRequestIncompatibleDownload = onRequestIncompatibleDownload,
                        onInstallVerifiedApk = onInstallVerifiedApk,
                        onRequestUninstall = onRequestUninstall,
                        onLaunchEmulator = onLaunchEmulator
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) EmuPalette.AccentSelectedBg else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, EmuPalette.AccentBlue.copy(alpha = 0.5f)) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) EmuPalette.AccentBlue else EmuPalette.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color(0xFFD8E9FF) else EmuPalette.TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorDetailedListCard(
    row: EmulatorCatalogRow,
    onResolveRelease: (String, Boolean) -> Unit,
    onEnqueueDownload: (String) -> Unit,
    onRequestIncompatibleDownload: (String, String) -> Unit,
    onInstallVerifiedApk: (String) -> Unit,
    onRequestUninstall: (String, String) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    val avatarColor = remember(row.entry.id) { avatarTintFor(row.entry.id) }
    val avatarLetter = remember(row.entry.name) { row.entry.name.firstOrNull()?.toString() ?: "E" }
    val multiSystemLabel = stringResource(R.string.emulators_system_multisystem)
    val fallbackSystemLabel = stringResource(R.string.emulators_system_fallback)
    val systemLabel = remember(row.entry.systemIds, multiSystemLabel, fallbackSystemLabel) {
        prettySystemName(row.entry.systemIds, multiSystemLabel, fallbackSystemLabel)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = EmuPalette.CardBg,
        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Fila superior: Avatar + Nombre/Sistema + Nivel + Estado
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(avatarColor.first),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = avatarLetter,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = avatarColor.second
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmuPalette.TextPrimary
                        )
                        Text(
                            text = stringResource(
                                R.string.emulators_evidence_line,
                                systemLabel,
                                row.entry.configTierEvidence.status,
                                row.entry.configTierEvidence.summary
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                val isInstalled = row.installedRecord?.installed == true
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    MetaPill(stringResource(R.string.emulators_tier_pill, row.entry.configTier))
                    val (pillBg, pillText, pillLabel) = when {
                        isInstalled && row.showDownloadButton -> Triple(
                            EmuPalette.AccentSelectedBg,
                            EmuPalette.AccentBlue,
                            stringResource(R.string.emulators_status_update)
                        )
                        isInstalled -> Triple(
                            EmuPalette.BadgeGreenBg,
                            EmuPalette.BadgeGreenText,
                            stringResource(R.string.emulators_status_installed)
                        )
                        else -> Triple(
                            EmuPalette.PillBg,
                            EmuPalette.TextSecondary,
                            stringResource(R.string.emulators_status_not_installed)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = pillBg,
                        border = BorderStroke(1.dp, pillText.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = pillText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            when (val vr = row.variantResolution) {
                is VariantResolution.NoVariantForProfile -> {
                    Text(
                        stringResource(R.string.emulators_no_variant, vr.reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
                    )
                }

                is VariantResolution.Selected -> {
                    val inst = row.installedRecord
                    val isInstalled = inst?.installed == true
                    val referenceTag = row.resolvedVersionTag ?: vr.variant.source.pinnedVersion
                    val notInstalledLabel = stringResource(R.string.emulators_status_not_installed)
                    val installedSummary = if (isInstalled) {
                        "${inst?.versionName ?: "?"} (code ${inst?.versionCode ?: "?"})"
                    } else {
                        notInstalledLabel
                    }
                    val providerSummary = "${vr.variant.source.provider}${vr.variant.source.repo?.let { " ($it)" } ?: ""}"

                    // Banda técnica detallada en formato lista
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.emulators_list_meta_line1, installedSummary, referenceTag, vr.variant.configSchemaVersion),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.emulators_list_meta_line2, vr.variant.packageId, vr.variant.variantId, providerSummary),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmuPalette.TextSecondary
                            )
                            row.resolvedDownloadUrl?.let { url ->
                                Text(
                                    text = stringResource(R.string.emulators_resolved_url, url),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmuPalette.BadgeGreenText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (row.entry.sharedConfigTargetPaths.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.emulators_shared_paths, row.entry.sharedConfigTargetPaths.joinToString()),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmuPalette.TextSecondary
                                )
                            }
                        }
                    }

                    row.versionCheck?.let { vc ->
                        Text(
                            text = vc.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (vc.status) {
                                VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING -> EmuPalette.BadgeErrorText
                                VersionCompatibilityStatus.UPDATE_AVAILABLE_COMPATIBLE -> EmuPalette.AccentBlue
                                VersionCompatibilityStatus.UP_TO_DATE -> EmuPalette.BadgeGreenText
                                VersionCompatibilityStatus.NOT_INSTALLED -> EmuPalette.TextSecondary
                            }
                        )
                    }

                    row.conflictEvaluation?.let { cf ->
                        if (cf.requiresUninstallConfirmation) {
                            Text(cf.explanation, style = MaterialTheme.typography.bodySmall, color = EmuPalette.BadgeErrorText)
                        }
                    }

                    row.persistedState?.let { ps ->
                        if (ps.status != "INSTALLED" && !ps.lastMessage.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.emulators_persisted_status, ps.status, ps.lastMessage),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ps.status == "FAILED" || ps.status == "DOWNGRADE_BLOCKED") EmuPalette.BadgeErrorText else EmuPalette.TextSecondary
                            )
                        }
                    }

                    // Acciones en fila
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isInstalled) {
                            Button(
                                onClick = { onLaunchEmulator(vr.variant.packageId) },
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmuPalette.AccentBlue,
                                    contentColor = EmuPalette.AccentBlueDarkText
                                )
                            ) {
                                Icon(EmuIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.common_open), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (row.showDownloadButton) {
                            Button(
                                onClick = {
                                    val vc = row.versionCheck
                                    if (vc?.status == VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING) {
                                        onRequestIncompatibleDownload(row.entry.id, vc.message)
                                    } else {
                                        onEnqueueDownload(row.entry.id)
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmuPalette.AccentBlue,
                                    contentColor = EmuPalette.AccentBlueDarkText
                                )
                            ) {
                                Text(
                                    if (isInstalled) stringResource(R.string.emulators_btn_download_update) else stringResource(R.string.emulators_btn_download),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        when (row.installButtonMode) {
                            InstallButtonMode.INSTALL_NEW -> {
                                Button(
                                    onClick = { onInstallVerifiedApk(row.entry.id) },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmuPalette.BadgeGreenText,
                                        contentColor = EmuPalette.AccentBlueDarkText
                                    )
                                ) { Text(stringResource(R.string.emulators_btn_install_apk), fontWeight = FontWeight.SemiBold) }
                            }
                            InstallButtonMode.REINSTALL_OR_REPAIR -> {
                                OutlinedButton(
                                    onClick = { onInstallVerifiedApk(row.entry.id) },
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EmuPalette.SecondaryButtonBg,
                                        contentColor = EmuPalette.TextPrimary
                                    )
                                ) { Text(stringResource(R.string.emulators_btn_reinstall)) }
                            }
                            InstallButtonMode.NONE -> Unit
                        }
                        OutlinedButton(
                            onClick = { onResolveRelease(row.entry.id, true) },
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmuPalette.SecondaryButtonBg,
                                contentColor = EmuPalette.TextPrimary
                            )
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.emulators_btn_check_update))
                        }
                        if (isInstalled && row.conflictEvaluation?.requiresUninstallConfirmation == true) {
                            OutlinedButton(
                                onClick = { onRequestUninstall(row.entry.id, vr.variant.packageId) },
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, EmuPalette.BadgeErrorText.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmuPalette.BadgeErrorBg,
                                    contentColor = EmuPalette.BadgeErrorText
                                )
                            ) { Text(stringResource(R.string.emulators_btn_uninstall_conflict)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmulatorShowcaseCard(
    row: EmulatorCatalogRow,
    modifier: Modifier = Modifier,
    onResolveRelease: (String, Boolean) -> Unit,
    onEnqueueDownload: (String) -> Unit,
    onRequestIncompatibleDownload: (String, String) -> Unit,
    onInstallVerifiedApk: (String) -> Unit,
    onRequestUninstall: (String, String) -> Unit,
    onLaunchEmulator: (String) -> Unit
) {
    val avatarColor = remember(row.entry.id) { avatarTintFor(row.entry.id) }
    val avatarLetter = remember(row.entry.name) { row.entry.name.firstOrNull()?.toString() ?: "E" }
    val multiSystemLabel = stringResource(R.string.emulators_system_multisystem)
    val fallbackSystemLabel = stringResource(R.string.emulators_system_fallback)
    val systemLabel = remember(row.entry.systemIds, multiSystemLabel, fallbackSystemLabel) {
        prettySystemName(row.entry.systemIds, multiSystemLabel, fallbackSystemLabel)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = EmuPalette.CardBg,
        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cabecera de tarjeta: Avatar + Nombre/Sistema + Nivel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(avatarColor.first),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = avatarLetter,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = avatarColor.second
                        )
                    }
                    Column {
                        Text(
                            text = row.entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmuPalette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = systemLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.TextSecondary
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                MetaPill(stringResource(R.string.emulators_tier_pill, row.entry.configTier))
            }

            when (val vr = row.variantResolution) {
                is VariantResolution.NoVariantForProfile -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.emulators_no_variant, vr.reason),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmuPalette.TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is VariantResolution.Selected -> {
                    val inst = row.installedRecord
                    val isInstalled = inst?.installed == true
                    val referenceTag = row.resolvedVersionTag ?: vr.variant.source.pinnedVersion
                    val providerPretty = vr.variant.source.provider.replace('_', ' ')

                    // Caja interna oscura de versión + badge de estado
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = EmuPalette.InnerPanelBg,
                        border = BorderStroke(1.dp, EmuPalette.BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isInstalled) {
                                        stringResource(R.string.emulators_installed_version_label)
                                    } else {
                                        stringResource(R.string.emulators_reference_label)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmuPalette.TextSecondary
                                )
                                Text(
                                    text = if (isInstalled) (inst?.versionName ?: stringResource(R.string.emulators_status_installed)) else referenceTag,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmuPalette.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isInstalled) {
                                        "code ${inst?.versionCode ?: "?"} · $providerPretty"
                                    } else {
                                        providerPretty
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmuPalette.TextSecondary
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            val (pillBg, pillText, pillLabel, showCheck) = when {
                                isInstalled && row.showDownloadButton -> Quad(
                                    EmuPalette.AccentSelectedBg,
                                    EmuPalette.AccentBlue,
                                    stringResource(R.string.emulators_status_update),
                                    false
                                )
                                isInstalled -> Quad(
                                    EmuPalette.BadgeGreenBg,
                                    EmuPalette.BadgeGreenText,
                                    stringResource(R.string.emulators_status_installed),
                                    true
                                )
                                else -> Quad(
                                    EmuPalette.PillBg,
                                    EmuPalette.TextSecondary,
                                    stringResource(R.string.emulators_status_not_installed),
                                    false
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = pillBg,
                                border = BorderStroke(1.dp, pillText.copy(alpha = 0.25f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (showCheck) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = pillText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pillText
                                    )
                                }
                            }
                        }
                    }

                    // Chips técnicos compactos (Paquete, Variante, Origen)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaPill(stringResource(R.string.emulators_chip_package, vr.variant.packageId), monospace = true)
                        MetaPill(stringResource(R.string.emulators_chip_variant, vr.variant.variantId), monospace = true)
                        MetaPill(stringResource(R.string.emulators_chip_source, vr.variant.source.provider, referenceTag), monospace = true)
                    }

                    // Avisos de compatibilidad / conflicto / estado persistido cuando aportan información
                    row.versionCheck?.let { vc ->
                        if (vc.status != VersionCompatibilityStatus.UP_TO_DATE && vc.status != VersionCompatibilityStatus.NOT_INSTALLED) {
                            Text(
                                text = vc.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (vc.status == VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING) {
                                    EmuPalette.BadgeErrorText
                                } else {
                                    EmuPalette.AccentBlue
                                }
                            )
                        }
                    }

                    row.conflictEvaluation?.let { cf ->
                        if (cf.requiresUninstallConfirmation) {
                            Text(cf.explanation, style = MaterialTheme.typography.bodySmall, color = EmuPalette.BadgeErrorText)
                        }
                    }

                    row.persistedState?.let { ps ->
                        if (ps.status != "INSTALLED" && !ps.lastMessage.isNullOrBlank()) {
                            Text(
                                text = "${ps.status}: ${ps.lastMessage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ps.status == "FAILED" || ps.status == "DOWNGRADE_BLOCKED") {
                                    EmuPalette.BadgeErrorText
                                } else {
                                    EmuPalette.TextSecondary
                                }
                            )
                        }
                    }

                    // Botones pill inferiores
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isInstalled) {
                            Button(
                                onClick = { onLaunchEmulator(vr.variant.packageId) },
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmuPalette.AccentBlue,
                                    contentColor = EmuPalette.AccentBlueDarkText
                                )
                            ) {
                                Icon(EmuIcons.OpenExternal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.common_open), fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (row.showDownloadButton) {
                            Button(
                                onClick = {
                                    val vc = row.versionCheck
                                    if (vc?.status == VersionCompatibilityStatus.UPDATE_INCOMPATIBLE_REQUIRES_WARNING) {
                                        onRequestIncompatibleDownload(row.entry.id, vc.message)
                                    } else {
                                        onEnqueueDownload(row.entry.id)
                                    }
                                },
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmuPalette.AccentBlue,
                                    contentColor = EmuPalette.AccentBlueDarkText
                                )
                            ) {
                                Text(
                                    if (isInstalled) stringResource(R.string.emulators_btn_download_update) else stringResource(R.string.emulators_btn_download),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        when (row.installButtonMode) {
                            InstallButtonMode.INSTALL_NEW -> {
                                Button(
                                    onClick = { onInstallVerifiedApk(row.entry.id) },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmuPalette.BadgeGreenText,
                                        contentColor = EmuPalette.AccentBlueDarkText
                                    )
                                ) {
                                    Text(stringResource(R.string.emulators_btn_install_apk), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            InstallButtonMode.REINSTALL_OR_REPAIR -> {
                                OutlinedButton(
                                    onClick = { onInstallVerifiedApk(row.entry.id) },
                                    shape = RoundedCornerShape(24.dp),
                                    border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = EmuPalette.SecondaryButtonBg,
                                        contentColor = EmuPalette.TextPrimary
                                    )
                                ) {
                                    Text(stringResource(R.string.emulators_btn_reinstall))
                                }
                            }
                            InstallButtonMode.NONE -> Unit
                        }

                        OutlinedButton(
                            onClick = { onResolveRelease(row.entry.id, true) },
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = EmuPalette.SecondaryButtonBg,
                                contentColor = EmuPalette.TextPrimary
                            )
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.emulators_btn_check_update))
                        }

                        if (isInstalled && row.conflictEvaluation?.requiresUninstallConfirmation == true) {
                            OutlinedButton(
                                onClick = { onRequestUninstall(row.entry.id, vr.variant.packageId) },
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.dp, EmuPalette.BadgeErrorText.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmuPalette.BadgeErrorBg,
                                    contentColor = EmuPalette.BadgeErrorText
                                )
                            ) {
                                Text(stringResource(R.string.emulators_btn_uninstall_conflict))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private fun avatarTintFor(emulatorId: String): Pair<Color, Color> = when (emulatorId) {
    "melonds", "watermelonds" -> Color(0xFF1E324D) to Color(0xFF9AC5FF)
    "nethersx2" -> Color(0xFF2B2444) to Color(0xFFC4B5FD)
    "azahar" -> Color(0xFF15342B) to Color(0xFF6EE7B7)
    "eden" -> Color(0xFF3A1E2A) to Color(0xFFF9A8D4)
    "cemu" -> Color(0xFF163241) to Color(0xFF7DD3FC)
    "retroarch" -> Color(0xFF2E2A19) to Color(0xFFFDE68A)
    else -> Color(0xFF212B3B) to Color(0xFFCBD5E1)
}

private fun prettySystemName(systemIds: List<String>, multiSystemLabel: String, fallbackLabel: String): String {
    if (systemIds.size > 2) return multiSystemLabel
    return systemIds.joinToString(" / ") { id ->
        when (id.lowercase()) {
            "3ds" -> "Nintendo 3DS"
            "nds" -> "Nintendo DS"
            "ps2" -> "PlayStation 2"
            "psx" -> "PlayStation"
            "switch" -> "Nintendo Switch"
            "wiiu" -> "Nintendo Wii U"
            "gba" -> "Game Boy Advance"
            else -> id.uppercase()
        }
    }.ifBlank { fallbackLabel }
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
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkSectionCard {
                Text(stringResource(R.string.folders_step1_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                Text(
                    stringResource(R.string.folders_step1_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                val eval = state.storageEvaluation
                if (eval != null) {
                    val color = when (eval.status) {
                        StorageRootStatus.READY -> EmuPalette.BadgeGreenText
                        StorageRootStatus.VOLUME_REMOVED, StorageRootStatus.VOLUME_UUID_CHANGED -> EmuPalette.BadgeErrorText
                        else -> EmuPalette.BadgeAmberText
                    }
                    Text(eval.message, style = MaterialTheme.typography.bodySmall, color = color)
                }
                val internalLabel = stringResource(R.string.common_internal)
                val microSdLabel = stringResource(R.string.common_microsd)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.availableVolumes.filter { it.directoryPath != null }.forEach { vol ->
                        val selected = state.storageEvaluation?.savedChoice?.volumeRootPath == vol.directoryPath
                        val freeGb = vol.availableBytes?.let { stringResource(R.string.common_free_gb, it / 1_073_741_824.0) } ?: ""
                        DarkFilterPill(
                            label = "${vol.description} (${if (vol.isPrimary) internalLabel else microSdLabel} · $freeGb)",
                            selected = selected,
                            onClick = { onSelectVolume(vol) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = state.storageEvaluation?.status == StorageRootStatus.READY,
                        onClick = onBuildEmulationTree,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmuPalette.AccentBlue, contentColor = EmuPalette.AccentBlueDarkText)
                    ) {
                        Text(stringResource(R.string.folders_btn_create_tree), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        enabled = state.storageEvaluation?.status == StorageRootStatus.READY,
                        onClick = onGenerateStagedConfigs,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = EmuPalette.SecondaryButtonBg, contentColor = EmuPalette.TextPrimary)
                    ) {
                        Text(stringResource(R.string.folders_btn_prepare_configs))
                    }
                }
                state.lastTreeBuildResult?.let { tree ->
                    MetaPill(
                        stringResource(
                            R.string.folders_tree_summary,
                            tree.createdDirs.size,
                            tree.alreadyExistedDirs.size,
                            tree.failedDirs.size
                        ),
                        monospace = true
                    )
                }
            }
        }

        if (state.lastGeneratedConfigs.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.folders_generated_title, state.lastGeneratedConfigs.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
            }
            items(state.lastGeneratedConfigs) { item ->
                DarkSectionCard {
                    Text(
                        "${item.emulatorId} · ${item.relativePath} (${item.schemaVersion})",
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextPrimary
                    )
                    if (item.succeeded) {
                        Text(
                            if (item.backupCreated != null) {
                                stringResource(R.string.folders_generated_ok_backup, item.backupCreated.backupId)
                            } else {
                                stringResource(R.string.folders_generated_ok)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = EmuPalette.BadgeGreenText
                        )
                    } else {
                        Text(
                            stringResource(R.string.common_error_prefix, item.errors.joinToString()),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmuPalette.BadgeErrorText
                        )
                    }
                }
            }
        }

        item {
            DarkSectionCard {
                Text(stringResource(R.string.folders_backups_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                Text(stringResource(R.string.backup_private_limit_notice), style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextSecondary)
                MetaPill(stringResource(R.string.folders_backups_count, state.backups.size))
            }
        }

        items(state.backups, key = { it.backupId }) { backup ->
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(backup.backupId, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextPrimary)
                        Text(
                            stringResource(R.string.folders_backup_meta, backup.originalPath, backup.sha256.take(16)),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmuPalette.TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = { onRequestRestoreBackup(backup) },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                    ) {
                        Text(stringResource(R.string.common_restore))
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
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkSectionCard {
                Text(stringResource(R.string.controllers_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                Text(
                    stringResource(R.string.controllers_desc, cState.connectedGamepads.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshControllers,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, EmuPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = EmuPalette.SecondaryButtonBg, contentColor = EmuPalette.TextPrimary)
                    ) {
                        Text(stringResource(R.string.controllers_btn_scan))
                    }
                    Button(
                        enabled = cState.player1 != null,
                        onClick = onApplyBindingsNow,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmuPalette.AccentBlue, contentColor = EmuPalette.AccentBlueDarkText)
                    ) {
                        Text(stringResource(R.string.controllers_btn_apply), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (cState.connectedGamepads.isEmpty()) {
            item {
                DarkSectionCard {
                    Text(
                        stringResource(R.string.controllers_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
                    )
                }
            }
        }

        items(cState.connectedGamepads, key = { "${it.deviceId}_${it.descriptor}" }) { pad ->
            val axesLabel = stringResource(R.string.controllers_axes_label)
            DarkSectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.controllers_player_slot, pad.slotIndex + 1, pad.name),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (pad.slotIndex == 0) EmuPalette.BadgeGreenText else EmuPalette.AccentBlue
                    )
                    if (pad.slotIndex > 0) {
                        OutlinedButton(
                            onClick = { onSetPreferredPlayer1(pad.descriptor) },
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                        ) {
                            Text(stringResource(R.string.controllers_btn_use_p1))
                        }
                    }
                }
                Text(
                    "VID=0x${pad.vendorId.toString(16).padStart(4, '0')} PID=0x${pad.productId.toString(16).padStart(4, '0')} | external=${pad.isExternal}\n" +
                        "Descriptor: ${pad.descriptor}\n" +
                        "Eden GUID: ${pad.edenGuid}\n" +
                        "$axesLabel: L=(${pad.axes.leftX},${pad.axes.leftY}) R=(${pad.axes.rightX},${pad.axes.rightY}) Hat=(${pad.axes.hatX},${pad.axes.hatY}) Triggers=(L=${pad.axes.leftTriggerAxis},R=${pad.axes.rightTriggerAxis})",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmuPalette.TextSecondary
                )
            }
        }

        if (cState.hotplugEvents.isNotEmpty()) {
            item {
                DarkSectionCard {
                    Text(
                        stringResource(R.string.controllers_hotplug_title, cState.hotplugEvents.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = EmuPalette.TextPrimary
                    )
                    cState.hotplugEvents.take(8).forEach { ev ->
                        Text(
                            "${ev.timestampIso} [${ev.eventType}] #${ev.deviceId} ${ev.deviceName ?: ""}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmuPalette.TextSecondary
                        )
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
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkSectionCard {
                Text(
                    stringResource(R.string.config_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Text(
                    stringResource(R.string.config_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                Button(
                    onClick = onApplyTieredConfiguration,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmuPalette.AccentBlue, contentColor = EmuPalette.AccentBlueDarkText)
                ) {
                    Text(stringResource(R.string.config_btn_apply), fontWeight = FontWeight.SemiBold)
                }
                state.lastTieredReport?.let { rep ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetaPill(stringResource(R.string.config_pill_installed, rep.installedCount, rep.entries.size))
                        MetaPill(stringResource(R.string.config_pill_auto, rep.autoConfiguredCount))
                        MetaPill(stringResource(R.string.config_pill_assisted, rep.assistedReadyCount))
                        MetaPill(stringResource(R.string.config_pill_manual, rep.manualRequiredCount))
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
        EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY -> stringResource(R.string.config_status_auto)
        EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY -> stringResource(R.string.config_status_auto_partial)
        EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT -> stringResource(R.string.config_status_assisted)
        EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED -> stringResource(R.string.config_status_manual)
        EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE -> stringResource(R.string.config_status_no_variant)
        EmulatorExecutionStatus.SKIPPED_LIMITED_MODE -> stringResource(R.string.config_status_limited)
        EmulatorExecutionStatus.FAILED -> stringResource(R.string.config_status_failed)
    }
    val badgeColor = when (item.executionStatus) {
        EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY,
        EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY -> EmuPalette.BadgeGreenText
        EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT -> EmuPalette.AccentBlue
        EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED,
        EmulatorExecutionStatus.SKIPPED_LIMITED_MODE -> EmuPalette.BadgeAmberText
        EmulatorExecutionStatus.FAILED -> EmuPalette.BadgeErrorText
        EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE -> EmuPalette.TextSecondary
    }

    DarkSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.emulatorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = EmuPalette.TextPrimary)
                Text(
                    if (item.installed) {
                        stringResource(R.string.config_tier_installed, item.manifestTier, item.installedVersionName ?: "?")
                    } else {
                        stringResource(R.string.config_tier_not_installed, item.manifestTier)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = EmuPalette.TextSecondary
                )
            }
            if (item.installed && item.packageId != null) {
                OutlinedButton(
                    onClick = { onLaunchEmulator(item.packageId) },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, EmuPalette.BorderStrong)
                ) {
                    Text(stringResource(R.string.common_open))
                }
            }
        }

        Text(badgeText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = badgeColor)
        Text(item.headline, style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextPrimary)

        if (item.verifiedWrittenFiles.isNotEmpty()) {
            Text(
                stringResource(R.string.config_written_files, item.verifiedWrittenFiles.size),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = EmuPalette.TextPrimary
            )
            item.verifiedWrittenFiles.take(4).forEach { path ->
                Text("  • $path", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = EmuPalette.TextSecondary)
            }
            if (item.verifiedWrittenFiles.size > 4) {
                Text(
                    stringResource(R.string.config_written_more, item.verifiedWrittenFiles.size - 4),
                    style = MaterialTheme.typography.labelSmall,
                    color = EmuPalette.TextSecondary
                )
            }
        }

        if (item.assistedSteps.isNotEmpty()) {
            Text(
                stringResource(R.string.config_assisted_steps_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = EmuPalette.TextPrimary
            )
            item.assistedSteps.forEach { step ->
                Text(step, style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextSecondary)
            }
        }

        if (item.manualValues.isNotEmpty()) {
            Text(
                stringResource(R.string.config_manual_values_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = EmuPalette.TextPrimary
            )
            item.manualValues.forEach { mv ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mv.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = EmuPalette.TextPrimary)
                        Text(mv.value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, color = EmuPalette.TextSecondary)
                    }
                    TextButton(onClick = { onCopyToClipboard(mv.label, mv.value) }) {
                        Text(stringResource(R.string.common_copy))
                    }
                }
            }
        }

        Text(
            stringResource(R.string.config_external_display, item.layoutPlan.summary),
            style = MaterialTheme.typography.labelSmall,
            color = EmuPalette.TextSecondary
        )
        item.layoutPlan.manualInstructions.forEach { instr ->
            Text("  - $instr", style = MaterialTheme.typography.labelSmall, color = EmuPalette.TextSecondary)
        }

        item.privateDataNotice?.let { notice ->
            Text(notice, style = MaterialTheme.typography.labelSmall, color = EmuPalette.BadgeAmberText)
        }

        if (item.errors.isNotEmpty()) {
            item.errors.forEach { err ->
                Text(stringResource(R.string.common_error_prefix, err), style = MaterialTheme.typography.labelSmall, color = EmuPalette.BadgeErrorText)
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
    val allLabel = stringResource(R.string.common_all)
    val systemFilters = listOf(
        "all" to allLabel,
        "psx" to "PSX",
        "ps2" to "PS2",
        "nds" to "NDS",
        "gba" to "GBA",
        "switch" to "Switch",
        "wiiu" to "Wii U",
        "3ds" to "3DS"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkSectionCard {
                Text(
                    stringResource(R.string.bios_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = EmuPalette.TextPrimary
                )
                Text(
                    stringResource(R.string.bios_privacy_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmuPalette.TextSecondary
                )
                Button(
                    onClick = onRunBiosVerification,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmuPalette.AccentBlue, contentColor = EmuPalette.AccentBlueDarkText)
                ) {
                    Text(stringResource(R.string.bios_btn_check), fontWeight = FontWeight.SemiBold)
                }
                state.biosReport?.let { rep ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetaPill(stringResource(R.string.bios_pill_valid, rep.validCount))
                        MetaPill(stringResource(R.string.bios_pill_missing, rep.missingRequiredCount))
                        MetaPill(stringResource(R.string.bios_pill_mismatch, rep.mismatchCount))
                        MetaPill(stringResource(R.string.bios_pill_private, rep.unverifiableCount))
                    }
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                systemFilters.forEach { (id, label) ->
                    DarkFilterPill(
                        label = label,
                        selected = selectedSystem == id,
                        onClick = { selectedSystem = id }
                    )
                }
            }
        }

        val itemsList = state.biosReport?.results
            ?.filter { selectedSystem == "all" || it.systemId == selectedSystem }
            .orEmpty()

        if (state.biosReport == null) {
            item {
                DarkSectionCard {
                    Text(
                        stringResource(R.string.bios_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmuPalette.TextSecondary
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
        BiosCheckStatus.VALID_ALTERNATIVE -> EmuPalette.BadgeGreenText
        BiosCheckStatus.MISSING -> if (item.required) EmuPalette.BadgeErrorText else EmuPalette.BadgeAmberText
        BiosCheckStatus.HASH_MISMATCH -> EmuPalette.BadgeErrorText
        BiosCheckStatus.UNVERIFIABLE_PRIVATE -> EmuPalette.BadgeAmberText
    }
    val localizedStatusLabel = when (item.status) {
        BiosCheckStatus.VALID_PRIMARY -> stringResource(R.string.bios_status_valid_primary)
        BiosCheckStatus.VALID_ALTERNATIVE -> stringResource(R.string.bios_status_valid_alt)
        BiosCheckStatus.MISSING -> stringResource(R.string.bios_status_missing)
        BiosCheckStatus.HASH_MISMATCH -> stringResource(R.string.bios_status_mismatch)
        BiosCheckStatus.UNVERIFIABLE_PRIVATE -> stringResource(R.string.bios_status_private)
    }

    DarkSectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${item.systemDisplayName} · ${item.displayName}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = EmuPalette.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                localizedStatusLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
        Text(
            if (item.required) stringResource(R.string.bios_required) else stringResource(R.string.bios_optional),
            style = MaterialTheme.typography.labelSmall,
            color = EmuPalette.TextSecondary
        )
        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = EmuPalette.TextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.bios_target_path), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = EmuPalette.TextPrimary)
                Text(
                    item.expectedPlacementPath,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmuPalette.TextSecondary
                )
            }
            TextButton(onClick = { onCopyToClipboard(item.displayName, item.expectedPlacementPath) }) {
                Text(stringResource(R.string.bios_btn_copy_path))
            }
        }
        Text(
            stringResource(R.string.bios_source, item.sourceCitation),
            style = MaterialTheme.typography.labelSmall,
            color = EmuPalette.TextSecondary
        )
    }
}
