@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.runtime.Composable
import ee.schimke.composeai.rccreation.compose.layout.RemoteComposable
import ee.schimke.composeai.rccreation.compose.layout.RemoteDrawScope
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf

// Shape primitives: a rounded polygon or star, and a shape repeated round a ring or over a grid.
// Like the other primitives they know nothing of any one watch; angles are WFF degrees, 0 at twelve
// o'clock, clockwise.

/**
 * A regular polygon of [sides] about ([centerX], [centerY]), its corners [radius] out, turned by
 * [rotation] degrees (a corner at twelve o'clock at 0). With [innerRadius] below 1 it is a star:
 * that fraction of [radius] is where the points' valleys sit. [rounding], 0 to 1, rounds every
 * corner, up to curves that meet mid-edge: many sides, an inner radius near 0.9 and full rounding
 * give Material 3 Expressive's scalloped "cookie" shapes; four sides and some rounding a squircle.
 * Filled with [color] (`null` for none) and outlined with [strokeColor] at [strokeWidth].
 */
@Composable
@RemoteComposable
public fun RemotePolygon(
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 120f,
  sides: Int = 6,
  innerRadius: Float = 1f,
  rounding: Float = 0f,
  rotation: Float = 0f,
  color: Long? = 0xFF3F51B5,
  strokeColor: Long? = null,
  strokeWidth: Float = 4f,
) {
  if (radius <= 0f) return
  val path = polygonPath(centerX, centerY, radius, sides, innerRadius, rounding, rotation)
  WatchFaceCanvas {
    if (color != null) drawPath(path, fill(color))
    if (strokeColor != null && strokeWidth > 0f) {
      drawPath(path, stroke(strokeColor, strokeWidth, round = true))
    }
  }
}

/** The outline [RemotePolygon] draws, as a closed path. */
internal fun polygonPath(
  cx: Float,
  cy: Float,
  radius: Float,
  sides: Int,
  innerRadius: Float,
  rounding: Float,
  rotation: Float,
): RemotePath {
  val n = sides.coerceIn(3, 128)
  val inner = innerRadius.coerceIn(0.05f, 1f)
  val star = inner < 1f
  val count = if (star) n * 2 else n
  val step = 360f / count
  val points =
    (0 until count).map { i ->
      polar(cx, cy, if (star && i % 2 == 1) radius * inner else radius, rotation + step * i)
    }
  // Each corner is cut back along both its edges by t of their length and the cut joined by a
  // quadratic through the corner: t = 0.5 meets the next corner's curve mid-edge.
  val t = rounding.coerceIn(0f, 1f) * 0.5f
  return RemotePath().apply {
    if (t <= 0f) {
      moveTo(points[0].first, points[0].second)
      for (i in 1 until count) lineTo(points[i].first, points[i].second)
      close()
      return@apply
    }
    fun along(from: Pair<Float, Float>, to: Pair<Float, Float>) =
      (from.first + (to.first - from.first) * t) to (from.second + (to.second - from.second) * t)
    val start = along(points[0], points[1])
    moveTo(start.first, start.second)
    for (k in 1..count) {
      val corner = points[k % count]
      val before = along(corner, points[k - 1])
      val after = along(corner, points[(k + 1) % count])
      lineTo(before.first, before.second)
      quadTo(corner.first, corner.second, after.first, after.second)
    }
    close()
  }
}

/** The shape a [RemoteRepeat] places. */
public enum class RepeatShape {
  /** A dot of diameter `shapeWidth`. */
  DOT,

  /** A pill `shapeWidth` wide and `shapeLength` long. */
  CAPSULE,

  /** A rectangle with softened corners. */
  ROUND_RECT,

  /** A straight stroke `shapeWidth` thick. */
  LINE,
}

/** Where a [RemoteRepeat] puts its copies. */
public enum class RepeatLayout {
  /** `count` copies round a circle, `angleStep` degrees apart, each turned to face the centre. */
  RING,

  /** `columns` x `rows` copies, `spacingX` and `spacingY` apart, from (`x`, `y`). */
  GRID,
}

/**
 * Copies of one small [shape] in a pattern: round a ring ([RepeatLayout.RING]: [count] copies
 * [radius] out, [angleStep] degrees apart from [startAngle], 0 spreading them evenly) or over a
 * grid ([RepeatLayout.GRID]: [columns] x [rows] centred on ([x], [y]) + spacing). Each copy is
 * turned by [tilt] degrees (on a ring, from pointing at the centre) plus [tiltStep] per copy, and
 * with [alternate] every other copy (a checkerboard on a grid) a further 90°: a woven or basket
 * pattern. A [rotation] value turns the whole set about ([centerX], [centerY]) by [rotationSweep]
 * degrees per unit. Radial capsule bursts, dotted tracks, meshes and weaves are all this.
 */
@Composable
@RemoteComposable
public fun RemoteRepeat(
  shape: RepeatShape = RepeatShape.CAPSULE,
  layout: RepeatLayout = RepeatLayout.RING,
  count: Int = 24,
  centerX: Float = WatchFaceDefaults.SIZE / 2f,
  centerY: Float = WatchFaceDefaults.SIZE / 2f,
  radius: Float = 180f,
  startAngle: Float = 0f,
  angleStep: Float = 0f,
  columns: Int = 8,
  rows: Int = 8,
  x: Float = 85f,
  y: Float = 85f,
  spacingX: Float = 40f,
  spacingY: Float = 40f,
  shapeWidth: Float = 8f,
  shapeLength: Float = 28f,
  tilt: Float = 0f,
  tiltStep: Float = 0f,
  alternate: Boolean = false,
  color: Long = 0xFF90A4AE,
  rotation: RemoteFloat? = null,
  rotationSweep: Float = 360f,
) {
  val copies =
    when (layout) {
      RepeatLayout.RING -> {
        val n = count.coerceIn(1, MAX_COPIES)
        val step = if (angleStep == 0f) 360f / n else angleStep
        (0 until n).map { i ->
          val angle = startAngle + step * i
          val (px, py) = polar(centerX, centerY, radius, angle)
          Copy(px, py, angle + tilt + tiltStep * i + if (alternate && i % 2 == 1) 90f else 0f)
        }
      }
      RepeatLayout.GRID -> {
        val c = columns.coerceIn(1, MAX_COPIES)
        val r = rows.coerceIn(1, MAX_COPIES / c)
        (0 until r).flatMap { row ->
          (0 until c).map { col ->
            val i = row * c + col
            Copy(
              x + spacingX * col,
              y + spacingY * row,
              tilt + tiltStep * i + if (alternate && (row + col) % 2 == 1) 90f else 0f,
            )
          }
        }
      }
    }
  WatchFaceCanvas {
    val draw: RemoteDrawScope.() -> Unit = {
      for (copy in copies) drawCopy(shape, copy, shapeWidth, shapeLength, color)
    }
    if (rotation == null) draw() else rotate(rotation * rotationSweep, off(centerX, centerY), draw)
  }
}

private class Copy(val x: Float, val y: Float, val angle: Float)

private const val MAX_COPIES = 720

/** One [shape] centred on [copy], its length along [Copy.angle]. */
private fun RemoteDrawScope.drawCopy(
  shape: RepeatShape,
  copy: Copy,
  width: Float,
  length: Float,
  color: Long,
) {
  val w = width.coerceAtLeast(0f)
  val l = length.coerceAtLeast(0f)
  if (shape == RepeatShape.DOT) {
    drawCircle(fill(color), (w / 2f).rf, off(copy.x, copy.y))
    return
  }
  rotate(copy.angle.rf, off(copy.x, copy.y)) {
    when (shape) {
      RepeatShape.CAPSULE,
      RepeatShape.ROUND_RECT -> {
        val corner = if (shape == RepeatShape.CAPSULE) minOf(w, l) / 2f else minOf(w, l) / 4f
        drawRoundRect(
          fill(color),
          off(copy.x - w / 2f, copy.y - l / 2f),
          sz(w, l),
          corner(corner, corner),
        )
      }
      RepeatShape.LINE ->
        drawLine(
          stroke(color, w, round = false),
          off(copy.x, copy.y - l / 2f),
          off(copy.x, copy.y + l / 2f),
        )
      RepeatShape.DOT -> Unit
    }
  }
}
