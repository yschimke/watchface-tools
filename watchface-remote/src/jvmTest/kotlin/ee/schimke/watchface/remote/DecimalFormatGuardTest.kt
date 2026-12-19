package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.rf
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `numberFormat` against `java.text.DecimalFormat` (US symbols), for the patterns it plays. A
 * constant value folds at capture with the player's own formatter, so the text can be read back.
 */
class DecimalFormatGuardTest {
  private val patterns =
    listOf(
      "#",
      "0",
      "00",
      "000",
      "#.#",
      "#.##",
      "0.0",
      "0.00",
      "0.0#",
      "#,###",
      "#,##0.00",
      "00x",
      "#.0",
      ".00",
      ".##",
      "#.0#",
      "'o''clock '0",
      "''0''",
      "'it''s'#.#",
    )

  private val values =
    listOf(
      0f,
      0.5f,
      0.4f,
      0.001f,
      1f,
      2.5f,
      3.5f,
      0.125f,
      7.25f,
      9.99f,
      10.666667f,
      32f,
      320f,
      1234f,
      98765.43f,
      100000.01f,
      -0.5f,
      -2f,
      -7.25f,
      -1234.5f,
      // Float scaling makes these look like ties (1.015f * 100f is exactly 101.5f); a constant is
      // rounded in Double, as DecimalFormat rounds the double.
      1.015f,
      2.675f,
      1.005f,
      0.045f,
      8.345f,
      -1.015f,
    )

  /** Negative subpatterns, whose affixes but not digits are used, and the default `-`. */
  private val signed =
    listOf("#.##;(#.##)", "0.0;'neg '0.00", "0;-0x", "#,##0;(#,##0)", "#;#-", "'a'0;'b'0'c'")

  /** `%` and `‰` multiply; a quoted one is literal. */
  private val scaled = listOf("#%", "#.#%", "0.00%;(0.00%)", "#\u2030", "'%'#")

  private val small = listOf(0f, 0.256f, 0.5f, 0.125f, 1.5f, 12.34f, -0.256f, -0.004f, -1.5f)

  @Test fun numberFormatMatchesDecimalFormat() = assertMatches(patterns + signed, values)

  @Test fun percentAndPerMilleMatchDecimalFormat() = assertMatches(scaled, small)

  private fun assertMatches(patterns: List<String>, values: List<Float>) {
    val symbols = DecimalFormatSymbols.getInstance(Locale.US)
    val mismatches = mutableListOf<String>()
    for (pattern in patterns) for (value in values) {
      val expected = DecimalFormat(pattern, symbols).format(value.toDouble())
      val played = wffNumberFormat(pattern, value.rf).constantValueOrNull
      if (played != expected)
        mismatches += "numberFormat('$pattern', $value): $played, not $expected"
    }
    assertEquals(emptyList(), mismatches)
  }
}
