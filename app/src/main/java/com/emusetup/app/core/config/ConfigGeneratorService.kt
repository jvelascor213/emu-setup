package com.emusetup.app.core.config

import android.content.Context
import com.emusetup.app.core.storage.BackupMetadata
import com.emusetup.app.core.storage.ConfigBackupManager
import com.emusetup.app.core.storage.EmulationPaths
import com.emusetup.app.core.storage.WriteWithBackupResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class GeneratedConfigOutcome(
    val emulatorId: String,
    val relativePath: String,
    val schemaVersion: String,
    val succeeded: Boolean,
    val writtenPath: String? = null,
    val backupCreated: BackupMetadata? = null,
    val errors: List<String> = emptyList()
)

data class TemplateSpec(
    val emulatorId: String,
    val assetPath: String,
    val destRelativeToConfigsDir: String,
    val schemaVersion: String,
    val format: ConfigFormat
)

enum class ConfigFormat {
    INI,
    QT_INI,
    XML_SPACES,
    XML_TABS,
    RETROARCH_CFG,
    RETROARCH_OPT,
    JSON
}

/**
 * Genera, serializa, valida contra esquema y escribe en `Emulation/configs/<emulador>/`
 * todas las plantillas de configuración creando backup con marca de tiempo antes de sobrescribir (RF-08, RF-12).
 */
@Singleton
class ConfigGeneratorService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun buildDefaultSpecs(): List<TemplateSpec> = buildList {
        add(TemplateSpec("azahar", "templates/azahar/config.ini.tpl", "azahar/config.ini", "azahar-ini-v1", ConfigFormat.INI))
        add(TemplateSpec("eden", "templates/eden/config.ini.tpl", "eden/config.ini", "eden-qt-ini-v1", ConfigFormat.QT_INI))
        add(TemplateSpec("cemu", "templates/cemu/settings.xml.tpl", "cemu/settings.xml", "cemu-xml-v1", ConfigFormat.XML_SPACES))
        add(TemplateSpec("cemu", "templates/cemu/controller0.xml.tpl", "cemu/controller0.xml", "cemu-controller-xml-v1", ConfigFormat.XML_TABS))
        add(TemplateSpec("retroarch", "templates/retroarch/retroarch.cfg.tpl", "retroarch/retroarch.cfg", "retroarch-cfg-v1", ConfigFormat.RETROARCH_CFG))

        val optCores = listOf(
            "Beetle PSX",
            "Beetle PSX HW",
            "FCEUmm",
            "FinalBurn Neo",
            "Gambatte",
            "mGBA",
            "SwanStation",
            "VBA Next"
        )
        for (core in optCores) {
            add(
                TemplateSpec(
                    emulatorId = "retroarch",
                    assetPath = "templates/retroarch/config/$core/$core.opt",
                    destRelativeToConfigsDir = "retroarch/config/$core/$core.opt",
                    schemaVersion = "retroarch-opt-v1",
                    format = ConfigFormat.RETROARCH_OPT
                )
            )
        }
    }

    suspend fun generateAllStagedConfigs(
        emulationRoot: File,
        templateContext: TemplateContext
    ): List<GeneratedConfigOutcome> = withContext(Dispatchers.IO) {
        buildDefaultSpecs().map { spec ->
            generateSingle(spec, emulationRoot, templateContext)
        }
    }

    fun generateSingleFromRawTemplate(
        spec: TemplateSpec,
        rawTemplate: String,
        emulationRoot: File,
        templateContext: TemplateContext
    ): GeneratedConfigOutcome {
        val rendered = when (val r = TemplateEngine.render(rawTemplate, templateContext)) {
            is TemplateRenderResult.UnresolvedVariables -> {
                return GeneratedConfigOutcome(
                    emulatorId = spec.emulatorId,
                    relativePath = spec.destRelativeToConfigsDir,
                    schemaVersion = spec.schemaVersion,
                    succeeded = false,
                    errors = listOf("Variables sin resolver: ${r.missingKeys.joinToString()}")
                )
            }
            is TemplateRenderResult.Success -> r.renderedText
        }

        val serialized = runCatching {
            when (spec.format) {
                ConfigFormat.INI -> IniSerializer.parse(rendered).serialize()
                ConfigFormat.QT_INI -> QtIniSerializer.sanitizeSensitiveKeys(
                    QtIniSerializer.parse(rendered),
                    safeDeviceName = templateContext.deviceName
                ).serialize()
                ConfigFormat.XML_SPACES -> XmlConfigSerializer.parse(rendered, indentUnit = "    ").serialize()
                ConfigFormat.XML_TABS -> XmlConfigSerializer.parse(rendered, indentUnit = "\t").serialize()
                ConfigFormat.RETROARCH_CFG -> RetroArchCfgSerializer.parse(rendered)
                    .sanitizeDeviceSpecificAndSecrets()
                    .serialize()
                ConfigFormat.RETROARCH_OPT -> RetroArchCfgSerializer.parse(rendered).serialize()
                ConfigFormat.JSON -> JsonConfigSerializer.parse(rendered).serialize()
            }
        }.getOrElse { err ->
            return GeneratedConfigOutcome(
                emulatorId = spec.emulatorId,
                relativePath = spec.destRelativeToConfigsDir,
                schemaVersion = spec.schemaVersion,
                succeeded = false,
                errors = listOf("Error de serialización (${spec.format}): ${err.message}")
            )
        }

        when (val validation = ConfigSchemaValidator.validate(spec.schemaVersion, serialized)) {
            is SchemaValidationResult.Invalid -> {
                return GeneratedConfigOutcome(
                    emulatorId = spec.emulatorId,
                    relativePath = spec.destRelativeToConfigsDir,
                    schemaVersion = spec.schemaVersion,
                    succeeded = false,
                    errors = validation.errors
                )
            }
            SchemaValidationResult.Valid -> Unit
        }

        val targetFile = File(EmulationPaths.configsDir(emulationRoot), spec.destRelativeToConfigsDir)
        return when (val writeRes = ConfigBackupManager.writeWithBackup(emulationRoot, spec.emulatorId, targetFile, serialized)) {
            is WriteWithBackupResult.Written -> GeneratedConfigOutcome(
                emulatorId = spec.emulatorId,
                relativePath = spec.destRelativeToConfigsDir,
                schemaVersion = spec.schemaVersion,
                succeeded = true,
                writtenPath = writeRes.targetPath,
                backupCreated = writeRes.backupCreated
            )
            is WriteWithBackupResult.BlockedPrivatePath -> GeneratedConfigOutcome(
                emulatorId = spec.emulatorId,
                relativePath = spec.destRelativeToConfigsDir,
                schemaVersion = spec.schemaVersion,
                succeeded = false,
                errors = listOf(writeRes.reason)
            )
            is WriteWithBackupResult.Failed -> GeneratedConfigOutcome(
                emulatorId = spec.emulatorId,
                relativePath = spec.destRelativeToConfigsDir,
                schemaVersion = spec.schemaVersion,
                succeeded = false,
                errors = listOf(writeRes.reason)
            )
        }
    }

    private fun generateSingle(
        spec: TemplateSpec,
        emulationRoot: File,
        templateContext: TemplateContext
    ): GeneratedConfigOutcome {
        val rawTemplate = runCatching {
            context.assets.open(spec.assetPath).use { it.readBytes().decodeToString() }
        }.getOrElse { err ->
            return GeneratedConfigOutcome(
                emulatorId = spec.emulatorId,
                relativePath = spec.destRelativeToConfigsDir,
                schemaVersion = spec.schemaVersion,
                succeeded = false,
                errors = listOf("No se pudo leer plantilla '${spec.assetPath}': ${err.message}")
            )
        }
        return generateSingleFromRawTemplate(spec, rawTemplate, emulationRoot, templateContext)
    }
}
