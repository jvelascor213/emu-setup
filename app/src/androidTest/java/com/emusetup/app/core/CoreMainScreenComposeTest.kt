package com.emusetup.app.core

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.emusetup.app.core.i18n.AppLanguage
import com.emusetup.app.core.ui.CoreMainScreen
import com.emusetup.app.core.ui.CoreUiState
import com.emusetup.app.phase0.model.PermissionsState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba de instrumentación UI Jetpack Compose:
 * - Verifica modo limitado sin errores cuando faltan permisos (RF-01).
 * - Navega por Guía, Emuladores (Cuadrícula/Lista), Saves, BIOS / Keys y Configuración.
 * - Valida la nueva pestaña Aplicación (sobre Developer y About) y el cambio en vivo a Inglés.
 */
@RunWith(AndroidJUnit4::class)
class CoreMainScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun limitedModeNavigationAndLanguageSwitch_workCleanly() {
        var currentState by mutableStateOf(
            CoreUiState(
                permissions = PermissionsState(
                    manageExternalStorageGranted = false,
                    requestInstallPackagesGranted = false,
                    limitedModeActive = true
                ),
                appLanguage = AppLanguage.SPANISH
            )
        )

        composeRule.setContent {
            MaterialTheme {
                CoreMainScreen(
                    state = currentState,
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
                    onLanguageChange = { lang -> currentState = currentState.copy(appLanguage = lang) },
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

        // Abrir Configuración -> Aplicación (primera pestaña), Developer y About
        composeRule.onNodeWithContentDescription("Configuración").performClick()
        composeRule.onNodeWithText("Aplicación").assertIsDisplayed()
        composeRule.onNodeWithText("Idioma de la aplicación").assertIsDisplayed()
        composeRule.onNodeWithText("Developer").assertIsDisplayed()
        composeRule.onNodeWithText("About").assertIsDisplayed()

        // Comprobar Developer y About en español
        composeRule.onNodeWithText("Developer").performClick()
        composeRule.onNodeWithText("Registro").assertIsDisplayed()
        composeRule.onNodeWithText("Diagnóstico F0").assertIsDisplayed()

        composeRule.onNodeWithText("About").performClick()
        composeRule.onNodeWithText("Versión").assertIsDisplayed()
        composeRule.onNodeWithText("Actualización de Emu Setup (GitHub Releases)").assertIsDisplayed()

        // Volver a Aplicación y cambiar idioma a English en vivo
        composeRule.onNodeWithText("Aplicación").performClick()
        composeRule.onNodeWithText("English").performClick()

        // Verificar que toda la pantalla cambió al inglés
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Application").assertIsDisplayed()
        composeRule.onNodeWithText("Application language").assertIsDisplayed()
        composeRule.onNodeWithText("Active").assertIsDisplayed()

        // Cerrar Configuración y verificar que la navegación principal está en inglés
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Home").performClick()
        composeRule.onNodeWithText("Welcome to Emu Setup").assertIsDisplayed()
        composeRule.onNodeWithText("View step-by-step guide").assertIsDisplayed()
    }
}
