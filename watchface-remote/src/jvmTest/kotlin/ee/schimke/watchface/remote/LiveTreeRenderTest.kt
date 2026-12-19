package ee.schimke.watchface.remote

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.compose.LocalRcAnimationClock
import ee.schimke.composeai.rcplayer.compose.LocalRcTimeSource
import ee.schimke.composeai.rcplayer.compose.RcAnimationClock
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import ee.schimke.composeai.rcplayer.runtime.RcTimeSnapshot
import ee.schimke.composeai.rcplayer.runtime.RcTimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * What the tree plays live: transforms of every target and their presets, expressions, gyros,
 * conditions, user configurations, ambient variants beyond alpha, gradients, bitmaps and bitmap
 * fonts. Each face is played at a frozen 10:08:32 with the named values a host would set.
 */
@OptIn(ExperimentalTestApi::class)
class LiveTreeRenderTest {
  private val size = 450

  private val clock =
    object : RcTimeSource {
      override fun currentTimeMillis(): Long = 1_766_052_512_000L

      override fun snapshot(epochMillis: Long): RcTimeSnapshot =
        RcTimeSnapshot(
          epochMillis = epochMillis,
          year = 2025,
          month = 12,
          dayOfMonth = 18,
          dayOfYear = 352,
          hour = 10,
          minute = 8,
          second = 32,
          isoDayOfWeek = 4,
          offsetSeconds = 0,
        )
    }

  private fun play(
    root: WatchFaceNode,
    named: Map<String, RcNamedValue> = emptyMap(),
    images: Map<String, ImageBitmap> = emptyMap(),
    animationSeconds: Float? = null,
  ): PixelMap {
    val bytes = runBlocking { captureRemoteWatchFace(root, size, images = images) }
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent {
        val values = mutableStateMapOf<String, RcNamedValue>().apply { putAll(named) }
        val animation = animationSeconds?.let { seconds -> RcAnimationClock { seconds } }
        CompositionLocalProvider(
          LocalRcTimeSource provides clock,
          LocalRcAnimationClock provides animation,
        ) {
          RcComposePlayer(bytes, Modifier.fillMaxSize(), namedValues = values)
        }
      }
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

  private fun float(value: Float) = RcNamedValue.FloatValue(value)

  private fun Color.isRed() = red > 0.8f && green < 0.2f && blue < 0.2f

  private fun Color.isGreen() = green > 0.8f && red < 0.2f && blue < 0.2f

  private fun Color.isBlue() = blue > 0.8f && red < 0.2f && green < 0.2f

  private fun Color.isBlack() = red < 0.05f && green < 0.05f && blue < 0.05f

  private fun scene(vararg content: WatchFaceNode, face: List<WatchFaceNode> = emptyList()) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf("content" to content.toList(), "face" to face),
    )

  private fun rect(
    id: String,
    props: Map<String, String> = emptyMap(),
    variants: List<WatchFaceNode> = emptyList(),
  ) =
    WatchFaceNode(
      id,
      "wff/part-draw",
      mapOf(
        "x" to "0",
        "y" to "200",
        "width" to "50",
        "height" to "50",
        "shape" to "rectangle",
        "fillColor" to "#ffff0000",
      ) + props,
      mapOf("variants" to variants),
    )

  private fun transform(
    target: String,
    value: String,
    mode: String? = null,
    vararg more: Pair<String, String>,
  ) =
    WatchFaceNode(
      "t-$target",
      "wff/transform",
      buildMap {
        put("target", target)
        put("value", value)
        mode?.let { put("mode", it) }
        putAll(more)
      },
    )

  @Test
  fun aTransformMovesAPartByAnExpression() {
    // x follows [SECOND] * 10: 320 at the frozen 10:08:32.
    val image = play(scene(rect("bar", variants = listOf(transform("x", "[SECOND] * 10")))))
    assertTrue(image[340, 225].isRed(), "the bar did not move to x 320: ${image[340, 225]}")
    assertTrue(image[25, 225].isBlack(), "the bar stayed at x 0")
  }

  @Test
  fun aCustomFillWithKeepsByAdding() {
    // `fillWith="custom"` is the transform's own value: BY still adds it to the static x.
    val image =
      play(
        scene(
          rect(
            "bar",
            mapOf("x" to "100"),
            listOf(transform("x", "50", "BY", "fillWith" to "custom")),
          ),
        ),
      )
    assertTrue(image[175, 225].isRed(), "custom BY did not add 50 to x 100: ${image[175, 225]}")
    assertTrue(image[110, 225].isBlack(), "custom BY replaced x instead of adding to it")
  }

  @Test
  fun aByTransformAddsToTheStaticValue() {
    val image = play(scene(rect("bar", mapOf("x" to "100"), listOf(transform("x", "50", "BY")))))
    assertTrue(image[175, 225].isRed(), "BY did not add 50 to x 100: ${image[175, 225]}")
    assertTrue(image[110, 225].isBlack(), "the bar stayed at x 100")
  }

  @Test
  fun widthAndAlphaTransformsAndExpressionAttributesPlay() {
    val wide = play(scene(rect("bar", variants = listOf(transform("width", "[MINUTE] * 50")))))
    assertTrue(wide[380, 225].isRed(), "width [MINUTE] * 50 is 400 at 10:08: ${wide[380, 225]}")
    val faded = play(scene(rect("bar", variants = listOf(transform("alpha", "128")))))
    assertTrue(faded[25, 225].red in 0.35f..0.65f, "alpha 128 was not applied: ${faded[25, 225]}")
    // An attribute written as an expression.
    val expressed = play(scene(rect("bar", mapOf("y" to "[HOUR_0_23] * 30"))))
    assertTrue(expressed[25, 325].isRed(), "y [HOUR_0_23] * 30 is 300: ${expressed[25, 325]}")
  }

  /** A ring arc round the whole face, from twelve o'clock, filled by [transforms]. */
  private fun arc(vararg transforms: WatchFaceNode) =
    WatchFaceNode(
      "ring",
      "wff/part-draw",
      mapOf(
        "x" to "25",
        "y" to "25",
        "width" to "400",
        "height" to "400",
        "shape" to "arc",
        "startAngle" to "0",
        "endAngle" to "360",
        "strokeColor" to "#ffff0000",
        "strokeWidth" to "20",
      ),
      mapOf("variants" to transforms.toList()),
    )

  @Test
  fun fillWithBatterySweepsAnArcLive() {
    val battery = WatchFaceNode("fill", "wff/transform", mapOf("fillWith" to "battery"))
    // The preview battery is 76%: the arc reaches past nine o'clock (270) but not 300.
    val full = play(scene(arc(battery)))
    assertTrue(full[35, 225].isRed(), "a 76% arc should pass nine o'clock: ${full[35, 225]}")
    assertTrue(!full[51, 125].isRed(), "a 76% arc should stop before 300 degrees")
    // At 20% it ends before three o'clock.
    val low = play(scene(arc(battery)), mapOf(WatchFaceData.BATTERY to float(20f)))
    assertTrue(low[225, 35].isRed(), "the arc starts at twelve")
    assertTrue(!low[415, 225].isRed(), "a 20% arc should stop before three o'clock")
  }

  @Test
  fun aFillPresetWinsOverAnExplicitTarget() {
    // A preset sets endAngle whatever `target` says: the arc fills rather than turning, and a
    // startAngle target cannot recurse into the preset's own start.
    for (target in listOf("angle", "startAngle")) {
      val battery =
        WatchFaceNode(
          "fill",
          "wff/transform",
          mapOf("fillWith" to "battery", "target" to target),
        )
      val low = play(scene(arc(battery)), mapOf(WatchFaceData.BATTERY to float(20f)))
      assertTrue(low[225, 35].isRed(), "target $target: the arc starts at twelve")
      assertTrue(!low[415, 225].isRed(), "target $target: a 20% fill stops before three o'clock")
    }
  }

  @Test
  fun startAndEndAngleTransformsDriveAnArc() {
    // endAngle follows the second hand: 192 degrees at 32 seconds, so past six o'clock only.
    val image = play(scene(arc(transform("endAngle", "[SECOND] * 6"))))
    assertTrue(image[225, 415].isRed(), "the arc should reach six o'clock: ${image[225, 415]}")
    assertTrue(!image[35, 225].isRed(), "the arc should stop before nine o'clock")
    // startAngle at 90 with the end at 360: nothing at one o'clock, something at nine.
    val started = play(scene(arc(transform("startAngle", "90"))))
    assertTrue(!started[320, 60].isRed(), "the arc should begin at three o'clock")
    assertTrue(started[35, 225].isRed(), "the arc should still pass nine o'clock")
  }

  @Test
  fun aThicknessTransformWidensAStroke() {
    val stroke =
      WatchFaceNode(
        "stroke",
        "wff/stroke",
        mapOf("color" to "#ffff0000", "thickness" to "2"),
        mapOf("content" to listOf(transform("thickness", "[MINUTE] * 10"))),
      )
    val shape =
      WatchFaceNode(
        "circle",
        "wff/shape",
        mapOf("shape" to "ellipse"),
        mapOf("content" to listOf(stroke)),
      )
    val part =
      WatchFaceNode(
        "ring",
        "wff/part-draw",
        mapOf("x" to "25", "y" to "25", "width" to "400", "height" to "400"),
        mapOf("content" to listOf(shape)),
      )
    // 80 px thick at 10:08: the stroke reaches 60 px in from the edge.
    val image = play(scene(part))
    assertTrue(image[225, 90].isRed(), "the stroke did not thicken: ${image[225, 90]}")
  }

  @Test
  fun aConditionDrawsTheFirstBranchThatHolds() {
    fun branch(id: String, component: String, color: String, expression: String? = null) =
      WatchFaceNode(
        id,
        component,
        expression?.let { mapOf("expression" to it) } ?: emptyMap(),
        mapOf("content" to listOf(rect("$id-r", mapOf("fillColor" to color)))),
      )
    val condition =
      WatchFaceNode(
        "c",
        "wff/condition",
        slots =
          mapOf(
            "branches" to
              listOf(
                branch("low", "wff/compare", "#ff00ff00", "[BATTERY_PERCENT] < 50"),
                branch("late", "wff/compare", "#ffff0000", "[SECOND] > 30"),
                branch("else", "wff/default", "#ff0000ff"),
              ),
          ),
      )
    assertTrue(play(scene(condition))[25, 225].isRed(), "[SECOND] > 30 holds at 10:08:32")
    val low = play(scene(condition), mapOf(WatchFaceData.BATTERY to float(20f)))
    assertTrue(low[25, 225].isGreen(), "the first true compare wins: ${low[25, 225]}")
    val named =
      WatchFaceNode(
        "c2",
        "wff/condition",
        slots =
          mapOf(
            "branches" to
              listOf(
                WatchFaceNode(
                  "exprs",
                  "wff/raw",
                  mapOf(
                    "xml" to
                      "<Expressions><Expression name=\"early\"><![CDATA[[SECOND] < 10]]></Expression></Expressions>",
                  ),
                ),
                branch("e", "wff/compare", "#ffff0000", "early"),
                branch("d", "wff/default", "#ff0000ff"),
              ),
          ),
      )
    // The compare names an expression of the condition's raw <Expressions>: false at 32 seconds.
    val image = play(scene(named))
    assertTrue(image[25, 225].isBlue(), "the default should draw: ${image[25, 225]}")
  }

  @Test
  fun aNamedConditionExpressionIsRead() {
    assertEquals(
      listOf("late" to "[SECOND] > 30"),
      namedExpressions(
        "<Expressions><Expression name=\"late\"><![CDATA[[SECOND] > 30]]></Expression></Expressions>",
      ),
    )
    assertEquals(
      listOf("lo" to "[BATTERY_PERCENT] < 20"),
      namedExpressions(
        "<Expressions><Expression name=\"lo\">[BATTERY_PERCENT] &lt; 20</Expression></Expressions>",
      ),
    )
    // A CDATA body that spans lines, as a hand-written face writes a long one.
    assertEquals(
      listOf("busy" to "[STEP_COUNT] > 100 &&\n  [HEART_RATE] > 90"),
      namedExpressions(
        "<Expressions><Expression name=\"busy\"><![CDATA[[STEP_COUNT] > 100 &&\n" +
          "  [HEART_RATE] > 90]]></Expression></Expressions>",
      ),
    )
  }

  private val themes =
    WatchFaceNode(
      "configs",
      "wff/user-configurations",
      slots =
        mapOf(
          "content" to
            listOf(
              WatchFaceNode(
                "theme",
                "wff/color-configuration",
                mapOf("id" to "theme", "defaultValue" to "red"),
                mapOf(
                  "options" to
                    listOf(
                      WatchFaceNode(
                        "r",
                        "wff/color-option",
                        mapOf("id" to "red", "colors" to "#ff0000 #0000ff"),
                      ),
                      WatchFaceNode(
                        "g",
                        "wff/color-option",
                        mapOf("id" to "green", "colors" to "#00ff00 #ff0000"),
                      ),
                    ),
                ),
              ),
              WatchFaceNode(
                "layout",
                "wff/list-configuration",
                mapOf("id" to "layout"),
                mapOf(
                  "options" to
                    listOf(
                      WatchFaceNode("a", "wff/list-option", mapOf("id" to "plain")),
                      WatchFaceNode("b", "wff/list-option", mapOf("id" to "busy")),
                    ),
                ),
              ),
              WatchFaceNode(
                "seconds",
                "wff/boolean-configuration",
                mapOf("id" to "seconds", "defaultValue" to "FALSE"),
              ),
            ),
        ),
    )

  @Test
  fun aColourConfigurationIsLive() {
    val part = rect("bar", mapOf("fillColor" to "[CONFIGURATION.theme.0]"))
    assertTrue(
      play(scene(part, face = listOf(themes)))[25, 225].isRed(),
      "the default theme is red",
    )
    val green =
      play(
        scene(part, face = listOf(themes)),
        mapOf(WatchFaceData.configuration("theme") to float(1f)),
      )
    assertTrue(
      green[25, 225].isGreen(),
      "choosing the second option did not recolour: ${green[25, 225]}",
    )
    val set =
      play(
        scene(part, face = listOf(themes)),
        mapOf(
          WatchFaceData.configurationColor("theme", 0) to RcNamedValue.Color(0xFF0000FF.toInt()),
        ),
      )
    assertTrue(set[25, 225].isBlue(), "a host-set colour did not win: ${set[25, 225]}")
  }

  @Test
  fun aRecaptureWithAnotherDefaultUsesItsOwnDefault() {
    val sector =
      WatchFaceNode(
        "sector",
        "rc/sector",
        mapOf(
          "innerRadius" to "0",
          "outerRadius" to "200",
          "startAngle" to "0",
          "sweepAngle" to "360",
          "color" to "[CONFIGURATION.theme.1]",
        ),
      )
    // The same configuration id and options, captured first with red then with green as default.
    assertTrue(play(scene(sector, face = listOf(themes)))[225, 100].isBlue(), "red's colour 1")
    val greenDefault =
      WatchFaceNode(
        "configs",
        "wff/user-configurations",
        slots =
          mapOf(
            "content" to
              listOf(
                themes.slots.getValue("content").first().let {
                  it.copy(properties = it.properties + ("defaultValue" to "green"))
                },
              ),
          ),
      )
    val second = play(scene(sector, face = listOf(greenDefault)))
    assertTrue(
      second[225, 100].isRed(),
      "the second capture reused the first's default: ${second[225, 100]}",
    )
  }

  @Test
  fun anRcComponentFollowsAConfigurationColour() {
    val sector =
      WatchFaceNode(
        "sector",
        "rc/sector",
        mapOf(
          "innerRadius" to "0",
          "outerRadius" to "200",
          "startAngle" to "0",
          "sweepAngle" to "360",
          "color" to "[CONFIGURATION.theme.1]",
        ),
      )
    assertTrue(
      play(scene(sector, face = listOf(themes)))[225, 100].isBlue(),
      "the default's colour 1 is blue",
    )
    val chosen =
      play(
        scene(sector, face = listOf(themes)),
        mapOf(WatchFaceData.configuration("theme") to float(1f)),
      )
    assertTrue(
      chosen[225, 100].isRed(),
      "the rc/ sector did not follow the theme: ${chosen[225, 100]}",
    )
  }

  @Test
  fun listAndBooleanScenesFollowTheirConfiguration() {
    fun option(id: String, component: String, color: String) =
      WatchFaceNode(
        id,
        component,
        mapOf("id" to id),
        mapOf("content" to listOf(rect("$id-r", mapOf("fillColor" to color)))),
      )
    val list =
      WatchFaceNode(
        "switch",
        "wff/scene-list-configuration",
        mapOf("id" to "layout"),
        mapOf(
          "options" to
            listOf(
              option("plain", "wff/scene-list-option", "#ffff0000"),
              option("busy", "wff/scene-list-option", "#ff0000ff"),
            ),
        ),
      )
    assertTrue(
      play(scene(list, face = listOf(themes)))[25, 225].isRed(),
      "the first option is the default",
    )
    val busy =
      play(
        scene(list, face = listOf(themes)),
        mapOf(WatchFaceData.configuration("layout") to float(1f)),
      )
    assertTrue(busy[25, 225].isBlue(), "the busy layout did not show: ${busy[25, 225]}")
    val bool =
      WatchFaceNode(
        "toggle",
        "wff/scene-boolean-configuration",
        mapOf("id" to "seconds"),
        mapOf("options" to listOf(option("TRUE", "wff/scene-boolean-option", "#ff00ff00"))),
      )
    assertTrue(play(scene(bool, face = listOf(themes)))[25, 225].isBlack(), "FALSE by default")
    val on =
      play(
        scene(bool, face = listOf(themes)),
        mapOf(WatchFaceData.configuration("seconds") to float(1f)),
      )
    assertTrue(
      on[25, 225].isGreen(),
      "switching the boolean on did not show its part: ${on[25, 225]}",
    )
  }

  private fun ambient(target: String, value: String) =
    WatchFaceNode(
      "v-$target",
      "wff/variant",
      mapOf("mode" to "AMBIENT", "target" to target, "value" to value),
    )

  @Test
  fun ambientVariantsRecolourResizeAndDim() {
    val part =
      rect(
        "bar",
        variants = listOf(ambient("fillColor", "#ff0000ff"), ambient("width", "200")),
      )
    val interactive = play(scene(part))
    assertTrue(
      interactive[25, 225].isRed() && interactive[150, 225].isBlack(),
      "interactive is a small red bar",
    )
    val ambientMode = play(scene(part), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))
    assertTrue(
      ambientMode[150, 225].isBlue(),
      "ambient should be a wide blue bar: ${ambientMode[150, 225]}",
    )
    val dimmed = rect("dim", variants = listOf(ambient("alpha", "128")))
    assertTrue(play(scene(dimmed))[25, 225].isRed(), "a dimming variant leaves interactive opaque")
    val dim = play(scene(dimmed), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))[25, 225]
    assertTrue(dim.red in 0.35f..0.65f, "the ambient alpha 128 was not applied: $dim")
  }

  @Test
  fun ambientTextVariantsChangeColourAndSize() {
    val text =
      WatchFaceNode(
        "label",
        "wff/part-text",
        mapOf(
          "x" to "0",
          "y" to "150",
          "width" to "450",
          "height" to "150",
          "text" to "WWW",
          "fontSize" to "20",
          "color" to "#ffff0000",
        ),
        mapOf("variants" to listOf(ambient("color", "#ff0000ff"), ambient("fontSize", "120"))),
      )
    val ambientMode = play(scene(text), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))
    val blue =
      (0 until 450 step 2)
        .flatMap { x -> (150 until 300 step 2).map { y -> ambientMode[x, y] } }
        .count { it.isBlue() }
    assertTrue(blue > 400, "ambient text should be large and blue: $blue blue pixels")
  }

  @Test
  fun aGradientPaintsAcrossItsShape() {
    val gradient =
      WatchFaceNode(
        "lg",
        "wff/linear-gradient",
        mapOf(
          "startX" to "0",
          "startY" to "0",
          "endX" to "400",
          "endY" to "0",
          "colors" to "#ffff0000 #ff0000ff",
          "positions" to "0 1",
        ),
      )
    val fill = WatchFaceNode("f", "wff/fill", slots = mapOf("content" to listOf(gradient)))
    val shape =
      WatchFaceNode(
        "s",
        "wff/shape",
        mapOf("shape" to "rectangle"),
        mapOf("content" to listOf(fill)),
      )
    val part =
      WatchFaceNode(
        "p",
        "wff/part-draw",
        mapOf("x" to "25", "y" to "200", "width" to "400", "height" to "50"),
        mapOf("content" to listOf(shape)),
      )
    val image = play(scene(part))
    val left = image[30, 225]
    val right = image[420, 225]
    assertTrue(left.red > 0.8f && left.blue < 0.2f, "the gradient should start red: $left")
    assertTrue(right.blue > 0.8f && right.red < 0.2f, "the gradient should end blue: $right")
    val sweep =
      WatchFaceNode(
        "sg",
        "wff/sweep-gradient",
        mapOf(
          "centerX" to "200",
          "centerY" to "200",
          "startAngle" to "0",
          "endAngle" to "180",
          "colors" to "#ffff0000 #ff0000ff",
        ),
      )
    val sweepPart =
      WatchFaceNode(
        "p2",
        "wff/part-draw",
        mapOf("x" to "25", "y" to "25", "width" to "400", "height" to "400"),
        mapOf(
          "content" to
            listOf(
              WatchFaceNode(
                "s2",
                "wff/shape",
                mapOf("shape" to "ellipse"),
                mapOf(
                  "content" to
                    listOf(
                      WatchFaceNode("f2", "wff/fill", slots = mapOf("content" to listOf(sweep))),
                    ),
                ),
              ),
            ),
        ),
      )
    val swept = play(scene(sweepPart))
    // Just clockwise of twelve is still red; just before six it is blue, and it holds blue after.
    assertTrue(swept[235, 60].red > 0.7f, "the sweep should start red at twelve: ${swept[235, 60]}")
    assertTrue(swept[215, 390].blue > 0.7f, "the sweep should be blue past six: ${swept[215, 390]}")
    assertTrue(notesOf(scene(part)).none { "gradient" in it.message }, "a typed gradient was noted")
  }

  /** A disc filled with a red-to-blue sweep from [start] to [end], centred on the face. */
  private fun sweptDisc(start: String, end: String, direction: String = "CLOCKWISE") =
    scene(
      WatchFaceNode(
        "disc",
        "wff/part-draw",
        mapOf("x" to "25", "y" to "25", "width" to "400", "height" to "400"),
        mapOf(
          "content" to
            listOf(
              WatchFaceNode(
                "s",
                "wff/shape",
                mapOf("shape" to "ellipse"),
                mapOf(
                  "content" to
                    listOf(
                      WatchFaceNode(
                        "f",
                        "wff/fill",
                        slots =
                          mapOf(
                            "content" to
                              listOf(
                                WatchFaceNode(
                                  "sg",
                                  "wff/sweep-gradient",
                                  mapOf(
                                    "centerX" to "200",
                                    "centerY" to "200",
                                    "startAngle" to start,
                                    "endAngle" to end,
                                    "direction" to direction,
                                    "colors" to "#ffff0000 #ff00ff00 #ff0000ff",
                                  ),
                                ),
                              ),
                          ),
                      ),
                    ),
                ),
              ),
            ),
        ),
      ),
    )

  /** The face's colours round a circle of radius 150, every 10°. */
  private fun PixelMap.ring(): List<Color> =
    (0 until 36).map { i ->
      val a = Math.toRadians(i * 10.0 + 5.0)
      this[(225 + 150 * kotlin.math.sin(a)).toInt(), (225 - 150 * kotlin.math.cos(a)).toInt()]
    }

  private fun assertSameRing(expected: List<Color>, actual: List<Color>, message: String) {
    for ((i, pair) in expected.zip(actual).withIndex()) {
      val (e, a) = pair
      val close =
        kotlin.math.abs(e.red - a.red) < 0.06f &&
          kotlin.math.abs(e.green - a.green) < 0.06f &&
          kotlin.math.abs(e.blue - a.blue) < 0.06f
      assertTrue(close, "$message at ${i * 10 + 5}°: expected $e, drew $a")
    }
  }

  @Test
  fun aSweepGradientWithLiveAnglesTurnsAsTheyChange() {
    // 96° and 276° at the frozen 10:08:32.
    for (direction in listOf("CLOCKWISE", "COUNTER_CLOCKWISE")) {
      val live = sweptDisc("[SECOND] * 3", "[SECOND] * 3 + 180", direction)
      assertTrue(notesOf(live).none { "sweep" in it.message }, "${notesOf(live)}")
      assertSameRing(
        play(sweptDisc("96", "276", direction)).ring(),
        play(live).ring(),
        "$direction: the live sweep is not drawn from 96°",
      )
    }
    // A live span: from 30° to 30° + 2 x 32 = 94°.
    assertSameRing(
      play(sweptDisc("30", "94")).ring(),
      play(sweptDisc("30", "30 + [SECOND] * 2")).ring(),
      "the live span is not drawn to 94°",
    )
  }

  @Test
  fun aGyroOffsetsAPartByTheWristsTilt() {
    val gyro = WatchFaceNode("g", "wff/gyro", mapOf("x" to "[ACCELEROMETER_ANGLE_X] * 5"))
    val part = rect("bar", variants = listOf(gyro))
    assertTrue(play(scene(part))[25, 225].isRed(), "a flat watch leaves the part in place")
    val tilted = play(scene(part), mapOf(WatchFaceData.accelerometer("angleX") to float(40f)))
    assertTrue(
      tilted[225, 225].isRed() && !tilted[25, 225].isRed(),
      "a 40 degree tilt moves it 200",
    )
  }

  @Test
  fun templateParametersAreExpressionsAndHostValues() {
    fun label(text: String, parameters: String? = null) =
      WatchFaceNode(
        "label",
        "wff/part-text",
        buildMap {
          put("x", "50")
          put("y", "200")
          put("width", "350")
          put("height", "60")
          put("fontSize", "40")
          put("text", text)
          parameters?.let { put("parameters", it) }
        },
      )
    fun pixels(node: WatchFaceNode) =
      play(scene(node)).let { map ->
        (0 until size step 3).flatMap { x -> (200 until 260 step 3).map { y -> map[x, y] } }
      }
    assertEquals(
      pixels(label("64")),
      pixels(label("%d", "[SECOND] * 2")),
      "an expression parameter",
    )
    assertEquals(pixels(label("21 C")), pixels(label("%d C", "[WEATHER.TEMPERATURE]")), "weather")
    assertEquals(pixels(label("72 bpm")), pixels(label("%d bpm", "[HEART_RATE]")), "heart rate")
    assertEquals(pixels(label("2.50")), pixels(label("%.2f", "5 / 2")), "a %f precision")
    assertEquals(pixels(label("Thursday")), pixels(label("%s", "[DAY_OF_WEEK_F]")), "a day name")
    assertEquals(pixels(label("Dec")), pixels(label("%s", "[MONTH_S]")), "a month name")
  }

  @Test
  fun bitmapsAreNamedHostBitmaps() {
    val image =
      WatchFaceNode(
        "img",
        "wff/part-image",
        mapOf(
          "x" to "100",
          "y" to "100",
          "width" to "250",
          "height" to "250",
          "resource" to "dial",
        ),
      )
    val notes = notesOf(scene(image))
    assertTrue(notes.isEmpty(), "a bitmap resource is played: $notes")
    // The placeholder frames the image's bounds until the host sets watchface.resource.dial.
    val drawn = play(scene(image))
    assertTrue(!drawn[225, 225].isBlack(), "the placeholder did not draw: ${drawn[225, 225]}")
    assertTrue(drawn[50, 50].isBlack(), "the placeholder overflowed")
    val photos =
      WatchFaceNode(
        "img2",
        "wff/part-image",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250"),
        mapOf(
          "variants" to
            listOf(WatchFaceNode("ph", "wff/photos", mapOf("source" to "[CONFIGURATION.album]"))),
        ),
      )
    assertTrue(notesOf(scene(photos)).isEmpty(), "photos are played")
    assertTrue(!play(scene(photos))[225, 225].isBlack(), "the photo placeholder did not draw")
  }

  @Test
  fun aDesignsOwnImagesAreDrawnInPlaceOfThePlaceholders() {
    val red =
      org.jetbrains.skia
        .Bitmap()
        .apply {
          allocN32Pixels(8, 8)
          erase(org.jetbrains.skia.Color.RED)
        }
        .asComposeImageBitmap()
    fun image(id: String, props: Map<String, String>, slots: Map<String, List<WatchFaceNode>>) =
      WatchFaceNode(
        id,
        "wff/part-image",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250") + props,
        slots,
      )
    val photo =
      image(
        "img",
        emptyMap(),
        mapOf(
          "variants" to
            listOf(WatchFaceNode("ph", "wff/photos", mapOf("source" to "[CONFIGURATION.album]"))),
        ),
      )
    val photos = play(scene(photo), images = mapOf(WatchFaceData.photos("album") to red))
    assertTrue(photos[225, 225].isRed(), "the design's photo was not drawn: ${photos[225, 225]}")
    val resource = image("img", mapOf("resource" to "dial"), emptyMap())
    val drawn = play(scene(resource), images = mapOf(WatchFaceData.resource("dial") to red))
    assertTrue(drawn[225, 225].isRed(), "the design's bitmap was not drawn: ${drawn[225, 225]}")
    assertTrue(!play(scene(resource))[225, 225].isRed(), "the placeholder is red")
  }

  /**
   * A host swaps a named bitmap while the face runs: the photo is set as encoded bytes
   * ([RcNamedValue.Image]) under its name, with no capture again, and draws in place of the
   * placeholder; a hand or glyph bitmap the same way under its resource name.
   */
  @Test
  fun aHostSetsAPhotoAndABitmapResourceByName() {
    val png =
      org.jetbrains.skia.Image.makeFromBitmap(
          org.jetbrains.skia.Bitmap().apply {
            allocN32Pixels(8, 8)
            erase(org.jetbrains.skia.Color.RED)
          },
        )
        .encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!
        .bytes
    val photo =
      WatchFaceNode(
        "img",
        "wff/part-image",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250"),
        mapOf(
          "variants" to
            listOf(WatchFaceNode("ph", "wff/photos", mapOf("source" to "[CONFIGURATION.album]"))),
        ),
      )
    assertTrue(!play(scene(photo))[225, 225].isRed(), "the photo placeholder is red")
    val photos =
      play(scene(photo), named = mapOf(WatchFaceData.photos("album") to RcNamedValue.Image(png)))
    assertTrue(photos[225, 225].isRed(), "the host's photo was not drawn: ${photos[225, 225]}")
    val resource =
      WatchFaceNode(
        "img",
        "wff/part-image",
        mapOf(
          "x" to "100",
          "y" to "100",
          "width" to "250",
          "height" to "250",
          "resource" to "dial",
        ),
      )
    val drawn =
      play(
        scene(resource),
        named = mapOf(WatchFaceData.resource("dial") to RcNamedValue.Image(png)),
      )
    assertTrue(drawn[225, 225].isRed(), "the host's bitmap was not drawn: ${drawn[225, 225]}")
  }

  @Test
  fun aHandBitmapIsANamedBitmapWithABarUntilSet() {
    val hand =
      WatchFaceNode(
        "h",
        "wff/clock-hand",
        mapOf(
          "type" to "hour",
          "x" to "215",
          "y" to "75",
          "width" to "20",
          "height" to "150",
          "pivotX" to "0.5",
          "pivotY" to "1",
          "resource" to "hour_hand",
          "tintColor" to "#ffff0000",
        ),
      )
    val clock = WatchFaceNode("clock", "wff/analog-clock", slots = mapOf("hands" to listOf(hand)))
    assertTrue(notesOf(scene(clock)).isEmpty(), "a hand bitmap is played")
    // The hour hand at 10:08 points to about 304 degrees: up and to the left of the centre.
    val image = play(scene(clock))
    assertTrue(
      image[160, 185].isRed(),
      "the tinted hand bar is not at ten past ten: ${image[160, 185]}",
    )
  }

  @Test
  fun aTintedHalfTransparentImageFadesOnce() {
    val hand =
      WatchFaceNode(
        "h",
        "wff/clock-hand",
        mapOf(
          "type" to "hour",
          "x" to "215",
          "y" to "75",
          "width" to "20",
          "height" to "150",
          "pivotX" to "0.5",
          "pivotY" to "1",
          "resource" to "hour_hand",
          "tintColor" to "#ffff0000",
          "alpha" to "128",
        ),
      )
    val clock = WatchFaceNode("clock", "wff/analog-clock", slots = mapOf("hands" to listOf(hand)))
    // An opaque red tint at alpha 128 over black reads about half red, not a quarter.
    val red = play(scene(clock))[160, 185].red
    assertTrue(red in 0.4f..0.6f, "the hand should be about 50% red, not faded twice: $red")
  }

  @Test
  fun bitmapFontTextDrawsItsGlyphs() {
    fun glyph(name: String) =
      WatchFaceNode(
        "g$name",
        "wff/bitmap-character",
        mapOf("name" to name, "resource" to "digit_$name", "width" to "40", "height" to "60"),
      )
    val font =
      WatchFaceNode(
        "fonts",
        "wff/bitmap-fonts",
        slots =
          mapOf(
            "content" to
              listOf(
                WatchFaceNode(
                  "font",
                  "wff/bitmap-font",
                  mapOf("name" to "digits"),
                  mapOf("content" to (0..9).map { glyph("$it") }),
                ),
              ),
          ),
      )
    val text =
      WatchFaceNode(
        "t",
        "wff/part-text",
        mapOf(
          "x" to "0",
          "y" to "150",
          "width" to "450",
          "height" to "150",
          "text" to "%02d",
          "parameters" to "[MINUTE]",
          "bitmapFont" to "digits",
        ),
      )
    val face = scene(text, face = listOf(font))
    assertTrue(notesOf(face).isEmpty(), "a bitmap font is played: ${notesOf(face)}")
    val image = play(face)
    // "08": two 40 px glyph placeholders centred on the face.
    assertTrue(!image[205, 225].isBlack(), "the first glyph did not draw: ${image[205, 225]}")
    assertTrue(!image[245, 225].isBlack(), "the second glyph did not draw: ${image[245, 225]}")
    assertTrue(image[150, 225].isBlack(), "the glyphs are not centred")
  }

  private fun animation(vararg props: Pair<String, String>) =
    WatchFaceNode("anim", "wff/animation", mapOf("duration" to "1") + props)

  /** The bar moved to x 300 by a transform that plays [animation]. */
  private fun movedBar(animation: WatchFaceNode) =
    scene(
      rect(
        "bar",
        variants =
          listOf(
            WatchFaceNode(
              "t",
              "wff/transform",
              mapOf("target" to "x", "value" to "300"),
              mapOf("content" to listOf(animation)),
            ),
          ),
      ),
    )

  /** Where the 50 px bar's left edge is along y 225, to the nearest 10 px. */
  private fun PixelMap.barX(): Int? = (0..440 step 10).firstOrNull { this[it + 5, 225].isRed() }

  @Test
  fun aRepeatingAnimationPlaysAgainFromTheStart() {
    val repeating = movedBar(animation("repeat" to "-1"))
    assertTrue(notesOf(repeating).none { it.nodeId == "anim" }, "${notesOf(repeating)}")
    // Half way through the second play: back at x 150, not settled at 300.
    assertEquals(150, play(repeating, animationSeconds = 1.5f).barX())
    // Twice more after the first, then it settles at the end.
    val twice = movedBar(animation("repeat" to "2"))
    assertEquals(150, play(twice, animationSeconds = 2.5f).barX())
    assertEquals(300, play(twice, animationSeconds = 3.5f).barX())
  }

  @Test
  fun anAnimationAdvancesInFramesAtItsFps() {
    val stepped = movedBar(animation("fps" to "2"))
    assertTrue(notesOf(stepped).none { it.nodeId == "anim" }, "${notesOf(stepped)}")
    // At two frames a second, 0.75 s in still shows the frame at 0.5 s.
    assertEquals(150, play(stepped, animationSeconds = 0.75f).barX())
    assertEquals(0, play(stepped, animationSeconds = 0.4f).barX())
    assertEquals(300, play(stepped, animationSeconds = 1.2f).barX())
  }

  /** A stick from the centre to twelve o'clock, turned from 10° to 350° by [animation]. */
  private fun turnedStick(animation: WatchFaceNode) =
    scene(
      WatchFaceNode(
        "stick",
        "wff/part-draw",
        mapOf(
          "x" to "200",
          "y" to "25",
          "width" to "50",
          "height" to "200",
          "pivotY" to "1",
          "angle" to "10",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
        mapOf(
          "variants" to
            listOf(
              WatchFaceNode(
                "t",
                "wff/transform",
                mapOf("target" to "angle", "value" to "350"),
                mapOf("content" to listOf(animation)),
              ),
            ),
        ),
      ),
    )

  @Test
  fun anAngleTurnsTheWayItsAnimationSays() {
    val back = turnedStick(animation("angleDirection" to "COUNTER_CLOCKWISE"))
    assertTrue(notesOf(back).none { it.nodeId == "anim" }, "${notesOf(back)}")
    // Counter-clockwise from 10° to 350° is 20° back through twelve: half way it points up.
    val half = play(back, animationSeconds = 0.5f)
    assertTrue(half[225, 40].isRed(), "the stick did not turn back through twelve")
    assertTrue(!half[225, 410].isRed(), "the stick went round by six")
    // Clockwise it goes the long way, 340° forward: half way it points down.
    val round =
      play(turnedStick(animation("angleDirection" to "CLOCKWISE")), animationSeconds = 0.5f)
    assertTrue(round[225, 410].isRed(), "the stick did not go round by six")
    assertTrue(!round[225, 40].isRed(), "the stick went back through twelve")
  }

  /**
   * Once a counter-clockwise play from 10° to 350° ends, the angle rests at -10°, where it turned
   * to, as the reference renderer settles it, not at 350°: a transform after it starts from there.
   */
  @Test
  fun aTurnedAngleSettlesWhereItTurnedTo() {
    val back = turnedStick(animation("angleDirection" to "COUNTER_CLOCKWISE"))
    val stick = back.slots.getValue("content").single()
    val then =
      WatchFaceNode(
        "t2",
        "wff/transform",
        mapOf("target" to "angle", "value" to "180"),
        mapOf(
          "content" to
            listOf(WatchFaceNode("anim2", "wff/animation", mapOf("duration" to "2", "fps" to "2"))),
        ),
      )
    val chained =
      scene(stick.copy(slots = mapOf("variants" to stick.slots.getValue("variants") + then)))
    // One second in, the first play has ended and the second is half way from -10° to 180°: 85°,
    // just above three o'clock. From 350° it would be half way to 265°, by nine.
    val image = play(chained, animationSeconds = 1f)
    assertTrue(image[380, 215].isRed(), "the second turn did not start from -10°")
    assertTrue(!image[70, 240].isRed(), "the second turn started from 350°")
  }

  @Test
  fun anAnimationOfALiveValueNotesWhatOnlyItsFirstPlayHas() {
    val animation = animation("fps" to "2")
    val notes =
      notesOf(
        scene(
          rect(
            "bar",
            variants =
              listOf(
                WatchFaceNode(
                  "t",
                  "wff/transform",
                  mapOf("target" to "x", "value" to "[SECOND] * 5"),
                  mapOf("content" to listOf(animation)),
                ),
              ),
          ),
        ),
      )
    assertTrue(notes.any { it.nodeId == "anim" && "fps" in it.message }, "$notes")
  }

  @Test
  fun whatCannotBePlayedIsNoted() {
    val notes =
      notesOf(
        scene(
          rect("a", variants = listOf(transform("x", "[UTC_TIMESTAMP] % 450"))),
          rect("b", mapOf("y" to "numberFormat([SECOND], 2)")),
        ),
      )
    assertTrue(notes.any { it.nodeId == "t-x" && "UTC_TIMESTAMP" in it.message }, "$notes")
    assertTrue(notes.any { it.nodeId == "b" && "numberformat" in it.message }, "$notes")
  }

  private fun PixelMap.reds(xs: IntRange, ys: IntRange): Int = xs.sumOf { x ->
    ys.count { y -> this[x, y].isRed() }
  }

  private fun slotText(text: String) =
    mapOf("watchface.complication.1.text" to RcNamedValue.Text(text))

  @Test
  fun aCircularPartTextInAComplicationShowsTheSlotTextAlongItsArc() {
    val text =
      WatchFaceNode(
        "rim",
        "wff/part-text",
        mapOf(
          "x" to "0",
          "y" to "0",
          "width" to "450",
          "height" to "450",
          "text" to "%s",
          "parameters" to "[COMPLICATION.TEXT]",
          "fontSize" to "40",
          "color" to "#ffff0000",
          "align" to "CENTER",
          "circleStartAngle" to "60",
          "circleEndAngle" to "120",
        ),
      )
    val body =
      WatchFaceNode(
        "short",
        "wff/complication",
        mapOf("type" to "SHORT_TEXT"),
        mapOf("content" to listOf(text)),
      )
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf(
          "slotId" to "1",
          "supportedTypes" to "SHORT_TEXT",
          "x" to "0",
          "y" to "0",
          "width" to "450",
          "height" to "450",
          "boundsType" to "RECTANGLE",
        ),
        mapOf("variants" to listOf(body)),
      )
    val image = play(scene(slot), slotText("MON 61"))
    // Centred on three o'clock, just inside the rim: glyphs from radius ~195 to 225.
    val rim = image.reds(410..449, 150..300)
    assertTrue(rim > 80, "no slot text along the arc at three o'clock: $rim red pixels")
    // Not in the box: nothing in the middle of the face, nothing at twelve.
    assertEquals(0, image.reds(120..330, 190..260), "the text was drawn in its box")
    assertEquals(0, image.reds(150..300, 0..40), "the text reached twelve o'clock")
    // It is the slot's own text: a longer one spans more of the arc.
    val longer = play(scene(slot), slotText("MONDAY 61 SUNNY")).reds(380..449, 60..390)
    assertTrue(longer > play(scene(slot), slotText("M")).reds(380..449, 60..390), "not live")
  }

  /**
   * A complication's monochromatic image is tinted by its part's `tintColor`, as WFF tints it: a
   * white icon the provider sends draws in the face's accent.
   */
  @Test
  fun aSlotsMonochromaticImageTakesItsTint() {
    val white =
      org.jetbrains.skia.Image.makeFromBitmap(
          org.jetbrains.skia.Bitmap().apply {
            allocN32Pixels(8, 8)
            erase(org.jetbrains.skia.Color.WHITE)
          },
        )
        .encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!
        .bytes
    val icon =
      WatchFaceNode(
        "icon",
        "wff/part-image",
        mapOf(
          "x" to "175",
          "y" to "175",
          "width" to "100",
          "height" to "100",
          "resource" to "[COMPLICATION.MONOCHROMATIC_IMAGE]",
          "tintColor" to "#ffff0000",
        ),
      )
    val body =
      WatchFaceNode(
        "short",
        "wff/complication",
        mapOf("type" to "SHORT_TEXT"),
        mapOf("content" to listOf(icon)),
      )
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf(
          "slotId" to "1",
          "supportedTypes" to "SHORT_TEXT",
          "x" to "0",
          "y" to "0",
          "width" to "450",
          "height" to "450",
          "boundsType" to "RECTANGLE",
        ),
        mapOf("variants" to listOf(body)),
      )
    val named =
      mapOf(
        WatchFaceComplicationData.name(1, WatchFaceComplicationData.MONOCHROMATIC_IMAGE) to
          RcNamedValue.Image(white),
      )
    val image = play(scene(slot), named)
    assertTrue(image[225, 225].isRed(), "the slot's icon was not tinted: ${image[225, 225]}")
  }

  @Test
  fun aCounterClockwiseCircularTextReadsAlongTheBottomInsideTheRim() {
    val text =
      WatchFaceNode(
        "rim",
        "wff/part-text",
        mapOf(
          "text" to "BOTTOM",
          "fontSize" to "40",
          "color" to "#ffff0000",
          "align" to "START",
          "circleStartAngle" to "210",
          "circleEndAngle" to "150",
          "circleDirection" to "COUNTER_CLOCKWISE",
        ),
      )
    val image = play(scene(text))
    // From seven o'clock towards five, along the bottom of the face, inside it.
    assertTrue(image.reds(100..224, 380..449) > 80, "no text from seven o'clock")
    assertEquals(0, image.reds(0..449, 0..300), "the text left the bottom of the face")
  }

  @Test
  fun centredCircularTextAcrossTwelveSitsAtTwelve() {
    // Clockwise from 300 to 60 crosses twelve: its middle is 0, not the 180 an average gives.
    val text =
      WatchFaceNode(
        "rim",
        "wff/part-text",
        mapOf(
          "text" to "TOP",
          "fontSize" to "40",
          "color" to "#ffff0000",
          "align" to "CENTER",
          "circleStartAngle" to "300",
          "circleEndAngle" to "60",
        ),
      )
    val image = play(scene(text))
    assertTrue(image.reds(150..300, 0..80) > 80, "the text is not at twelve o'clock")
    assertEquals(0, image.reds(0..449, 300..449), "the text went to six o'clock")
  }

  private fun curved(vararg more: Pair<String, String>) =
    WatchFaceNode(
      "curve",
      "rc/curved-text",
      mapOf(
        "text" to "FIXED",
        "radius" to "150",
        "angle" to "90",
        "fontSize" to "40",
        "color" to "#ffff0000",
      ) + more,
    )

  @Test
  fun curvedTextWithASourceShowsTheHostSetText() {
    val image = play(scene(curved("source" to "complication.1.text")), slotText("WWWW"))
    // Centred on three o'clock at radius 150: about x 375.
    val shown = image.reds(340..410, 150..300)
    assertTrue(shown > 80, "the host's text is not along the circle: $shown red pixels")
    assertTrue(
      play(scene(curved("source" to "complication.1.text")), slotText("WWWWWWWW"))
        .reds(300..420, 60..390) > shown,
      "the curved text does not follow the host's text",
    )
  }

  @Test
  fun curvedTextWithoutASourceDrawsItsFixedTextAsBefore() {
    val fixed = play(scene(curved()))
    assertTrue(fixed.reds(340..410, 150..300) > 40, "the fixed text is not drawn")
    val blank = play(scene(curved("source" to "")))
    for (x in 0 until size step 3) for (y in 0 until size step 3) {
      assertEquals(fixed[x, y], blank[x, y], "an empty source changed the fixed text at $x,$y")
    }
  }

  @Test
  fun amPmSourcesAreTextsAndNoNoteIsMade() {
    fun text(params: String) =
      WatchFaceNode(
        "clock",
        "wff/part-text",
        mapOf("text" to "%s", "parameters" to params, "fontSize" to "40", "color" to "#ffff0000"),
      )
    for (source in listOf("[AMPM_STRING]", "[AMPM_STRING_ENG]", "[AMPM_STRING_SHORT]")) {
      val root = scene(text(source))
      assertEquals(emptyList(), notesOf(root), source)
      assertTrue(play(root).reds(150..300, 190..260) > 20, "$source drew nothing")
    }
    // At 10:08 it is morning: "AM" and "A" differ in width.
    assertTrue(
      play(scene(text("[AMPM_STRING]"))).reds(0..449, 0..449) >
        play(scene(text("[AMPM_STRING_SHORT]"))).reds(0..449, 0..449),
    )
  }

  @Test
  fun anRcTextComponentWithoutAFamilyDrawsAsBefore() {
    fun value(vararg more: Pair<String, String>) =
      WatchFaceNode(
        "v",
        "rc/value-text",
        mapOf("value" to "steps", "fontSize" to "40", "color" to "#ffff0000") + more,
      )
    val before = play(scene(value()))
    val empty = play(scene(value("family" to "")))
    for (x in 0 until size step 3) for (y in 0 until size step 3) {
      assertEquals(before[x, y], empty[x, y], "an empty family changed the text at $x,$y")
    }
    assertEquals(emptyList(), notesOf(scene(value("family" to "google_sans_flex_500"))))
  }

  @Test
  fun liveCurvedTextIsCentredInTheTypefaceItIsDrawnIn() {
    // Live curved text in a named family is centred on its anchor at three o'clock. The text is
    // measured in that family (measuredTextWidth); this test player measures every family in its
    // default face, so the check guards the centring rather than the family's own advances.
    val text =
      WatchFaceNode(
        "c",
        "rc/curved-text",
        mapOf(
          "source" to "words",
          "angle" to "90",
          "radius" to "170",
          "fontSize" to "30",
          "color" to "#ffff0000",
          "family" to "google_sans_flex_500",
        ),
      )
    // No typeface is loaded for the family here, so the player draws and measures it in its
    // default.
    val image = play(scene(text))
    // The angles (WFF degrees, 0 at twelve) of every red pixel round the centre.
    val angles = mutableListOf<Double>()
    for (x in 0 until size) for (y in 0 until size) {
      if (image[x, y].isRed()) {
        angles += Math.toDegrees(kotlin.math.atan2((x - 225).toDouble(), (225 - y).toDouble()))
      }
    }
    assertTrue(angles.size > 50, "the curved text drew nothing")
    val middle = (angles.min() + angles.max()) / 2
    assertTrue(kotlin.math.abs(middle - 90) < 2.5, "the text is centred on $middle, not 90")
  }

  private fun disc(color: String, variants: List<WatchFaceNode> = emptyList()) =
    WatchFaceNode(
      "disc",
      "rc/sector",
      mapOf(
        "innerRadius" to "0",
        "outerRadius" to "200",
        "startAngle" to "0",
        "sweepAngle" to "360",
        "color" to color,
      ),
      mapOf("variants" to variants),
    )

  @Test
  fun anRcComponentInAHalfTransparentGroupIsHalfTransparent() {
    val group =
      WatchFaceNode(
        "half",
        "wff/group",
        mapOf("x" to "0", "y" to "0", "width" to "450", "height" to "450", "alpha" to "128"),
        mapOf("content" to listOf(disc("#ffff0000"))),
      )
    assertTrue(notesOf(scene(group)).isEmpty(), "the group's alpha is played")
    val faded = play(scene(group))[225, 100]
    assertTrue(
      faded.red in 0.35f..0.65f && faded.green < 0.1f,
      "the group's alpha 128 was not applied to the rc/ sector: $faded",
    )
    assertTrue(play(scene(disc("#ffff0000")))[225, 100].isRed(), "alone it is opaque")
  }

  @Test
  fun anRcComponentsColourTakesItsAmbientVariant() {
    val sector = disc("#ffff0000", variants = listOf(ambient("color", "#ff0000ff")))
    assertTrue(notesOf(scene(sector)).isEmpty(), "the ambient colour is played")
    assertTrue(play(scene(sector))[225, 100].isRed(), "interactive is red")
    val ambientMode = play(scene(sector), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))
    assertTrue(
      ambientMode[225, 100].isBlue(),
      "the rc/ sector did not switch colour in ambient: ${ambientMode[225, 100]}",
    )
    // A configuration's colour blends too, and a variant of anything but a colour is noted.
    val themed = disc("[CONFIGURATION.theme.1]", variants = listOf(ambient("color", "#ff00ff00")))
    val night =
      play(scene(themed, face = listOf(themes)), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))
    assertTrue(night[225, 100].isGreen(), "a configuration colour's ambient: ${night[225, 100]}")
    assertTrue(play(scene(themed, face = listOf(themes)))[225, 100].isBlue(), "its colour 1")
    val sized = disc("#ffff0000", variants = listOf(ambient("outerRadius", "100")))
    assertTrue(notesOf(scene(sized)).any { "outerRadius" in it.message }, "not noted")
  }

  @Test
  fun tappingAPhotoShowsTheDesignsNextPhoto() {
    fun solid(color: Int) =
      org.jetbrains.skia
        .Bitmap()
        .apply {
          allocN32Pixels(8, 8)
          erase(color)
        }
        .asComposeImageBitmap()
    val photo =
      WatchFaceNode(
        "img",
        "wff/part-image",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250"),
        mapOf(
          "variants" to
            listOf(
              WatchFaceNode(
                "ph",
                "wff/photos",
                mapOf("source" to "[CONFIGURATION.album]", "change" to "TAP"),
              ),
            ),
        ),
      )
    val album =
      mapOf(
        WatchFaceData.photo("album", 0) to solid(org.jetbrains.skia.Color.RED),
        WatchFaceData.photo("album", 1) to solid(org.jetbrains.skia.Color.GREEN),
      )
    val notes = mutableListOf<WatchFaceTreeNote>()
    val bytes = runBlocking {
      captureRemoteWatchFace(scene(photo), size, images = album) { notes += it }
    }
    assertTrue(notes.isEmpty(), "a tap over two design photos is played: $notes")
    val shots = mutableListOf<PixelMap>()
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent {
        CompositionLocalProvider(LocalRcTimeSource provides clock) {
          RcComposePlayer(bytes, Modifier.fillMaxSize())
        }
      }
      waitForIdle()
      repeat(3) {
        shots += onRoot().captureToImage().toPixelMap()
        onRoot().performTouchInput { click(Offset(225f, 225f)) }
        waitForIdle()
      }
    }
    assertTrue(shots[0][225, 225].isRed(), "the first photo first: ${shots[0][225, 225]}")
    assertTrue(shots[1][225, 225].isGreen(), "a tap shows the second: ${shots[1][225, 225]}")
    assertTrue(shots[2][225, 225].isRed(), "another goes round to the first: ${shots[2][225, 225]}")
    // One design photo is the named bitmap's contents; the tap stays the host's, and noted.
    val one = mapOf(WatchFaceData.photo("album", 0) to solid(org.jetbrains.skia.Color.RED))
    assertTrue(play(scene(photo), images = one)[225, 225].isRed(), "the single photo is drawn")
    assertTrue(notesOf(scene(photo)).any { "TAP" in it.message }, "one photo's TAP is noted")
  }

  @Test
  fun aShadedRcColourFollowsItsAmbientVariant() {
    // A diamond index paints one half in its colour and the other in a shade of it.
    val indices =
      WatchFaceNode(
        "indices",
        "rc/hour-indices",
        mapOf(
          "style" to "diamond",
          "length" to "60",
          "indexWidth" to "30",
          "color" to "#ffff0000",
        ),
        mapOf("variants" to listOf(ambient("color", "#ff000000"))),
      )
    fun reds(map: PixelMap) =
      (0 until size step 3)
        .flatMap { x -> (0 until size step 3).map { y -> map[x, y] } }
        .count { it.red > 0.3f && it.green < 0.15f && it.blue < 0.15f }
    val interactive = reds(play(scene(indices)))
    assertTrue(interactive > 100, "interactive diamonds are red and shaded red: $interactive")
    val ambientMode = reds(play(scene(indices), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f))))
    assertEquals(0, ambientMode, "a shaded half stayed red in ambient")
  }

  @Test
  fun aPhotoAtALivePositionIsTappedWhereItIsDrawn() {
    fun solid(color: Int) =
      org.jetbrains.skia
        .Bitmap()
        .apply {
          allocN32Pixels(8, 8)
          erase(color)
        }
        .asComposeImageBitmap()
    // At the frozen 10:08:32 its x is 160: drawn over 160..260, nowhere near the face's left edge.
    val photo =
      WatchFaceNode(
        "img",
        "wff/part-image",
        mapOf("x" to "[SECOND] * 5", "y" to "300", "width" to "100", "height" to "100"),
        mapOf(
          "variants" to
            listOf(
              WatchFaceNode(
                "ph",
                "wff/photos",
                mapOf("source" to "[CONFIGURATION.album]", "change" to "TAP"),
              ),
            ),
        ),
      )
    val album =
      mapOf(
        WatchFaceData.photo("album", 0) to solid(org.jetbrains.skia.Color.RED),
        WatchFaceData.photo("album", 1) to solid(org.jetbrains.skia.Color.GREEN),
      )
    val bytes = runBlocking { captureRemoteWatchFace(scene(photo), size, images = album) }
    lateinit var before: PixelMap
    lateinit var after: PixelMap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      setContent {
        CompositionLocalProvider(LocalRcTimeSource provides clock) {
          RcComposePlayer(bytes, Modifier.fillMaxSize())
        }
      }
      waitForIdle()
      before = onRoot().captureToImage().toPixelMap()
      onRoot().performTouchInput { click(Offset(240f, 350f)) }
      waitForIdle()
      after = onRoot().captureToImage().toPixelMap()
    }
    assertTrue(before[240, 350].isRed(), "the first photo at x 160: ${before[240, 350]}")
    assertTrue(after[240, 350].isGreen(), "a tap where it is drawn missed: ${after[240, 350]}")
  }

  @Test
  fun aNoneRcColourShowsItsAmbientColourInAmbient() {
    val polygon =
      WatchFaceNode(
        "poly",
        "rc/polygon",
        mapOf("radius" to "150", "sides" to "6", "color" to "none"),
        mapOf("variants" to listOf(ambient("color", "#ffff0000"))),
      )
    val interactive = play(scene(polygon))[225, 225]
    assertTrue(!interactive.isRed(), "a `none` colour fills nothing interactive: $interactive")
    val night = play(scene(polygon), mapOf(WatchFaceAmbient.NAMED_VALUE to float(1f)))[225, 225]
    assertTrue(night.isRed(), "the ambient colour of a `none` colour did not fill: $night")
  }
}
