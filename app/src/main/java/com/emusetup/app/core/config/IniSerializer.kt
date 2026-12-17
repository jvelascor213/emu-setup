package com.emusetup.app.core.config

/**
 * Serializador INI estructurado (formato Azahar `config.ini`):
 * preserva secciones, comentarios `#`, líneas en blanco, orden de claves y formato `key = value` / `key = `.
 */
class IniDocument internal constructor(
    private val lines: MutableList<IniLine>
) {
    internal sealed interface IniLine {
        data class Raw(val text: String) : IniLine
        data class Section(val name: String, val rawHeader: String) : IniLine
        data class Entry(
            val section: String,
            val key: String,
            var value: String,
            val separator: String = " = "
        ) : IniLine
    }

    fun get(section: String, key: String): String? =
        lines.filterIsInstance<IniLine.Entry>()
            .firstOrNull { it.section == section && it.key == key }
            ?.value

    fun set(section: String, key: String, value: String): IniDocument {
        val existing = lines.filterIsInstance<IniLine.Entry>()
            .firstOrNull { it.section == section && it.key == key }
        if (existing != null) {
            existing.value = value
            return this
        }

        val sectionIdx = lines.indexOfFirst { it is IniLine.Section && it.name == section }
        if (sectionIdx >= 0) {
            var insertIdx = sectionIdx + 1
            while (insertIdx < lines.size && lines[insertIdx] !is IniLine.Section) {
                insertIdx++
            }
            // Insertar antes de líneas en blanco finales de la sección
            while (insertIdx > sectionIdx + 1 && lines[insertIdx - 1] is IniLine.Raw && (lines[insertIdx - 1] as IniLine.Raw).text.isBlank()) {
                insertIdx--
            }
            lines.add(insertIdx, IniLine.Entry(section, key, value))
        } else {
            if (lines.isNotEmpty() && (lines.last() as? IniLine.Raw)?.text?.isNotBlank() != false) {
                lines.add(IniLine.Raw(""))
            }
            lines.add(IniLine.Section(section, "[$section]"))
            lines.add(IniLine.Entry(section, key, value))
        }
        return this
    }

    fun sections(): Set<String> =
        lines.filterIsInstance<IniLine.Section>().map { it.name }.toSet()

    fun serialize(): String = lines.joinToString("\n") { line ->
        when (line) {
            is IniLine.Raw -> line.text
            is IniLine.Section -> line.rawHeader
            is IniLine.Entry -> "${line.key}${line.separator}${line.value}"
        }
    }
}

object IniSerializer {

    fun parse(content: String, defaultSeparator: String = " = "): IniDocument {
        val normalized = content.replace("\r\n", "\n")
        val rawLines = normalized.split("\n")
        val parsed = mutableListOf<IniDocument.IniLine>()
        var currentSection = ""

        for (raw in rawLines) {
            val trimmed = raw.trim()
            when {
                trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") -> {
                    parsed += IniDocument.IniLine.Raw(raw)
                }
                trimmed.startsWith("[") && trimmed.endsWith("]") -> {
                    currentSection = trimmed.substring(1, trimmed.length - 1)
                    parsed += IniDocument.IniLine.Section(currentSection, raw)
                }
                raw.contains("=") -> {
                    val eqIdx = raw.indexOf('=')
                    val key = raw.substring(0, eqIdx).trim()
                    val afterEq = raw.substring(eqIdx + 1)
                    val value = afterEq.trim()
                    val sep = if (raw.contains(" = ")) " = " else defaultSeparator
                    parsed += IniDocument.IniLine.Entry(currentSection, key, value, sep)
                }
                else -> {
                    parsed += IniDocument.IniLine.Raw(raw)
                }
            }
        }
        return IniDocument(parsed)
    }
}
