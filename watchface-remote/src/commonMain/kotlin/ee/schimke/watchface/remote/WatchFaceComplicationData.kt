@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.createNamedRemoteImageBitmap
import ee.schimke.composeai.rccreation.compose.state.max

/**
 * The data a complication provider fills a slot with, as named values a host sets: one name per
 * field of every Wear complication type, so any drawing can read any slot.
 *
 * | Type                      | Fields                                                          |
 * |---------------------------|-----------------------------------------------------------------|
 * | `SHORT_TEXT`, `LONG_TEXT` | [TEXT], [TITLE], [MONOCHROMATIC_IMAGE]                          |
 * | `RANGED_VALUE`            | [VALUE], [MIN], [MAX], [TEXT], [TITLE], [MONOCHROMATIC_IMAGE]   |
 * | `GOAL_PROGRESS`           | [VALUE], [TARGET], [TEXT], [TITLE], [MONOCHROMATIC_IMAGE]       |
 * | `WEIGHTED_ELEMENTS`       | [elementWeight] and [elementColor] per element, [TEXT], [TITLE] |
 * | `MONOCHROMATIC_IMAGE`     | [MONOCHROMATIC_IMAGE]                                           |
 * | `SMALL_IMAGE`             | [SMALL_IMAGE]                                                   |
 * | `PHOTO_IMAGE`             | [PHOTO_IMAGE]                                                   |
 *
 * Every name is `watchface.complication.<slot>.<field>` ([name]). Each has a preview default, as
 * [WatchFaceData]'s do, so a design previews as a filled gauge rather than an empty one until a
 * provider sets it. WFF's `[COMPLICATION.RANGED_VALUE_VALUE]` and friends read the same names.
 */
public object WatchFaceComplicationData {
  public const val TEXT: String = "text"
  public const val TITLE: String = "title"

  /** A ranged or goal value. */
  public const val VALUE: String = "value"

  /** A ranged value's lower bound. */
  public const val MIN: String = "min"

  /** A ranged value's upper bound. */
  public const val MAX: String = "max"

  /** A goal-progress value's target: the value may pass it. */
  public const val TARGET: String = "target"

  public const val MONOCHROMATIC_IMAGE: String = "monochromaticImage"
  public const val SMALL_IMAGE: String = "smallImage"
  public const val PHOTO_IMAGE: String = "photoImage"

  /**
   * How many weighted elements the provider sent: elements from this index on weigh nothing, so a
   * provider sending fewer than the preview's three leaves no phantom elements behind.
   */
  public const val ELEMENT_COUNT: String = "elementCount"

  /** The most weighted elements a drawing reads from one slot. */
  public const val MAX_ELEMENTS: Int = 6

  /** The named value for [field] of complication [slot]. */
  public fun name(slot: Int, field: String): String = "watchface.complication.$slot.$field"

  /** The field name of weighted element [index]'s weight. */
  public fun elementWeight(index: Int): String = "element.$index.weight"

  /** The field name of weighted element [index]'s colour. */
  public fun elementColor(index: Int): String = "element.$index.color"

  /** Preview defaults: a ranged value 62 of 0–100, a goal 7 200 of 10 000, three elements. */
  public val previewNumbers: Map<String, Float> =
    linkedMapOf(
      VALUE to 62f,
      MIN to 0f,
      MAX to 100f,
      TARGET to 100f,
      ELEMENT_COUNT to 3f,
      elementWeight(0) to 3f,
      elementWeight(1) to 2f,
      elementWeight(2) to 1f,
    )

  /** The preview colour of weighted element [index]. */
  public fun previewElementColor(index: Int): Long = PREVIEW_COLORS[index % PREVIEW_COLORS.size]

  private val PREVIEW_COLORS = longArrayOf(0xFF4FC3F7, 0xFFFFB74D, 0xFF81C784, 0xFFE57373)

  /** A number [field] of [slot], at its preview default until the provider sets it. */
  public fun number(slot: Int, field: String): RemoteFloat =
    RemoteFloat.createNamedRemoteFloat(name(slot, field), previewNumbers[field] ?: 0f)

  /** A text [field] ([TEXT] or [TITLE]) of [slot]. */
  public fun text(slot: Int, field: String = TEXT): RemoteString =
    RemoteString.createNamedRemoteString(name(slot, field), if (field == TITLE) "" else "--")

  /** [slot]'s ranged value as a fraction of its range, 0–1. */
  public fun rangedFraction(slot: Int): RemoteFloat {
    val min = number(slot, MIN)
    return clamp(
      (number(slot, VALUE) - min) / max(number(slot, MAX) - min, 0.0001f),
      0f,
      1f,
    )
  }

  /** [slot]'s goal progress as a fraction of its target, 0–1 (a passed goal is full). */
  public fun goalFraction(slot: Int): RemoteFloat =
    clamp(number(slot, VALUE) / max(number(slot, TARGET), 0.0001f), 0f, 1f)

  /**
   * The weight of [slot]'s element [index]; 0 for an element at or past [ELEMENT_COUNT], one the
   * provider did not send, whatever its weight's preview default.
   */
  public fun weight(slot: Int, index: Int): RemoteFloat =
    number(slot, elementWeight(index)) *
      clamp(number(slot, ELEMENT_COUNT) - index.toFloat(), 0f, 1f)

  /** The colour of [slot]'s element [index]. */
  public fun color(slot: Int, index: Int): RemoteColor =
    RemoteColor.createNamedRemoteColor(
      name(slot, elementColor(index)),
      previewElementColor(index).toInt(),
    )

  /** An image [field] of [slot]: [MONOCHROMATIC_IMAGE], [SMALL_IMAGE] or [PHOTO_IMAGE]. */
  public fun image(slot: Int, field: String = MONOCHROMATIC_IMAGE): RemoteImageBitmap =
    RemoteImageBitmap.createNamedRemoteImageBitmap(name(slot, field), placeholder)

  // A faint disc until the provider sends the image, so a design shows where its icon goes.
  private val placeholder: ImageBitmap by lazy {
    ImageBitmap(16, 16).also { image ->
      Canvas(image).drawCircle(Offset(8f, 8f), 7f, Paint().apply { color = Color(0x66FFFFFF) })
    }
  }
}
