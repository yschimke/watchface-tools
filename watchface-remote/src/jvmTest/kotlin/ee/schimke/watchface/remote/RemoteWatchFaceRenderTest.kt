package ee.schimke.watchface.remote

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Captures faces to `.rc` and plays them with rc-players' CMP player: the WFF templates straight
 * from their UI Builder design JSON (no WFF XML anywhere), and a face only Remote Compose can draw.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class RemoteWatchFaceRenderTest {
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

  private fun ImageBitmap.distinctColours(): Int {
    val map = toPixelMap()
    return (0 until height step 3)
      .flatMap { y -> (0 until width step 3).map { x -> map[x, y] } }
      .distinct()
      .size
  }

  private fun ImageBitmap.at(x: Int, y: Int) = toPixelMap()[x, y]

  private fun save(name: String, image: ImageBitmap) {
    val dir = System.getProperty("watchface.remote.renders") ?: return
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
    File(dir).apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
  }

  private fun template(
    name: String,
    dir: File = catalogDir,
  ): Pair<ByteArray, List<WatchFaceTreeNote>> {
    val notes = mutableListOf<WatchFaceTreeNote>()
    val tree = designTree(dir.resolve("ui-builder/designs/$name.json"))
    val bytes = runBlocking { captureRemoteWatchFace(tree, size) { notes += it } }
    return bytes to notes
  }

  @Test
  fun theAnalogTemplatePlaysWithoutWffXml() {
    val (bytes, notes) = template("analog-watch-face")
    val image = play(bytes)
    save("analog-watch-face", image)
    assertTrue(image.distinctColours() > 8, "the analog face drew almost nothing")
    // The cap at the centre is white; the corner is outside the circular clip.
    assertTrue(image.at(225, 225).red > 0.9f, "no hand cap at the centre: ${image.at(225, 225)}")
    assertTrue(image.at(2, 2).alpha < 0.1f || image.at(2, 2).red < 0.05f, "the face is not clipped")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun theDigitalTemplatePlaysWithoutWffXml() {
    val (bytes, notes) = template("digital-watch-face")
    val image = play(bytes)
    save("digital-watch-face", image)
    assertTrue(image.distinctColours() > 8, "the digital face drew almost nothing")
    // The blue ring at the top of the bezel.
    val ring = image.at(225, 18)
    assertTrue(ring.blue > 0.8f && ring.red < 0.5f, "no ring: $ring")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun theRemoteTemplateMixesWffAndRemoteOnlyComponents() {
    val (bytes, notes) = template("remote-watch-face", remoteCatalogDir)
    val image = play(bytes)
    save("remote-watch-face-template", image)
    assertTrue(image.distinctColours() > 12, "the remote template drew almost nothing")
    assertTrue(notes.none { it.message.contains("unknown") }, "$notes")
  }

  @Test
  fun aRemoteOnlyFacePlays() {
    val bytes = runBlocking {
      captureRemoteWatchFace(size) {
        RemoteWatchFace(backgroundColor = 0xFF101418) {
          RemoteTickRing()
          RemoteDayProgressRing(radius = 170f)
          RemoteProgressRing(
            ee.schimke.composeai.rccreation.compose.state.RemoteFloat.createNamedRemoteFloat(
              "steps.fraction",
              0.62f,
            ),
            radius = 150f,
            color = 0xFF9CCC65,
          )
          RemoteCurvedText("REMOTE COMPOSE", radius = 196f, fontSize = 20f, color = 0xFFB0BEC5)
          WatchFaceTimeText("HH:mm", 0f, 175f, 450f, 100f, fontSize = 88f)
          RemoteWorldClock("UTC", 0f, 125f, 270f, 200f, 40f, fontSize = 26f, color = 0xFF80DEEA)
          WatchFaceClockHand(WatchFaceHand.HOUR, 219f, 115f, 12f, 120f, pivotY = 110f / 120f)
          WatchFaceClockHand(
            WatchFaceHand.MINUTE,
            221f,
            60f,
            8f,
            175f,
            color = 0xFFE3F2FD,
            pivotY = 165f / 175f,
          )
          RemoteSecondsTrail()
        }
      }
    }
    val image = play(bytes)
    save("remote-only-watch-face", image)
    assertTrue(image.distinctColours() > 12, "the remote-only face drew almost nothing")
    // The step ring's track and fill sit at radius 150 to the right of the centre.
    val step = image.at(225 + 150, 225)
    assertTrue(step.green > step.red, "no step progress ring at 3 o'clock: $step")
  }

  private fun scene(vararg content: WatchFaceNode) =
    WatchFaceNode(
      "scene",
      "wff/scene",
      mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
      mapOf("content" to content.toList()),
    )

  private fun playTree(root: WatchFaceNode): ImageBitmap =
    play(runBlocking { captureRemoteWatchFace(root, size) })

  private fun ImageBitmap.isRed(x: Int, y: Int) = at(x, y).let { it.red > 0.8f && it.green < 0.2f }

  @Test
  fun aPartTurnsAroundItsOwnPivot() {
    // A 100 x 20 bar at (300, 200) turned 90 degrees on its own centre (350, 210) stands upright.
    val part =
      WatchFaceNode(
        "bar",
        "wff/part-draw",
        mapOf(
          "x" to "300",
          "y" to "200",
          "width" to "100",
          "height" to "20",
          "angle" to "90",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
      )
    val image = playTree(scene(part))
    assertTrue(image.isRed(350, 170), "the bar is not upright at its own centre")
    assertTrue(!image.isRed(310, 210), "the bar still lies flat")
  }

  @Test
  fun aPartWithoutASizeFillsItsEnclosingBox() {
    val part =
      WatchFaceNode(
        "fill",
        "wff/part-draw",
        mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
      )
    val group =
      WatchFaceNode(
        "group",
        "wff/group",
        mapOf("x" to "100", "y" to "100", "width" to "200", "height" to "200"),
        mapOf("content" to listOf(part)),
      )
    val image = playTree(scene(group))
    assertTrue(image.isRed(200, 200), "the sizeless part drew nothing")
    assertTrue(!image.isRed(350, 350), "the sizeless part overflowed its group")
  }

  @Test
  fun aCounterClockwiseArcSweepsTheOtherWay() {
    // 0 to 90 counter-clockwise is the long way round, through nine o'clock and not three.
    val arc =
      WatchFaceNode(
        "arc",
        "wff/part-draw",
        mapOf(
          "x" to "25",
          "y" to "25",
          "width" to "400",
          "height" to "400",
          "shape" to "arc",
          "startAngle" to "0",
          "endAngle" to "90",
          "direction" to "COUNTER_CLOCKWISE",
          "strokeColor" to "#ffff0000",
          "strokeWidth" to "20",
        ),
      )
    val image = playTree(scene(arc))
    assertTrue(image.isRed(35, 225), "the arc does not pass nine o'clock")
    // It ends at three o'clock; half past one, between twelve and three, is the gap it leaves.
    assertTrue(!image.isRed(359, 91), "the arc took the short way, through half past one")
  }

  @Test
  fun aTransparentPartDrawsNothing() {
    val part =
      WatchFaceNode(
        "hidden",
        "wff/part-draw",
        mapOf(
          "x" to "100",
          "y" to "100",
          "width" to "250",
          "height" to "250",
          "alpha" to "0",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
      )
    assertTrue(!playTree(scene(part)).isRed(225, 225), "an alpha 0 part was drawn")
  }

  @Test
  fun anInlineArcKeepsItsOwnBox() {
    // A 100 x 100 arc centred at (50, 50) of a part at (300, 300): its ring stays near (350, 300),
    // not on the part's 450 box.
    val arc =
      WatchFaceNode(
        "arc",
        "wff/part-draw",
        mapOf(
          "x" to "300",
          "y" to "300",
          "width" to "450",
          "height" to "450",
          "shape" to "arc",
          "centerX" to "50",
          "centerY" to "50",
          "shapeWidth" to "100",
          "shapeHeight" to "100",
          "strokeColor" to "#ffff0000",
          "strokeWidth" to "10",
        ),
      )
    val image = playTree(scene(arc))
    assertTrue(image.isRed(350, 305), "the arc is not in its own box")
  }

  @Test
  fun ambientOnlyContentIsHiddenInInteractiveMode() {
    // alpha 0 with an AMBIENT variant raising it: WFF's ambient-only text. Played interactive.
    val variant =
      WatchFaceNode(
        "v",
        "wff/variant",
        mapOf("mode" to "AMBIENT", "target" to "alpha", "value" to "255"),
      )
    val part =
      WatchFaceNode(
        "ambient-only",
        "wff/part-draw",
        mapOf(
          "x" to "100",
          "y" to "100",
          "width" to "250",
          "height" to "250",
          "alpha" to "0",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
        mapOf("content" to listOf(variant)),
      )
    assertTrue(!playTree(scene(part)).isRed(225, 225), "ambient-only content shows interactive")
  }

  @Test
  fun aConfigurationWhoseDefaultHasNoBranchDrawsNothing() {
    val shown =
      WatchFaceNode(
        "red",
        "wff/part-draw",
        mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
      )
    val option =
      WatchFaceNode(
        "true",
        "wff/scene-boolean-option",
        mapOf("id" to "TRUE"),
        mapOf("content" to listOf(shown)),
      )
    val config =
      WatchFaceNode(
        "cfg",
        "wff/scene-boolean-configuration",
        mapOf("id" to "showRed"),
        mapOf("options" to listOf(option)),
      )
    val setting =
      WatchFaceNode(
        "setting",
        "wff/boolean-configuration",
        mapOf("id" to "showRed", "defaultValue" to "FALSE"),
      )
    val root =
      WatchFaceNode(
        "scene",
        "wff/scene",
        mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
        mapOf("content" to listOf(config), "configurations" to listOf(setting)),
      )
    assertTrue(!playTree(root).isRed(225, 225), "the TRUE branch drew though the default is FALSE")
  }

  @Test
  fun anOmittedDefaultIsResolvedFromItsDeclaration() {
    fun fill(id: String, color: String) =
      WatchFaceNode(id, "wff/part-draw", mapOf("shape" to "rectangle", "fillColor" to color))
    fun branch(component: String, id: String, color: String) =
      WatchFaceNode(
        "b-$id",
        component,
        mapOf("id" to id),
        mapOf("content" to listOf(fill(id, color))),
      )
    fun root(content: WatchFaceNode, setting: WatchFaceNode) =
      WatchFaceNode(
        "scene",
        "wff/scene",
        mapOf("width" to "450", "height" to "450", "clipShape" to "NONE"),
        mapOf("content" to listOf(content), "configurations" to listOf(setting)),
      )
    // A boolean without a default is TRUE: a FALSE-only branch draws nothing.
    val onlyFalse =
      WatchFaceNode(
        "cfg",
        "wff/scene-boolean-configuration",
        mapOf("id" to "flag"),
        mapOf("options" to listOf(branch("wff/scene-boolean-option", "FALSE", "#ffff0000"))),
      )
    val flag = WatchFaceNode("flag", "wff/boolean-configuration", mapOf("id" to "flag"))
    assertTrue(!playTree(root(onlyFalse, flag)).isRed(225, 225), "the FALSE branch was drawn")
    // A list without a default takes its first declared option, whatever the branches' order.
    val list =
      WatchFaceNode(
        "list",
        "wff/list-configuration",
        mapOf("id" to "style"),
        mapOf(
          "options" to
            listOf(
              WatchFaceNode("o1", "wff/list-option", mapOf("id" to "plain")),
              WatchFaceNode("o2", "wff/list-option", mapOf("id" to "loud")),
            ),
        ),
      )
    val reordered =
      WatchFaceNode(
        "cfg",
        "wff/scene-list-configuration",
        mapOf("id" to "style"),
        mapOf(
          "options" to
            listOf(
              branch("wff/scene-list-option", "loud", "#ffff0000"),
              branch("wff/scene-list-option", "plain", "#ff00ff00"),
            ),
        ),
      )
    val pixel = playTree(root(reordered, list)).at(225, 225)
    assertTrue(pixel.green > 0.8f && pixel.red < 0.2f, "not the first declared option: $pixel")
  }

  @Test
  fun aDigitalClockWithoutASizeCentresItsTextInItsGroup() {
    // A 200 x 100 group at (0, 0): the clock's text centres at (100, 50), not the face's centre.
    val text =
      WatchFaceNode(
        "t",
        "wff/time-text",
        mapOf("format" to "HH", "fontSize" to "60", "color" to "#ffff0000"),
      )
    val clock = WatchFaceNode("clock", "wff/digital-clock", slots = mapOf("texts" to listOf(text)))
    val group =
      WatchFaceNode(
        "g",
        "wff/group",
        mapOf("x" to "0", "y" to "0", "width" to "200", "height" to "100"),
        mapOf("content" to listOf(clock)),
      )
    val image = playTree(scene(group))
    val red =
      (60..140).flatMap { x -> (30..70).map { y -> x to y } }.count { (x, y) -> image.isRed(x, y) }
    assertTrue(red > 20, "no text around (100, 50)")
    assertTrue(!image.isRed(225, 225), "the text sits at the face's centre")
  }

  @Test
  fun aTransparentClockHandDrawsNothing() {
    val hand =
      WatchFaceNode(
        "h",
        "wff/clock-hand",
        mapOf(
          "type" to "hour",
          "x" to "200",
          "y" to "0",
          "width" to "50",
          "height" to "450",
          "alpha" to "0",
          "tintColor" to "#ffff0000",
        ),
      )
    val clock = WatchFaceNode("c", "wff/analog-clock", slots = mapOf("hands" to listOf(hand)))
    assertTrue(!playTree(scene(clock)).isRed(225, 225), "an alpha 0 hand was drawn")
  }

  @Test
  fun aHalfTransparentGroupFadesItsChildren() {
    val part =
      WatchFaceNode(
        "red",
        "wff/part-draw",
        mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
      )
    val group =
      WatchFaceNode(
        "g",
        "wff/group",
        mapOf("x" to "0", "y" to "0", "width" to "450", "height" to "450", "alpha" to "128"),
        mapOf("content" to listOf(part)),
      )
    val red = playTree(scene(group)).at(225, 225).red
    assertTrue(red in 0.35f..0.65f, "the group's alpha 128 was not applied: red $red")
  }

  @Test
  fun complicationTextInsideAGroupStillReadsItsSlot() {
    val text =
      WatchFaceNode(
        "label",
        "wff/part-text",
        mapOf("text" to "%s", "parameters" to "[COMPLICATION.TEXT]"),
      )
    val wrapper = WatchFaceNode("wrap", "wff/group", slots = mapOf("content" to listOf(text)))
    val body =
      WatchFaceNode("short", "wff/complication", slots = mapOf("content" to listOf(wrapper)))
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf("slotId" to "2", "x" to "100", "y" to "100", "width" to "100", "height" to "50"),
        mapOf("variants" to listOf(body)),
      )
    val notes = mutableListOf<WatchFaceTreeNote>()
    runBlocking { captureRemoteWatchFace(scene(slot), size, onNote = { notes += it }) }
    assertTrue(
      notes.none { it.message.contains("outside a complication") },
      "the wrapped label lost its slot: $notes",
    )
  }

  @Test
  fun startAndEndAlignedTextStayInsideTheirBox() {
    // A box from x 100 to 350: START text begins at 100, END text ends at 350.
    fun text(id: String, align: String, y: String) =
      WatchFaceNode(
        id,
        "wff/part-text",
        mapOf(
          "text" to "WWW",
          "x" to "100",
          "y" to y,
          "width" to "250",
          "height" to "60",
          "fontSize" to "40",
          "align" to align,
          "color" to "#ffff0000",
        ),
      )
    val image = playTree(scene(text("start", "START", "100"), text("end", "END", "300")))
    fun redColumns(y0: Int, y1: Int) =
      (0 until size).filter { x -> (y0..y1).any { y -> image.isRed(x, y) } }
    val start = redColumns(100, 160)
    val end = redColumns(300, 360)
    assertTrue(start.isNotEmpty() && start.min() >= 95 && start.max() < 300, "START: $start")
    assertTrue(end.isNotEmpty() && end.max() <= 355 && end.min() > 150, "END: $end")
  }

  @Test
  fun aTransparentOrAmbientOnlyComplicationSlotIsHidden() {
    fun slot(id: String, alpha: String, vararg variants: WatchFaceNode): WatchFaceNode {
      val red =
        WatchFaceNode(
          "$id-red",
          "wff/part-draw",
          mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
        )
      val body =
        WatchFaceNode("$id-body", "wff/complication", slots = mapOf("content" to listOf(red)))
      return WatchFaceNode(
        id,
        "wff/complication-slot",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250", "alpha" to alpha),
        mapOf("variants" to listOf(body), "content" to variants.toList()),
      )
    }
    val ambient =
      WatchFaceNode(
        "v",
        "wff/variant",
        mapOf("mode" to "AMBIENT", "target" to "alpha", "value" to "255"),
      )
    assertTrue(!playTree(scene(slot("hidden", "0"))).isRed(225, 225), "an alpha 0 slot drew")
    assertTrue(
      !playTree(scene(slot("ambient", "0", ambient))).isRed(225, 225),
      "an ambient-only slot drew in interactive mode",
    )
  }

  @Test
  fun aRotationTransformReplacesTheStaticAngleUnlessItIsBy() {
    // A 10 x 200 bar standing on the centre, angle 90, following the ticking second hand. The
    // clock is frozen at :32, so the hand reads 192 degrees: TO (the default) points it down,
    // slightly left of 6 o'clock; BY adds the 90 and points it left, above 9 o'clock.
    fun hand(mode: String?): WatchFaceNode {
      val transform =
        WatchFaceNode(
          "t",
          "wff/transform",
          buildMap {
            put("target", "angle")
            put("rotateWith", "second-ticking")
            mode?.let { put("mode", it) }
          },
        )
      return WatchFaceNode(
        "hand",
        "wff/part-draw",
        mapOf(
          "x" to "220",
          "y" to "25",
          "width" to "10",
          "height" to "200",
          "angle" to "90",
          "pivotY" to "1",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
        mapOf("content" to listOf(transform)),
      )
    }
    // 150 px along 192 degrees: (194, 372); along 282 degrees: (78, 194).
    val to = playTree(scene(hand(null)))
    assertTrue(to.isRed(194, 372) && !to.isRed(78, 194), "TO kept the static angle")
    val by = playTree(scene(hand("BY")))
    assertTrue(by.isRed(78, 194) && !by.isRed(194, 372), "BY dropped the static angle")
  }

  @Test
  fun aByRotationAddsToTheRotationBeforeIt() {
    // The hand follows the ticking second (192 degrees at :32), then adds the minute (about
    // 51 degrees at 10:08:32): about 243 degrees, pointing down-left of 9 o'clock.
    val second =
      WatchFaceNode(
        "s",
        "wff/transform",
        mapOf("target" to "angle", "rotateWith" to "second-ticking"),
      )
    val minute =
      WatchFaceNode(
        "m",
        "wff/transform",
        mapOf("target" to "angle", "rotateWith" to "minute", "mode" to "BY"),
      )
    val hand =
      WatchFaceNode(
        "hand",
        "wff/part-draw",
        mapOf(
          "x" to "220",
          "y" to "25",
          "width" to "10",
          "height" to "200",
          "pivotY" to "1",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
        mapOf("content" to listOf(second, minute)),
      )
    val image = playTree(scene(hand))
    assertTrue(image.isRed(137, 272), "the two rotations were not added")
    assertTrue(!image.isRed(194, 372), "only the second rotation was drawn")
    assertTrue(!image.isRed(342, 131), "only the minute rotation was drawn")
  }

  @Test
  fun aComplicationIsClippedToItsStatedBoundingBox() {
    val red =
      WatchFaceNode(
        "red",
        "wff/part-draw",
        mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
      )
    val body = WatchFaceNode("body", "wff/complication", slots = mapOf("content" to listOf(red)))
    // The slot spans x 100..350; its bounding box only slot x 50..150, face x 150..250.
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf(
          "x" to "100",
          "y" to "200",
          "width" to "250",
          "height" to "50",
          "wffExtras" to """{"bounds:x":"50","bounds:width":"100","boundsAttrOrder":"x width"}""",
        ),
        mapOf("variants" to listOf(body)),
      )
    val image = playTree(scene(slot))
    assertTrue(image.isRed(200, 225), "the bounding box drew nothing")
    assertTrue(!image.isRed(120, 225) && !image.isRed(300, 225), "drawn past the bounding box")
  }

  @Test
  fun aSlotDrawsTheLayoutForItsDefaultType() {
    fun layout(type: String, color: String) =
      WatchFaceNode(
        "body-$type",
        "wff/complication",
        mapOf("type" to type),
        mapOf(
          "content" to
            listOf(
              WatchFaceNode(
                "fill-$type",
                "wff/part-draw",
                mapOf("shape" to "rectangle", "fillColor" to color),
              ),
            ),
        ),
      )
    fun slot(defaultType: String) =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf(
          "x" to "100",
          "y" to "200",
          "width" to "250",
          "height" to "50",
          "supportedTypes" to "SHORT_TEXT EMPTY",
          "defaultSystemProviderType" to defaultType,
        ),
        mapOf(
          "variants" to listOf(layout("EMPTY", "#ffff0000"), layout("SHORT_TEXT", "#ff00ff00")),
        ),
      )
    val short = playTree(scene(slot("SHORT_TEXT"))).at(225, 225)
    assertTrue(short.green > 0.8f && short.red < 0.2f, "the EMPTY layout was drawn: $short")
    assertTrue(playTree(scene(slot("EMPTY"))).isRed(225, 225), "the EMPTY layout was not drawn")
  }

  @Test
  fun aComplicationSlotTurnsByItsOwnAngle() {
    val red =
      WatchFaceNode(
        "red",
        "wff/part-draw",
        mapOf("shape" to "rectangle", "fillColor" to "#ffff0000"),
      )
    val body = WatchFaceNode("body", "wff/complication", slots = mapOf("content" to listOf(red)))
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf("x" to "100", "y" to "200", "width" to "250", "height" to "50", "angle" to "90"),
        mapOf("variants" to listOf(body)),
      )
    val image = playTree(scene(slot))
    assertTrue(image.isRed(225, 130), "the slot did not turn upright")
    assertTrue(!image.isRed(120, 225), "the slot still lies flat")
  }

  @Test
  fun aShapeWithoutATypeIsAnEllipse() {
    val fill = WatchFaceNode("f", "wff/fill", mapOf("color" to "#ffff0000"))
    val shape =
      WatchFaceNode(
        "s",
        "wff/shape",
        mapOf("x" to "0", "y" to "0", "width" to "250", "height" to "250"),
        mapOf("content" to listOf(fill)),
      )
    val part =
      WatchFaceNode(
        "p",
        "wff/part-draw",
        mapOf("x" to "100", "y" to "100", "width" to "250", "height" to "250"),
        mapOf("content" to listOf(shape)),
      )
    val image = playTree(scene(part))
    assertTrue(image.isRed(225, 225), "the untyped shape was skipped")
    assertTrue(!image.isRed(105, 105), "the untyped shape is not an ellipse")
  }

  @Test
  fun aComplicationsDrawingIsClippedToItsSlot() {
    // A slot from x 100 to 350 whose drawing runs from x 0 to 450.
    val wide =
      WatchFaceNode(
        "wide",
        "wff/part-draw",
        mapOf(
          "x" to "-100",
          "y" to "0",
          "width" to "450",
          "height" to "50",
          "shape" to "rectangle",
          "fillColor" to "#ffff0000",
        ),
      )
    val body = WatchFaceNode("body", "wff/complication", slots = mapOf("content" to listOf(wide)))
    val slot =
      WatchFaceNode(
        "slot",
        "wff/complication-slot",
        mapOf("x" to "100", "y" to "200", "width" to "250", "height" to "50"),
        mapOf("variants" to listOf(body)),
      )
    val image = playTree(scene(slot))
    assertTrue(image.isRed(225, 225), "the slot drew nothing")
    assertTrue(!image.isRed(50, 225) && !image.isRed(400, 225), "the drawing left its slot")
  }

  @Test
  fun aClocksVariantIsNotDrawnAsExtraTimeText() {
    val text =
      WatchFaceNode(
        "t",
        "wff/time-text",
        mapOf("x" to "0", "y" to "0", "width" to "450", "height" to "60", "color" to "#ffff0000"),
      )
    val variant =
      WatchFaceNode(
        "v",
        "wff/variant",
        mapOf("mode" to "AMBIENT", "target" to "alpha", "value" to "0"),
      )
    val clock =
      WatchFaceNode("c", "wff/digital-clock", slots = mapOf("texts" to listOf(text, variant)))
    val image = playTree(scene(clock))
    // A stray default TimeText would draw white digits across the face's centre.
    val white =
      (100..350).flatMap { x -> (200..250).map { y -> image.at(x, y) } }.count { it.green > 0.8f }
    assertTrue(white == 0, "a variant was drawn as time text: $white white pixels")
  }

  @Test
  fun aTextWithOnlyParametersShowsItsFirstParameter() {
    val label =
      WatchFaceNode(
        "label",
        "wff/part-text",
        mapOf(
          "x" to "100",
          "y" to "200",
          "width" to "250",
          "height" to "50",
          "fontSize" to "40",
          "parameters" to "[MINUTE]",
          "color" to "#ffff0000",
        ),
      )
    val image = playTree(scene(label))
    val red =
      (100..350)
        .flatMap { x -> (200..250).map { y -> x to y } }
        .count { (x, y) -> image.isRed(x, y) }
    assertTrue(red > 20, "the parameter-only text drew nothing")
  }

  @Test
  fun formattedAndEscapedTemplateSpecifiersAreFilled() {
    // At the frozen 10:08, "%02d:%02d" reads "10:08" and "100%%" reads "100%".
    fun label(text: String, parameters: String? = null) =
      WatchFaceNode(
        "label",
        "wff/part-text",
        buildMap {
          putAll(
            mapOf(
              "x" to "50",
              "y" to "200",
              "width" to "350",
              "height" to "60",
              "fontSize" to "40",
            ),
          )
          put("text", text)
          parameters?.let { put("parameters", it) }
        },
      )
    fun pixels(node: WatchFaceNode) =
      playTree(scene(node)).toPixelMap().let { map ->
        (0 until size step 3).flatMap { x -> (200 until 260 step 3).map { y -> map[x, y] } }
      }
    assertEquals(
      pixels(label("10:08")),
      pixels(label("%02d:%02d", "[HOUR_0_23]\n[MINUTE]")),
      "a %02d template was not filled",
    )
    assertEquals(pixels(label("100%")), pixels(label("100%%")), "%% was not one percent sign")
    // [MINUTE] is unpadded unless the specifier or the _Z source asks for two digits.
    assertEquals(pixels(label("8 min")), pixels(label("%d min", "[MINUTE]")), "[MINUTE] was padded")
    assertEquals(
      pixels(label("08")),
      pixels(label("%s", "[MINUTE_Z]")),
      "[MINUTE_Z] was not padded",
    )
  }

  @Test
  fun textIsClippedToItsBox() {
    // 60 px text in a 100 x 20 box: nothing may spill above or below it.
    val label =
      WatchFaceNode(
        "label",
        "wff/part-text",
        mapOf(
          "text" to "WWWWWW",
          "x" to "175",
          "y" to "215",
          "width" to "100",
          "height" to "20",
          "fontSize" to "60",
          "color" to "#ffff0000",
        ),
      )
    val image = playTree(scene(label))
    val outside =
      (0 until size)
        .flatMap { x -> (150..205).map { y -> x to y } + (245..300).map { y -> x to y } }
        .count { (x, y) -> image.isRed(x, y) }
    val inside =
      (175..275)
        .flatMap { x -> (215..235).map { y -> x to y } }
        .count { (x, y) -> image.isRed(x, y) }
    assertTrue(inside > 0, "the text drew nothing")
    assertTrue(outside == 0, "the text spilled out of its box: $outside pixels")
  }

  @Test
  fun aNoneShapeDrawsNothingAndAGradientIsNoted() {
    val blank =
      WatchFaceNode("blank", "wff/part-draw", mapOf("shape" to "none", "fillColor" to "#ffff0000"))
    assertTrue(!playTree(scene(blank)).isRed(225, 225), "a none shape was drawn")
    val gradient = WatchFaceNode("g", "wff/raw", mapOf("xml" to "<LinearGradient/>"))
    val endTurn =
      WatchFaceNode("turn", "wff/raw", mapOf("xml" to """<Transform target="endAngle"/>"""))
    val fill =
      WatchFaceNode(
        "f",
        "wff/fill",
        mapOf("color" to "#ffff0000"),
        mapOf("content" to listOf(gradient)),
      )
    val shape =
      WatchFaceNode(
        "s",
        "wff/shape",
        mapOf(
          "x" to "0",
          "y" to "0",
          "width" to "450",
          "height" to "450",
          "endAngle" to "[SECOND] * 6",
        ),
        mapOf("content" to listOf(fill, endTurn)),
      )
    val part = WatchFaceNode("p", "wff/part-draw", slots = mapOf("content" to listOf(shape)))
    val notes = mutableListOf<WatchFaceTreeNote>()
    runBlocking { captureRemoteWatchFace(scene(part), size, onNote = { notes += it }) }
    assertTrue(notes.any { "gradient" in it.message }, "the gradient was dropped silently: $notes")
    assertTrue(notes.any { it.nodeId == "turn" }, "the shape's raw transform was dropped silently")
    // An expression-valued attribute is played, so it is not noted.
    assertTrue(notes.none { it.nodeId == "s" }, "the shape's expression was not played: $notes")
  }
}
