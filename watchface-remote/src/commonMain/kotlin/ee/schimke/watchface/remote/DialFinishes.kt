@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.shaders.RemoteBrush
import ee.schimke.composeai.rccreation.compose.shaders.linearGradient
import ee.schimke.composeai.rccreation.compose.shaders.radialGradient
import ee.schimke.composeai.rccreation.compose.shaders.sweepGradient
import ee.schimke.composeai.rccreation.compose.state.rf
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Dial finishes: the surface under everything else. Realistic faces are mostly finish: a sunburst
// catches light along a diameter, guilloché engraving shades by pattern, a fumé dial darkens to its
// edge. WFF draws each only as a bitmap; here they are vector, any colour, at any size.

/** A guilloché (engine-turned) engraving. */
public enum class GuillochePattern {
  /** Rings about the centre, as on a snailed sub-dial. */
  CONCENTRIC,

  /** Rings that undulate round the dial: a "wave" or barleycorn turning. */
  WAVE,

  /** Clous de Paris: a grid of small pyramids, lit on one side. */
  HOBNAIL,
}

/**
 * A sunburst dial: brushed rays from the centre whose sheen turns with the light, so two opposite
 * sectors are bright and the two between dark — the finish of most dress and sports watches.
 */
@Composable
@RemoteComposable
public fun RemoteSunburstDial(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  color: Long = 0xFF1F3A5F,
  highlight: Long = 0xFF5D86B8,
  rays: Int = 90,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(fill(color), radius.rf, center)
    val sheen =
      brushed(
        RemoteBrush.sweepGradient(
          colors(
            color,
            highlight,
            color,
            shade(color, 0.7f),
            color,
            highlight,
            color,
            shade(color, 0.7f),
            color,
          ),
          center,
        ),
      )
    drawCircle(sheen, radius.rf, center)
    // The brushing itself: fine rays, alternately lighter and darker than the sheen beneath.
    for (i in 0 until rays) {
      val (x, y) = polar(centerX, centerY, radius, 360f * i / rays)
      val ray = stroke(if (i % 2 == 0) 0x14FFFFFF else 0x14000000, 1.2f)
      drawLine(ray, center, off(x, y))
    }
  }
}

/** A guilloché dial: [pattern] engraved over [color], clipped to the dial's circle. */
@Composable
@RemoteComposable
public fun RemoteGuillocheDial(
  pattern: GuillochePattern = GuillochePattern.WAVE,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  color: Long = 0xFFE9E4D8,
  lineColor: Long = 0x40000000,
  density: Int = 30,
) {
  require(density > 0) { "a guilloché needs at least one line" }
  if (radius <= 0f) return
  WatchFaceCanvas {
    drawCircle(fill(color), radius.rf, off(centerX, centerY))
    clipPath(circlePath(centerX, centerY, radius)) {
      val spacing = radius / density
      when (pattern) {
        GuillochePattern.CONCENTRIC ->
          for (i in 1..density) {
            drawCircle(stroke(lineColor, 1.1f), (spacing * i).rf, off(centerX, centerY))
          }
        GuillochePattern.WAVE -> {
          val lobes = 14
          val steps = 240
          for (i in 1..density) {
            val r0 = spacing * i
            val amplitude = spacing * 0.45f
            val path = RemotePath()
            for (s in 0..steps) {
              val t = 2f * PI.toFloat() * s / steps
              val r = r0 + amplitude * sin(lobes * t + i * 0.35f)
              val x = centerX + r * sin(t)
              val y = centerY - r * cos(t)
              if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, stroke(lineColor, 1f))
          }
        }
        GuillochePattern.HOBNAIL -> {
          // Two families of diagonal grooves make the pyramids; a light line beside each dark
          // one is the lit facet.
          val step = spacing * 1.6f
          val reach = radius * 1.5f
          val lit = withAlpha(0xFFFFFFFF, 0x55)
          for (angle in listOf(45f, -45f)) {
            rotate(angle.rf, off(centerX, centerY)) {
              // A counted loop: the groove count depends only on the density, never on a step
              // that a degenerate radius could make zero.
              val grooves = (2f * reach / step).toInt()
              for (groove in 0..grooves) {
                val x = centerX - reach + groove * step
                drawLine(
                  stroke(lineColor, 1.6f, round = false),
                  off(x, centerY - reach),
                  off(x, centerY + reach),
                )
                drawLine(
                  stroke(lit, 1f, round = false),
                  off(x + 1.8f, centerY - reach),
                  off(x + 1.8f, centerY + reach),
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * A fumé (smoked) dial: [centerColor] in the middle darkening to [edgeColor] at the rim — a
 * gradient WFF only gained in format version 3, and then not on every element.
 */
@Composable
@RemoteComposable
public fun RemoteDialVignette(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  centerColor: Long = 0xFF2F5240,
  edgeColor: Long = 0xFF08120D,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(
      brushed(RemoteBrush.radialGradient(colors(centerColor, edgeColor), center, radius.rf)),
      radius.rf,
      center,
    )
  }
}

/**
 * A sector dial: the minute track, the hour ring and the centre in alternating tones, divided by a
 * crosshair — the 1930s scientific layout many field and dress watches revive.
 */
@Composable
@RemoteComposable
public fun RemoteSectorDial(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 218f,
  color: Long = 0xFFE6E1D3,
  accent: Long = 0xFFCBC3AE,
  lineColor: Long = 0xFF6D6656,
) {
  WatchFaceCanvas {
    val center = off(centerX, centerY)
    drawCircle(fill(color), radius.rf, center)
    ring(centerX, centerY, radius * 0.58f, radius * 0.8f, accent)
    for (r in listOf(radius * 0.58f, radius * 0.8f, radius)) {
      drawCircle(stroke(lineColor, 1.5f), r.rf, center)
    }
    val line = stroke(lineColor, 1.5f, round = false)
    drawLine(line, off(centerX - radius, centerY), off(centerX + radius, centerY))
    drawLine(line, off(centerX, centerY - radius), off(centerX, centerY + radius))
  }
}

/**
 * The reflection on a domed crystal: a soft highlight to the upper left and a bright line along the
 * rim. Drawn last, over the hands; hidden in ambient, where there is no light to reflect.
 */
@Composable
@RemoteComposable
public fun RemoteCrystalGlare(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 225f,
  intensity: Float = 0.35f,
) {
  val alpha = (255 * intensity.coerceIn(0f, 1f)).toInt()
  WatchFaceGroup(hiddenInAmbient = true) {
    WatchFaceCanvas {
      clipPath(circlePath(centerX, centerY, radius)) {
        val glow = off(centerX - radius * 0.35f, centerY - radius * 0.45f)
        drawCircle(
          brushed(
            RemoteBrush.radialGradient(
              colors(withAlpha(0xFFFFFFFF, alpha), 0x00FFFFFF),
              glow,
              (radius * 0.75f).rf,
            ),
          ),
          (radius * 0.75f).rf,
          glow,
        )
        // The rim: a thin arc where the dome turns towards the light.
        val rim = radius - 6f
        drawArc(
          brushed(
            RemoteBrush.linearGradient(
              colors(withAlpha(0xFFFFFFFF, alpha), 0x00FFFFFF),
              off(centerX - rim, centerY - rim),
              off(centerX, centerY),
            ),
            stroke(0xFFFFFFFF, 5f),
          ),
          190f.rf,
          90f.rf,
          false,
          off(centerX - rim, centerY - rim),
          sz(rim * 2, rim * 2),
        )
      }
    }
  }
}
