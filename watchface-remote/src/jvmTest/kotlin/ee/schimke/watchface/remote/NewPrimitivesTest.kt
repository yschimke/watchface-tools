package ee.schimke.watchface.remote

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.rs
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * The primitives that turn a ring by a value, draw polygons and repeated shapes, read another time
 * zone, keep a stopwatch, and spell the time in words — each played from its design node at the
 * frozen clock, Thursday 2025-12-18 10:08:32 UTC.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class NewPrimitivesTest {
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

  private fun node(id: String, properties: Map<String, String>): ImageBitmap {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val bytes = runBlocking {
      captureRemoteWatchFace(scene(WatchFaceNode("n", id, properties)), size) { notes += it }
    }
    assertEquals(emptyList(), notes, "$id: notes")
    return play(bytes)
  }

  private val rendersDir: File? = System.getProperty("watchface.remote.renders")?.let(::File)

  private fun save(name: String, image: ImageBitmap) {
    val dir = rendersDir ?: return
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
    File(dir, "primitives").apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
  }

  private fun ImageBitmap.onCircle(degrees: Float, radius: Float): Color {
    val r = degrees * PI / 180.0
    return toPixelMap()[(225 + radius * sin(r)).toInt(), (225 - radius * cos(r)).toInt()]
  }

  /** Whether any pixel within [r] of the point at [degrees] on a circle of [radius] is lit. */
  private fun ImageBitmap.litNear(degrees: Float, radius: Float, r: Int = 6): Boolean {
    val a = degrees * PI / 180.0
    val cx = (225 + radius * sin(a)).toInt()
    val cy = (225 - radius * cos(a)).toInt()
    val map = toPixelMap()
    return (-r..r).any { dx -> (-r..r).any { dy -> map[cx + dx, cy + dy].isLit() } }
  }

  private fun Color.isLit() = red + green + blue > 1.2f

  private fun ImageBitmap.pixels() = toPixelMap().buffer.toList()

  // A ring turned by a value.

  @Test
  fun aLabelRingTurnsWithItsValue() {
    fun ring(rotation: String, sweep: String = "360") =
      node(
        "rc/scale-labels",
        mapOf(
          "labels" to "W,,,",
          "radius" to "150",
          "fontSize" to "40",
          "rotation" to rotation,
          "rotationSweep" to sweep,
        ),
      )
    val still = ring("")
    assertTrue(still.litNear(0f, 150f), "unturned, the label sits at twelve")
    val quarter = ring("0.25")
    assertTrue(quarter.litNear(90f, 150f), "a quarter turn takes it to three")
    assertTrue(!quarter.litNear(0f, 150f, 3))
    val back = ring("0.25", "-360")
    assertTrue(back.litNear(270f, 150f), "a negative sweep turns it anticlockwise")
  }

  @Test
  fun anUprightLabelStaysLevelAsTheRingTurns() {
    // A label carried a quarter turn round draws exactly as one placed at three o'clock.
    val turned =
      node(
        "rc/scale-labels",
        mapOf("labels" to "W", "radius" to "150", "fontSize" to "60", "rotation" to "0.25"),
      )
    val placed =
      node(
        "rc/scale-labels",
        mapOf("labels" to "W", "radius" to "150", "fontSize" to "60", "startAngle" to "90"),
      )
    val a = turned.toPixelMap()
    val b = placed.toPixelMap()
    var differ = 0
    for (y in 0 until size) for (x in 0 until size) {
      val ca = a[x, y]
      val cb = b[x, y]
      if (abs(ca.red - cb.red) + abs(ca.green - cb.green) + abs(ca.blue - cb.blue) > 0.3f) differ++
    }
    assertTrue(differ < 40, "the turned upright label differs on $differ pixels")
    // A radial one turns with the ring instead.
    val radial =
      node(
        "rc/scale-labels",
        mapOf(
          "labels" to "W",
          "radius" to "150",
          "fontSize" to "60",
          "rotation" to "0.25",
          "orientation" to "radial",
        ),
      )
    assertNotEquals(placed.pixels(), radial.pixels())
  }

  @Test
  fun aScaleTurnsWithItsValue() {
    val image =
      node(
        "rc/scale",
        mapOf(
          "divisions" to "4",
          "mark" to "dot",
          "radius" to "160",
          "majorEvery" to "1",
          "majorWidth" to "16",
          "majorColor" to "#FFFFFFFF",
          "rotation" to "0.125",
        ),
      )
    assertTrue(image.litNear(45f, 152f), "the first dot turns to 45°")
    assertTrue(!image.litNear(0f, 152f, 3))
  }

  @Test
  fun unboundRingsDrawAsBefore() {
    // A blank rotation is no rotation: the same drawing as the composable with none.
    val viaTree = node("rc/scale-labels", mapOf("rotation" to ""))
    val direct =
      play(
        runBlocking {
          captureRemoteWatchFace(size) {
            RemoteWatchFace(clipCircle = false) {
              RemoteScaleLabels()
              RemoteScale()
            }
          }
        },
      )
    val both =
      play(
        runBlocking {
          captureRemoteWatchFace(
            scene(
              WatchFaceNode("a", "rc/scale-labels", mapOf("rotation" to "")),
              WatchFaceNode("b", "rc/scale"),
            ),
            size,
          )
        },
      )
    assertEquals(direct.pixels(), both.pixels())
    assertTrue(viaTree.pixels().isNotEmpty())
  }

  // Polygons and stars.

  @Test
  fun aPolygonFillsItsCentreAndStarsHaveValleys() {
    val hexagon = node("rc/polygon", mapOf("radius" to "150", "color" to "#FFFFFFFF"))
    assertTrue(hexagon.onCircle(0f, 0f).isLit())
    assertTrue(hexagon.onCircle(0f, 140f).isLit(), "a corner points at twelve")
    assertTrue(!hexagon.onCircle(30f, 145f).isLit(), "mid-edge is inside the circle's radius")
    val star =
      node(
        "rc/polygon",
        mapOf("radius" to "150", "sides" to "5", "innerRadius" to "0.4", "color" to "#FFFFFFFF"),
      )
    assertTrue(star.onCircle(0f, 130f).isLit(), "a point")
    assertTrue(!star.onCircle(36f, 100f).isLit(), "a valley")
  }

  @Test
  fun roundingCutsTheCorners() {
    fun square(rounding: String) =
      node(
        "rc/polygon",
        mapOf(
          "radius" to "150",
          "sides" to "4",
          "rotation" to "45",
          "rounding" to rounding,
          "color" to "#FFFFFFFF",
        ),
      )
    assertTrue(square("0").onCircle(45f, 140f).isLit(), "a sharp corner")
    assertTrue(!square("1").onCircle(45f, 140f).isLit(), "a rounded corner")
    assertTrue(square("1").onCircle(0f, 100f).isLit())
    // A scalloped "cookie": many sides, shallow valleys, full rounding.
    val cookie =
      node(
        "rc/polygon",
        mapOf(
          "radius" to "170",
          "sides" to "12",
          "innerRadius" to "0.88",
          "rounding" to "1",
          "color" to "#FFB39DDB",
          "strokeColor" to "#FF4A148C",
          "strokeWidth" to "6",
        ),
      )
    save("polygon-cookie", cookie)
    assertTrue(cookie.onCircle(0f, 120f).red > 0.5f)
  }

  // Repeated shapes.

  @Test
  fun aRepeatPlacesCopiesRoundTheRingAndTurnsWithAValue() {
    fun dots(rotation: String) =
      node(
        "rc/repeat",
        mapOf(
          "shape" to "dot",
          "count" to "4",
          "radius" to "150",
          "shapeWidth" to "20",
          "color" to "#FFFFFFFF",
          "rotation" to rotation,
        ),
      )
    val still = dots("")
    assertTrue(still.onCircle(0f, 150f).isLit())
    assertTrue(still.onCircle(90f, 150f).isLit())
    assertTrue(!still.onCircle(45f, 150f).isLit())
    val turned = dots("0.125")
    assertTrue(turned.onCircle(45f, 150f).isLit(), "the set turns by an eighth")
    assertTrue(!turned.onCircle(0f, 150f).isLit())
  }

  @Test
  fun aWovenGridAlternatesItsCopies() {
    val weave =
      node(
        "rc/repeat",
        mapOf(
          "layout" to "grid",
          "columns" to "2",
          "rows" to "1",
          "x" to "175",
          "y" to "225",
          "spacingX" to "100",
          "shapeWidth" to "10",
          "shapeLength" to "60",
          "alternate" to "true",
          "color" to "#FFFFFFFF",
        ),
      )
    val map = weave.toPixelMap()
    // The first stands upright, the second lies across.
    assertTrue(map[175, 200].isLit() && !map[200, 225].isLit())
    assertTrue(map[300, 225].isLit() && !map[275, 200].isLit())
  }

  // Another time zone, the stopwatch and the time in words.

  private fun textAt(value: RemoteString): ImageBitmap =
    play(
      runBlocking {
        captureRemoteWatchFace(size) {
          RemoteWatchFace(backgroundColor = 0xFF000000) {
            WatchFaceText(value, 0f, 175f, 450f, 100f, fontSize = 36f)
          }
        }
      },
    )

  private fun assertShows(expected: String, value: RemoteString) =
    assertEquals(textAt(expected.rs).pixels(), textAt(value).pixels(), "should show $expected")

  @Test
  fun aZoneSuffixReadsTheClockAtThatOffset() {
    // 10:08 UTC, the device at UTC.
    assertShows("15", valueText("hour24@+5:30", 0))
    assertShows("38", valueText("minute@+5:30", 0))
    assertShows("2", valueText("hour24@-8", 0))
    assertShows("2", valueText("hour12@-8", 0))
    assertShows("10", valueText("hour24@Z", 0))
    // 23:08 the day before: Wednesday, 4 counting Sunday as 1.
    assertShows("4", valueText("dayOfWeek@-11", 0))
    assertShows("6", valueText("dayOfWeek@+14", 0))
    assertNull(WatchFaceZone.parseOffset("+25"))
    assertEquals(330, WatchFaceZone.parseOffset("+05:30"))
    assertEquals(-480, WatchFaceZone.parseOffset("-8"))
  }

  @Test
  fun aZonedHourHandPointsAtThatZonesHour() {
    // 15:38 at +5:30: the hour hand of a 12-hour dial just past half past three.
    val image =
      node(
        "rc/pointer",
        mapOf("value" to "hour@+5:30", "length" to "180", "width" to "10", "color" to "#FFFFFFFF"),
      )
    val angle = (3f + 38f / 60f) * 30f
    assertTrue(image.onCircle(angle, 150f).isLit(), "the hand should point at $angle°")
    assertTrue(!image.onCircle(300f, 150f).isLit())
  }

  @Test
  fun theTimeReadsInWords() {
    assertShows("five past ten", WatchFaceWords.sentence())
    assertShows("eight minutes past ten", WatchFaceWords.sentence(exact = true))
    // 15:38 at +5:30.
    assertShows("twenty-five to four", WatchFaceWords.sentence(zone = WatchFaceZone(330)))
    assertShows(
      "twenty-two minutes to four",
      WatchFaceWords.sentence(exact = true, zone = WatchFaceZone(330)),
    )
    // 10:08 at +1:52 is 12:00: on the hour.
    assertShows("twelve o'clock", WatchFaceWords.sentence(zone = WatchFaceZone(112)))
    assertShows("Five past ten", WatchFaceWords.sentence(case = WordCase.SENTENCE))
    assertShows("FIVE PAST TEN", WatchFaceWords.sentence(case = WordCase.UPPER))
    assertShows("quarter past ten", WatchFaceWords.sentence(zone = WatchFaceZone(7)))
    assertShows("half past ten", WatchFaceWords.sentence(zone = WatchFaceZone(22)))
    assertShows("one minute to eleven", WatchFaceWords.sentence(true, WatchFaceZone(51)))
    assertShows("five past ten", valueText("words", 0))
    assertShows("twenty-two minutes to four", valueText("words.exact@+5:30", 0))
    val lines = WatchFaceWords.lines()
    assertShows("five", lines[0])
    assertShows("past", lines[1])
    assertShows("ten", lines[2])
  }

  @Test
  fun timeWordsDrawFromTheirNode() {
    val image = node("rc/time-words", mapOf("case" to "sentence"))
    save("time-words", image)
    assertTrue(image.toPixelMap().let { map -> (165 until 285).any { y -> map[225, y].isLit() } })
  }

  @Test
  fun aPusherInAHiddenBranchDoesNothing() {
    // The pusher sits in the TRUE branch of a boolean setting whose default is FALSE.
    val pusher =
      WatchFaceNode(
        "pusher",
        "rc/stopwatch-control",
        mapOf("x" to "175", "y" to "300", "width" to "100", "height" to "100"),
      )
    val root =
      WatchFaceNode(
        "scene",
        "wff/scene",
        mapOf("width" to "450", "height" to "450", "backgroundColor" to "#ff000000"),
        mapOf(
          "face" to
            listOf(
              WatchFaceNode(
                "configs",
                "wff/user-configurations",
                slots =
                  mapOf(
                    "content" to
                      listOf(
                        WatchFaceNode(
                          "show",
                          "wff/boolean-configuration",
                          mapOf("id" to "show", "defaultValue" to "FALSE"),
                        ),
                      ),
                  ),
              ),
            ),
          "content" to
            listOf(
              WatchFaceNode(
                "running",
                "rc/value-text",
                mapOf(
                  "value" to "stopwatch.running",
                  "x" to "0",
                  "y" to "100",
                  "width" to "450",
                  "height" to "60",
                ),
              ),
              WatchFaceNode(
                "branch",
                "wff/scene-boolean-configuration",
                mapOf("id" to "show"),
                mapOf(
                  "options" to
                    listOf(
                      WatchFaceNode(
                        "on",
                        "wff/scene-boolean-option",
                        mapOf("id" to "TRUE"),
                        mapOf("content" to listOf(pusher)),
                      ),
                    ),
                ),
              ),
            ),
        ),
      )
    val bytes = runBlocking { captureRemoteWatchFace(root, size) }
    val expected =
      play(
        runBlocking {
          captureRemoteWatchFace(size) {
            RemoteWatchFace(backgroundColor = 0xFF000000) {
              RemoteValueText("0", x = 0f, y = 100f, width = 450f, height = 60f)
            }
          }
        },
      )
    lateinit var after: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      onRoot().performTouchInput { click(Offset(225f, 350f)) }
      waitForIdle()
      after = onRoot().captureToImage()
    }
    val a = after.toPixelMap()
    val b = expected.toPixelMap()
    assertTrue(
      (100 until 160).all { y -> (150 until 300).all { x -> a[x, y] == b[x, y] } },
      "a tap on the hidden pusher started the stopwatch",
    )
  }

  @Test
  fun aPusherStartsStopsAndResetsTheStopwatch() {
    val bytes = runBlocking {
      captureRemoteWatchFace(size) {
        RemoteWatchFace(backgroundColor = 0xFF000000) {
          RemoteValueText("stopwatch.running", x = 0f, y = 100f, width = 450f, height = 60f)
          RemoteValueText("stopwatch.elapsed", x = 0f, y = 180f, width = 450f, height = 60f)
          RemoteStopwatchControl(x = 175f, y = 300f, width = 100f, height = 100f)
          RemoteStopwatchControl(
            StopwatchAction.RESET,
            x = 50f,
            y = 200f,
            width = 60f,
            height = 60f,
          )
        }
      }
    }
    fun shows(text: String, image: ImageBitmap, top: Int): Boolean {
      val expected =
        play(
          runBlocking {
            captureRemoteWatchFace(size) {
              RemoteWatchFace(backgroundColor = 0xFF000000) {
                RemoteValueText(text, x = 0f, y = top.toFloat(), width = 450f, height = 60f)
              }
            }
          },
        )
      val a = image.toPixelMap()
      val b = expected.toPixelMap()
      return (top until top + 60).all { y -> (150 until 300).all { x -> a[x, y] == b[x, y] } }
    }
    val shots = mutableListOf<ImageBitmap>()
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent { FrozenPlayer(bytes) }
      waitForIdle()
      shots += onRoot().captureToImage()
      onRoot().performTouchInput { click(Offset(225f, 350f)) }
      waitForIdle()
      shots += onRoot().captureToImage()
      // Outside every region: nothing changes.
      onRoot().performTouchInput { click(Offset(330f, 350f)) }
      waitForIdle()
      shots += onRoot().captureToImage()
      onRoot().performTouchInput { click(Offset(80f, 230f)) }
      waitForIdle()
      shots += onRoot().captureToImage()
      onRoot().performTouchInput { click(Offset(225f, 350f)) }
      waitForIdle()
      shots += onRoot().captureToImage()
    }
    save("stopwatch-running", shots[1])
    assertTrue(shows("0", shots[0], 100), "stopped at first")
    assertTrue(shows("1", shots[1], 100), "a tap starts it")
    assertTrue(shots[1].toPixelMap()[225, 301].red > 0.8f, "the running ring shows")
    assertTrue(shows("1", shots[2], 100), "a tap outside the pusher does nothing")
    assertTrue(shows("1", shots[3], 100), "reset leaves it running")
    assertTrue(shows("0", shots[3], 180), "reset reads zero")
    assertTrue(shows("0", shots[4], 100), "a second tap stops it")
  }

  @Test
  fun aFaceComposesFromTheNewPrimitives() {
    // A reader face: the hour numerals turn past a fixed index at twelve, a woven ring of capsules
    // turns with the seconds, the time is spelt out on a scalloped centre, a second zone reads
    // +5:30, and a stopwatch register with its pusher sits at six.
    val image =
      play(
        runBlocking {
          captureRemoteWatchFace(size) {
            RemoteWatchFace(backgroundColor = 0xFF10131A) {
              RemoteRepeat(
                count = 60,
                radius = 208f,
                shapeWidth = 5f,
                shapeLength = 16f,
                tilt = 30f,
                alternate = true,
                color = 0xFF37474F,
                rotation = WatchFaceData.source("seconds"),
              )
              RemoteScaleLabels(
                labels = "12,1,2,3,4,5,6,7,8,9,10,11",
                radius = 160f,
                fontSize = 32f,
                color = 0xFFECEFF1,
                rotation = WatchFaceData.source("hour"),
                rotationSweep = -360f,
              )
              RemoteScale(
                divisions = 60,
                radius = 198f,
                length = 5f,
                width = 2f,
                majorLength = 10f,
                majorWidth = 3f,
                color = 0x66ECEFF1,
                rotation = WatchFaceData.source("hour"),
                rotationSweep = -360f,
              )
              RemotePolygon(
                centerY = 30f,
                radius = 14f,
                sides = 3,
                rotation = 180f,
                color = 0xFFFF7043,
              )
              RemotePolygon(
                radius = 118f,
                sides = 12,
                innerRadius = 0.9f,
                rounding = 1f,
                color = 0xFF283593,
              )
              RemoteTimeWords(
                x = 115f,
                y = 128f,
                width = 220f,
                height = 96f,
                fontSize = 28f,
                case = WordCase.SENTENCE,
              )
              RemoteValueText(
                "hour24@+5:30",
                x = 150f,
                y = 226f,
                width = 150f,
                height = 24f,
                fontSize = 17f,
                color = 0xFF9FA8DA,
                prefix = "IST ",
                suffix = "h",
              )
              RemoteArc(
                WatchFaceData.source("stopwatch.seconds"),
                centerY = 290f,
                radius = 24f,
                strokeWidth = 3f,
                color = 0xFFFF7043,
              )
              RemotePointer(
                WatchFaceData.source("stopwatch.seconds"),
                centerY = 290f,
                length = 20f,
                width = 3f,
                color = 0xFFFF7043,
              )
              RemoteStopwatchControl(
                x = 199f,
                y = 264f,
                width = 52f,
                height = 52f,
                color = 0x22FFFFFF,
              )
            }
          }
        },
      )
    save("new-primitives-face", image)
    assertTrue(image.toPixelMap()[225, 30].red > 0.8f, "the fixed index at twelve")
  }
}
