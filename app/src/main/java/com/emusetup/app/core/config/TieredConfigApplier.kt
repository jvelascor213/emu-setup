package com.emusetup.app.core.config

import android.content.Context
import com.emusetup.app.core.download.ResumableDownloader
import com.emusetup.app.core.input.ControllerProfile
import com.emusetup.app.core.input.EmulatorBindingGenerators
import com.emusetup.app.core.manifest.DeviceProfileEntry
import com.emusetup.app.core.manifest.EmuManifest
import com.emusetup.app.core.manifest.EmulatorManifestEntry
import com.emusetup.app.core.manifest.VariantResolution
import com.emusetup.app.core.manifest.VariantResolver
import com.emusetup.app.core.storage.BackupMetadata
import com.emusetup.app.core.storage.ConfigBackupManager
import com.emusetup.app.core.storage.EmulationPaths
import com.emusetup.app.core.storage.WriteWithBackupResult
import com.emusetup.app.phase0.model.InstalledPackageRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class EmulatorExecutionStatus {
    CONFIGURED_AUTOMATICALLY,
    AUTO_PARTIAL_AND_ASSISTED_READY,
    CONFIG_READY_TO_IMPORT,
    MANUAL_CONFIG_REQUIRED,
    NO_VARIANT_FOR_PROFILE,
    SKIPPED_LIMITED_MODE,
    FAILED
}

data class CopyableManualValue(
    val label: String,
    val value: String
)

data class EmulatorTierSummary(
    val emulatorId: String,
    val emulatorName: String,
    val packageId: String?,
    val installed: Boolean,
    val installedVersionName: String?,
    val manifestTier: String,
    val tierEvidenceSummary: String,
    val executionStatus: EmulatorExecutionStatus,
    val headline: String,
    val verifiedWrittenFiles: List<String> = emptyList(),
    val backupsCreated: List<BackupMetadata> = emptyList(),
    val assistedSteps: List<String> = emptyList(),
    val manualValues: List<CopyableManualValue> = emptyList(),
    val layoutPlan: ExternalDisplayLayoutPlan,
    val privateDataNotice: String? = null,
    val errors: List<String> = emptyList()
)

data class TieredExecutionReport(
    val profileId: String,
    val isDualScreen: Boolean,
    val limitedMode: Boolean,
    val entries: List<EmulatorTierSummary>
) {
    val installedCount: Int get() = entries.count { it.installed }
    val autoConfiguredCount: Int get() = entries.count {
        it.executionStatus == EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY ||
            it.executionStatus == EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY
    }
    val assistedReadyCount: Int get() = entries.count {
        it.executionStatus == EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT ||
            it.executionStatus == EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY
    }
    val manualRequiredCount: Int get() = entries.count {
        it.executionStatus == EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED
    }
}

fun interface TemplateAssetReader {
    fun readAsset(assetPath: String): String
}

/**
 * Orquestador de configuración por niveles (FASE 3):
 * 1) Procesa estrictamente en orden AUTO -> ASISTIDO -> MANUAL según `config_tier` del manifiesto.
 * 2) Nunca escribe en Android/data ni /data/data (PA-10 Opción A).
 * 3) Nunca declara "configurado automáticamente" nada que no se haya escrito y verificado en disco.
 */
class TieredConfigEngine(
    private val templateReader: TemplateAssetReader
) {

    fun execute(
        manifest: EmuManifest,
        profile: DeviceProfileEntry,
        isDualScreen: Boolean,
        includeOptional: Boolean,
        useAzaharGooglePlay: Boolean,
        installedByEmulatorId: Map<String, InstalledPackageRecord>,
        hasStoragePermission: Boolean,
        emulationRoot: File?,
        primarySharedStorageRoot: File?,
        templateContext: TemplateContext,
        player1: ControllerProfile? = null,
        player2: ControllerProfile? = null
    ): TieredExecutionReport {
        val tierOrder = mapOf("AUTO" to 0, "ASISTIDO" to 1, "MANUAL" to 2)
        val filtered = manifest.emulators
            .filter { includeOptional || !it.optional }
            .sortedBy { tierOrder[it.configTier.uppercase()] ?: 3 }

        val results = filtered.map { entry ->
            processEmulator(
                entry = entry,
                profile = profile,
                isDualScreen = isDualScreen,
                useAzaharGooglePlay = useAzaharGooglePlay,
                installed = installedByEmulatorId[entry.id],
                hasStoragePermission = hasStoragePermission,
                emulationRoot = emulationRoot,
                primarySharedStorageRoot = primarySharedStorageRoot,
                templateContext = templateContext,
                player1 = player1,
                player2 = player2
            )
        }

        return TieredExecutionReport(
            profileId = profile.id,
            isDualScreen = isDualScreen,
            limitedMode = !hasStoragePermission,
            entries = results
        )
    }

    private fun processEmulator(
        entry: EmulatorManifestEntry,
        profile: DeviceProfileEntry,
        isDualScreen: Boolean,
        useAzaharGooglePlay: Boolean,
        installed: InstalledPackageRecord?,
        hasStoragePermission: Boolean,
        emulationRoot: File?,
        primarySharedStorageRoot: File?,
        templateContext: TemplateContext,
        player1: ControllerProfile?,
        player2: ControllerProfile?
    ): EmulatorTierSummary {
        val useAlt = entry.id == "azahar" && useAzaharGooglePlay
        val variantRes = VariantResolver.resolve(entry, profile, useAltVariant = useAlt)
        val layoutPlan = ExternalDisplayLayoutPolicy.planFor(entry.id, isDualScreen)
        val privateNotice = privateNoticeFor(entry.id)

        if (variantRes is VariantResolution.NoVariantForProfile) {
            return EmulatorTierSummary(
                emulatorId = entry.id,
                emulatorName = entry.name,
                packageId = null,
                installed = false,
                installedVersionName = null,
                manifestTier = entry.configTier,
                tierEvidenceSummary = entry.configTierEvidence.summary,
                executionStatus = EmulatorExecutionStatus.NO_VARIANT_FOR_PROFILE,
                headline = "Omitido: ${variantRes.reason}",
                layoutPlan = layoutPlan
            )
        }

        val selected = variantRes as VariantResolution.Selected
        val pkgId = selected.variant.packageId
        val isInstalled = installed?.installed == true
        val renderedManual = renderManualInstructions(entry, templateContext)
        val renderedSteps = renderSteps(entry.assistedImportSteps, templateContext)

        return when (entry.configTier.uppercase()) {
            "AUTO" -> applyAutoEmulator(
                entry = entry,
                pkgId = pkgId,
                installed = installed,
                hasStoragePermission = hasStoragePermission,
                emulationRoot = emulationRoot,
                primarySharedStorageRoot = primarySharedStorageRoot,
                templateContext = templateContext,
                layoutPlan = layoutPlan,
                renderedSteps = renderedSteps,
                renderedManual = renderedManual,
                privateNotice = privateNotice,
                player1 = player1
            )

            "ASISTIDO" -> applyAssistedEmulator(
                entry = entry,
                pkgId = pkgId,
                installed = installed,
                hasStoragePermission = hasStoragePermission,
                emulationRoot = emulationRoot,
                primarySharedStorageRoot = primarySharedStorageRoot,
                templateContext = templateContext,
                layoutPlan = layoutPlan,
                renderedSteps = renderedSteps,
                renderedManual = renderedManual,
                privateNotice = privateNotice,
                player1 = player1,
                player2 = player2
            )

            else -> EmulatorTierSummary(
                emulatorId = entry.id,
                emulatorName = entry.name,
                packageId = pkgId,
                installed = isInstalled,
                installedVersionName = installed?.versionName,
                manifestTier = entry.configTier,
                tierEvidenceSummary = entry.configTierEvidence.summary,
                executionStatus = EmulatorExecutionStatus.MANUAL_CONFIG_REQUIRED,
                headline = "Abre ${entry.name} y configúrala manualmente",
                manualValues = renderedManual,
                layoutPlan = layoutPlan,
                privateDataNotice = privateNotice
            )
        }
    }

    private fun applyAutoEmulator(
        entry: EmulatorManifestEntry,
        pkgId: String,
        installed: InstalledPackageRecord?,
        hasStoragePermission: Boolean,
        emulationRoot: File?,
        primarySharedStorageRoot: File?,
        templateContext: TemplateContext,
        layoutPlan: ExternalDisplayLayoutPlan,
        renderedSteps: List<String>,
        renderedManual: List<CopyableManualValue>,
        privateNotice: String?,
        player1: ControllerProfile?
    ): EmulatorTierSummary {
        if (!hasStoragePermission || emulationRoot == null || primarySharedStorageRoot == null) {
            return EmulatorTierSummary(
                emulatorId = entry.id,
                emulatorName = entry.name,
                packageId = pkgId,
                installed = installed?.installed == true,
                installedVersionName = installed?.versionName,
                manifestTier = entry.configTier,
                tierEvidenceSummary = entry.configTierEvidence.summary,
                executionStatus = EmulatorExecutionStatus.SKIPPED_LIMITED_MODE,
                headline = "Modo limitado: concede MANAGE_EXTERNAL_STORAGE y elige raíz para aplicar configuración automática.",
                assistedSteps = renderedSteps,
                manualValues = renderedManual,
                layoutPlan = layoutPlan,
                privateDataNotice = privateNotice
            )
        }

        val written = mutableListOf<String>()
        val backups = mutableListOf<BackupMetadata>()
        val errors = mutableListOf<String>()

        if (entry.id == "azahar") {
            val tpl = runCatching { templateReader.readAsset("templates/azahar/config.ini.tpl") }.getOrElse {
                errors += "No se pudo leer plantilla Azahar: ${it.message}"
                return failedSummary(entry, pkgId, installed, layoutPlan, errors, privateNotice)
            }
            val rendered = when (val r = TemplateEngine.render(tpl, templateContext)) {
                is TemplateRenderResult.Success -> r.renderedText
                is TemplateRenderResult.UnresolvedVariables -> {
                    errors += "Variables sin resolver en Azahar: ${r.missingKeys.joinToString()}"
                    return failedSummary(entry, pkgId, installed, layoutPlan, errors, privateNotice)
                }
            }
            val doc = IniSerializer.parse(rendered)
            // Aplicar layout RF-09 y bindings dinámicos del mando P1 (RF-10)
            layoutPlan.iniOverrides.forEach { (k, v) -> doc.set("Layout", k, v) }
            if (player1 != null) {
                EmulatorBindingGenerators.applyAzaharBindings(doc, player1)
            }
            val serialized = doc.serialize()

            when (val v = ConfigSchemaValidator.validate("azahar-ini-v1", serialized)) {
                is SchemaValidationResult.Invalid -> {
                    errors += v.errors
                    return failedSummary(entry, pkgId, installed, layoutPlan, errors, privateNotice)
                }
                SchemaValidationResult.Valid -> Unit
            }

            // 1) Copia en Emulation/configs/azahar/config.ini
            val stagedFile = File(EmulationPaths.emulatorConfigDir(emulationRoot, "azahar"), "config.ini")
            writeAndVerify(emulationRoot, "azahar", stagedFile, serialized, written, backups, errors)

            // 2) Destino nativo compartido de Azahar (/storage/emulated/0/Azahar/config/config.ini)
            val nativeTarget = File(primarySharedStorageRoot, "Azahar/config/config.ini")
            writeAndVerify(emulationRoot, "azahar", nativeTarget, serialized, written, backups, errors)
            // Asegura carpeta compartida gpu_drivers de Azahar
            File(primarySharedStorageRoot, "Azahar/gpu_drivers").mkdirs()
        } else {
            errors += "No hay plantilla AUTO registrada para '${entry.id}'."
        }

        if (errors.isNotEmpty() || written.isEmpty()) {
            return failedSummary(entry, pkgId, installed, layoutPlan, errors, privateNotice)
        }

        return EmulatorTierSummary(
            emulatorId = entry.id,
            emulatorName = entry.name,
            packageId = pkgId,
            installed = installed?.installed == true,
            installedVersionName = installed?.versionName,
            manifestTier = entry.configTier,
            tierEvidenceSummary = entry.configTierEvidence.summary,
            executionStatus = EmulatorExecutionStatus.CONFIGURED_AUTOMATICALLY,
            headline = "Configurado automáticamente (${written.size} archivo(s) escritos y verificados).",
            verifiedWrittenFiles = written,
            backupsCreated = backups,
            assistedSteps = renderedSteps,
            manualValues = renderedManual,
            layoutPlan = layoutPlan,
            privateDataNotice = privateNotice
        )
    }

    private fun applyAssistedEmulator(
        entry: EmulatorManifestEntry,
        pkgId: String,
        installed: InstalledPackageRecord?,
        hasStoragePermission: Boolean,
        emulationRoot: File?,
        primarySharedStorageRoot: File?,
        templateContext: TemplateContext,
        layoutPlan: ExternalDisplayLayoutPlan,
        renderedSteps: List<String>,
        renderedManual: List<CopyableManualValue>,
        privateNotice: String?,
        player1: ControllerProfile?,
        player2: ControllerProfile?
    ): EmulatorTierSummary {
        if (!hasStoragePermission || emulationRoot == null) {
            return EmulatorTierSummary(
                emulatorId = entry.id,
                emulatorName = entry.name,
                packageId = pkgId,
                installed = installed?.installed == true,
                installedVersionName = installed?.versionName,
                manifestTier = entry.configTier,
                tierEvidenceSummary = entry.configTierEvidence.summary,
                executionStatus = EmulatorExecutionStatus.SKIPPED_LIMITED_MODE,
                headline = "Modo limitado: concede permiso de almacenamiento y elige raíz para generar configs listas para importar.",
                assistedSteps = renderedSteps,
                manualValues = renderedManual,
                layoutPlan = layoutPlan,
                privateDataNotice = privateNotice
            )
        }

        val written = mutableListOf<String>()
        val backups = mutableListOf<BackupMetadata>()
        val errors = mutableListOf<String>()
        var wroteNativeSharedAuto = false

        when (entry.id) {
            "retroarch" -> {
                stageSingleTemplate(
                    emulatorId = "retroarch",
                    assetPath = "templates/retroarch/retroarch.cfg.tpl",
                    destFile = File(EmulationPaths.emulatorConfigDir(emulationRoot, "retroarch"), "retroarch.cfg"),
                    schemaVersion = "retroarch-cfg-v1",
                    format = ConfigFormat.RETROARCH_CFG,
                    emulationRoot = emulationRoot,
                    templateContext = templateContext,
                    written = written,
                    backups = backups,
                    errors = errors,
                    player1 = player1,
                    player2 = player2
                )
                val cores = listOf(
                    "Beetle PSX", "Beetle PSX HW", "FCEUmm", "FinalBurn Neo",
                    "Gambatte", "mGBA", "SwanStation", "VBA Next"
                )
                for (core in cores) {
                    val optAsset = "templates/retroarch/config/$core/$core.opt"
                    val stagedOpt = File(EmulationPaths.emulatorConfigDir(emulationRoot, "retroarch"), "config/$core/$core.opt")
                    stageSingleTemplate("retroarch", optAsset, stagedOpt, "retroarch-opt-v1", ConfigFormat.RETROARCH_OPT, emulationRoot, templateContext, written, backups, errors)
                    if (primarySharedStorageRoot != null) {
                        val nativeOpt = File(primarySharedStorageRoot, "RetroArch/config/$core/$core.opt")
                        val before = written.size
                        stageSingleTemplate("retroarch", optAsset, nativeOpt, "retroarch-opt-v1", ConfigFormat.RETROARCH_OPT, emulationRoot, templateContext, written, backups, errors)
                        if (written.size > before) wroteNativeSharedAuto = true
                    }
                }
            }
            "eden" -> {
                stageSingleTemplate(
                    emulatorId = "eden",
                    assetPath = "templates/eden/config.ini.tpl",
                    destFile = File(EmulationPaths.emulatorConfigDir(emulationRoot, "eden"), "config.ini"),
                    schemaVersion = "eden-qt-ini-v1",
                    format = ConfigFormat.QT_INI,
                    emulationRoot = emulationRoot,
                    templateContext = templateContext,
                    written = written,
                    backups = backups,
                    errors = errors,
                    player1 = player1,
                    player2 = player2
                )
            }
            "cemu" -> {
                stageSingleTemplate(
                    emulatorId = "cemu",
                    assetPath = "templates/cemu/settings.xml.tpl",
                    destFile = File(EmulationPaths.emulatorConfigDir(emulationRoot, "cemu"), "settings.xml"),
                    schemaVersion = "cemu-xml-v1",
                    format = ConfigFormat.XML_SPACES,
                    emulationRoot = emulationRoot,
                    templateContext = templateContext,
                    written = written,
                    backups = backups,
                    errors = errors
                )
                if (player1 != null) {
                    val ctrl0Xml = EmulatorBindingGenerators.generateCemuControllerXml(player1, "Wii U GamePad")
                    if (ConfigSchemaValidator.validate("cemu-controller-xml-v1", ctrl0Xml) is SchemaValidationResult.Valid) {
                        writeAndVerify(emulationRoot, "cemu", File(EmulationPaths.emulatorConfigDir(emulationRoot, "cemu"), "controller0.xml"), ctrl0Xml, written, backups, errors)
                    }
                    if (player2 != null) {
                        val ctrl1Xml = EmulatorBindingGenerators.generateCemuControllerXml(player2, "Wii U Pro Controller")
                        if (ConfigSchemaValidator.validate("cemu-controller-xml-v1", ctrl1Xml) is SchemaValidationResult.Valid) {
                            writeAndVerify(emulationRoot, "cemu", File(EmulationPaths.emulatorConfigDir(emulationRoot, "cemu"), "controller1.xml"), ctrl1Xml, written, backups, errors)
                        }
                    }
                } else {
                    stageSingleTemplate(
                        emulatorId = "cemu",
                        assetPath = "templates/cemu/controller0.xml.tpl",
                        destFile = File(EmulationPaths.emulatorConfigDir(emulationRoot, "cemu"), "controller0.xml"),
                        schemaVersion = "cemu-controller-xml-v1",
                        format = ConfigFormat.XML_TABS,
                        emulationRoot = emulationRoot,
                        templateContext = templateContext,
                        written = written,
                        backups = backups,
                        errors = errors
                    )
                }
            }
            "peanuts", "banana" -> {
                // Asegura la carpeta compartida del emulador (sin plantilla de archivo obligatoria)
                EmulationPaths.emulatorConfigDir(emulationRoot, entry.id).mkdirs()
            }
        }

        if (errors.isNotEmpty()) {
            return failedSummary(entry, pkgId, installed, layoutPlan, errors, privateNotice)
        }

        val status = if (wroteNativeSharedAuto) {
            EmulatorExecutionStatus.AUTO_PARTIAL_AND_ASSISTED_READY
        } else {
            EmulatorExecutionStatus.CONFIG_READY_TO_IMPORT
        }
        val headline = if (wroteNativeSharedAuto) {
            "Perfiles .opt aplicados automáticamente + retroarch.cfg listo para importar (sigue los pasos)."
        } else {
            "Config lista para importar en Emulation/configs/${entry.id}/ (sigue los pasos numerados)."
        }

        return EmulatorTierSummary(
            emulatorId = entry.id,
            emulatorName = entry.name,
            packageId = pkgId,
            installed = installed?.installed == true,
            installedVersionName = installed?.versionName,
            manifestTier = entry.configTier,
            tierEvidenceSummary = entry.configTierEvidence.summary,
            executionStatus = status,
            headline = headline,
            verifiedWrittenFiles = written,
            backupsCreated = backups,
            assistedSteps = renderedSteps,
            manualValues = renderedManual,
            layoutPlan = layoutPlan,
            privateDataNotice = privateNotice
        )
    }

    private fun stageSingleTemplate(
        emulatorId: String,
        assetPath: String,
        destFile: File,
        schemaVersion: String,
        format: ConfigFormat,
        emulationRoot: File,
        templateContext: TemplateContext,
        written: MutableList<String>,
        backups: MutableList<BackupMetadata>,
        errors: MutableList<String>,
        player1: ControllerProfile? = null,
        player2: ControllerProfile? = null
    ) {
        val raw = runCatching { templateReader.readAsset(assetPath) }.getOrElse {
            errors += "No se pudo leer '$assetPath': ${it.message}"
            return
        }
        val rendered = when (val r = TemplateEngine.render(raw, templateContext)) {
            is TemplateRenderResult.Success -> r.renderedText
            is TemplateRenderResult.UnresolvedVariables -> {
                errors += "Variables sin resolver en '$assetPath': ${r.missingKeys.joinToString()}"
                return
            }
        }
        val serialized = runCatching {
            when (format) {
                ConfigFormat.INI -> IniSerializer.parse(rendered).serialize()
                ConfigFormat.QT_INI -> {
                    val doc = QtIniSerializer.sanitizeSensitiveKeys(
                        QtIniSerializer.parse(rendered),
                        safeDeviceName = templateContext.deviceName
                    )
                    if (player1 != null) {
                        EmulatorBindingGenerators.applyEdenBindings(doc, player1, player2)
                    }
                    doc.serialize()
                }
                ConfigFormat.XML_SPACES -> XmlConfigSerializer.parse(rendered, indentUnit = "    ").serialize()
                ConfigFormat.XML_TABS -> XmlConfigSerializer.parse(rendered, indentUnit = "\t").serialize()
                ConfigFormat.RETROARCH_CFG -> {
                    val doc = RetroArchCfgSerializer.parse(rendered).sanitizeDeviceSpecificAndSecrets()
                    if (player1 != null) {
                        EmulatorBindingGenerators.applyRetroArchBindings(doc, player1, player2)
                    }
                    doc.serialize()
                }
                ConfigFormat.RETROARCH_OPT -> RetroArchCfgSerializer.parse(rendered).serialize()
                ConfigFormat.JSON -> JsonConfigSerializer.parse(rendered).serialize()
            }
        }.getOrElse {
            errors += "Error serializando '$assetPath': ${it.message}"
            return
        }

        when (val v = ConfigSchemaValidator.validate(schemaVersion, serialized)) {
            is SchemaValidationResult.Invalid -> {
                errors += v.errors
                return
            }
            SchemaValidationResult.Valid -> Unit
        }

        writeAndVerify(emulationRoot, emulatorId, destFile, serialized, written, backups, errors)
    }

    private fun writeAndVerify(
        emulationRoot: File,
        emulatorId: String,
        targetFile: File,
        content: String,
        written: MutableList<String>,
        backups: MutableList<BackupMetadata>,
        errors: MutableList<String>
    ) {
        when (val res = ConfigBackupManager.writeWithBackup(emulationRoot, emulatorId, targetFile, content)) {
            is WriteWithBackupResult.Written -> {
                // Verificación real post-escritura: nunca declarar configurado sin comprobar en disco
                val expectedBytes = content.toByteArray(Charsets.UTF_8)
                val verified = targetFile.exists() && targetFile.length() == expectedBytes.size.toLong() &&
                    ResumableDownloader.computeSha256(targetFile).isNotBlank()
                if (verified) {
                    written += res.targetPath
                    res.backupCreated?.let { backups += it }
                } else {
                    errors += "No se pudo verificar en disco el archivo escrito: ${res.targetPath}"
                }
            }
            is WriteWithBackupResult.BlockedPrivatePath -> errors += res.reason
            is WriteWithBackupResult.Failed -> errors += res.reason
        }
    }

    private fun renderSteps(steps: List<String>, ctx: TemplateContext): List<String> =
        steps.map { step ->
            when (val r = TemplateEngine.render(step, ctx)) {
                is TemplateRenderResult.Success -> r.renderedText
                is TemplateRenderResult.UnresolvedVariables -> step
            }
        }

    private fun renderManualInstructions(
        entry: EmulatorManifestEntry,
        ctx: TemplateContext
    ): List<CopyableManualValue> = entry.manualInstructions.map { item ->
        val rendered = when (val r = TemplateEngine.render(item.value, ctx)) {
            is TemplateRenderResult.Success -> r.renderedText
            is TemplateRenderResult.UnresolvedVariables -> item.value
        }
        CopyableManualValue(label = item.label, value = rendered)
    }

    private fun privateNoticeFor(emulatorId: String): String? = when (emulatorId) {
        "eden", "peanuts", "banana" ->
            "Nota: las keys y el firmware ya importados dentro de la carpeta privada de esta app son \"no verificables desde fuera de la app\"."
        "melonds", "watermelonds", "nethersx2" ->
            "Nota: sus preferencias internas viven en almacenamiento privado (/data/data), inaccesible sin root ni ADB."
        else -> null
    }

    private fun failedSummary(
        entry: EmulatorManifestEntry,
        pkgId: String,
        installed: InstalledPackageRecord?,
        layoutPlan: ExternalDisplayLayoutPlan,
        errors: List<String>,
        privateNotice: String?
    ) = EmulatorTierSummary(
        emulatorId = entry.id,
        emulatorName = entry.name,
        packageId = pkgId,
        installed = installed?.installed == true,
        installedVersionName = installed?.versionName,
        manifestTier = entry.configTier,
        tierEvidenceSummary = entry.configTierEvidence.summary,
        executionStatus = EmulatorExecutionStatus.FAILED,
        headline = "No se pudo aplicar ni verificar la configuración.",
        layoutPlan = layoutPlan,
        privateDataNotice = privateNotice,
        errors = errors
    )
}

@Singleton
class AndroidTieredConfigApplier @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val engine = TieredConfigEngine { assetPath ->
        context.assets.open(assetPath).use { it.readBytes().decodeToString() }
    }

    suspend fun execute(
        manifest: EmuManifest,
        profile: DeviceProfileEntry,
        isDualScreen: Boolean,
        includeOptional: Boolean,
        useAzaharGooglePlay: Boolean,
        installedByEmulatorId: Map<String, InstalledPackageRecord>,
        hasStoragePermission: Boolean,
        emulationRoot: File?,
        primarySharedStorageRoot: File?,
        templateContext: TemplateContext,
        player1: ControllerProfile? = null,
        player2: ControllerProfile? = null
    ): TieredExecutionReport = withContext(Dispatchers.IO) {
        engine.execute(
            manifest = manifest,
            profile = profile,
            isDualScreen = isDualScreen,
            includeOptional = includeOptional,
            useAzaharGooglePlay = useAzaharGooglePlay,
            installedByEmulatorId = installedByEmulatorId,
            hasStoragePermission = hasStoragePermission,
            emulationRoot = emulationRoot,
            primarySharedStorageRoot = primarySharedStorageRoot,
            templateContext = templateContext,
            player1 = player1,
            player2 = player2
        )
    }
}
