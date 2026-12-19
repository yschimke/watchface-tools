@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.common.TextFromFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.selectIfLt

/**
 * WFF's `numberFormat(pattern, value)`: [value] formatted with a `DecimalFormat` [pattern], as text
 * the player computes every frame.
 *
 * The pattern's digits (`#`, `0`), its grouping (`,` every 3 or 4 digits), its decimal point and
 * literal prefix and suffix text (`'quoted'` too) are played: zero-padded integers (`"00"`), a
 * fixed number of decimals (`"0.00"`) or at most so many (`"#.##"`, trailing zeros dropped; `#.#`
 * keeps an integer digit, `0.5`, and `#.0` does not, `.5`), rounded half to even as `DecimalFormat`
 * does: a constant exactly, in Double, at capture; a live value in the player's 32-bit floats,
 * where a tie made by float scaling can round up. A negative subpattern (`#;(#)`) gives a negative
 * value its own prefix and suffix, chosen live on the sign (without one, `-` and the positive
 * affixes); `%` and `‰` multiply by 100 and 1000. A currency sign or an exponent is not played, and
 * neither is zero padding together with grouping or a minimum of more than one decimal below a
 * larger maximum (`"0.00#"`): each throws a [WffExpressionException] that names it.
 */
internal fun wffNumberFormat(pattern: String, value: RemoteFloat): RemoteString {
  val spec = NumberPattern.parse(pattern)
  val scale = pow10(spec.maxFrac)
  // The value as a whole number of its last shown decimal, rounded half to even: exact while it
  // stays within a float's 24 bits.
  // The fraction is taken before any increment: adding 0.5 to a whole value of 2^23 or more
  // would itself round, to the next even number.
  val shown = if (spec.multiplier == 1f) value else value * spec.multiplier
  val constant = value.constantValueOrNull
  val n: RemoteFloat =
    if (constant != null) {
      // A constant is formatted at capture: rounded in Double, as DecimalFormat rounds the double,
      // so float scaling makes no false ties (1.015f * 100f is exactly 101.5f).
      val scaled = kotlin.math.abs(constant.toDouble() * spec.multiplier) * pow10(spec.maxFrac)
      val base = kotlin.math.floor(scaled)
      val rest = scaled - base
      val up = rest > 0.5 || (rest == 0.5 && base % 2.0 == 1.0)
      (base + if (up) 1.0 else 0.0).toFloat().rf
    } else {
      // The player has nothing finer than a 32-bit float, so a live value whose scaling lands
      // on a tie can round up where DecimalFormat's double would not.
      val scaled = abs(shown) * scale
      val base = floor(scaled)
      val rest = scaled - base
      val roundUp =
        rest.isGreaterThan(0.5f.rf).or(rest.isEqualTo(0.5f.rf).and((base % 2f).isEqualTo(1f.rf)))
      base + roundUp.select(1f.rf, 0f.rf)
    }
  val fraction = n % scale
  val whole = (n - fraction) / scale

  // With no decimals shown at least one digit is printed (`#` gives `0`); before a decimal point a
  // pattern without a required integer digit drops a zero (`#.0` gives `.5`).
  val alone = spec.integerText(whole, maxOf(1, spec.minInt))
  val integer =
    if (spec.minInt > 0) spec.integerText(whole, spec.minInt)
    else whole.isEqualTo(0f.rf).select("".rs, alone)

  fun withDecimals(shown: Int): RemoteString {
    if (shown == 0) return alone
    val digits = floor(fraction / pow10(spec.maxFrac - shown))
    return integer +
      ".".rs +
      digits.toRemoteStringWithPadding(
        shown.toShort(),
        0,
        TextFromFloat.PAD_PRE_ZERO or TextFromFloat.PAD_AFTER_NONE,
      )
  }

  // The fewest decimals, no fewer than the minimum, that drop only zeros.
  var body = withDecimals(spec.maxFrac)
  for (shown in spec.maxFrac - 1 downTo spec.minFrac) {
    body =
      (fraction % pow10(spec.maxFrac - shown)).isEqualTo(0f.rf).select(withDecimals(shown), body)
  }
  fun around(prefix: String, suffix: String): RemoteString {
    var text = body
    if (prefix.isNotEmpty()) text = prefix.rs + text
    if (suffix.isNotEmpty()) text += suffix.rs
    return text
  }
  // A negative value, -0.4 rounded to `0` included, takes the negative subpattern's affixes.
  return selectIfLt(
    shown,
    0f.rf,
    around(spec.negativePrefix, spec.negativeSuffix),
    around(spec.prefix, spec.suffix),
  )
}

/**
 * [value]'s digits, zero-padded to at least [width]: unlike [WatchFaceTime.digits], a number with
 * more digits than [width] keeps them all, as ICU and `DecimalFormat` widths are minimums.
 */
private fun atLeastDigits(value: RemoteFloat, width: Int, flags: Int = 0): RemoteString {
  val plain =
    value.toRemoteStringWithPadding(
      NumberPattern.INTEGER_WIDTH.toShort(),
      0,
      TextFromFloat.PAD_PRE_NONE or TextFromFloat.PAD_AFTER_NONE or flags,
    )
  if (width <= 1) return plain
  val padded =
    value.toRemoteStringWithPadding(
      width.toShort(),
      0,
      TextFromFloat.PAD_PRE_ZERO or TextFromFloat.PAD_AFTER_NONE,
    )
  return abs(value).isGreaterThanOrEqualTo(pow10(width).rf).select(plain, padded)
}

/**
 * The text quoted from the `'` at [start] in [pattern], where `''` is an apostrophe (`'o''clock'`
 * is `o'clock`), and the index after its closing quote.
 */
private fun quotedText(pattern: String, start: Int): Pair<String, Int> {
  val text = StringBuilder()
  var index = start + 1
  while (index < pattern.length) {
    val c = pattern[index]
    if (c == '\'') {
      if (pattern.getOrNull(index + 1) != '\'') return text.toString() to index + 1
      index++
    }
    text.append(c)
    index++
  }
  return text.toString() to index
}

private fun pow10(n: Int): Float {
  var p = 1f
  repeat(n) { p *= 10f }
  return p
}

/** A `DecimalFormat` pattern, the parts of it that [wffNumberFormat] plays. */
private class NumberPattern(
  val prefix: String,
  val suffix: String,
  /** The negative subpattern's prefix and suffix: `-` and the positive ones without a `;`. */
  val negativePrefix: String,
  val negativeSuffix: String,
  /** 100 for `%`, 1000 for `‰`, else 1. */
  val multiplier: Float,
  val minInt: Int,
  val grouping: Int,
  val minFrac: Int,
  val maxFrac: Int,
) {
  /** The integer part [whole], at least [minInt] digits, grouped every [grouping] digits. */
  fun integerText(whole: RemoteFloat, minDigits: Int): RemoteString {
    val groupFlag =
      when (grouping) {
        3 -> TextFromFloat.GROUPING_BY3
        4 -> TextFromFloat.GROUPING_BY4
        else -> TextFromFloat.GROUPING_NONE
      }
    return atLeastDigits(whole, minDigits, groupFlag)
  }

  companion object {
    /** Wide enough for every digit a float holds, and its grouping separators. */
    const val INTEGER_WIDTH = 15

    /** The most decimals played: a float holds no more. */
    const val MAX_DECIMALS = 6

    fun parse(pattern: String): NumberPattern {
      fun fail(why: String): Nothing =
        throw WffExpressionException("numberFormat() pattern `$pattern`: $why is not played")
      val subpatterns = splitUnquoted(pattern)
      if (subpatterns.size > 2) fail("more than one `;`")
      val positive = Part.parse(subpatterns[0], ::fail)
      // Only the negative subpattern's prefix and suffix are used; its digits are the positive's.
      val negative = subpatterns.getOrNull(1)?.let { Part.parse(it, ::fail) }
      val number = positive.number
      if (number.isEmpty()) fail("a pattern without digits")
      val pieces = number.split('.')
      if (pieces.size > 2) fail("more than one decimal point")
      val integer = pieces[0]
      val fraction = pieces.getOrElse(1) { "" }
      if (',' in fraction) fail("grouping after the decimal point")
      var minInt = integer.count { it == '0' }
      val grouping = integer.lastIndexOf(',').let { if (it < 0) 0 else integer.length - it - 1 }
      if (',' in integer && grouping !in setOf(3, 4)) fail("grouping by $grouping digits")
      if (grouping > 0 && minInt > 1) fail("zero padding with grouping")
      var minFrac = fraction.count { it == '0' }
      // As DecimalFormat reads a pattern with a point but no `0`: the last integer `#` becomes `0`
      // (`#.##` is `0.##`, 0.5 is `0.5`), or with no integer `#` the first decimal does (`.##` is
      // `.0#`). `#.0` keeps no integer digit: 0.5 is `.5`.
      if ('.' in number && '0' !in number && '#' in number) {
        if ('#' in integer) minInt = 1 else minFrac = 1
      }
      val maxFrac = fraction.length
      if (maxFrac > MAX_DECIMALS) fail("more than $MAX_DECIMALS decimals")
      if (minFrac > 1 && maxFrac > minFrac) fail("at least $minFrac and at most $maxFrac decimals")
      val multipliers = listOfNotNull(positive.multiplier, negative?.multiplier).distinct()
      if (multipliers.size > 1) fail("both a percent and a per-mille sign")
      return NumberPattern(
        prefix = positive.prefix,
        suffix = positive.suffix,
        negativePrefix = negative?.prefix ?: ("-" + positive.prefix),
        negativeSuffix = negative?.suffix ?: positive.suffix,
        multiplier = multipliers.singleOrNull() ?: 1f,
        minInt = minInt,
        grouping = grouping,
        minFrac = minFrac,
        maxFrac = maxFrac,
      )
    }

    /** [pattern] split at each `;` outside quotes. */
    private fun splitUnquoted(pattern: String): List<String> {
      val parts = mutableListOf<String>()
      var quoted = false
      var from = 0
      for ((index, c) in pattern.withIndex()) {
        if (c == '\'') quoted = !quoted
        if (c == ';' && !quoted) {
          parts += pattern.substring(from, index)
          from = index + 1
        }
      }
      parts += pattern.substring(from)
      return parts
    }
  }

  /** One subpattern: its prefix, digits, suffix, and the `%` / `‰` multiplier it carries. */
  private class Part(
    val prefix: String,
    val number: String,
    val suffix: String,
    val multiplier: Float?,
  ) {
    companion object {
      fun parse(text: String, fail: (String) -> Nothing): Part {
        val prefix = StringBuilder()
        val number = StringBuilder()
        val suffix = StringBuilder()
        var multiplier: Float? = null
        var part = 0 // 0 prefix, 1 number, 2 suffix
        var index = 0
        fun literal(c: Char) {
          if (part == 1) part = 2
          (if (part == 0) prefix else suffix).append(c)
        }
        fun scale(by: Float, c: Char) {
          if (multiplier != null) fail("more than one percent or per-mille sign")
          multiplier = by
          literal(c)
        }
        while (index < text.length) {
          val c = text[index]
          when {
            c == '\'' -> {
              if (text.getOrNull(index + 1) == '\'') {
                literal('\'')
                index += 2
                continue
              }
              val (quoted, next) = quotedText(text, index)
              for (q in quoted) literal(q)
              index = next
              continue
            }
            c in "#0,." -> {
              if (part == 2) fail("a digit after the suffix")
              part = 1
              number.append(c)
            }
            c == '%' -> scale(100f, c)
            c == '\u2030' -> scale(1000f, c)
            c == '\u00A4' -> fail("a currency sign")
            c == 'E' && part == 1 -> fail("an exponent (`E`)")
            c.isDigit() -> fail("the digit `$c`")
            else -> literal(c)
          }
          index++
        }
        return Part(prefix.toString(), number.toString(), suffix.toString(), multiplier)
      }
    }
  }
}

/**
 * WFF's `icuText(pattern)`: the current time formatted with an ICU date [pattern], in English as
 * the module's other names are. Played letters: `G`, `y` (`yy` two digits), `M`/`L` (number, `MMM`
 * short name, `MMMM` full, `MMMMM` initial), `d`, `D`, `E` (`EEEE` full, `EEEEE` initial, `EEEEEE`
 * two letters), `c` from `ccc`, `a`, `h`, `H`, `k`, `K`, `m`, `s` and `S` to milliseconds; `'…'`
 * quotes text. Any other letter throws a [WffExpressionException] naming it.
 */
internal fun wffIcuText(pattern: String): RemoteString {
  val t = WatchFaceTime
  var result: RemoteString? = null
  fun append(part: RemoteString) {
    result = result?.plus(part) ?: part
  }
  val literal = StringBuilder()
  fun flush() {
    if (literal.isNotEmpty()) append(literal.toString().rs)
    literal.clear()
  }
  fun fail(why: String): Nothing =
    throw WffExpressionException("icuText() pattern `$pattern`: $why is not played")
  // A width is a minimum; only `yy` cuts the year, below.
  fun number(value: RemoteFloat, run: Int) = atLeastDigits(value, run)
  fun name(full: RemoteString, short: RemoteString, run: Int): RemoteString =
    when {
      run <= 3 -> short
      run == 4 -> full
      run == 5 -> full.substring(0, 1)
      else -> full.substring(0, 2)
    }
  var index = 0
  while (index < pattern.length) {
    val c = pattern[index]
    if (c == '\'') {
      if (pattern.getOrNull(index + 1) == '\'') {
        literal.append('\'')
        index += 2
        continue
      }
      val (quoted, next) = quotedText(pattern, index)
      literal.append(quoted)
      index = next
      continue
    }
    if (!(c in 'a'..'z' || c in 'A'..'Z')) {
      literal.append(c)
      index++
      continue
    }
    var run = 1
    while (index + run < pattern.length && pattern[index + run] == c) run++
    val part: RemoteString =
      when (c) {
        'G' ->
          when {
            run <= 3 -> "AD".rs
            run == 4 -> "Anno Domini".rs
            else -> "A".rs
          }
        'y' ->
          when (run) {
            1 -> number(t.year(), 1)
            2 -> number(t.year() % 100f, 2)
            else -> number(t.year(), run)
          }
        'M',
        'L' -> if (run <= 2) number(t.month(), run) else name(t.monthName(), t.monthShort(), run)
        'd' -> if (run <= 2) number(t.dayOfMonth(), run) else fail("`$c` ${run} wide")
        'D' -> if (run <= 3) number(t.dayOfYear(), run) else fail("`$c` ${run} wide")
        'E' -> name(t.dayOfWeekName(), t.dayOfWeekShort(), run)
        'c' ->
          if (run >= 3) name(t.dayOfWeekName(), t.dayOfWeekShort(), run)
          else fail("the numeric local day of the week `$c`")
        'a' -> if (run <= 4) t.amPm() else t.amPm(short = true).lowercase()
        'h' -> if (run <= 2) number(t.hour12(), run) else fail("`$c` ${run} wide")
        'H' -> if (run <= 2) number(t.hour24(), run) else fail("`$c` ${run} wide")
        'k' ->
          if (run <= 2) number((t.hour24() + 23f) % 24f + 1f, run) else fail("`$c` ${run} wide")
        'K' -> if (run <= 2) number(t.hour24() % 12f, run) else fail("`$c` ${run} wide")
        'm' -> if (run <= 2) number(t.minute(), run) else fail("`$c` ${run} wide")
        's' -> if (run <= 2) number(floor(t.second()), run) else fail("`$c` ${run} wide")
        'S' ->
          if (run <= 3) number(floor(t.millisecond() / pow10(3 - run)), run)
          else fail("`$c` ${run} wide")
        else -> fail("the letter `$c`")
      }
    flush()
    append(part)
    index += run
  }
  flush()
  return result ?: "".rs
}

/**
 * WFF's `icuBestText(skeleton)`: the ICU pattern English (`en_US`) gives for a date and time
 * [skeleton], as `DateTimePatternGenerator.getBestPattern` would, then [wffIcuText]. The skeleton's
 * date fields (`y`, `M`/`L`, `d`, `E`) and time fields (`h`, `H`, `j`, `m`, `s`, `a`) are matched
 * to CLDR's English formats, widened to the skeleton's widths, and joined `date, time`. A skeleton
 * with other fields, or a combination English has no format for, throws a [WffExpressionException].
 */
internal fun wffIcuBestText(skeleton: String): RemoteString = wffIcuText(icuBestPattern(skeleton))

/** The English pattern for an ICU [skeleton]; see [wffIcuBestText]. */
internal fun icuBestPattern(skeleton: String): String {
  fun fail(why: String): Nothing =
    throw WffExpressionException("icuBestText() skeleton `$skeleton`: $why is not played")
  val widths = linkedMapOf<Char, Int>()
  for (c in skeleton) {
    if (!(c in 'a'..'z' || c in 'A'..'Z')) continue
    val field =
      when (c) {
        'L' -> 'M'
        'c' -> 'E'
        'j' -> 'h'
        else -> c
      }
    if (field !in "yMdEahHms") fail("the field `$c`")
    widths[field] = (widths[field] ?: 0) + 1
  }
  val month = widths['M'] ?: 0
  fun key(fields: String) = buildString {
    for (f in fields) {
      val w = widths[f] ?: continue
      // A month name is looked up as `MMM` and widened after; a number as `M`.
      append(if (f == 'M') (if (w <= 2) "M" else "MMM") else "$f")
    }
  }
  val dateKey = key("yMEd")
  val hour = if ('H' in widths) "H" else if ('h' in widths) "h" else ""
  val timeKey = hour + (if ('m' in widths) "m" else "") + (if ('s' in widths) "s" else "")
  if (timeKey.isEmpty() && 'a' in widths) fail("`a` without an hour")

  val joined = EN_FORMATS[dateKey + timeKey]
  val pattern =
    when {
      joined != null -> joined
      timeKey.isEmpty() -> EN_FORMATS[dateKey] ?: fail("the date fields `$dateKey`")
      dateKey.isEmpty() -> EN_FORMATS[timeKey] ?: fail("the time fields `$timeKey`")
      else ->
        (EN_FORMATS[dateKey] ?: fail("the date fields `$dateKey`")) +
          ", " +
          (EN_FORMATS[timeKey] ?: fail("the time fields `$timeKey`"))
    }
  return widen(pattern, widths, month)
}

/**
 * [pattern] with its text fields widened to the skeleton's: `MMMM` for a full month name, `EEEE`
 * for a full day name, a padded day or year, as ICU's pattern generator adjusts them.
 */
private fun widen(pattern: String, widths: Map<Char, Int>, month: Int): String = buildString {
  var index = 0
  var quoted = false
  while (index < pattern.length) {
    val c = pattern[index]
    if (c == '\'') {
      quoted = !quoted
      append(c)
      index++
      continue
    }
    var run = 1
    while (!quoted && index + run < pattern.length && pattern[index + run] == c) run++
    val wanted =
      when {
        quoted -> null
        (c == 'M' || c == 'L') && run >= 3 && month >= 4 -> month
        (c == 'M' || c == 'L') && run < 3 && month in 1..2 -> month
        (c == 'E' || c == 'c') && (widths['E'] ?: 0) >= 4 -> widths['E']
        c == 'd' -> widths['d']
        c == 'y' -> widths['y']
        else -> null
      }
    repeat(wanted ?: run) { append(c) }
    index += run
  }
}

/** CLDR's English (`en`) available formats, keyed by canonical skeleton. */
private val EN_FORMATS: Map<String, String> =
  mapOf(
    "d" to "d",
    "E" to "ccc",
    "Ed" to "d E",
    "M" to "L",
    "Md" to "M/d",
    "MEd" to "E, M/d",
    "MMM" to "LLL",
    "MMMd" to "MMM d",
    "MMMEd" to "E, MMM d",
    "y" to "y",
    "yM" to "M/y",
    "yMd" to "M/d/y",
    "yMEd" to "E, M/d/y",
    "yMMM" to "MMM y",
    "yMMMd" to "MMM d, y",
    "yMMMEd" to "E, MMM d, y",
    "h" to "h a",
    "H" to "HH",
    "hm" to "h:mm a",
    "Hm" to "HH:mm",
    "hms" to "h:mm:ss a",
    "Hms" to "HH:mm:ss",
    "ms" to "mm:ss",
    "m" to "m",
    "s" to "s",
    "Ehm" to "E h:mm a",
    "EHm" to "E HH:mm",
    "Ehms" to "E h:mm:ss a",
    "EHms" to "E HH:mm:ss",
  )
