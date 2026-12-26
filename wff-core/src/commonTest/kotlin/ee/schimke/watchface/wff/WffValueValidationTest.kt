package ee.schimke.watchface.wff

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regression tests for the value, expression, data source and content-model checks, built from the
 * minimal faces the dogfood runs reduced their findings to.
 */
val WffValueValidationTest by testSuite {
  test("numeric values collapse xml whitespace") {
    // XSD numeric types collapse whitespace; WffXmlParser keeps attribute text verbatim.
    val padded =
      WffXmlParser.parse(
        """<WatchFace width=" 450 " height="450  "><Scene><PartDraw x=" 0" y="0 " width="10" height="10">$SHAPE</PartDraw></Scene></WatchFace>""",
      )
    assertEquals(emptyList(), errors(padded))
  }

  test("nan fails a bounded number") {
    // Font size is a positive float: NaN compares false against every bound, so it must be refused
    // explicitly, as the XSD validator does.
    val doc =
      face(
        """<PartText x="0" y="0" width="450" height="50"><Text><Font family="SYNC_TO_DEVICE" size="NaN" color="#ffffffff">x</Font></Text></PartText>""",
      )
    val d = only(doc)
    assertEquals(WffDiagnosticCode.INVALID_VALUE, d.code)
    assertTrue(d.path.endsWith("/Font/@size"), d.path)
  }

  test("bad colour is an error with its path") {
    // a/work: `<Fill color="not-a-colour"/>` packaged with exit 0.
    val doc =
      face(
        """<PartDraw x="0" y="0" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Fill color="not-a-colour"/></Ellipse></PartDraw>""",
      )
    val d = only(doc)
    assertEquals(WffDiagnosticCode.INVALID_VALUE, d.code)
    assertEquals("/WatchFace/Scene/PartDraw/Ellipse/Fill/@color", d.path)
    assertTrue("not-a-colour" in d.message, d.message)
  }

  testSuite("colour formats") {
    for (ok in
      listOf("#ff000000", "#FF00aa", "[CONFIGURATION.themeColor.1]", "[COMPLICATION.TEXT]")) {
      test("$ok is accepted") {
        val doc =
          face(
            """<PartDraw x="0" y="0" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Fill color="$ok"/></Ellipse></PartDraw>""",
          )
        assertEquals(emptyList(), WffValidator.check(doc, WffVersion.V4), ok)
      }
    }
    for (bad in listOf("#fff", "#12345", "red", "ff000000", "#ggg000")) {
      test("$bad is refused") {
        val doc =
          face(
            """<PartDraw x="0" y="0" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Fill color="$bad"/></Ellipse></PartDraw>""",
          )
        assertEquals(WffDiagnosticCode.INVALID_VALUE, only(doc, WffVersion.V4).code, bad)
      }
    }
  }

  test("numbers and booleans") {
    val bad = face("""<PartDraw x="0" y="0" width="abc" height="10">$SHAPE</PartDraw>""")
    val d = only(bad)
    assertEquals(WffDiagnosticCode.INVALID_VALUE, d.code)
    assertEquals("/WatchFace/Scene/PartDraw/@width", d.path)

    val negative = face("""<PartDraw x="0" y="0" width="-5" height="10">$SHAPE</PartDraw>""")
    assertEquals("/WatchFace/Scene/PartDraw/@width", only(negative).path)

    val flag =
      face(
        """<PartDraw x="0" y="0" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Stroke color="#ffffffff" thickness="2" cap="BUTT"/></Ellipse></PartDraw>""",
      )
    assertEquals(emptyList(), WffValidator.check(flag, WffVersion.V1))
    val enumBad =
      face(
        """<PartDraw x="0" y="0" width="10" height="10"><Ellipse x="0" y="0" width="10" height="10"><Stroke color="#ffffffff" thickness="2" cap="POINTY"/></Ellipse></PartDraw>""",
      )
    assertEquals("/WatchFace/Scene/PartDraw/Ellipse/Stroke/@cap", only(enumBad).path)
  }

  test("enum value newer than target and not in the enum") {
    // a/work: supportedTypes="GOAL_PROGRESS WEIGHTED_ELEMENTS BOGUS" at v1.
    val doc = face(slot("0", "SHORT_TEXT GOAL_PROGRESS WEIGHTED_ELEMENTS"))
    val v1 = errors(doc, WffVersion.V1)
    assertTrue(v1.all { it.code == WffDiagnosticCode.VALUE_TOO_NEW }, v1.toString())
    assertEquals(
      listOf("/WatchFace/Scene/ComplicationSlot/@supportedTypes"),
      v1.map { it.path }.distinct(),
    )
    assertEquals(emptyList(), WffValidator.check(doc, WffVersion.V2))
    assertEquals(WffVersion.V2, WffValidator.minimumVersion(doc))

    val bogus = face(slot("0", "SHORT_TEXT BOGUS"))
    assertEquals(WffDiagnosticCode.INVALID_VALUE, only(bogus).code)
  }

  test("duplicate slot id") {
    val doc = face(slot("0", "SHORT_TEXT") + slot("0", "SHORT_TEXT") + slot("1", "SHORT_TEXT"))
    val d = only(doc)
    assertEquals(WffDiagnosticCode.DUPLICATE_ID, d.code)
    assertEquals("/WatchFace/Scene/ComplicationSlot[2]/@slotId", d.path)
  }

  test("template needs a parameter") {
    // c/work/repro/T1-template-without-parameter.xml
    val doc =
      face(
        """<PartText x="0" y="0" width="450" height="40"><Text><Font family="SYNC_TO_DEVICE" size="24" color="#FFFFFFFF"><Template><![CDATA[Hello]]></Template></Font></Text></PartText>""",
      )
    val d = only(doc)
    assertEquals(WffDiagnosticCode.MISSING_REQUIRED_CHILD, d.code)
    assertEquals("/WatchFace/Scene/PartText/Text/Font/Template", d.path)
    assertTrue("Parameter" in d.message, d.message)
  }

  test("list option holds exactly one child") {
    // b/work/repro/lo-draw-text.xml: a scene-level ListOption holding two children.
    val two =
      face(
        """<ListConfiguration id="w">
             <ListOption id="a">
               <PartDraw x="0" y="0" width="1" height="1">$SHAPE</PartDraw>
               <PartText x="0" y="0" width="1" height="1"><Text><Font family="SYNC_TO_DEVICE" size="3" color="#ffffffff"><Template>%s<Parameter expression="1"/></Template></Font></Text></PartText>
             </ListOption>
           </ListConfiguration>""",
      )
    val d = only(two)
    assertEquals(WffDiagnosticCode.TOO_MANY_CHILDREN, d.code)
    assertEquals("/WatchFace/Scene/ListConfiguration/ListOption", d.path)
    assertTrue("Group" in d.message, d.message)

    val one =
      face(
        """<ListConfiguration id="w"><ListOption id="a"><Group name="g" x="0" y="0" width="1" height="1"/></ListOption></ListConfiguration>""",
      )
    assertEquals(emptyList(), errors(one))

    val none = face("""<ListConfiguration id="w"><ListOption id="a"/></ListConfiguration>""")
    assertEquals(WffDiagnosticCode.MISSING_REQUIRED_CHILD, only(none).code)
  }

  test("weather source needs version2") {
    // c/work/repro/V1-weather-at-v1.xml
    val doc = face(text("[WEATHER.TEMPERATURE]"))
    val v1 = only(doc, WffVersion.V1)
    assertEquals(WffDiagnosticCode.DATA_SOURCE_TOO_NEW, v1.code)
    assertEquals("/WatchFace/Scene/PartText/Text/Font/Template/Parameter/@expression", v1.path)
    assertEquals(emptyList(), errors(doc, WffVersion.V2))
    assertEquals(WffVersion.V2, WffValidator.minimumVersion(doc))
    // indexed forms resolve through the {index} pattern
    assertEquals(
      WffVersion.V2,
      WffValidator.minimumVersion(face(text("[WEATHER.HOURS.3.TEMPERATURE]"))),
    )
  }

  test("data source and function versions") {
    assertEquals(WffVersion.V1, WffValidator.minimumVersion(face(text("[HOUR_0_23] * 15"))))
    assertEquals(WffVersion.V2, WffValidator.minimumVersion(face(text("[SECOND_TENS_DIGIT]"))))
    assertEquals(WffVersion.V3, WffValidator.minimumVersion(face(text("[SECONDS_SINCE_EPOCH]"))))
    assertEquals(
      WffVersion.V4,
      WffValidator.minimumVersion(face(text("colorRgb(255, 0, 0)"))),
    )
    val d = only(face(text("colorRgb(255, 0, 0)")), WffVersion.V3)
    assertEquals(WffDiagnosticCode.FUNCTION_TOO_NEW, d.code)
  }

  test("unknown source and function are errors") {
    // d/work/probes/repro-... `[NOT_A_SOURCE]`
    val d = only(face(text("[NOT_A_SOURCE]")))
    assertEquals(WffDiagnosticCode.UNKNOWN_DATA_SOURCE, d.code)
    assertTrue("NOT_A_SOURCE" in d.message, d.message)
    assertEquals(WffDiagnosticCode.UNKNOWN_FUNCTION, only(face(text("frobnicate(1)"))).code)
    // arity matters: clamp takes three arguments
    assertEquals(WffDiagnosticCode.UNKNOWN_FUNCTION, only(face(text("clamp(1, 2)"))).code)
  }

  testSuite("face defined sources are not unknown") {
    for (e in
      listOf("[CONFIGURATION.theme]", "[COMPLICATION.RANGED_VALUE_VALUE]", "[REFERENCE.r]")) {
      test("$e") {
        assertEquals(emptyList(), WffValidator.check(face(text(e)), WffVersion.V4), e)
      }
    }
  }

  test("garbage expression is reported with its node path") {
    // d/work/probes/v1-datasource.xml: `[NOT_A_REAL_SOURCE] + (1`
    val doc =
      face(
        text("[WEATHER.TEMPERATURE]", "%d") + text("[NOT_A_REAL_SOURCE] + (1", "%d"),
      )
    val d = errors(doc).single()
    assertEquals(WffDiagnosticCode.INVALID_EXPRESSION, d.code)
    assertEquals(
      "/WatchFace/Scene/PartText[2]/Text/Font/Template/Parameter/@expression",
      d.path,
    )
  }

  test("expression syntax") {
    val valid =
      listOf(
        "[SECOND] * 6 + 180",
        "(1 + 2) * 3",
        "-[HOUR_0_23]",
        "[HOUR_0_23] > 12 ? 1 : 0",
        "clamp([BATTERY_PERCENT], 0, 100)",
        "numberFormat(\"00\", [MINUTE])",
        "\"--\"",
        "[A] == [B] && ![C]",
        "colorRgb(10, 20, 30)",
        "extractColorFromColors(#ff0000 #00ff00 #0000ff, 3, 1)",
      )
    for (e in valid) assertNull(WffExpressions.parse(e).syntaxError, e)
    val invalid =
      listOf(
        "",
        "--",
        "[NOT_A_REAL_SOURCE] + (1",
        "(1 + 2",
        "1 +",
        "* 3",
        "[SECOND",
        "SECOND]",
        "1 ? 2",
        "max(1,",
        "\"unterminated",
        "1 \$ 2",
      )
    for (e in invalid) assertTrue(
      WffExpressions.parse(e).syntaxError != null,
      "'$e' should not parse",
    )
    val a = WffExpressions.parse("clamp([BATTERY_PERCENT], 0, 100) + [WEATHER.HOURS.2.UV_INDEX]")
    assertEquals(listOf("BATTERY_PERCENT", "WEATHER.HOURS.2.UV_INDEX"), a.sources)
    assertEquals(listOf("clamp/3"), a.functions)
  }

  test("expression element text") {
    val bad =
      WffXmlParser.parse(
        """<WatchFace width="1" height="1"><Scene><Condition><Expressions><Expression name="e"><![CDATA[[A + ]]></Expression></Expressions><Compare expression="e"><PartDraw x="0" y="0" width="1" height="1">$SHAPE</PartDraw></Compare></Condition></Scene></WatchFace>""",
      )
    val d = errors(bad).single { it.code == WffDiagnosticCode.INVALID_EXPRESSION }
    assertEquals("/WatchFace/Scene/Condition/Expressions/Expression", d.path)
  }

  test("every diagnostic carries a node path") {
    val doc =
      face(
        slot("0", "BOGUS") +
          slot("0", "SHORT_TEXT") +
          text("[NOPE] +") +
          """<PartDraw x="0" y="0" width="abc" height="10">$SHAPE</PartDraw>""",
      )
    val all = WffValidator.check(doc, WffVersion.V1)
    assertTrue(all.size >= 4, all.toString())
    assertTrue(all.all { it.path.startsWith("/WatchFace/") }, all.toString())
  }

  /**
   * Google's documented data-source table (developer.android.com/training/wearables/wff/common/
   * attributes/source-type, checked 2026-11-18) and its VersionRegistry list none of these seven,
   * so the version is the XSD's first listing and cannot be corrected from a Google source. The
   * documented weather names are `WEATHER.DAY_TEMPERATURE_HIGH` and `..._LOW` (version 2); the bare
   * `WEATHER.TEMPERATURE_HIGH`/`_LOW` appear only in the XSDs, from version 2.
   */
  test("data sources google does not document keep the xsd version") {
    for (n in
      listOf(
        "LANGUAGE_CODE",
        "LANGUAGE_COUNTRY_CODE",
        "LANGUAGE_TEXT_DIRECTION",
        "AMPM_STRING_ENG",
        "AMPM_STRING_SHORT",
      )) {
      assertEquals(1, GENERATED_DATA_SOURCES[n], n)
    }
    for (n in listOf("WEATHER.TEMPERATURE_HIGH", "WEATHER.TEMPERATURE_LOW")) {
      assertEquals(2, GENERATED_DATA_SOURCES[n], n)
    }
    // the documented spellings, version 2
    assertEquals(2, GENERATED_DATA_SOURCES["WEATHER.DAY_TEMPERATURE_HIGH"])
    assertEquals(2, GENERATED_DATA_SOURCES["WEATHER.DAY_TEMPERATURE_LOW"])
    assertEquals(1, GENERATED_DATA_SOURCES["LANGUAGE_LOCALE_NAME"])
  }

  test("children out of sequence order are reported") {
    // SecondHand is `Variant*` then `Sweep | Tick` (an xs:sequence).
    fun hand(children: String) =
      face(
        """<AnalogClock x="0" y="0" width="450" height="450"><SecondHand resource="s" x="0" y="0" width="10" height="10">$children</SecondHand></AnalogClock>""",
      )
    val variant = """<Variant mode="AMBIENT" target="alpha" value="0"/>"""
    val bad = hand("""<Sweep frequency="15"/>$variant""")
    val d = bad.let { errors(it).filter { e -> e.code == WffDiagnosticCode.ELEMENT_OUT_OF_ORDER } }
    assertEquals(1, d.size, errors(bad).toString())
    assertEquals("/WatchFace/Scene/AnalogClock/SecondHand/Variant", d.single().path)
    assertTrue("<Variant> must come before <Sweep>" in d.single().message, d.single().message)
    // the right order, and two Variants around nothing, are fine
    val good = hand("""$variant$variant<Sweep frequency="15"/>""")
    assertEquals(
      emptyList(),
      errors(good).filter { it.code == WffDiagnosticCode.ELEMENT_OUT_OF_ORDER },
    )
  }

  test("required children query") {
    val template = WffSchema.elements.getValue("Template")
    assertEquals(listOf("Parameter"), WffSchema.requiredChildren(template).map { it.id })
    assertTrue(!WffSchema.mayRemoveChild(template, "Parameter", listOf("Parameter")))
    assertTrue(WffSchema.mayRemoveChild(template, "Parameter", listOf("Parameter", "Parameter")))
    assertTrue(!WffSchema.mayRemoveChild(template, "Parameter", listOf("Other")))
    val listOption = WffSchema.elements.getValue("ListConfiguration.ListOption")
    // a scene-level ListOption needs exactly one child
    assertTrue(!WffSchema.mayRemoveChild(listOption, "Group", listOf("Group")))
  }
}

private val SHAPE =
  """<Ellipse x="0" y="0" width="1" height="1"><Fill color="#ffffffff"/></Ellipse>"""

private fun face(scene: String) =
  WffXmlParser.parse("""<WatchFace width="450" height="450"><Scene>$scene</Scene></WatchFace>""")

private fun text(expression: String, template: String = "%s") =
  """<PartText x="0" y="0" width="450" height="50"><Text><Font family="SYNC_TO_DEVICE" size="30" color="#ffffffff"><Template>$template<Parameter expression="$expression"/></Template></Font></Text></PartText>"""

private fun errors(doc: WffDocument, v: WffVersion = WffVersion.LATEST) =
  WffValidator.errors(doc, v)

private fun only(doc: WffDocument, v: WffVersion = WffVersion.LATEST): WffDiagnostic =
  errors(doc, v).single()

private fun slot(id: String, types: String) =
  """<ComplicationSlot slotId="$id" displayName="a" x="0" y="0" width="100" height="100" supportedTypes="$types"><BoundingOval x="0" y="0" width="100" height="100"/><Complication type="SHORT_TEXT"><PartDraw x="0" y="0" width="10" height="10">$SHAPE</PartDraw></Complication></ComplicationSlot>"""
