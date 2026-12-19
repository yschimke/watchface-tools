package ee.schimke.watchface.remote

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.compose.LocalRcTimeSource
import ee.schimke.composeai.rcplayer.compose.RcBundledTypefaceLoader
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.composeai.rcplayer.compose.RcFontFace
import ee.schimke.composeai.rcplayer.compose.RcFontFaces
import ee.schimke.composeai.rcplayer.compose.RcTypefaceLoader
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import ee.schimke.composeai.rcplayer.runtime.RcTimeSnapshot
import ee.schimke.composeai.rcplayer.runtime.RcTimeSource
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

/**
 * Plays the Pixel Watch face recreations in `docs/design/pixel-faces/designs`: original UI Builder
 * designs in the spirit of Google's faces, used for before/after comparisons in
 * `docs/design/pixel-watch-faces.md`.
 *
 * Each `<name>.json` is a design document, played with [captureRemoteWatchFace] at the frozen
 * 10:08:32. An optional `<name>.values.json` lists the renders to make of it:
 * ```
 * { "renders": [ { "suffix": "-ambient", "values": { "watchface.ambient": 1 } },
 *               { "suffix": "-running", "clicks": [[x, y]], "elapse": 754000 } ] }
 * ```
 *
 * `values` are the named values a host sets (a number is a float, `#aarrggbb` a colour, any other
 * string a text); `clicks` are taps made, in order, before the capture. The clock stays at 10:08:32
 * unless a render has `elapse`: then, after the clicks, the face's wall clock moves on that many
 * milliseconds and the player draws again before the capture — how a stopwatch started by a tap
 * shows time on its registers. With `-Pwatchface.pixel.renders=<dir>` each render is written as
 * `<name><suffix>.png`, with the tree's notes as `<name>.notes.txt`.
 *
 * A design's font assets are `docs/design/pixel-faces/fonts/<family>.ttf`, loaded as the host's
 * typefaces.
 *
 * Only API the player has had from the start is used here, so the same harness renders the designs
 * on older revisions for the "before" images.
 */
@OptIn(ExperimentalTestApi::class)
class PixelRecreationRenderTest {
  private val size = 450

  private val designsDir: File =
    System.getProperty("watchface.pixel.designs")?.let(::File)
      ?: File("../docs/design/pixel-faces/designs").canonicalFile

  private val rendersDir: File? = System.getProperty("watchface.pixel.renders")?.let(::File)

  /**
   * The font assets the designs name as a `family`: `../fonts/<family>.ttf` beside the designs,
   * handed to the player as a host would hand it a design's fonts. A family with no file is drawn
   * with the player's default.
   */
  private val fonts: RcTypefaceLoader by lazy {
    val dir = designsDir.resolveSibling("fonts")
    val faces =
      dir
        .listFiles { f -> f.extension == "ttf" || f.extension == "otf" }
        .orEmpty()
        .associate { file ->
          file.nameWithoutExtension to
            RcFontFaces(RcFontFace(file.nameWithoutExtension, file.readBytes(), 400, false))
        }
    RcBundledTypefaceLoader(faces)
  }

  /**
   * The frozen 10:08:32 of the other render tests, on 2025-12-18 UTC, until a render's `elapse`
   * moves it on by [elapsedMillis].
   */
  private class StoppedClock : RcTimeSource {
    var elapsedMillis: Long = 0L

    override fun currentTimeMillis(): Long = START + elapsedMillis

    override fun snapshot(epochMillis: Long): RcTimeSnapshot {
      val t = Instant.ofEpochMilli(epochMillis).atOffset(ZoneOffset.UTC)
      return RcTimeSnapshot(
        epochMillis = epochMillis,
        year = t.year,
        month = t.monthValue,
        dayOfMonth = t.dayOfMonth,
        dayOfYear = t.dayOfYear,
        hour = t.hour,
        minute = t.minute,
        second = t.second,
        isoDayOfWeek = t.dayOfWeek.value,
        offsetSeconds = 0,
      )
    }

    private companion object {
      const val START = 1_766_052_512_000L
    }
  }

  private class Render(
    val suffix: String,
    val values: Map<String, RcNamedValue>,
    val clicks: List<Offset>,
    /** Wall-clock milliseconds that pass after the clicks, before the capture. */
    val elapseMillis: Long,
  )

  private fun renders(design: File): List<Render> {
    val sidecar = design.resolveSibling(design.nameWithoutExtension + ".values.json")
    if (!sidecar.exists()) return listOf(Render("", emptyMap(), emptyList(), 0L))
    val document = Json.parseToJsonElement(sidecar.readText()).jsonObject
    return document.getValue("renders").jsonArray.map { element ->
      val render = element.jsonObject
      Render(
        suffix = render["suffix"]?.jsonPrimitive?.content.orEmpty(),
        values =
          render["values"]?.jsonObject.orEmpty().mapValues { (_, v) ->
            namedValue(v.jsonPrimitive, design)
          },
        clicks =
          (render["clicks"] as? JsonArray).orEmpty().map { click ->
            val (x, y) = click.jsonArray.map { it.jsonPrimitive.content.toFloat() }
            Offset(x, y)
          },
        elapseMillis = render["elapse"]?.jsonPrimitive?.content?.toLong() ?: 0L,
      )
    }
  }

  /**
   * The design's own bitmaps: the sidecar's `images`, a named bitmap's name to a PNG beside the
   * designs (a sample photo, say), written into the document as that bitmap's contents.
   */
  private fun images(design: File): Map<String, ImageBitmap> {
    val sidecar = design.resolveSibling(design.nameWithoutExtension + ".values.json")
    if (!sidecar.exists()) return emptyMap()
    val images = Json.parseToJsonElement(sidecar.readText()).jsonObject["images"]?.jsonObject
    return images.orEmpty().mapValues { (_, file) ->
      val png = design.resolveSibling(file.jsonPrimitive.content).readBytes()
      Image.makeFromEncoded(png).toComposeImageBitmap()
    }
  }

  /**
   * A sidecar value: a boolean or number, `#aarrggbb` for a colour, `image:<file>` for a bitmap a
   * host sets by name (a PNG beside the designs: a complication's icon, a photo), else text.
   */
  private fun namedValue(value: JsonPrimitive, design: File): RcNamedValue {
    value.booleanOrNull?.let {
      return RcNamedValue.FloatValue(if (it) 1f else 0f)
    }
    if (!value.isString)
      value.doubleOrNull?.let {
        return RcNamedValue.FloatValue(it.toFloat())
      }
    val text = value.content
    if (text.startsWith("image:")) {
      return RcNamedValue.Image(design.resolveSibling(text.removePrefix("image:")).readBytes())
    }
    return if (text.matches(Regex("#[0-9a-fA-F]{8}"))) {
      RcNamedValue.Color(text.substring(1).toLong(16).toInt())
    } else {
      RcNamedValue.Text(text)
    }
  }

  private fun play(bytes: ByteArray, render: Render): ImageBitmap {
    val values = mutableStateMapOf<String, RcNamedValue>().apply { putAll(render.values) }
    val clock = StoppedClock()
    lateinit var image: ImageBitmap
    runSkikoComposeUiTest(Size(size.toFloat(), size.toFloat()), Density(1f)) {
      // A render that lets time pass drives the frame clock itself. With the clock advancing on its
      // own, the test cancels the player's ticking as an infinite animation the first time it waits
      // for idle, and nothing would draw the face again at the later time.
      val stepped = render.elapseMillis > 0L
      if (stepped) mainClock.autoAdvance = false
      fun settle() =
        if (stepped) repeat(SETTLE_FRAMES) { mainClock.advanceTimeByFrame() } else waitForIdle()
      setContent {
        CompositionLocalProvider(LocalRcTimeSource provides clock) {
          RcComposePlayer(
            bytes,
            Modifier.fillMaxSize(),
            namedValues = values,
            typefaces = fonts,
          )
        }
      }
      settle()
      for (tap in render.clicks) {
        onRoot().performTouchInput { click(tap) }
        settle()
      }
      if (stepped) {
        clock.elapsedMillis += render.elapseMillis
        // A second of frames at the later time: the per-second tick and a continuous read both
        // draw in it.
        mainClock.advanceTimeBy(1_000L)
      }
      image = onRoot().captureToImage()
    }
    return image
  }

  private companion object {
    const val SETTLE_FRAMES = 4
  }

  private fun ImageBitmap.distinctColours(): Int {
    val map = toPixelMap()
    return (0 until height step 5)
      .flatMap { y -> (0 until width step 5).map { x -> map[x, y] } }
      .distinct()
      .size
  }

  private fun save(name: String, image: ImageBitmap) {
    val dir = rendersDir ?: return
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!
    dir.apply { mkdirs() }.resolve("$name.png").writeBytes(png.bytes)
  }

  @Test
  fun everyRecreationPlays() {
    val designs =
      designsDir
        .listFiles { f -> f.name.endsWith(".json") && !f.name.endsWith(".values.json") }
        .orEmpty()
        .sortedBy { it.name }
    assertTrue(designs.isNotEmpty(), "no designs in $designsDir")
    val blank = mutableListOf<String>()
    for (design in designs) {
      val name = design.nameWithoutExtension
      val notes = mutableListOf<WatchFaceTreeNote>()
      val bytes = runBlocking {
        captureRemoteWatchFace(designTree(design), size, images = images(design)) { notes += it }
      }
      rendersDir?.let { dir ->
        dir.mkdirs()
        dir
          .resolve("$name.notes.txt")
          .writeText(
            notes
              .map { "${it.nodeId} (${it.component}): ${it.message}" }
              .distinct()
              .joinToString(
                separator = "\n",
                postfix = if (notes.isEmpty()) "" else "\n",
              ),
          )
      }
      for (render in renders(design)) {
        val image = play(bytes, render)
        save(name + render.suffix, image)
        if (image.distinctColours() < 4) blank += name + render.suffix
      }
    }
    assertTrue(blank.isEmpty(), "drew almost nothing: $blank")
  }
}
