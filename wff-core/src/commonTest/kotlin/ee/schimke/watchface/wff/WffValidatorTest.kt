package ee.schimke.watchface.wff

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertTrue

val WffValidatorTest by testSuite {
  test("minimal face passes at V1") {
    val doc =
      parse(
        """<WatchFace width="450" height="450"><Scene><Group name="g" x="0" y="0" width="1" height="1"/></Scene></WatchFace>""",
      )
    assertEquals(emptyList(), WffValidator.check(doc, WffVersion.V1))
    assertEquals(WffVersion.V1, WffValidator.minimumVersion(doc))
  }

  test("v2 only construct fails at V1") {
    val doc =
      parse(
        """<WatchFace width="450" height="450">
             <UserConfigurations><Flavors defaultValue="a"><Flavor id="a" displayName="A"><Configuration id="c" optionId="o"/></Flavor></Flavors></UserConfigurations>
             <Scene/>
           </WatchFace>""",
      )
    val v1 = WffValidator.errors(doc, WffVersion.V1)
    assertEquals(
      listOf(
        "/WatchFace/UserConfigurations/Flavors",
        "/WatchFace/UserConfigurations/Flavors/Flavor",
        "/WatchFace/UserConfigurations/Flavors/Flavor/Configuration",
      ),
      v1.filter { it.code == WffDiagnosticCode.ELEMENT_TOO_NEW }.map { it.path },
    )
    assertEquals(emptyList(), WffValidator.check(doc, WffVersion.V2))
    assertEquals(WffVersion.V2, WffValidator.minimumVersion(doc))
  }

  test("newer attribute is an error on an older target") {
    // Group@blendMode arrived in format version 5.
    val doc =
      parse(
        """<WatchFace width="1" height="1"><Scene><Group name="g" x="0" y="0" width="1" height="1" blendMode="MULTIPLY"/></Scene></WatchFace>""",
      )
    val d = WffValidator.check(doc, WffVersion.V4).single()
    assertEquals(WffDiagnosticCode.ATTRIBUTE_TOO_NEW, d.code)
    assertEquals("/WatchFace/Scene/Group/@blendMode", d.path)
    assertEquals(emptyList(), WffValidator.check(doc, WffVersion.V5))
    assertEquals(WffVersion.V5, WffValidator.minimumVersion(doc))
  }

  test("generated schema covers the latest version") {
    assertEquals(GENERATED_LATEST_VERSION, WffVersion.LATEST.number)
    val listOption = WffSchema.elements.getValue("UserConfigurations.ListConfiguration.ListOption")
    assertEquals(WffVersion.V5, listOption.attribute("childSettingIds")?.sinceVersion)
    assertEquals(WffVersion.V5, listOption.attribute("complicationSlotIds")?.sinceVersion)
    assertEquals(
      WffVersion.V5,
      WffSchema.elements.getValue("Font").attribute("minSize")?.sinceVersion,
    )
  }

  test("missing required attribute and paths") {
    val doc =
      parse(
        """<WatchFace width="1" height="1"><Scene>
             <Group name="a" x="0" y="0" width="1" height="1"/>
             <Group name="b" x="0" y="0" width="1" height="1"><PartText x="0" y="0" width="1" height="1"><Variant mode="AMBIENT" target="alpha"/></PartText></Group>
           </Scene></WatchFace>""",
      )
    val d = WffValidator.check(doc, WffVersion.V4).single()
    assertEquals(WffDiagnosticCode.MISSING_REQUIRED_ATTRIBUTE, d.code)
    assertEquals("/WatchFace/Scene/Group[2]/PartText/Variant", d.path)
  }

  test("disallowed child is error unknown element is warning") {
    val doc =
      parse(
        """<WatchFace width="1" height="1"><Scene><Stroke color="#fff" thickness="1"/><Mystery a="b"><Inner/></Mystery></Scene></WatchFace>""",
      )
    val byCode = WffValidator.check(doc, WffVersion.V4).associateBy { it.code }
    assertEquals(WffSeverity.ERROR, byCode.getValue(WffDiagnosticCode.DISALLOWED_CHILD).severity)
    assertEquals(
      "/WatchFace/Scene/Stroke",
      byCode.getValue(WffDiagnosticCode.DISALLOWED_CHILD).path,
    )
    assertEquals(WffSeverity.WARNING, byCode.getValue(WffDiagnosticCode.UNKNOWN_ELEMENT).severity)
    assertEquals(
      "/WatchFace/Scene/Mystery",
      byCode.getValue(WffDiagnosticCode.UNKNOWN_ELEMENT).path,
    )
    assertEquals(2, byCode.size)
    // passthrough: the unknown subtree survives a round trip
    assertTrue(WffXmlParser.parse(doc.toXml()).toXml().contains("<Mystery a=\"b\">"))
  }

  test("wrong root is reported") {
    val d = WffValidator.check(parse("<Other/>"), WffVersion.V1).single()
    assertEquals(WffDiagnosticCode.UNEXPECTED_ROOT, d.code)
  }

  testSuite("schema is self consistent") {
    for (spec in WffSchema.elements.values) {
      test("$spec") {
        for (id in spec.childIds) {
          assertTrue(id in WffSchema.elements, "${spec.id} references unknown child $id")
        }
        val names = spec.childIds.map { WffSchema.elements.getValue(it).name }
        assertEquals(names.size, names.toSet().size, "${spec.id} has ambiguous child names $names")
      }
    }
  }
}

private fun parse(xml: String) = WffXmlParser.parse(xml)
