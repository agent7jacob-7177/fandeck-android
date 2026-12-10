package com.code7.fandeck.data.feed

/** What [readXml] reports, in document order. */
internal sealed interface XmlEvent {
    data class Start(
        val name: String,
        val attributes: Map<String, String>,
    ) : XmlEvent

    data class End(
        val name: String,
    ) : XmlEvent

    data class Text(
        val text: String,
    ) : XmlEvent
}

/** The document is not well-formed XML (or has a DOCTYPE, which a feed never needs). */
internal class XmlSyntaxException(
    message: String,
) : Exception(message)

/**
 * A small non-validating XML reader, enough for an Atom feed: elements, attributes, text with the
 * predefined and numeric entities, CDATA, comments and processing instructions. Names are reported
 * as written (`yt:videoId`), as a SAX parser without namespace awareness does.
 *
 * Like SAX, it reports every event up to the first error and then throws [XmlSyntaxException]:
 * for a DOCTYPE (so no entity can be declared or fetched), an unknown entity, a mismatched or
 * unclosed element, or text outside the root element.
 */
internal fun readXml(
    xml: String,
    onEvent: (XmlEvent) -> Unit,
) {
    XmlScanner(xml, onEvent).run()
}

private class XmlScanner(
    private val xml: String,
    private val onEvent: (XmlEvent) -> Unit,
) {
    private var pos = if (xml.startsWith(BYTE_ORDER_MARK)) 1 else 0
    private val open = ArrayDeque<String>()
    private var rootSeen = false

    fun run() {
        while (pos < xml.length) {
            if (xml[pos] == '<') markup() else text()
        }
        if (open.isNotEmpty()) fail("Unclosed element <${open.last()}>")
        if (!rootSeen) fail("No root element")
    }

    private fun markup() {
        when {
            xml.startsWith("<?", pos) -> pos = after("?>")
            xml.startsWith("<!--", pos) -> pos = after("-->")
            xml.startsWith("<![CDATA[", pos) -> cdata()
            xml.startsWith("<!", pos) -> fail("DOCTYPE and declarations are not allowed")
            xml.startsWith("</", pos) -> endTag()
            else -> startTag()
        }
    }

    private fun cdata() {
        val start = pos + CDATA_OPEN.length
        val end = xml.indexOf("]]>", start).takeIf { it >= 0 } ?: fail("Unclosed CDATA")
        if (open.isEmpty()) fail("CDATA outside the root element")
        onEvent(XmlEvent.Text(xml.substring(start, end)))
        pos = end + CDATA_CLOSE_LENGTH
    }

    private fun text() {
        val end = xml.indexOf('<', pos).let { if (it < 0) xml.length else it }
        val raw = xml.substring(pos, end)
        pos = end
        if (open.isEmpty()) {
            if (raw.isNotBlank()) fail("Text outside the root element")
            return
        }
        onEvent(XmlEvent.Text(XmlEntities.decode(raw)))
    }

    private fun endTag() {
        val close = xml.indexOf('>', pos).takeIf { it >= 0 } ?: fail("Unclosed end tag")
        val name = xml.substring(pos + 2, close).trimEnd()
        if (open.lastOrNull() != name) fail("Unexpected </$name>")
        open.removeLast()
        pos = close + 1
        onEvent(XmlEvent.End(name))
    }

    private fun startTag() {
        pos++
        val name = name()
        if (open.isEmpty() && rootSeen) fail("A second root element <$name>")
        val attributes = LinkedHashMap<String, String>()
        while (true) {
            skipSpace()
            when {
                pos >= xml.length -> {
                    fail("Unclosed start tag <$name>")
                }

                xml.startsWith("/>", pos) -> {
                    pos += 2
                    rootSeen = true
                    onEvent(XmlEvent.Start(name, attributes))
                    onEvent(XmlEvent.End(name))
                    return
                }

                xml[pos] == '>' -> {
                    pos++
                    rootSeen = true
                    open.addLast(name)
                    onEvent(XmlEvent.Start(name, attributes))
                    return
                }

                else -> {
                    attribute(attributes)
                }
            }
        }
    }

    private fun attribute(into: MutableMap<String, String>) {
        val key = name()
        skipSpace()
        if (pos >= xml.length || xml[pos] != '=') fail("Attribute $key has no value")
        pos++
        skipSpace()
        val quote = xml.getOrNull(pos)?.takeIf { it == '"' || it == '\'' } ?: fail("Unquoted attribute $key")
        val end = xml.indexOf(quote, pos + 1).takeIf { it >= 0 } ?: fail("Unclosed attribute $key")
        val raw = xml.substring(pos + 1, end)
        if ('<' in raw) fail("'<' in attribute $key")
        if (key in into) fail("Duplicate attribute $key")
        into[key] = XmlEntities.decode(raw)
        pos = end + 1
    }

    private fun name(): String {
        val start = pos
        while (pos < xml.length && isXmlNameChar(xml[pos])) pos++
        if (pos == start) fail("Missing name")
        return xml.substring(start, pos)
    }

    private fun skipSpace() {
        while (pos < xml.length && xml[pos].isWhitespace()) pos++
    }

    private fun after(marker: String): Int =
        xml.indexOf(marker, pos).takeIf { it >= 0 }?.plus(marker.length) ?: fail("Unclosed $marker")

    private companion object {
        val BYTE_ORDER_MARK = Char(0xFEFF)
        const val CDATA_OPEN = "<![CDATA["
        const val CDATA_CLOSE_LENGTH = 3
    }
}

private fun fail(message: String): Nothing = throw XmlSyntaxException(message)

/** Whether [c] can be part of an element or attribute name (this reader is lenient about which). */
private fun isXmlNameChar(c: Char) = !c.isWhitespace() && c != '>' && c != '/' && c != '='

/** The predefined and numeric character references of XML. */
private object XmlEntities {
    private const val HEX = 16
    private const val SURROGATE_START = 0xD800
    private const val SURROGATE_END = 0xDFFF
    private const val SUPPLEMENTARY_START = 0x10000
    private const val MAX_CODE_POINT = 0x10FFFF
    private const val LOW_SURROGATE_START = 0xDC00
    private const val SURROGATE_BITS = 10
    private const val LOW_SURROGATE_MASK = 0x3FF
    private val NAMED = mapOf("lt" to "<", "gt" to ">", "amp" to "&", "quot" to "\"", "apos" to "'")

    fun decode(raw: String): String {
        if ('&' !in raw) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c != '&') {
                out.append(c)
                i++
                continue
            }
            val semi = raw.indexOf(';', i).takeIf { it > i } ?: fail("Unterminated entity")
            appendEntity(out, raw.substring(i + 1, semi))
            i = semi + 1
        }
        return out.toString()
    }

    private fun appendEntity(
        out: StringBuilder,
        entity: String,
    ) {
        val named = NAMED[entity]
        if (named != null) {
            out.append(named)
            return
        }
        val code =
            when {
                entity.startsWith("#x") -> entity.substring(2).toIntOrNull(HEX)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()
                else -> null
            } ?: fail("Unknown entity &$entity;")
        appendCodePoint(out, code)
    }

    private fun appendCodePoint(
        out: StringBuilder,
        code: Int,
    ) {
        when {
            code in 1 until SURROGATE_START || code in (SURROGATE_END + 1) until SUPPLEMENTARY_START -> {
                out.append(code.toChar())
            }

            code in SUPPLEMENTARY_START..MAX_CODE_POINT -> {
                val offset = code - SUPPLEMENTARY_START
                out.append((SURROGATE_START + (offset shr SURROGATE_BITS)).toChar())
                out.append((LOW_SURROGATE_START + (offset and LOW_SURROGATE_MASK)).toChar())
            }

            else -> {
                fail("Invalid character reference $code")
            }
        }
    }
}
