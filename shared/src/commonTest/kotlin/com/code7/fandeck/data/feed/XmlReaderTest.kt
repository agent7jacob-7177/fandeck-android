package com.code7.fandeck.data.feed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class XmlReaderTest {
    private fun events(xml: String): List<XmlEvent> = buildList { readXml(xml) { add(it) } }

    @Test
    fun elementsAttributesAndTextComeInDocumentOrder() {
        val xml = """<?xml version="1.0"?><!-- c --><feed a='1'><yt:videoId>x</yt:videoId><m:t url="u&amp;v"/></feed>"""
        assertEquals(
            listOf(
                XmlEvent.Start("feed", mapOf("a" to "1")),
                XmlEvent.Start("yt:videoId", emptyMap()),
                XmlEvent.Text("x"),
                XmlEvent.End("yt:videoId"),
                XmlEvent.Start("m:t", mapOf("url" to "u&v")),
                XmlEvent.End("m:t"),
                XmlEvent.End("feed"),
            ),
            events(xml),
        )
    }

    @Test
    fun entitiesAndCdataAreDecoded() {
        val texts =
            events(
                "<a>&lt;&gt;&quot;&apos;&#233;&#x1F600;<![CDATA[<b>&amp;]]></a>",
            ).filterIsInstance<XmlEvent.Text>()
        assertEquals("<>\"'é😀<b>&amp;", texts.joinToString("") { it.text })
    }

    @Test
    fun malformedDocumentsFailAfterTheEventsBeforeTheError() {
        val seen = mutableListOf<XmlEvent>()
        assertFailsWith<XmlSyntaxException> { readXml("<feed><entry>") { seen.add(it) } }
        assertEquals(listOf<XmlEvent>(XmlEvent.Start("feed", emptyMap()), XmlEvent.Start("entry", emptyMap())), seen)
        assertFailsWith<XmlSyntaxException> { events("<a></b>") }
        assertFailsWith<XmlSyntaxException> { events("<a>&nope;</a>") }
        assertFailsWith<XmlSyntaxException> {
            events(
                "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>",
            )
        }
        assertFailsWith<XmlSyntaxException> { events("text<a/>") }
        assertFailsWith<XmlSyntaxException> { events("<a/><b/>") }
    }

    @Test
    fun feedParserKeepsEntriesBeforeAnError() {
        val xml =
            "<feed><entry><yt:videoId>v1</yt:videoId><title>One</title><published>p</published>" +
                "<media:thumbnail url=\"t\"/></entry><entry><title>Two"
        assertEquals(listOf(Video("v1", "One", "p", "t")), YouTubeFeedParser.parse(xml))
    }
}
