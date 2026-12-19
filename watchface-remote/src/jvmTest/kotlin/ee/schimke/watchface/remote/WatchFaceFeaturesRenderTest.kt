package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rccreation.compose.state.rs
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * Plays every feature component from a design node — as the UI Builder holds it, with only its
 * declared defaults — and the surveyed archetype faces composed from them, at the frozen clock
 * (Thursday 2025-12-18, 10:08:32).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class WatchFaceFeaturesRenderTest {
  private val size = 450

  private fun play(bytes: ByteArray): ImageBitmap {
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      image = onRoot().captureToImage()
    }
    return image
  }

  private fun face(background: Long = 0xFF15191E, content: @Composable () -> Unit): ImageBitmap =
    play(
      runBlocking {
        captureRemoteWatchFace(size) { RemoteWatchFace(backgroundColor = background) { content() } }
      },
    )

  private val rendersDir: File? = System.getProperty("watchface.remote.renders")?.let(::File)

  private fun save(name: String, image: ImageBitmap) {
    val dir = rendersDir ?: return
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
    File(dir, "features").apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
  }

  private fun ImageBitmap.distinctColours(): Int {
    val map = toPixelMap()
    return (0 until height step 3)
      .flatMap { y -> (0 until width step 3).map { x -> map[x, y] } }
      .distinct()
      .size
  }

  private fun ImageBitmap.at(x: Number, y: Number): Color = toPixelMap()[x.toInt(), y.toInt()]

  private fun Color.luma() = 0.299f * red + 0.587f * green + 0.114f * blue

  /** The brightest pixel in a box: where a glyph's ink is. */
  private fun ImageBitmap.peak(x0: Number, y0: Number, x1: Number, y1: Number): Float {
    val map = toPixelMap()
    var best = 0f
    for (y in y0.toInt() until y1.toInt()) for (x in x0.toInt() until x1.toInt()) {
      best = maxOf(best, map[x, y].luma())
    }
    return best
  }

  private fun featureFace(id: String?, properties: Map<String, String> = emptyMap()): ImageBitmap {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val content = listOfNotNull(id?.let { WatchFaceNode("feature", it, properties) })
    val root =
      WatchFaceNode(
        "scene",
        "wff/scene",
        mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
        mapOf("content" to content),
      )
    val bytes = runBlocking { captureRemoteWatchFace(root, size) { notes += it } }
    assertEquals(emptyList(), notes.filter { it.nodeId == "feature" }, "$id: notes")
    return play(bytes)
  }

  @Test
  fun everyFeatureDrawsFromItsDesignNode() {
    val renders = mutableListOf<Pair<String, ImageBitmap>>()
    val blank = featureFace(null).distinctColours()
    for (feature in WatchFaceFeatures.all) {
      val image = featureFace(feature.id)
      save(feature.id.removePrefix("rc/"), image)
      renders += feature.displayName to image
      assertTrue(
        image.distinctColours() > blank + 2,
        "${feature.id} drew nothing over the dial (${image.distinctColours()} colours)",
      )
    }
    rendersDir?.let { contactSheet(renders, File(it, "features/all-features.png")) }
  }

  private fun text(value: ee.schimke.composeai.rccreation.compose.state.RemoteString) = face {
    WatchFaceText(value, 0f, 175f, 450f, 100f, fontSize = 80f)
  }

  @Test
  fun anUnpaddedNumberKeepsEveryDigit() {
    // The 18th, unpadded: both digits, as plain text would draw them (not a truncated "8").
    val day = text(WatchFaceTime.digits(WatchFaceTime.dayOfMonth(), 1))
    val literal = text("18".rs)
    assertEquals(literal.toPixelMap().buffer.toList(), day.toPixelMap().buffer.toList())
    val hour = text(WatchFaceTime.format("h:mm"))
    val hourLiteral = text("10:08".rs)
    assertEquals(hourLiteral.toPixelMap().buffer.toList(), hour.toPixelMap().buffer.toList())
  }

  @Test
  fun theWeekdayIsCountedFromSunday() {
    // 2025-12-18 is a Thursday; the player publishes ISO day 4.
    val day = text(WatchFaceTime.dayOfWeekShort())
    val literal = text("Thu".rs)
    assertEquals(literal.toPixelMap().buffer.toList(), day.toPixelMap().buffer.toList())
  }

  @Test
  fun theMoonIsAWaningCrescentTwoDaysBeforeNew() {
    // 2025-12-18 is 0.94 of a synodic month after the reference new moon (the next is 12-20):
    // waning, lit only in a sliver on the left.
    val image = face { RemoteMoonPhase(centerX = 225f, centerY = 225f, radius = 100f) }
    save("moon-phase-2025-12-18", image)
    val lit = image.at(225 - 96, 225)
    val dark = image.at(225 + 40, 225)
    assertTrue(lit.luma() > 0.7f, "no lit limb on the left: $lit")
    assertTrue(dark.luma() < 0.3f, "the right of a waning moon is dark: $dark")
    assertTrue(image.at(225 - 40, 225).luma() < 0.3f, "a crescent's middle is dark")
  }

  @Test
  fun theWordClockSaysFivePastTen() {
    val image = face { RemoteWordClock() }
    save("word-clock-10-08", image)
    // Row 2 holds TWENTY (unlit) then FIVE (lit); row 0 holds HALF (unlit). Cells are 30 px from
    // (45, 90).
    fun cell(row: Int, column: Int) =
      image.peak(45 + column * 30 + 4, 90 + row * 30 + 4, 45 + column * 30 + 26, 90 + row * 30 + 26)
    assertTrue(cell(2, 6) > 0.8f, "FIVE is not lit")
    assertTrue(cell(3, 0) > 0.8f, "PAST is not lit")
    assertTrue(cell(6, 9) > 0.8f, "TEN (the hour) is not lit")
    assertTrue(cell(0, 6) < 0.4f, "HALF is lit")
    assertTrue(cell(2, 0) < 0.4f, "TWENTY is lit")
    assertTrue(cell(8, 1) < 0.4f, "O'CLOCK is lit")
  }

  @Test
  fun theSegmentDisplayShowsTenOhEight() {
    val image = face { RemoteSegmentTime(blinkColon = false) }
    save("segment-time-10-08", image)
    // Segment a (top) of each digit: off for 1, on for 0, 0 and 8. Lit segments are dark ink.
    val digitWidth = 120f * 0.52f
    val step = digitWidth + 120f * 0.14f
    fun top(digit: Int): Float {
      val colon = if (digit >= 2) 120f * 0.22f else 0f
      return image.at(75f + digit * step + colon + digitWidth / 2f, 165f + 6.6f).luma()
    }
    assertTrue(top(0) > 0.45f, "the 1 lights its top segment")
    for (digit in 1..3) assertTrue(top(digit) < 0.3f, "digit $digit has no top segment")
  }

  @Test
  fun segmentSecondsStayOnTheFaceAndThePanel() {
    val background = 0xFF5D6B52
    val image = face(background) { RemoteSegmentTime(showSeconds = true, blinkColon = false) }
    save("segment-time-seconds", image)
    // With seconds the digits shrink so the display keeps HH:mm's width (75 to 341.4) plus the
    // seconds: the panel, digits included, ends before x = 420 and nothing is drawn beyond it.
    val map = image.toPixelMap()
    val face = Color(background.toInt())
    for (x in 420 until 436) for (y in 180 until 270) {
      assertEquals(face, map[x, y], "drawn past the display at ($x, $y)")
    }
    // The seconds ("32", from x = 355 at y = 235 to 274) are drawn, on the panel.
    val panel = Color(0xFF9BAE8A.toInt())
    assertEquals(panel, map[370, 220], "no panel above the seconds")
    assertTrue(
      image.peak(355, 235, 398, 274) > 0f &&
        (355 until 398).any { x ->
          (235 until 274).any { y -> map[x, y].luma() < 0.2f }
        },
      "the seconds draw no lit segment",
    )
  }

  @Test
  fun degenerateDesignValuesDrawWithoutHangingOrThrowing() {
    // A zero radius once looped forever in the hobnail pattern; a zero density threw.
    for (pattern in listOf("hobnail", "wave", "concentric")) {
      featureFace("rc/guilloche-dial", mapOf("pattern" to pattern, "radius" to "0"))
      featureFace("rc/guilloche-dial", mapOf("pattern" to pattern, "density" to "0"))
    }
    featureFace("rc/sunburst-dial", mapOf("rays" to "-3"))
    // A tick ring needs one tick; zero threw in both the interpreter and the exported source.
    featureFace("rc/tick-ring", mapOf("count" to "0"))
  }

  @Test
  fun theBinaryClockCountsTenHours() {
    val image = face { RemoteBinaryClock() }
    save("binary-clock-10-08-32", image)
    // Column 0 is the tens of hours (1 → bottom dot lit); column 1 the units (0 → none lit).
    fun dot(column: Int, bit: Int) =
      image.at(105 + column * 40 + (column / 2) * 14 + 13, 125 + (3 - bit) * 40 + 13)
    assertTrue(dot(0, 0).blue > 0.8f, "tens of hours bit 0 is dark: ${dot(0, 0)}")
    assertTrue(dot(1, 0).blue < 0.5f, "units of hours bit 0 is lit")
    // 08 minutes: units 8 = bit 3.
    assertTrue(dot(3, 3).blue > 0.8f, "minute units bit 3 is dark")
    assertTrue(dot(3, 0).blue < 0.5f, "minute units bit 0 is lit")
  }

  @Test
  fun everyPropertyDefaultIsWellFormed() {
    for (feature in WatchFaceFeatures.components) {
      assertTrue(feature.id.startsWith("rc/"), feature.id)
      assertTrue(WatchFaceComponents[feature.id] != null, "${feature.id} is not in the catalog")
      val names = feature.properties.map { it.name }
      assertEquals(names.size, names.toSet().size, "${feature.id} repeats a property")
      val parameters = feature.call.arguments.map { it.parameter }
      assertEquals(parameters.size, parameters.toSet().size, "${feature.id} repeats a parameter")
      for (p in feature.properties) {
        val default = p.default ?: continue
        when (p.type) {
          WatchFaceFeatures.PropertyType.NUMBER,
          WatchFaceFeatures.PropertyType.INTEGER ->
            assertTrue(default.toFloatOrNull() != null, "${feature.id}.${p.name}: $default")
          WatchFaceFeatures.PropertyType.COLOR ->
            assertTrue(default == "none" || parseColor(default) != null, "${feature.id}.${p.name}")
          WatchFaceFeatures.PropertyType.BOOLEAN -> assertTrue(default in setOf("true", "false"))
          WatchFaceFeatures.PropertyType.STRING ->
            if (p.allowedValues.isNotEmpty()) {
              assertTrue(default in p.allowedValues, "${feature.id}.${p.name}: $default")
            }
        }
      }
    }
    assertEquals(30, WatchFaceFeatures.all.size)
    assertEquals(12, WatchFaceFeatures.primitives.size)
    assertEquals(48, WatchFaceFeatures.components.size)
  }

  @Test
  fun theArchetypeTemplatesPlayFromTheirDesignJson() {
    for (name in listOf("dive-watch-face", "dress-watch-face", "lcd-watch-face")) {
      val notes = mutableListOf<WatchFaceTreeNote>()
      val tree = designTree(remoteCatalogDir.resolve("ui-builder/designs/$name.json"))
      val image = play(runBlocking { captureRemoteWatchFace(tree, size) { notes += it } })
      save("template-$name", image)
      assertEquals(emptyList(), notes, "$name: notes")
      assertTrue(image.distinctColours() > 10, "the $name template drew almost nothing")
    }
  }

  /** The surveyed archetypes, each composed from the feature components. */
  @Test
  fun theArchetypeFacesPlay() {
    val faces =
      listOf(
        "dress" to
          @Composable {
            RemoteGuillocheDial(GuillochePattern.WAVE, color = 0xFFEDE7DA)
            RemoteRailroadTrack(color = 0xFF3A3A3A, radius = 212f, width = 10f)
            RemoteHourIndices(
              HourIndexStyle.APPLIED,
              color = 0xFFC9A44C,
              radius = 190f,
              length = 30f,
              width = 9f,
              skip = setOf(6),
            )
            RemoteNumeralRing(
              NumeralStyle.ROMAN,
              NumeralSet.CARDINAL,
              radius = 140f,
              fontSize = 30f,
              color = 0xFF2B2B2B,
              skip = setOf(6),
            )
            RemoteMoonPhase(centerY = 318f, radius = 26f)
            RemoteStyledHands(HandStyle.DAUPHINE, color = 0xFFD8B25A)
            RemoteHandCap(color = 0xFFD8B25A)
            RemoteCrystalGlare()
          },
        "dive" to
          @Composable {
            RemoteSunburstDial(radius = 191f, color = 0xFF0F2A44, highlight = 0xFF2F6597)
            RemoteDiveBezel()
            RemoteLumePlots(radius = 168f, size = 11f)
            RemoteDateWindow(
              x = 318f,
              y = 205f,
              width = 44f,
              height = 38f,
              magnified = true,
              fontSize = 22f,
            )
            RemoteStyledHands(
              HandStyle.SWORD,
              hourLength = 110f,
              minuteLength = 160f,
              color = 0xFFECECEC,
            )
            RemoteStyledSecondsHand(SecondHandStyle.LOLLIPOP, length = 170f)
            RemoteHandCap(jewel = null)
            RemoteCrystalGlare(radius = 191f, intensity = 0.25f)
          },
        "chronograph" to
          @Composable {
            RemoteTachymeterScale()
            RemoteHourIndices(
              HourIndexStyle.BATON,
              radius = 188f,
              length = 20f,
              width = 6f,
              doubleAtTwelve = false,
              skip = setOf(3, 6, 9),
            )
            RemoteSubdial(SubdialKind.SMALL_SECONDS, centerX = 140f, centerY = 225f)
            RemoteSubdial(SubdialKind.MINUTES, centerX = 310f, centerY = 225f)
            RemoteSubdial(SubdialKind.HOURS_24, centerX = 225f, centerY = 310f)
            RemoteStyledHands(HandStyle.BATON, hourLength = 110f, minuteLength = 170f, width = 12f)
            RemoteStyledSecondsHand(
              SecondHandStyle.COUNTERWEIGHT,
              length = 180f,
              color = 0xFFFFB300,
            )
            RemoteHandCap(radius = 8f, jewel = null)
          },
        "pilot" to
          @Composable {
            RemoteDialVignette(centerColor = 0xFF2B2B2B, edgeColor = 0xFF0C0C0C)
            RemoteRailroadTrack(radius = 214f, width = 14f)
            RemoteNumeralRing(radius = 176f, fontSize = 40f, skip = setOf(12))
            RemoteHourIndices(
              HourIndexStyle.TRIANGLE,
              radius = 205f,
              length = 34f,
              width = 14f,
              color = 0xFFF2F2F2,
              doubleAtTwelve = false,
              skip = (1..11).toSet(),
            )
            RemotePowerReserve(centerX = 225f, centerY = 320f, radius = 44f)
            RemoteStyledHands(HandStyle.ARROW, hourLength = 110f, minuteLength = 170f, width = 14f)
            RemoteStyledSecondsHand(SecondHandStyle.NEEDLE, color = 0xFFF2F2F2, width = 2f)
            RemoteHandCap(radius = 7f, color = 0xFF2B2B2B, jewel = null)
          },
        "haute-horlogerie" to
          @Composable {
            RemoteGuillocheDial(
              GuillochePattern.HOBNAIL,
              color = 0xFF27344A,
              lineColor = 0x66000000,
            )
            RemoteHourIndices(
              HourIndexStyle.DIAMOND,
              radius = 205f,
              length = 22f,
              width = 10f,
              color = 0xFFE0E0E0,
              doubleAtTwelve = false,
            )
            RemoteRetrogradeDay(centerY = 140f, radius = 58f)
            RemotePowerReserve(centerX = 120f, centerY = 230f, radius = 40f)
            RemoteSubdial(
              SubdialKind.HOURS,
              centerX = 330f,
              centerY = 230f,
              radius = 46f,
              color = 0xFF1C2638,
            )
            RemoteTourbillon(centerY = 330f, radius = 46f)
            RemoteStyledHands(HandStyle.LEAF, hourLength = 100f, minuteLength = 175f, width = 14f)
            RemoteHandCap(radius = 8f)
            RemoteCrystalGlare(intensity = 0.25f)
          },
        "travel" to
          @Composable {
            RemoteWorldTimeRing()
            RemoteDialVignette(radius = 175f, centerColor = 0xFF20406A, edgeColor = 0xFF0A1424)
            RemoteHourIndices(
              HourIndexStyle.BATON,
              radius = 165f,
              length = 18f,
              width = 6f,
              color = 0xFFE9DFC4,
            )
            RemoteDaylightDial(centerY = 300f, radius = 44f)
            RemoteStyledHands(
              HandStyle.SKELETON,
              hourLength = 95f,
              minuteLength = 150f,
              width = 14f,
            )
            RemoteHandCap(radius = 7f, jewel = null)
          },
        "gmt" to
          @Composable {
            RemoteGmtBezel(offsetHours = -5f)
            RemoteSunburstDial(radius = 191f, color = 0xFF2A2A2A, highlight = 0xFF5A5A5A)
            RemoteHourIndices(
              HourIndexStyle.APPLIED,
              radius = 180f,
              length = 30f,
              width = 10f,
              skip = setOf(3),
            )
            RemoteDateWindow(
              x = 322f,
              y = 206f,
              width = 42f,
              height = 36f,
              magnified = true,
              fontSize = 20f,
            )
            RemoteStyledHands(HandStyle.BATON, hourLength = 105f, minuteLength = 160f, width = 12f)
            RemoteStyledSecondsHand(SecondHandStyle.ARROW, length = 170f, color = 0xFFEFEFEF)
            RemoteHandCap(radius = 7f, jewel = null)
          },
        "open-heart" to
          @Composable {
            RemoteSectorDial()
            RemoteNumeralRing(
              NumeralStyle.ARABIC,
              radius = 150f,
              fontSize = 26f,
              color = 0xFF3A3A3A,
              skip = setOf(7, 8),
            )
            RemoteRailroadTrack(color = 0xFF3A3A3A, radius = 206f, width = 10f)
            RemoteBalanceWheel(centerX = 150f, centerY = 300f)
            RemotePointerDate(radius = 188f, color = 0xFF6D6656)
            RemoteStyledHands(
              HandStyle.SWORD,
              color = 0xFF1C3D6E,
              hourLength = 110f,
              minuteLength = 170f,
              width = 12f,
            )
            RemoteHandCap(radius = 7f, color = 0xFF1C3D6E, jewel = null)
          },
        "lcd" to @Composable { RemoteSegmentTime(showSeconds = true) },
        "smart" to
          @Composable {
            RemoteActivityRings(radius = 205f, strokeWidth = 18f, gap = 5f)
            WatchFaceTimeText("HH:mm", 0f, 150f, 450f, 100f, fontSize = 84f)
            RemoteDaylightDial(centerX = 160f, centerY = 300f, radius = 34f)
            RemotePowerReserve(
              centerX = 290f,
              centerY = 315f,
              radius = 34f,
              label = "BATT",
              startAngle = -90f,
              sweepAngle = 180f,
            )
          },
        "word-clock" to @Composable { RemoteWordClock() },
        "binary" to @Composable { RemoteBinaryClock() },
        "jumping-hour" to
          @Composable {
            RemoteDialVignette(centerColor = 0xFF3B2A20, edgeColor = 0xFF120C08)
            RemoteJumpingHour()
            RemoteDateWindow(x = 179f, y = 300f, showDay = true, width = 46f, fontSize = 20f)
          },
      )
    val renders = faces.map { (name, content) ->
      val background =
        when (name) {
          "lcd" -> 0xFF5D6B52
          "smart",
          "word-clock",
          "binary" -> 0xFF000000
          else -> 0xFF15191E
        }
      val image = face(background) { content() }
      save("face-$name", image)
      assertTrue(image.distinctColours() > 10, "the $name face drew almost nothing")
      name to image
    }
    rendersDir?.let { contactSheet(renders, File(it, "features/all-faces.png")) }
  }

  /** Thumbnails of [renders] in a grid, labelled: the evidence a PR embeds. */
  private fun contactSheet(renders: List<Pair<String, ImageBitmap>>, file: File) {
    val columns = 6
    val thumb = 200f
    val label = 26f
    val rows = (renders.size + columns - 1) / columns
    val surface =
      Surface.makeRasterN32Premul((columns * thumb).toInt(), (rows * (thumb + label)).toInt())
    val canvas = surface.canvas
    canvas.clear(0xFF0B0D10.toInt())
    val typeface = FontMgr.default.legacyMakeTypeface("", FontStyle.NORMAL)
    val font = Font(typeface, 15f)
    val ink = Paint().apply { color = 0xFFDDDDDD.toInt() }
    renders.forEachIndexed { i, (name, image) ->
      val x = (i % columns) * thumb
      val y = (i / columns) * (thumb + label)
      val skia = Image.makeFromBitmap(image.asSkiaBitmap())
      canvas.drawImageRect(skia, Rect.makeXYWH(x + 6f, y + 4f, thumb - 12f, thumb - 12f))
      canvas.drawString(name, x + 8f, y + thumb + 12f, font, ink)
    }
    file.parentFile.mkdirs()
    file.writeBytes(surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes)
  }
}
