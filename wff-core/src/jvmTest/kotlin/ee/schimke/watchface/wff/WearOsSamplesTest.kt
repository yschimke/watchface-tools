package ee.schimke.watchface.wff

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Round-trips and validates the Apache-2.0 wear-os-samples watch faces (see the NOTICE next to
 * them).
 */
val WearOsSamplesTest by testSuite {
  testSuite("watch faces round trip") {
    for (name in expectedMinimum.keys) {
      test("$name") {
        val src = read("$name/raw/watchface.xml")
        val doc = WffXmlParser.parse(src)
        val once = WffXmlWriter.write(doc)
        val reparsed = WffXmlParser.parse(once)
        assertEquals(doc, reparsed, "$name: parse(write(x)) != x")
        assertEquals(once, WffXmlWriter.write(reparsed), "$name: writer is not idempotent")
      }
    }
  }

  testSuite("attribute order and text survive round trip") {
    for (name in expectedMinimum.keys) {
      test("$name") {
        val src = WffXmlParser.parse(read("$name/raw/watchface.xml"))
        val out = WffXmlParser.parse(WffXmlWriter.write(src))
        fun flatten(e: WffElement): List<String> =
          listOf("${e.name}${e.attributes.map { it.name to it.value }}${e.textContent()}") +
            e.childElements.flatMap(::flatten)
        assertEquals(flatten(src.root), flatten(out.root), name)
        assertEquals(src.prolog, out.prolog, "$name licence header")
      }
    }
  }

  testSuite("watch face info round trips") {
    for (name in expectedMinimum.keys) {
      test("$name") {
        val src = read("$name/xml/watch_face_info.xml")
        val doc = WffXmlParser.parse(src)
        val once = doc.toXml()
        assertEquals(once, WffXmlParser.parse(once).toXml(), name)
        val info = WffWatchFaceInfo.fromDocument(doc)
        assertTrue(info.preview.startsWith("@drawable/"), name)
        assertEquals(emptyList(), info.extra, "$name has unmodelled WatchFaceInfo elements")
      }
    }
  }

  testSuite("samples validate at their minimum version") {
    for ((name, min) in expectedMinimum) {
      test("$name, format $min") {
        val doc = WffXmlParser.parse(read("$name/raw/watchface.xml"))
        assertEquals(min, WffValidator.minimumVersion(doc), "$name minimum version")
        val diagnostics = WffValidator.check(doc, min)
        assertEquals(emptyList(), diagnostics.filter { it.severity == WffSeverity.ERROR }, name)
        assertEquals(emptyList(), diagnostics, "$name should have no warnings either")
        assertEquals(emptyList(), WffValidator.check(doc, WffVersion.LATEST), name)
      }
    }
  }

  testSuite("samples fail one version below their minimum") {
    for ((name, min) in expectedMinimum.filterValues { it > WffVersion.V1 }) {
      test("$name, format $min") {
        val doc = WffXmlParser.parse(read("$name/raw/watchface.xml"))
        val below = WffVersion.entries[min.ordinal - 1]
        assertTrue(WffValidator.errors(doc, below).isNotEmpty(), "$name should need > $below")
      }
    }
  }
}

// Minimum WFF version per sample according to the XSD-generated schema. Weather reads to v1
// because the validator does not yet check expression data sources ([WEATHER.*] is v2).
private val expectedMinimum =
  mapOf(
    "SimpleAnalog" to WffVersion.V1,
    "SimpleDigital" to WffVersion.V1,
    "Complications" to WffVersion.V2,
    "Flavors" to WffVersion.V2,
    "Weather" to WffVersion.V2, // [WEATHER.*] data sources arrived in format version 2
    "PhotosMulti" to WffVersion.V4,
    "PhotosMask" to WffVersion.V4,
  )

private fun read(path: String): String =
  checkNotNull(WffXmlParser::class.java.getResource("/wear-os-samples/$path")) { "missing $path" }
    .readText(Charsets.UTF_8)
