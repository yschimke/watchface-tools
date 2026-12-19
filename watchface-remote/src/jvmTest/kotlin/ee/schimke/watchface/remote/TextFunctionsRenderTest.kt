package ee.schimke.watchface.remote

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * WFF's text functions and bitwise operators, played: a part text whose parameter is the expression
 * must draw exactly what a part text of the expected literal draws, at the frozen 10:08:32 on
 * Thursday 2025-12-18. The expressions read the clock, so the player computes them.
 */
@OptIn(ExperimentalTestApi::class)
class TextFunctionsRenderTest {
  private val size = 450

  private fun text(props: Map<String, String>) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf(
        "content" to
          listOf(
            WatchFaceNode(
              "label",
              "wff/part-text",
              mapOf(
                "x" to "0",
                "y" to "180",
                "width" to "450",
                "height" to "90",
                "fontSize" to "36",
                "color" to "#ffff0000",
              ) + props,
            ),
          ),
      ),
    )

  private fun play(root: WatchFaceNode): PixelMap {
    val bytes = runBlocking { captureRemoteWatchFace(root, size) }
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image.toPixelMap()
  }

  private fun notesOf(root: WatchFaceNode): List<WatchFaceTreeNote> {
    val notes = mutableListOf<WatchFaceTreeNote>()
    runBlocking { captureRemoteWatchFace(root, size) { notes += it } }
    return notes
  }

  private fun reds(image: PixelMap): Int =
    (0 until size).sumOf { x ->
      (0 until size).count { y -> image[x, y].let { it.red > 0.5f && it.green < 0.3f } }
    }

  /** Each expression in [cases] plays as its expected text, and makes no note. */
  private fun assertPlays(cases: List<Pair<String, String>>) {
    val failures = mutableListOf<String>()
    for ((expression, expected) in cases) {
      val live = text(mapOf("text" to "%s", "parameters" to expression))
      assertEquals(emptyList(), notesOf(live), expression)
      val drawn = play(live)
      val wanted = play(text(mapOf("text" to expected)))
      assertTrue(reds(wanted) > 20, "`$expected` drew nothing")
      val same = (0 until size).all { x -> (0 until size).all { y -> drawn[x, y] == wanted[x, y] } }
      if (!same) failures += "$expression did not draw `$expected`"
    }
    assertEquals(emptyList(), failures)
  }

  @Test
  fun numberFormatPlaysDecimalFormatPatterns() =
    assertPlays(
      listOf(
        "numberFormat('00', [MINUTE])" to "08",
        "numberFormat('00', [SECOND] * 10)" to "320",
        "numberFormat('#.##', [SECOND] / 3)" to "10.67",
        "numberFormat('0.00', [MINUTE] / 2)" to "4.00",
        "numberFormat('#.##', [MINUTE] / 2)" to "4",
        "numberFormat('0.0#', [MINUTE] / 5)" to "1.6",
        // DecimalFormat keeps one integer digit even for `#`.
        "numberFormat('#.#', [SECOND] / 64)" to "0.5",
        // Past 2^23 the scaled value is already whole: it is not rounded up again.
        "numberFormat('0.00', [SECOND] + 99968.01)" to "100000.01",
        "numberFormat('#,###', [SECOND] * 1000)" to "32,000",
        "numberFormat('0.0', -[MINUTE] / 4)" to "-2.0",
        // Rounded half to even.
        "numberFormat('#', [SECOND] - 29.5)" to "2",
        "numberFormat('#', [SECOND] - 28.5)" to "4",
        "numberFormat('00 x', [MINUTE])" to "08 x",
        // A negative subpattern's affixes, chosen on the live sign.
        "numberFormat('#;(#)', [MINUTE] - 10)" to "(2)",
        "numberFormat('#;(#)', [MINUTE] - 6)" to "2",
        "numberFormat('#%', [SECOND] / 64)" to "50%",
      ),
    )

  @Test
  fun subTextAndTextLengthPlayOnLiveText() =
    assertPlays(
      listOf(
        "subText('abcdef', [SECOND] - 31, [MINUTE] - 4)" to "bcd",
        "subText([DAY_OF_WEEK_F], 0, 3)" to "Thu",
        "subText([DAY_OF_WEEK_F], 5, 99)" to "day",
        "textLength([DAY_OF_WEEK_F])" to "8",
        "textLength([MONTH_F]) + [MINUTE]" to "16",
      ),
    )

  @Test
  fun icuTextFormatsTheClock() =
    assertPlays(
      listOf(
        "icuText('HH:mm:ss')" to "10:08:32",
        "icuText('h:mm a')" to "10:08 AM",
        "icuText('EEE, MMM d, yyyy')" to "Thu, Dec 18, 2025",
        "icuText('EEEE d MMMM yy')" to "Thursday 18 December 25",
        "icuText(\"'Day' D\")" to "Day 352",
        "icuText('MM/dd EEEEE')" to "12/18 T",
        "icuText('k:mm SSS')" to "10:08 000",
        // A numeric field's width is a minimum: only `yy` cuts the year to two digits.
        "icuText('yyy y yy')" to "2025 2025 25",
        "icuText('DD')" to "352",
        // A doubled apostrophe is an apostrophe, inside quotes or out.
        "icuText(\"'o''clock' HH ''\")" to "o'clock 10 '",
      ),
    )

  @Test
  fun icuBestTextUsesEnglishFormats() =
    assertPlays(
      listOf(
        "icuBestText('yyyy MMM d EE a h:mm')" to "Thu, Dec 18, 2025, 10:08 AM",
        "icuBestText('Hm')" to "10:08",
        "icuBestText('MMMMEEEEd')" to "Thursday, December 18",
      ),
    )

  @Test
  fun bitwiseOperatorsPlay() =
    assertPlays(
      listOf(
        "[SECOND] & 7" to "0",
        "[MINUTE] | 3" to "11",
        "[MINUTE] ^ 15" to "7",
        "~[MINUTE]" to "-9",
        "[MINUTE] << 2" to "32",
        "[SECOND] >> 3" to "4",
      ),
    )
}
