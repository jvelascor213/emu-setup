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
import com.emusetup.app.core.i18n.ProvideAppLanguage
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

    private val pickCustomSavesDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            coreViewModel.setCustomSaveBackupTreeUri(uri)
        }
    }

    private val createDriveSaveZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            coreViewModel.completeDriveExportToUri(uri)
        }
    }

    private val importSaveZipLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            coreViewModel.importSavesFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val colorScheme = darkColorScheme(
            primary = Color(0xFF9AC5FF),
            onPrimary = Color(0xFF081B33),
            primaryContainer = Color(0xFF1F3554),
            onPrimaryContainer = Color(0xFFD8E9FF),
            secondary = Color(0xFF6EE7B7),
            onSecondary = Color(0xFF07291C),
            secondaryContainer = Color(0xFF122B20),
            onSecondaryContainer = Color(0xFFA7F3D0),
            tertiary = Color(0xFFFBBF24),
            onTertiary = Color(0xFF2E1E00),
            tertiaryContainer = Color(0xFF2B2110),
            onTertiaryContainer = Color(0xFFFDE68A),
            background = Color(0xFF0B0E14),
            onBackground = Color(0xFFF3F6FC),
            surface = Color(0xFF121720),
            onSurface = Color(0xFFF3F6FC),
            surfaceVariant = Color(0xFF18202C),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF232C3B),
            outlineVariant = Color(0xFF1C2432),
            error = Color(0xFFF87171),
            onError = Color(0xFF330808)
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

                LaunchedEffect(Unit) {
                    coreViewModel.saveShareEvents.collect { (fileName, uri) ->
                        shareZipUri(fileName, uri)
                    }
                }

                ProvideAppLanguage(language = coreState.appLanguage) {
                    CoreMainScreen(
                        state = coreState,
                        onRefresh = { coreViewModel.refreshPermissionsAndManifest() },
                        onLanguageChange = { coreViewModel.setAppLanguage(it) },
                    onRequestManageStorage = { openManageAllFilesSettings() },
                    onRequestInstallPackages = { openInstallUnknownAppsSettings() },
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
                    onRefreshSaves = { coreViewModel.refreshSaves() },
                    onEnsureOrderedSaveFolders = { coreViewModel.ensureOrderedSaveFolders() },
                    onPickCustomSaveDir = { pickCustomSavesDirLauncher.launch(null) },
                    onClearCustomSaveDir = { coreViewModel.setCustomSaveBackupTreeUri(null) },
                    onExportSavesLocal = { scope, emuId, gameId ->
                        coreViewModel.exportSavesToLocal(scope, emuId, gameId)
                    },
                    onExportSavesToDrive = { scope, emuId, gameId ->
                        val suggested = coreViewModel.prepareDriveExport(scope, emuId, gameId)
                        if (suggested != null) {
                            createDriveSaveZipLauncher.launch(suggested)
                        }
                    },
                    onShareSavesZip = { scope, emuId, gameId ->
                        coreViewModel.shareSavesZip(scope, emuId, gameId)
                    },
                    onImportSavesFromPicker = {
                        importSaveZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onImportLocalSaveBackup = { item -> coreViewModel.importSavesFromLocalBackup(item) },
                    onShareLocalSaveBackup = { item -> coreViewModel.shareExistingLocalBackup(item) },
                    onSelfUpdateUrlChange = { coreViewModel.setSelfUpdateRepoUrl(it) },
                    onAllowBetaSelfUpdatesChange = { coreViewModel.setAllowBetaSelfUpdates(it) },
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

    private fun shareZipUri(fileName: String, uri: Uri) {
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Emu Setup - Backup Saves ($fileName)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Compartir backup de saves"))
        }.onFailure { err ->
            phase0ViewModel.setStatusBanner("Error compartiendo backup ZIP: ${err.message}")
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
