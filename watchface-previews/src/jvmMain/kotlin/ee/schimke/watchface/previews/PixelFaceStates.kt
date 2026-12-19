package ee.schimke.watchface.previews

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import ee.schimke.composeai.rcplayer.compose.LocalRcTimeSource
import ee.schimke.composeai.rcplayer.compose.RcComposePlayer
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import ee.schimke.composeai.rcplayer.runtime.RcTimeSnapshot
import ee.schimke.composeai.rcplayer.runtime.RcTimeSource
import ee.schimke.watchface.remote.WatchFaceNode
import ee.schimke.watchface.remote.captureRemoteWatchFace
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.skia.Image

/** The face's size in the preview; the document is captured at twice this in pixels. */
internal const val FACE_DP = 225

/**
 * Faces side by side with a 12 dp gap: rest and inset, then, where the face has an expandable slot,
 * half expanded and expanded.
 */
internal const val TWO_STATES = FACE_DP * 2 + 12

internal const val THREE_STATES = FACE_DP * 3 + 12 * 2

internal const val FOUR_STATES = FACE_DP * 4 + 12 * 3

/** The captured document's size in pixels, the space `watchface.inset.bottom` is measured in. */
private const val FACE_PX = 450

/**
 * The design `adaptive/designs/<name>.json` played in each state its `<name>.values.json` lists,
 * side by side: at rest, with the bottom inset (the system strip it makes room for drawn over it)
 * and, where the face has an expandable slot, with that slot expanded.
 */
@Composable
internal fun PixelFaceStates(name: String) {
  val face = remember(name) { PixelFace.load(name) }
  Row(
    Modifier.background(Color.White),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    for (state in face.states) {
      Box(Modifier.size(FACE_DP.dp).clip(CircleShape)) {
        val values =
          remember(state) {
            mutableStateMapOf<String, RcNamedValue>().apply { putAll(state.values) }
          }
        CompositionLocalProvider(LocalRcTimeSource provides StoppedClock) {
          RcComposePlayer(face.document, Modifier.fillMaxSize(), namedValues = values)
        }
        state.insetBottom?.let { inset -> InsetStrip(inset / FACE_PX) }
      }
    }
  }
}

/** The system UI a bottom inset makes room for: a translucent strip over the bottom [fraction]. */
@Composable
private fun InsetStrip(fraction: Float) {
  Canvas(Modifier.fillMaxSize()) {
    val top = size.height * (1f - fraction)
    drawRect(Color(0xE1343842), Offset(0f, top), Size(size.width, size.height - top))
  }
}

private class FaceState(val values: Map<String, RcNamedValue>) {
  val insetBottom: Float? =
    (values["watchface.inset.bottom"] as? RcNamedValue.FloatValue)?.value?.takeIf { it > 0f }
}

private class PixelFace(val document: ByteArray, val states: List<FaceState>) {
  companion object {
    private val cache = mutableMapOf<String, PixelFace>()

    fun load(name: String): PixelFace =
      synchronized(cache) {
        cache.getOrPut(name) {
          val design = Json.parseToJsonElement(resource("adaptive/designs/$name.json")).jsonObject
          val sidecar =
            Json.parseToJsonElement(resource("adaptive/designs/$name.values.json")).jsonObject
          val images =
            sidecar["images"]?.jsonObject.orEmpty().mapValues { (_, file) ->
              image(
                java.io
                  .File("adaptive/designs", file.jsonPrimitive.content)
                  .normalize()
                  .invariantSeparatorsPath,
              )
            }
          val states =
            sidecar.getValue("renders").jsonArray.map { render ->
              FaceState(
                render.jsonObject["values"]?.jsonObject.orEmpty().mapValues { (_, v) ->
                  namedValue(v.jsonPrimitive)
                },
              )
            }
          val bytes =
            runBlocking(Dispatchers.Default) {
              captureRemoteWatchFace(tree(design), FACE_PX, images = images)
            }
          PixelFace(bytes, states)
        }
      }

    private fun bytes(path: String): ByteArray =
      checkNotNull(PixelFace::class.java.classLoader.getResourceAsStream(path)) {
          "no resource $path"
        }
        .use { it.readBytes() }

    private fun resource(path: String): String = bytes(path).decodeToString()

    private fun image(path: String): ImageBitmap =
      Image.makeFromEncoded(bytes(path)).toComposeImageBitmap()

    /** A UI Builder design document as the [WatchFaceNode] tree a host plays. */
    private fun tree(document: JsonObject): WatchFaceNode {
      val nodes = document.getValue("nodes").jsonObject
      fun build(id: String): WatchFaceNode {
        val node = nodes.getValue(id).jsonObject
        val properties =
          node["properties"]?.jsonObject.orEmpty().mapValues { (_, property) ->
            when (val value: JsonElement? = (property as JsonObject)["value"]) {
              is JsonPrimitive -> value.content
              else -> value.toString()
            }
          }
        val slots =
          node["slots"]?.jsonObject.orEmpty().mapValues { (_, ids) ->
            ids.jsonArray.map { build(it.jsonPrimitive.content) }
          }
        return WatchFaceNode(
          id,
          node.getValue("componentId").jsonPrimitive.content,
          properties,
          slots,
        )
      }
      return build(document.getValue("roots").jsonArray.single().jsonPrimitive.content)
    }

    /** A number is a float, `#aarrggbb` a colour, any other string a text. */
    private fun namedValue(value: JsonPrimitive): RcNamedValue {
      value.booleanOrNull?.let {
        return RcNamedValue.FloatValue(if (it) 1f else 0f)
      }
      if (!value.isString)
        value.doubleOrNull?.let {
          return RcNamedValue.FloatValue(it.toFloat())
        }
      val text = value.content
      return if (text.matches(Regex("#[0-9a-fA-F]{8}"))) {
        RcNamedValue.Color(text.substring(1).toLong(16).toInt())
      } else {
        RcNamedValue.Text(text)
      }
    }
  }
}

/** 10:08:32 on 2025-12-18 UTC, the time every face render shows. */
private object StoppedClock : RcTimeSource {
  private const val NOW = 1_766_052_512_000L

  override fun currentTimeMillis(): Long = NOW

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
}
