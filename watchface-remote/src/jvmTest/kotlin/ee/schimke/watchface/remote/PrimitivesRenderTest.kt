@file:OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)

package ee.schimke.watchface.remote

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
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rcplayer.runtime.RcTimeSource
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The primitives, played from design nodes as the UI Builder holds them, and the complication data
 * they bind to: every complication type's fields read through a slot's named values, whose preview
 * defaults stand in for a provider (a ranged value of 62 between 0 and 100, a goal of 62 of 100,
 * weights 3, 2 and 1).
 */
val PrimitivesRenderTest by testSuite {
  test("there are twelve primitives") { assertEquals(12, WatchFaceFeatures.primitives.size) }

  testSuite("every primitive draws from its design node") {
    val blank = testFixture { featureFace(null).distinctColours() }
    for (feature in WatchFaceFeatures.primitives) {
      test(feature.id) {
        assertEquals(WatchFaceFeatures.PRIMITIVES, feature.group, feature.id)
        val image = featureFace(feature.id)
        save(feature.id.removePrefix("rc/"), image)
        assertTrue(
          image.distinctColours() > blank(),
          "${feature.id} drew nothing over the dial (${image.distinctColours()} colours)",
        )
      }
    }
  }

  test("a ranged value arc fills to its fraction") {
    // 62 between 0 and 100: lit to 223°, dark after.
    val image = arc("complication.1")
    assertTrue(image.onCircle(200f, 150f).isLit(), "62% should reach 200°")
    assertTrue(!image.onCircle(245f, 150f).isLit(), "62% should stop before 245°")
  }

  test("a goal arc fills to its progress") {
    val image = arc("complication.1.goal")
    assertTrue(image.onCircle(200f, 150f).isLit())
    assertTrue(!image.onCircle(245f, 150f).isLit())
  }

  test("a segmented arc fills whole segments in turn") {
    // A battery-style bar of four segments at 62%: two full, the third half full, the fourth dark.
    val image = arc("0.62", mapOf("segments" to "4", "gap" to "10"))
    assertTrue(image.onCircle(40f, 150f).isLit())
    assertTrue(image.onCircle(130f, 150f).isLit())
    assertTrue(image.onCircle(195f, 150f).isLit())
    assertTrue(!image.onCircle(260f, 150f).isLit())
    assertTrue(!image.onCircle(320f, 150f).isLit())
  }

  test("an anticlockwise sweep fills the other way") {
    val image = arc("0.25", mapOf("sweepAngle" to "-360"))
    assertTrue(image.onCircle(330f, 150f).isLit(), "a negative sweep fills anticlockwise")
    assertTrue(!image.onCircle(30f, 150f).isLit())
  }

  test("weighted elements split the arc by weight") {
    // Weights 3, 2, 1 of 360°: the first element over 0–180°, the second 180–300°, the third
    // 300–360°, each in its preview colour.
    val image =
      featureFace(
        "rc/weighted-arc",
        mapOf("slot" to "1", "radius" to "150", "strokeWidth" to "24", "gap" to "0"),
      )
    fun matches(c: Color, argb: Long) =
      kotlin.math.abs(c.red - Color(argb).red) < 0.1f &&
        kotlin.math.abs(c.green - Color(argb).green) < 0.1f
    assertTrue(matches(image.onCircle(90f, 150f), WatchFaceComplicationData.previewElementColor(0)))
    assertTrue(
      matches(image.onCircle(240f, 150f), WatchFaceComplicationData.previewElementColor(1)),
    )
    assertTrue(
      matches(image.onCircle(330f, 150f), WatchFaceComplicationData.previewElementColor(2)),
    )
  }

  test("a pointer turns with its value") {
    // A half value over a 180° sweep from 270°: the pointer points at twelve.
    val image =
      featureFace(
        "rc/pointer",
        mapOf(
          "value" to "0.5",
          "startAngle" to "270",
          "sweepAngle" to "180",
          "length" to "180",
          "width" to "12",
          "color" to "#FFFFFFFF",
        ),
      )
    assertTrue(image.onCircle(0f, 150f).isLit(), "the pointer should point at twelve")
    assertTrue(!image.onCircle(90f, 150f).isLit())
  }

  test("a primitive inside a slot reads that slot") {
    // `complication` names the enclosing slot, so one layout serves every slot.
    assertEquals("complication.3", boundToSlot("complication", 3))
    assertEquals(
      "complication.3.text",
      boundToSlot("complication.text", 3),
    )
    assertEquals("complication.1", boundToSlot("complication.1", 3))
    assertEquals("battery", boundToSlot("battery", 3))
    assertEquals("complication", boundToSlot("complication", null))
  }

  test("wff ranged and goal values read the slot") {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val texts =
      listOf(
          "RANGED_VALUE_VALUE",
          "RANGED_VALUE_MIN",
          "RANGED_VALUE_MAX",
          "GOAL_PROGRESS_VALUE",
          "GOAL_PROGRESS_TARGET_VALUE",
        )
        .mapIndexed { i, field ->
          WatchFaceNode(
            "t$i",
            "wff/part-text",
            mapOf(
              "y" to "${i * 40}",
              "width" to "250",
              "height" to "40",
              "text" to "%s",
              "parameters" to "[COMPLICATION.$field]",
            ),
          )
        }
    val image = render(scene(slot(*texts.toTypedArray())), notes)
    save("wff-ranged-text", image)
    val map = image.toPixelMap()
    // Each row draws its number (62, 0, 100, 62, 100) inside the slot, not the host's "--".
    for (row in 0 until 5) {
      val top = 100 + row * 40
      assertTrue(
        (top until top + 40).any { y -> (100 until 350).any { x -> map[x, y].isLit() } },
        "row $row drew nothing",
      )
    }
    assertTrue(notes.none { it.nodeId.startsWith("t") }, "ranged and goal fields: $notes")
  }

  test("wff complication images draw the slot image") {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val icon =
      WatchFaceNode(
        "icon",
        "wff/part-image",
        mapOf(
          "x" to "100",
          "y" to "100",
          "width" to "50",
          "height" to "50",
          "resource" to "[COMPLICATION.MONOCHROMATIC_IMAGE]",
        ),
      )
    val image = render(scene(slot(icon)), notes)
    save("wff-slot-image", image)
    assertTrue(notes.none { it.nodeId == "icon" }, "the icon was outlined: $notes")
    // The placeholder disc shows where the provider's icon goes: slot (100, 100) + part (100, 100).
    assertTrue(image.toPixelMap()[225, 225].isLit() || image.toPixelMap()[225, 225].red > 0.2f)
  }

  test("a whole face composes from primitives alone") {
    // A sports face with no feature component: the bezel is a sector, a scale and labels; the
    // hands are pointers on the time; the battery is a segmented arc; the steps goal a gauge with a
    // pointer; complication 1 a ranged arc with its icon and value.
    val image =
      play(
        runBlocking {
          captureRemoteWatchFace(size) {
            RemoteWatchFace(backgroundColor = 0xFF0E1116) {
              RemoteSector(
                innerRadius = 196f,
                outerRadius = 225f,
                startAngle = 0f,
                sweepAngle = 360f,
                color = 0xFF1B2733,
              )
              RemoteSector(
                innerRadius = 196f,
                outerRadius = 225f,
                startAngle = 90f,
                sweepAngle = 180f,
                color = 0xFF8A1F2B,
              )
              RemoteScaleLabels(
                labels = "60,10,20,30,40,50",
                radius = 211f,
                fontSize = 18f,
                orientation = LabelOrientation.RADIAL,
              )
              RemoteScale(radius = 190f, length = 8f, majorLength = 18f)
              RemoteArc(
                WatchFaceData.source("battery"),
                centerX = 225f,
                centerY = 120f,
                radius = 46f,
                strokeWidth = 8f,
                startAngle = 225f,
                sweepAngle = 270f,
                color = 0xFF66BB6A,
                segments = 5,
              )
              RemoteValueText(
                "battery",
                x = 185f,
                y = 105f,
                width = 80f,
                height = 30f,
                suffix = "%",
              )
              RemoteArc(
                WatchFaceData.source("steps"),
                centerX = 130f,
                centerY = 250f,
                radius = 50f,
                strokeWidth = 6f,
                startAngle = 240f,
                sweepAngle = 240f,
                color = 0xFFFFB300,
                roundCap = false,
              )
              RemoteScale(
                divisions = 8,
                centerX = 130f,
                centerY = 250f,
                radius = 44f,
                startAngle = 240f,
                sweepAngle = 240f,
                length = 4f,
                width = 2f,
                majorEvery = 4,
                majorLength = 8f,
                majorWidth = 3f,
              )
              RemotePointer(
                WatchFaceData.source("steps"),
                style = HandStyle.SWORD,
                centerX = 130f,
                centerY = 250f,
                length = 40f,
                width = 5f,
                color = 0xFFFFB300,
                startAngle = 240f,
                sweepAngle = 240f,
              )
              RemoteValueText("steps", x = 90f, y = 285f, width = 80f, height = 24f, fontSize = 18f)
              RemoteArc(
                WatchFaceComplicationData.rangedFraction(1),
                centerX = 320f,
                centerY = 250f,
                radius = 50f,
                strokeWidth = 6f,
                color = 0xFF4FC3F7,
              )
              RemoteSlotImage(1, x = 305f, y = 215f, width = 30f, height = 30f)
              RemoteValueText(
                "complication.1.value",
                x = 280f,
                y = 250f,
                width = 80f,
                height = 30f,
                suffix = "%",
              )
              RemotePointer(
                WatchFaceData.source("hour"),
                style = HandStyle.DAUPHINE,
                length = 120f,
                width = 16f,
              )
              RemotePointer(
                WatchFaceData.source("minute"),
                style = HandStyle.DAUPHINE,
                length = 175f,
                width = 12f,
              )
              RemotePointer(
                WatchFaceData.source("seconds"),
                length = 185f,
                tail = 30f,
                width = 3f,
                color = 0xFFFF5252,
              )
            }
          }
        },
      )
    save("primitives-face", image)
    assertTrue(image.distinctColours() > 40, "the composed face drew too little")
  }

  testSuite("the month has its calendar length") {
    // February in common, leap, century and 400-year leap years; 30- and 31-day months.
    val cases =
      listOf(
        Triple(2025, 2, 28),
        Triple(2024, 2, 29),
        Triple(1900, 2, 28),
        Triple(2000, 2, 29),
        Triple(2025, 1, 31),
        Triple(2025, 4, 30),
        Triple(2024, 3, 31),
        Triple(2025, 9, 30),
        Triple(2024, 12, 31),
      )
    for ((year, month, days) in cases) {
      test("$year $month $days") {
        val clock = clockAt(year, month, 10)
        val shown = textAt(clock, WatchFaceTime.digits(WatchFaceTime.daysInMonth(), 1))
        val expected = textAt(clock, days.toString().rs)
        assertEquals(
          expected.toPixelMap().buffer.toList(),
          shown.toPixelMap().buffer.toList(),
          "$year-$month should have $days days",
        )
        val shownMonth = textAt(clock, WatchFaceTime.digits(WatchFaceTime.month(), 1))
        val expectedMonth = textAt(clock, month.toString().rs)
        assertEquals(
          expectedMonth.toPixelMap().buffer.toList(),
          shownMonth.toPixelMap().buffer.toList(),
          "$year-$month month",
        )
      }
    }
  }

  test("a faded slot image is dimmer") {
    fun centre(alpha: Float): Float {
      val image =
        play(
          runBlocking {
            captureRemoteWatchFace(size) {
              RemoteWatchFace(backgroundColor = 0xFF000000) {
                RemoteSlotImage(1, x = 175f, y = 175f, width = 100f, height = 100f, alpha = alpha)
              }
            }
          },
        )
      return image.toPixelMap()[225, 225].red
    }
    val opaque = centre(1f)
    val faded = centre(0.5f)
    assertTrue(opaque > 0.2f, "the placeholder should show: $opaque")
    assertTrue(faded < opaque * 0.75f, "alpha 0.5 should dim the image: $faded vs $opaque")
  }
}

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

private fun scene(vararg content: WatchFaceNode) =
  WatchFaceNode(
    "scene",
    "wff/scene",
    mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
    mapOf("content" to content.toList()),
  )

private fun render(root: WatchFaceNode, notes: MutableList<WatchFaceTreeNote>) =
  play(runBlocking { captureRemoteWatchFace(root, size) { notes += it } })

private fun featureFace(id: String?, properties: Map<String, String> = emptyMap()): ImageBitmap {
  val notes = mutableListOf<WatchFaceTreeNote>()
  val image =
    render(
      scene(*listOfNotNull(id?.let { WatchFaceNode("feature", it, properties) }).toTypedArray()),
      notes,
    )
  assertEquals(emptyList(), notes.filter { it.nodeId == "feature" }, "$id: notes")
  return image
}

private val rendersDir: File? = System.getProperty("watchface.remote.renders")?.let(::File)

private fun save(name: String, image: ImageBitmap) {
  val dir = rendersDir ?: return
  val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
  File(dir, "primitives").apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
}

private fun ImageBitmap.distinctColours(): Int {
  val map = toPixelMap()
  return (0 until height step 3)
    .flatMap { y -> (0 until width step 3).map { x -> map[x, y] } }
    .distinct()
    .size
}

/**
 * The pixel at [degrees] (WFF: 0 at twelve, clockwise) on a circle of [radius] about the centre.
 */
private fun ImageBitmap.onCircle(degrees: Float, radius: Float): Color {
  val r = degrees * PI / 180.0
  return toPixelMap()[(225 + radius * sin(r)).toInt(), (225 - radius * cos(r)).toInt()]
}

private fun Color.isLit() = red + green + blue > 1.2f

private fun arc(value: String, extra: Map<String, String> = emptyMap()) =
  featureFace(
    "rc/arc",
    mapOf(
      "value" to value,
      "radius" to "150",
      "strokeWidth" to "24",
      "color" to "#FFFFFFFF",
      "trackColor" to "none",
      "roundCap" to "false",
    ) + extra,
  )

private fun slot(vararg content: WatchFaceNode) =
  WatchFaceNode(
    "slot",
    "wff/complication-slot",
    mapOf(
      "slotId" to "2",
      "supportedTypes" to "RANGED_VALUE",
      "x" to "100",
      "y" to "100",
      "width" to "250",
      "height" to "250",
    ),
    mapOf(
      "variants" to
        listOf(
          WatchFaceNode(
            "ranged",
            "wff/complication",
            mapOf("type" to "RANGED_VALUE"),
            mapOf("content" to content.toList()),
          ),
        ),
    ),
  )

private fun textAt(clock: RcTimeSource?, value: RemoteString): ImageBitmap {
  val bytes = runBlocking {
    captureRemoteWatchFace(size) {
      RemoteWatchFace(backgroundColor = 0xFF000000) {
        WatchFaceText(value, 0f, 175f, 450f, 100f, fontSize = 80f)
      }
    }
  }
  lateinit var image: ImageBitmap
  runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
    setContent { if (clock == null) FrozenPlayer(bytes) else PlayerAt(clock, bytes) }
    waitForIdle()
    image = onRoot().captureToImage()
  }
  return image
}
