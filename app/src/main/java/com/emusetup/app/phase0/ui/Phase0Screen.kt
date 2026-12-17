package com.emusetup.app.phase0.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.emusetup.app.R
import com.emusetup.app.phase0.model.CapabilityMatrixEntry
import com.emusetup.app.phase0.model.TriState
import com.emusetup.app.phase0.ui.tabs.CapabilityMatrixTab
import com.emusetup.app.phase0.ui.tabs.DisplaysAndInputsTab
import com.emusetup.app.phase0.ui.tabs.ExportReportTab
import com.emusetup.app.phase0.ui.tabs.PackageInstallerTab
import com.emusetup.app.phase0.ui.tabs.PermissionsAndStorageTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Phase0Screen(
    state: Phase0UiState,
    onRefresh: () -> Unit,
    onRequestManageStorage: () -> Unit,
    onRequestInstallPackages: () -> Unit,
    onRunDirectProbe: () -> Unit,
    onRunSharedProbe: () -> Unit,
    onLaunchSafProbe: (String?) -> Unit,
    onInstallDummyAsset: (assetPath: String, operationLabel: String) -> Unit,
    onConfirmUninstallDummy: () -> Unit,
    onDualConfirmChange: (TriState) -> Unit,
    onUpdateMatrixEntry: (CapabilityMatrixEntry) -> Unit,
    onLaunchEmulator: (String) -> Unit,
    onRedactSdUuidChange: (Boolean) -> Unit,
    onSaveJsonReport: () -> Unit,
    onShareJsonReport: () -> Unit,
    onCopyMarkdownSummary: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_storage),
        stringResource(R.string.tab_installer),
        stringResource(R.string.tab_hardware),
        stringResource(R.string.tab_matrix),
        stringResource(R.string.tab_export)
    )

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
                            text = stringResource(R.string.phase0_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.btn_refresh)
                        )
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
            if (state.permissions.limitedModeActive) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Text(
                        text = stringResource(R.string.perm_limited_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            state.statusBannerMessage?.let { msg ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 8.dp
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                0 -> PermissionsAndStorageTab(
                    state = state,
                    onRequestManageStorage = onRequestManageStorage,
                    onRunDirectProbe = onRunDirectProbe,
                    onRunSharedProbe = onRunSharedProbe,
                    onLaunchSafProbe = onLaunchSafProbe
                )
                1 -> PackageInstallerTab(
                    state = state,
                    onRequestInstallPackages = onRequestInstallPackages,
                    onInstallDummyAsset = onInstallDummyAsset,
                    onConfirmUninstallDummy = onConfirmUninstallDummy
                )
                2 -> DisplaysAndInputsTab(
                    state = state,
                    onDualConfirmChange = onDualConfirmChange
                )
                3 -> CapabilityMatrixTab(
                    state = state,
                    onUpdateEntry = onUpdateMatrixEntry,
                    onLaunchEmulator = onLaunchEmulator
                )
                4 -> ExportReportTab(
                    state = state,
                    onRedactSdUuidChange = onRedactSdUuidChange,
                    onSaveJsonReport = onSaveJsonReport,
                    onShareJsonReport = onShareJsonReport,
                    onCopyMarkdownSummary = onCopyMarkdownSummary
                )
            }
        }
    }
}
