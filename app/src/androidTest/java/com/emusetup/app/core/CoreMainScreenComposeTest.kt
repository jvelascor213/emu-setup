package com.emusetup.app.core

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.emusetup.app.core.ui.CoreMainScreen
import com.emusetup.app.core.ui.CoreUiState
import com.emusetup.app.phase0.model.PermissionsState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de instrumentación UI Jetpack Compose:
 * - Verifica modo limitado sin errores cuando faltan permisos (RF-01).
 * - Navega a la pestaña BIOS / Keys y valida el aviso explícito de privacidad (RF-11).
 */
@RunWith(AndroidJUnit4::class)
class CoreMainScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun limitedModeBannerAndBiosPrivacyNotice_areRenderedCleanly() {
        val limitedState = CoreUiState(
            permissions = PermissionsState(
                manageExternalStorageGranted = false,
                requestInstallPackagesGranted = false,
                limitedModeActive = true
            )
        )

        composeRule.setContent {
            MaterialTheme {
                CoreMainScreen(
                    state = limitedState,
                    onRefresh = {},
                    onRequestManageStorage = {},
                    onRequestInstallPackages = {},
                    onDualConfirmChange = {},
                    onAzaharGooglePlayChange = {},
                    onIncludeOptionalChange = {},
                    onResolveRelease = { _, _ -> },
                    onEnqueueDownload = {},
                    onInstallVerifiedApk = {},
                    onConfirmUninstall = { _, _ -> },
                    onLaunchEmulator = {},
                    onSelectVolume = {},
                    onBuildEmulationTree = {},
                    onGenerateStagedConfigs = {},
                    onApplyTieredConfiguration = {},
                    onRefreshControllers = {},
                    onSetPreferredPlayer1 = {},
                    onRunBiosVerification = {},
                    onRefreshSaves = {},
                    onEnsureOrderedSaveFolders = {},
                    onPickCustomSaveDir = {},
                    onClearCustomSaveDir = {},
                    onExportSavesLocal = { _, _, _ -> },
                    onExportSavesToDrive = { _, _, _ -> },
                    onShareSavesZip = { _, _, _ -> },
                    onImportSavesFromPicker = {},
                    onImportLocalSaveBackup = {},
                    onShareLocalSaveBackup = {},
                    onSelfUpdateUrlChange = {},
                    onAllowBetaSelfUpdatesChange = {},
                    onCheckSelfUpdate = {},
                    onInstallSelfUpdate = {},
                    onCopyToClipboard = { _, _ -> },
                    onRestoreBackup = {},
                    onExportLogs = {},
                    phase0Content = {}
                )
            }
        }

        // Pantalla principal por defecto: Inicio con aviso de permisos y botón de Guía paso a paso
        composeRule.onNodeWithText("Bienvenido a Emu Setup").assertIsDisplayed()
        composeRule.onNodeWithText("Ver guía paso a paso").performClick()
        composeRule.onNodeWithText("Guía paso a paso de Emu Setup").assertIsDisplayed()

        // Usar shortcut de la guía para saltar directo a Emuladores y probar vista Cuadrícula / Lista
        composeRule.onNodeWithText("Ir a Emuladores").performClick()
        composeRule.onNodeWithText("Cuadrícula").assertIsDisplayed()
        composeRule.onNodeWithText("Lista").performClick()
        composeRule.onNodeWithText("Cuadrícula").performClick()

        // Navegar a Saves y comprobar alcance Por emulador o Todo
        composeRule.onNodeWithText("Saves").performClick()
        composeRule.onNodeWithText("Respaldar y restaurar partidas (Por emulador o Todo)").assertIsDisplayed()

        // Navegar a BIOS / Keys y comprobar el aviso de privacidad
        composeRule.onNodeWithText("BIOS / Keys").performClick()
        composeRule.onNodeWithText("Comprobar archivos de sistema (BIOS y keys)").assertIsDisplayed()
        composeRule.onNodeWithText("nunca incluye ni descarga BIOS", substring = true).assertIsDisplayed()

        // Abrir Configuración mediante el botón de engrane -> Developer (Registro/Diagnóstico) y About (Versión/Actualización)
        composeRule.onNodeWithContentDescription("Configuración").performClick()
        composeRule.onNodeWithText("Developer").assertIsDisplayed()
        composeRule.onNodeWithText("Registro").assertIsDisplayed()
        composeRule.onNodeWithText("Diagnóstico F0").assertIsDisplayed()

        composeRule.onNodeWithText("About").performClick()
        composeRule.onNodeWithText("Versión").assertIsDisplayed()
        composeRule.onNodeWithText("Actualización de Emu Setup (GitHub Releases)").assertIsDisplayed()
    }
}
