@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The WFF expression compiler, against constant sources: Remote Compose folds an expression of
 * constants to its value at capture, so each compiled expression can be read back as a number.
 */
class WffExpressionsTest {
  private val sources =
    mapOf(
      "SECOND" to 32f,
      "MINUTE" to 8f,
      "HOUR_0_23" to 10f,
      "BATTERY_PERCENT" to 76f,
      "STEP_COUNT" to 6420f,
      "STEP_GOAL" to 10000f,
    )

  private val compiler = WffExpressionCompiler { name ->
    when {
      name in sources -> WffLive.Num(sources.getValue(name).rf)
      name == "CONFIGURATION.theme" -> WffLive.Choice(1f.rf, listOf("light", "dark", "red"))
      name == "CONFIGURATION.showSeconds" -> WffLive.Bool(1f.rf.isGreaterThan(0.5f.rf))
      name == "DAY_OF_WEEK_S" -> WffLive.Text("Thu".rs, "Thu")
      else -> null
    }
  }

  private fun n(text: String): Float =
    compiler.number(text).constantValueOrNull ?: error("$text did not fold to a constant")

  private fun b(text: String): Boolean =
    compiler.condition(text).constantValueOrNull ?: error("$text did not fold to a constant")

  private fun close(expected: Double, actual: Float, text: String) =
    assertTrue(abs(expected - actual) < 1e-4, "$text: expected $expected, was $actual")

  @Test
  fun numbersAndArithmetic() {
    assertEquals(7f, n("1 + 2 * 3"))
    assertEquals(9f, n("(1 + 2) * 3"))
    assertEquals(-4f, n("-(2 + 2)"))
    assertEquals(2f, n("10 % 4"))
    assertEquals(2.5f, n("5 / 2"))
    assertEquals(1500f, n("1.5e3"))
    assertEquals(0.25f, n(".25"))
    assertEquals(4f, n("+4"))
    assertEquals(3f, n("1 - -2"))
  }

  @Test
  fun sourcesAreRead() {
    assertEquals(192f, n("[SECOND] * 6"))
    assertEquals(304f, n("([HOUR_0_23] % 12 + [MINUTE] / 60) * 30"))
    assertEquals(0.76f, n("[BATTERY_PERCENT] / 100"))
  }

  @Test
  fun comparisonsAndLogic() {
    assertTrue(b("[SECOND] > 30"))
    assertTrue(!b("[SECOND] < 30"))
    assertTrue(b("[SECOND] >= 32 && [MINUTE] <= 8"))
    assertTrue(b("[SECOND] == 0 || [MINUTE] != 0"))
    assertTrue(b("!([SECOND] == 0)"))
    assertTrue(b("true"))
    assertTrue(!b("false"))
    // A number is true when it is not zero.
    assertTrue(b("[MINUTE]"))
    assertEquals(1f, n("[SECOND] > 30"))
  }

  @Test
  fun theTernaryChooses() {
    assertEquals(1f, n("[SECOND] > 30 ? 1 : 2"))
    assertEquals(2f, n("[SECOND] > 40 ? 1 : 2"))
    assertEquals(3f, n("false ? 1 : true ? 3 : 4"))
  }

  @Test
  fun functions() {
    assertEquals(3f, n("round(2.5)"))
    assertEquals(2f, n("floor(2.7)"))
    assertEquals(3f, n("ceil(2.1)"))
    close(0.75, n("fract(3.75)"), "fract")
    assertEquals(4f, n("abs(-4)"))
    assertEquals(5f, n("clamp(9, 0, 5)"))
    assertEquals(0f, n("clamp(-9, 0, 5)"))
    assertEquals(2f, n("min(2, 3)"))
    assertEquals(3f, n("max(2, 3)"))
    assertEquals(8f, n("pow(2, 3)"))
    assertEquals(3f, n("sqrt(9)"))
    assertEquals(3f, n("cbrt(27)"))
    close(kotlin.math.sin(1.0), n("sin(1)"), "sin")
    close(kotlin.math.cos(1.0), n("cos(1)"), "cos")
    close(kotlin.math.tan(1.0), n("tan(1)"), "tan")
    close(kotlin.math.asin(0.5), n("asin(0.5)"), "asin")
    close(kotlin.math.acos(0.5), n("acos(0.5)"), "acos")
    close(kotlin.math.atan(1.0), n("atan(1)"), "atan")
    close(kotlin.math.ln(100.0), n("log(100)"), "log is natural")
    close(3.0, n("log2(8)"), "log2")
    close(2.0, n("log10(100)"), "log10")
    close(kotlin.math.E, n("exp(1)"), "exp")
    close(kotlin.math.E - 1, n("expm1(1)"), "expm1")
    close(180.0, n("deg(${PI})"), "deg")
    close(PI, n("rad(180)"), "rad")
    // Function names are not case sensitive.
    assertEquals(2f, n("ROUND(1.6)"))
  }

  @Test
  fun configurationsCompareByOption() {
    assertTrue(b("[CONFIGURATION.theme] == \"dark\""))
    assertTrue(b("'light' != [CONFIGURATION.theme]"))
    assertTrue(!b("[CONFIGURATION.theme] == \"missing\""))
    assertEquals(1f, n("[CONFIGURATION.theme]"))
    assertTrue(b("[CONFIGURATION.showSeconds] == true"))
    assertTrue(b("[CONFIGURATION.showSeconds] == \"TRUE\""))
    assertTrue(!b("[CONFIGURATION.showSeconds] == FALSE"))
  }

  @Test
  fun textComparesAndJoins() {
    assertTrue(b("[DAY_OF_WEEK_S] == 'thu'"))
    val joined = compiler.value("'a' + 'b'") as WffLive.Text
    assertEquals("ab", joined.constant)
  }

  @Test
  fun unplayableExpressionsSayWhy() {
    fun problem(text: String) =
      assertFailsWith<WffExpressionException> { compiler.number(text) }.message!!
    assertTrue("UTC_TIMESTAMP" in problem("[UTC_TIMESTAMP] + 1"), problem("[UTC_TIMESTAMP] + 1"))
    assertTrue("literal text pattern" in problem("numberFormat(1, 2)"))
    assertTrue("exponent" in problem("numberFormat('0.0E0', 2)"))
    assertTrue("currency" in problem("numberFormat('\u00A4#', 2)"))
    assertTrue("timestamp" in problem("icuText('h', 0)"))
    assertTrue("letter `z`" in problem("icuText('h z')"))
    assertTrue("formattime" in problem("formatTime(1)"))
    assertTrue("text is not a number" in problem("subText('abc', 0, 1)"))
    assertTrue("cannot read" in problem("1 +"))
    assertTrue("cannot read" in problem("(1 + 2"))
    assertTrue("cannot read" in problem("foo"))
    assertTrue("takes 3" in problem("clamp(1, 2)"))
    assertTrue("not a function" in problem("nope(1)"))
  }

  @Test
  fun bitwiseOperatorsWorkOnWholeNumbers() {
    assertEquals(7f, n("1 | 2 | 4"))
    assertEquals(1f, n("1 | 0"))
    assertEquals(2f, n("6 & 3"))
    assertEquals(5f, n("6 ^ 3"))
    assertEquals(-2f, n("~1"))
    assertEquals(-1f, n("~0"))
    assertEquals(16f, n("1 << 4"))
    assertEquals(64f, n("256 >> 2"))
    // The whole part, as WFF's integers.
    assertEquals(3f, n("3.7 | 1"))
    // Tighter than comparison, looser than arithmetic, as in Java.
    assertEquals(8f, n("1 + 1 << 2"))
    assertTrue(b("1 < 1 << 1"))
    assertEquals(0f, n("[SECOND] & 7"))
    assertEquals(11f, n("[MINUTE] | 3"))
  }

  @Test
  fun constantTextFunctionsFold() {
    fun text(expression: String) = (compiler.value(expression) as WffLive.Text).constant
    assertEquals("c d", text("subText('abc def', 2, 5)"))
    assertEquals("c def", text("subText(\"abc def\", 2, 7)"))
    // Out of range is kept within the text.
    assertEquals("def", text("subText('abc def', 4, 99)"))
    assertEquals(0f, n("textLength('')"))
    assertEquals(6f, n("textLength('abcdef')"))
    assertEquals(3f, n("textLength([DAY_OF_WEEK_S])"))
  }

  @Test
  fun icuSkeletonsPickEnglishPatterns() {
    assertEquals("E, MMM d, yyyy, h:mm a", icuBestPattern("yyyy MMM d EE a h:mm"))
    assertEquals("HH:mm", icuBestPattern("Hm"))
    assertEquals("h:mm a", icuBestPattern("jm"))
    assertEquals("EEEE, MMMM d", icuBestPattern("MMMMEEEEd"))
    assertEquals("MMMM d, y", icuBestPattern("yMMMMd"))
    assertEquals("MM/dd", icuBestPattern("MMdd"))
    assertEquals("E h:mm a", icuBestPattern("Ehm"))
    assertEquals("cccc", icuBestPattern("EEEE"))
    assertFailsWith<WffExpressionException> { icuBestPattern("Qy") }
  }

  @Test
  fun theParserKeepsPrecedence() {
    val tree = WffExpressionParser.parse("1 + 2 * 3 > 4 && !false")
    val and = tree as WffExpr.Binary
    assertEquals("&&", and.op)
    assertEquals(">", (and.left as WffExpr.Binary).op)
    assertEquals(WffExpr.Unary("!", WffExpr.Num(0.0)), and.right)
  }

  @Test
  fun liveSourcesStayLive() {
    // The real sources: the clock and named values are evaluated by the player, not folded.
    val live = WffExpressionCompiler { wffSource(it, null, Configurations(emptyMap())) }
    assertNull(live.number("[SECOND] * 6").constantValueOrNull)
    assertNull(live.number("[WEATHER.TEMPERATURE] + [HEART_RATE]").constantValueOrNull)
    assertNull(live.number("[ACCELEROMETER_ANGLE_X] * 0.5").constantValueOrNull)
    assertNull(live.condition("[STEP_PERCENT] >= 100").constantValueOrNull)
    // A complication's sources need a slot.
    assertFailsWith<WffExpressionException> { live.number("[COMPLICATION.RANGED_VALUE_VALUE]") }
    val inSlot = WffExpressionCompiler { wffSource(it, 3, Configurations(emptyMap())) }
    assertNull(inSlot.number("[COMPLICATION.RANGED_VALUE_VALUE]").constantValueOrNull)
  }

  @Test
  fun weatherFieldsAreNamedInLowerCamelCase() {
    assertEquals(
      "watchface.weather.chanceOfPrecipitation",
      WatchFaceData.weather("CHANCE_OF_PRECIPITATION"),
    )
    assertEquals(
      "watchface.weather.hours.1.temperature",
      WatchFaceData.weather("HOURS.1.TEMPERATURE"),
    )
  }
}
