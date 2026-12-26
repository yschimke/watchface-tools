package ee.schimke.watchface.wff

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

val WffXmlTest by testSuite {
  test("preserves attribute order and writes canonical form") {
    val doc =
      WffXmlParser.parse("""<?xml version="1.0"?><A z="1"  b='2'><B/><C   x="&amp;&lt;"></C></A>""")
    assertEquals(listOf("z", "b"), doc.root.attributes.map { it.name })
    assertEquals(
      "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n" +
        "<A z=\"1\" b=\"2\">\n  <B/>\n  <C x=\"&amp;&lt;\"/>\n</A>\n",
      doc.toXml(),
    )
  }

  test("mixed content is kept verbatim") {
    val src = "<T>♡ %s<P e=\"[X]\"/>\n   </T>"
    val doc = WffXmlParser.parse(src)
    assertEquals(3, doc.root.children.size)
    assertEquals("♡ %s", (doc.root.children[0] as WffText).text)
    assertEquals("\n   ", (doc.root.children[2] as WffText).text)
    val once = doc.toXml()
    assertTrue(once.contains("<T>♡ %s<P e=\"[X]\"/>\n   </T>"))
    assertEquals(once, WffXmlParser.parse(once).toXml())
  }

  test("cdata comments and prolog") {
    val src =
      "<!-- licence -->\n<R><!--c--><E name=\"n\"><![CDATA[[A] != null && [B] < 2]]></E></R>\n<!--tail-->"
    val doc = WffXmlParser.parse(src)
    assertEquals(listOf(WffComment(" licence ")), doc.prolog)
    assertEquals(listOf(WffComment("tail")), doc.epilog)
    val e = doc.root.firstChild("E")!!
    assertEquals(listOf<WffNode>(WffCData("[A] != null && [B] < 2")), e.children)
    val once = doc.toXml()
    assertEquals(doc, WffXmlParser.parse(once))
    assertEquals(once, WffXmlParser.parse(once).toXml())
  }

  test("cdata terminator is split and stable") {
    val doc = WffDocument(WffElement("E", children = listOf(WffCData("a]]>b"))))
    val once = doc.toXml()
    assertEquals("a]]>b", WffXmlParser.parse(once).root.textContent())
    assertEquals(once, WffXmlParser.parse(once).toXml())
  }

  test("attribute whitespace and escapes round trip") {
    val doc = WffDocument(WffElement("E", listOf(WffAttribute("v", "a\nb\t\"c\" & <d>\r"))))
    val back = WffXmlParser.parse(doc.toXml())
    assertEquals(doc, back)
  }

  test("malformed input fails with position") {
    val ex = assertFailsWith<WffParseException> { WffXmlParser.parse("<A>\n  <B></A>") }
    assertEquals(2, ex.line)
    assertFailsWith<WffParseException> { WffXmlParser.parse("<A a=1/>") }
    assertFailsWith<WffParseException> { WffXmlParser.parse("<A a=\"1\" a=\"2\"/>") }
    assertFailsWith<WffParseException> { WffXmlParser.parse("") }
    assertFailsWith<WffParseException> { WffXmlParser.parse("<A>&bogus;</A>") }
  }

  test("bom and crlf are normalised") {
    val doc = WffXmlParser.parse("﻿<A>\r\n<B/>\r\n</A>")
    assertEquals(listOf("B"), doc.root.childElements.map { it.name })
  }

  test("non breaking space is content not formatting") {
    val doc = WffXmlParser.parse("<A><Template>&#160;</Template></A>")
    val template = doc.root.childElements.single()
    assertEquals("\u00A0", template.textContent())
    assertEquals(doc, WffXmlParser.parse(doc.toXml()))
  }

  test("literal less than in attribute is rejected") {
    assertFailsWith<WffParseException> { WffXmlParser.parse("<Compare expression=\"[X] < 2\"/>") }
    val ok = WffXmlParser.parse("<Compare expression=\"[X] &lt; 2\"/>")
    assertEquals("[X] < 2", ok.root.attributes.single().value)
  }

  test("carriage return in c data survives") {
    val doc = WffDocument(WffElement("E", children = listOf(WffCData("a\rb"))))
    val once = doc.toXml()
    assertEquals("a\rb", WffXmlParser.parse(once).root.textContent())
    assertEquals(once, WffXmlParser.parse(once).toXml())
  }

  test("forbidden character references fail") {
    assertFailsWith<WffParseException> { WffXmlParser.parse("<T>&#0;</T>") }
    assertFailsWith<WffParseException> { WffXmlParser.parse("<T>&#xD800;</T>") }
    assertEquals("\uFFFD", WffXmlParser.parse("<T>&#xFFFD;</T>").root.textContent())
  }
}
