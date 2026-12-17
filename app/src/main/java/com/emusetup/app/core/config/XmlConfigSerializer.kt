package com.emusetup.app.core.config

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Serializador XML seguro (sin XXE/DTD) para configuraciones de Cemu (`settings.xml`, `controller0.xml`).
 * Preserva estructura jerárquica, declaración UTF-8, tags vacíos y escape XML estándar.
 */
class XmlConfigDocument internal constructor(
    private val document: Document,
    private val indentUnit: String
) {
    fun getText(vararg path: String): String? = findElement(*path)?.textContent

    fun setText(value: String, vararg path: String): XmlConfigDocument {
        val el = findOrCreateElement(*path)
        el.textContent = value
        return this
    }

    fun rootTagName(): String = document.documentElement.tagName

    private fun findElement(vararg path: String): Element? {
        var current: Element = document.documentElement
        val startIdx = if (path.isNotEmpty() && path[0] == current.tagName) 1 else 0
        for (i in startIdx until path.size) {
            val child = firstChildElement(current, path[i]) ?: return null
            current = child
        }
        return current
    }

    private fun findOrCreateElement(vararg path: String): Element {
        var current: Element = document.documentElement
        val startIdx = if (path.isNotEmpty() && path[0] == current.tagName) 1 else 0
        for (i in startIdx until path.size) {
            val existing = firstChildElement(current, path[i])
            current = existing ?: document.createElement(path[i]).also { current.appendChild(it) }
        }
        return current
    }

    private fun firstChildElement(parent: Element, tagName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && node.nodeName == tagName) {
                return node as Element
            }
        }
        return null
    }

    fun serialize(): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        writeElement(document.documentElement, 0, sb)
        return sb.toString().trimEnd('\n')
    }

    private fun writeElement(el: Element, depth: Int, sb: StringBuilder) {
        val indent = indentUnit.repeat(depth)
        sb.append(indent).append('<').append(el.tagName)

        val attrs = el.attributes
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            sb.append(' ').append(attr.nodeName).append("=\"").append(escapeXmlAttr(attr.nodeValue)).append('"')
        }

        val childElements = mutableListOf<Element>()
        val children = el.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) childElements += n as Element
        }

        if (childElements.isNotEmpty()) {
            sb.append(">\n")
            childElements.forEach { writeElement(it, depth + 1, sb) }
            sb.append(indent).append("</").append(el.tagName).append(">\n")
        } else {
            val text = el.textContent ?: ""
            if (text.isEmpty() && attrs.length > 0) {
                sb.append("/>\n")
            } else if (text.isEmpty() && isSelfClosingTag(el.tagName)) {
                sb.append("/>\n")
            } else {
                sb.append('>').append(escapeXmlText(text)).append("</").append(el.tagName).append(">\n")
            }
        }
    }

    private fun isSelfClosingTag(tag: String): Boolean =
        tag == "GamePaths" || tag == "GameCache" || tag == "AccountService"

    private fun escapeXmlText(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escapeXmlAttr(s: String): String = escapeXmlText(s)
        .replace("\"", "&quot;")
}

object XmlConfigSerializer {

    fun parse(content: String, indentUnit: String = "    "): XmlConfigDocument {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(ByteArrayInputStream(content.toByteArray(Charsets.UTF_8)))
        doc.documentElement.normalize()
        return XmlConfigDocument(doc, indentUnit)
    }
}
