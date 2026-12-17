package com.emusetup.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.emusetup.app.core.ui.CoreMainScreen
import com.emusetup.app.core.ui.CoreViewModel
import com.emusetup.app.phase0.export.Phase0ReportExporter
import com.emusetup.app.phase0.probe.StorageAccessProbe
import com.emusetup.app.phase0.ui.Phase0Screen
import com.emusetup.app.phase0.ui.Phase0ViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val coreViewModel: CoreViewModel by viewModels()
    private val phase0ViewModel: Phase0ViewModel by viewModels()

    private val safTreeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri: Uri? = if (result.resultCode == RESULT_OK) result.data?.data else null
        phase0ViewModel.onSafTreeResult(uri)
    }

    private val createJsonDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            phase0ViewModel.exportReportToUri(uri)
        }
    }

    private val createLogsDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val text = coreViewModel.buildExportableLogsText()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    private val installerConfirmLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        phase0ViewModel.refreshAll()
        coreViewModel.refreshPermissionsOnly()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val colorScheme = darkColorScheme(
            primary = Color(0xFF64B5F6),
            secondary = Color(0xFF81C784),
            tertiary = Color(0xFFFFB74D),
            background = Color(0xFF0F1419),
            surface = Color(0xFF171E26),
            surfaceVariant = Color(0xFF222C38)
        )

        setContent {
            MaterialTheme(colorScheme = colorScheme) {
                val coreState by coreViewModel.uiState.collectAsStateWithLifecycle()
                val phase0State by phase0ViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    phase0ViewModel.installerPrompts.collect { prompt ->
                        runCatching {
                            installerConfirmLauncher.launch(prompt.confirmIntent)
                        }.onFailure { err ->
                            phase0ViewModel.setStatusBanner("No se pudo abrir confirmación de ${prompt.operation}: ${err.message}")
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    coreViewModel.installPrompts.collect { prompt ->
                        runCatching {
                            installerConfirmLauncher.launch(prompt.confirmIntent)
                        }
                    }
                }

                CoreMainScreen(
                    state = coreState,
                    onRefresh = { coreViewModel.refreshPermissionsAndManifest() },
                    onRequestManageStorage = { openManageAllFilesSettings() },
                    onRequestInstallPackages = { openInstallUnknownAppsSettings() },
                    onRemoteManifestUrlChange = { coreViewModel.setRemoteManifestUrl(it) },
                    onReloadManifestFromRemote = {
                        coreViewModel.refreshPermissionsAndManifest(
                            remoteUrl = coreState.remoteManifestUrlInput.trim().takeIf { it.isNotEmpty() }
                        )
                    },
                    onDualConfirmChange = { coreViewModel.setUserDualConfirmation(it) },
                    onAzaharGooglePlayChange = { coreViewModel.setUseAzaharGooglePlay(it) },
                    onIncludeOptionalChange = { coreViewModel.setIncludeOptionalEmulators(it) },
                    onResolveRelease = { emuId, checkLatest ->
                        coreViewModel.resolveReleaseForEmulator(emuId, checkLatest)
                    },
                    onEnqueueDownload = { coreViewModel.enqueueDownloadAndVerify(it) },
                    onInstallVerifiedApk = { coreViewModel.installVerifiedApk(it) },
                    onConfirmUninstall = { emuId, pkgId ->
                        coreViewModel.confirmUninstallEmulator(emuId, pkgId)
                    },
                    onLaunchEmulator = { pkg -> launchPackage(pkg) },
                    onSelectVolume = { vol -> coreViewModel.selectStorageVolume(vol) },
                    onBuildEmulationTree = { coreViewModel.createOrVerifyEmulationTree() },
                    onGenerateStagedConfigs = { coreViewModel.generateStagedConfigTemplates() },
                    onApplyTieredConfiguration = { coreViewModel.applyTieredConfiguration() },
                    onRefreshControllers = { coreViewModel.refreshControllers() },
                    onSetPreferredPlayer1 = { desc -> coreViewModel.setPreferredPlayer1(desc) },
                    onRunBiosVerification = { coreViewModel.runBiosVerification() },
                    onSelfUpdateUrlChange = { coreViewModel.setSelfUpdateRepoUrl(it) },
                    onCheckSelfUpdate = { coreViewModel.checkSelfUpdate() },
                    onInstallSelfUpdate = { rel -> coreViewModel.downloadAndInstallSelfUpdate(rel) },
                    onCopyToClipboard = { label, text ->
                        val cm = getSystemService(ClipboardManager::class.java)
                        cm.setPrimaryClip(ClipData.newPlainText(label, text))
                    },
                    onRestoreBackup = { meta -> coreViewModel.restoreBackup(meta) },
                    onExportLogs = { createLogsDocumentLauncher.launch("emu_setup_logs.txt") },
                    phase0Content = {
                        Phase0Screen(
                            state = phase0State,
                            onRefresh = { phase0ViewModel.refreshAll() },
                            onRequestManageStorage = { openManageAllFilesSettings() },
                            onRequestInstallPackages = { openInstallUnknownAppsSettings() },
                            onRunDirectProbe = { phase0ViewModel.runDirectAndroidDataProbe() },
                            onRunSharedProbe = { phase0ViewModel.runSharedStorageWriteProbe() },
                            onLaunchSafProbe = { subPackage ->
                                val (docId, intent) = StorageAccessProbe.buildSafAndroidDataIntent(subPackage)
                                phase0ViewModel.prepareSafProbe(docId)
                                runCatching { safTreeLauncher.launch(intent) }
                                    .onFailure { phase0ViewModel.setStatusBanner("Error lanzando SAF: ${it.message}") }
                            },
                            onInstallDummyAsset = { asset, label -> phase0ViewModel.installDummyAsset(asset, label) },
                            onConfirmUninstallDummy = { phase0ViewModel.confirmUninstallDummy() },
                            onDualConfirmChange = { phase0ViewModel.setUserDualScreenConfirmation(it) },
                            onUpdateMatrixEntry = { phase0ViewModel.updateMatrixEntry(it) },
                            onLaunchEmulator = { pkg -> launchPackage(pkg) },
                            onRedactSdUuidChange = { phase0ViewModel.setRedactSdUuid(it) },
                            onSaveJsonReport = {
                                val safeModel = phase0State.deviceBuild.model.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "device" }
                                createJsonDocumentLauncher.launch("emu_setup_phase0_${safeModel}.json")
                            },
                            onShareJsonReport = { shareJsonReport() },
                            onCopyMarkdownSummary = { copyMarkdownSummary() }
                        )
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        phase0ViewModel.refreshAll()
        coreViewModel.refreshPermissionsOnly()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        phase0ViewModel.recordLiveKeyEvent(event)
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        phase0ViewModel.recordLiveMotionEvent(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun openManageAllFilesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }.onFailure {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun openInstallUnknownAppsSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:$packageName")
        )
        runCatching { startActivity(intent) }.onFailure {
            phase0ViewModel.setStatusBanner("No se pudo abrir Ajustes de orígenes desconocidos: ${it.message}")
        }
    }

    private fun launchPackage(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            startActivity(intent)
        } else {
            phase0ViewModel.setStatusBanner("No se encontró actividad lanzable para $packageName.")
        }
    }

    private fun shareJsonReport() {
        runCatching {
            val report = phase0ViewModel.buildCurrentReport()
            val (_, uri) = Phase0ReportExporter.writeToCacheForShare(
                this,
                report,
                phase0ViewModel.uiState.value.redactSdUuidOnExport
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Emu Setup - Captura Fase 0")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Compartir informe JSON de Fase 0"))
        }.onFailure { err ->
            phase0ViewModel.setStatusBanner("Error compartiendo JSON: ${err.message}")
        }
    }

    private fun copyMarkdownSummary() {
        val report = phase0ViewModel.buildCurrentReport()
        val md = Phase0ReportExporter.toMarkdownSummary(report, phase0ViewModel.uiState.value.redactSdUuidOnExport)
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Emu Setup Fase 0", md))
        phase0ViewModel.setStatusBanner("Resumen Markdown copiado al portapapeles.")
    }
}
