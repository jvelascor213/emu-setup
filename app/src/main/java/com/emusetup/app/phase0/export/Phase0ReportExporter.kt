package com.emusetup.app.phase0.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.emusetup.app.phase0.model.Phase0Report
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object Phase0ReportExporter {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun toJsonString(report: Phase0Report, redactSdUuid: Boolean = true): String {
        val sanitized = ReportSanitizer.sanitizeReport(report, redactSdUuid)
        return json.encodeToString(sanitized)
    }

    fun fromJsonString(raw: String): Phase0Report = json.decodeFromString(raw)

    fun writeToCacheForShare(
        context: Context,
        report: Phase0Report,
        redactSdUuid: Boolean = true
    ): Pair<File, Uri> {
        val exportDir = File(context.cacheDir, "phase0_exports").apply { mkdirs() }
        val safeModel = report.deviceBuild.model
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .ifBlank { "device" }
        val outFile = File(exportDir, "emu_setup_phase0_${safeModel}.json")
        outFile.writeText(toJsonString(report, redactSdUuid))
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        return outFile to uri
    }

    fun writeToUri(
        context: Context,
        destinationUri: Uri,
        report: Phase0Report,
        redactSdUuid: Boolean = true
    ): Result<Unit> = runCatching {
        val payload = toJsonString(report, redactSdUuid)
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
        } ?: error("No se pudo abrir flujo de salida para $destinationUri")
    }

    fun toMarkdownSummary(report: Phase0Report, redactSdUuid: Boolean = true): String {
        val r = ReportSanitizer.sanitizeReport(report, redactSdUuid)
        return buildString {
            appendLine("# Captura Fase 0 — Emu Setup")
            appendLine("- Generado: `${r.generatedAtIso}`")
            appendLine("- Dispositivo: `${r.deviceBuild.manufacturer} ${r.deviceBuild.model}` (Android ${r.deviceBuild.androidRelease}, SDK ${r.deviceBuild.sdkInt}, ABIs: ${r.deviceBuild.supportedAbis.joinToString()})")
            appendLine("- Permisos: `MANAGE_EXTERNAL_STORAGE=${r.permissions.manageExternalStorageGranted}`, `REQUEST_INSTALL_PACKAGES=${r.permissions.requestInstallPackagesGranted}`")
            appendLine()
            appendLine("## (a) Acceso a Android/data")
            appendLine("- Pruebas directas ejecutadas: ${r.directStorageProbes.size}")
            r.directStorageProbes.forEach { p ->
                appendLine("  - `${p.targetPath}`: exists=${p.exists}, canRead=${p.canRead}, canWrite=${p.canWrite}, listNull=${p.listFilesReturnedNull}, createOk=${p.createFileSucceeded}, err=${p.errorType ?: "none"}")
            }
            appendLine("- Pruebas SAF ejecutadas: ${r.safProbes.size}")
            r.safProbes.forEach { s ->
                appendLine("  - `${s.requestedInitialPath}` -> `${s.outcome}` (uri=${s.returnedTreeUri ?: "null"})")
            }
            appendLine()
            appendLine("## (b) PackageInstaller")
            appendLine("- Dummy app estado actual: installed=${r.dummyAppStatus.installed}, version=${r.dummyAppStatus.versionName ?: "-"} (${r.dummyAppStatus.versionCode ?: "-"})")
            r.packageInstallerEvents.forEach { ev ->
                appendLine("  - `[${ev.operation}]` ${ev.statusName} (${ev.statusCode}): ${ev.statusMessage ?: ""}")
            }
            appendLine()
            appendLine("## (c) Pantallas y Mandos")
            appendLine("- Heurística: `${r.displayHeuristic.classification}` (confianza=${r.displayHeuristic.confidence})")
            appendLine("- Confirmación usuario dual screen: `${r.userDualScreenConfirmation}`")
            r.displays.forEach { d ->
                appendLine("  - Display #${d.displayId} `${d.name}`: ${d.activeMode.physicalWidth}x${d.activeMode.physicalHeight}@${d.activeMode.refreshRate}Hz, presentation=${d.inPresentationCategory}, sink=${d.deviceProductInfo?.connectionToSinkLabel ?: "null"}, flags=${d.decodedFlags.joinToString()}")
            }
            val gamepads = r.inputDevices.filter { it.isGamepadOrJoystick }
            appendLine("- Mandos detectados (gamepad/joystick): ${gamepads.size} / ${r.inputDevices.size} totales")
            gamepads.forEach { g ->
                appendLine("  - `${g.name}` (vid=0x${g.vendorId.toString(16)}, pid=0x${g.productId.toString(16)}, external=${g.isExternal}, descriptor=`${g.descriptor}`)")
            }
            appendLine()
            appendLine("## (d) Volúmenes de almacenamiento")
            r.storageVolumes.forEach { v ->
                appendLine("  - `${v.description}`: path=`${v.directoryPath ?: "null"}`, primary=${v.isPrimary}, removable=${v.isRemovable}, state=${v.state}, uuid=${v.uuid ?: "null"}, canWrite=${v.canWriteRoot}")
            }
            appendLine()
            appendLine("## (e) Matriz de Capacidades y Emuladores Instalados")
            r.capabilityMatrix.forEach { m ->
                val pkg = r.installedEmulators.firstOrNull { it.id == m.emulatorId }
                val cert = pkg?.signingCertSha256?.firstOrNull()?.take(16)?.plus("...") ?: "no-instalado"
                appendLine("  - **${m.emulatorName}** (`${m.packageName}`): instalado=${pkg?.installed == true} v=${pkg?.versionName ?: "-"} cert=$cert | probado=${m.tested} | ubic=${m.configLocation} | tierSugerido=${m.suggestedTier} | tierConfirmado=${m.confirmedTier}")
            }
        }
    }
}
