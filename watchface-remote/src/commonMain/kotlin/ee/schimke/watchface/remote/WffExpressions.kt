@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteBoolean
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.RemoteInt
import ee.schimke.composeai.rccreation.compose.state.RemoteString
import ee.schimke.composeai.rccreation.compose.state.abs
import ee.schimke.composeai.rccreation.compose.state.acos
import ee.schimke.composeai.rccreation.compose.state.asin
import ee.schimke.composeai.rccreation.compose.state.atan
import ee.schimke.composeai.rccreation.compose.state.atan2
import ee.schimke.composeai.rccreation.compose.state.cbrt
import ee.schimke.composeai.rccreation.compose.state.ceil
import ee.schimke.composeai.rccreation.compose.state.clamp
import ee.schimke.composeai.rccreation.compose.state.cos
import ee.schimke.composeai.rccreation.compose.state.exp
import ee.schimke.composeai.rccreation.compose.state.floor
import ee.schimke.composeai.rccreation.compose.state.ln
import ee.schimke.composeai.rccreation.compose.state.max
import ee.schimke.composeai.rccreation.compose.state.min
import ee.schimke.composeai.rccreation.compose.state.pow
import ee.schimke.composeai.rccreation.compose.state.randRange
import ee.schimke.composeai.rccreation.compose.state.rb
import ee.schimke.composeai.rccreation.compose.state.rf
import ee.schimke.composeai.rccreation.compose.state.round
import ee.schimke.composeai.rccreation.compose.state.rs
import ee.schimke.composeai.rccreation.compose.state.sign
import ee.schimke.composeai.rccreation.compose.state.sin
import ee.schimke.composeai.rccreation.compose.state.sqrt
import ee.schimke.composeai.rccreation.compose.state.tan
import ee.schimke.composeai.rccreation.compose.state.toDeg
import ee.schimke.composeai.rccreation.compose.state.toRad

/**
 * A Watch Face Format expression, parsed: what `<Transform value>`, `<Compare expression>`, a
 * `<Parameter expression>` and a numeric attribute written as an expression hold.
 */
internal sealed interface WffExpr {
  data class Num(val value: Double) : WffExpr

  data class Text(val value: String) : WffExpr

  /** A bracketed data source, `[SECOND]`, without its brackets. */
  data class Source(val name: String) : WffExpr

  data class Unary(val op: String, val operand: WffExpr) : WffExpr

  data class Binary(val op: String, val left: WffExpr, val right: WffExpr) : WffExpr

  /** `condition ? then : otherwise`. */
  data class Ternary(val condition: WffExpr, val then: WffExpr, val otherwise: WffExpr) : WffExpr

  data class Call(val name: String, val args: List<WffExpr>) : WffExpr
}

/** Why an expression could not be read or played; the message names the construct. */
internal class WffExpressionException(message: String) : Exception(message)

/**
 * Parses WFF's expression grammar: numbers, `'text'` / `"text"`, `[SOURCE]`s, `true` / `false`,
 * function calls, parentheses, unary `-` `+` `!` `~`, and the binary operators from loosest to
 * tightest: `?:`, `||`, `&&`, `|`, `^`, `&`, `==` `!=`, `<` `<=` `>` `>=`, `<<` `>>`, `+` `-`, `*`
 * `/` `%`.
 */
internal object WffExpressionParser {
  fun parse(text: String): WffExpr = Parser(text).parseAll()

  private class Parser(val text: String) {
    var at = 0

    fun parseAll(): WffExpr {
      val expression = ternary()
      skip()
      if (at != text.length) fail("unexpected `${text.substring(at)}`")
      return expression
    }

    private fun fail(message: String): Nothing =
      throw WffExpressionException("cannot read `$text`: $message")

    private fun skip() {
      while (at < text.length && text[at].isWhitespace()) at++
    }

    private fun peek(): Char? {
      skip()
      return text.getOrNull(at)
    }

    /** Consumes [token] when it is next and not the start of a longer operator in [unless]. */
    private fun match(token: String, vararg unless: String): Boolean {
      skip()
      if (!text.startsWith(token, at)) return false
      if (unless.any { text.startsWith(it, at) }) return false
      at += token.length
      return true
    }

    private fun ternary(): WffExpr {
      val condition = or()
      if (!match("?")) return condition
      val then = ternary()
      if (!match(":")) fail("a `?` without its `:`")
      return WffExpr.Ternary(condition, then, ternary())
    }

    private fun binaryLevel(
      next: () -> WffExpr,
      vararg ops: Pair<String, Array<String>>,
    ): WffExpr {
      var left = next()
      while (true) {
        val op = ops.firstOrNull { (token, unless) -> match(token, *unless) }?.first ?: return left
        left = WffExpr.Binary(op, left, next())
      }
    }

    private fun or() = binaryLevel(::and, "||" to emptyArray())

    private fun and() = binaryLevel(::bitOr, "&&" to emptyArray())

    private fun bitOr() = binaryLevel(::bitXor, "|" to arrayOf("||"))

    private fun bitXor() = binaryLevel(::bitAnd, "^" to emptyArray())

    private fun bitAnd() = binaryLevel(::equality, "&" to arrayOf("&&"))

    private fun equality() = binaryLevel(::relation, "==" to emptyArray(), "!=" to emptyArray())

    private fun relation() =
      binaryLevel(
        ::shift,
        "<=" to emptyArray(),
        ">=" to emptyArray(),
        "<" to arrayOf("<<"),
        ">" to arrayOf(">>"),
      )

    private fun shift() = binaryLevel(::sum, "<<" to emptyArray(), ">>" to emptyArray())

    private fun sum() = binaryLevel(::product, "+" to emptyArray(), "-" to emptyArray())

    private fun product() =
      binaryLevel(::unary, "*" to emptyArray(), "/" to emptyArray(), "%" to emptyArray())

    private fun unary(): WffExpr {
      for (op in listOf("!", "-", "+", "~")) {
        if (op == "!" && match("!", "!=")) return WffExpr.Unary("!", unary())
        if (op != "!" && match(op)) {
          val operand = unary()
          return if (op == "+") operand else WffExpr.Unary(op, operand)
        }
      }
      return atom()
    }

    private fun atom(): WffExpr {
      val c = peek() ?: fail("it ends early")
      return when {
        c == '(' -> {
          at++
          val inner = ternary()
          if (!match(")")) fail("a `(` without its `)`")
          inner
        }
        c == '[' -> {
          val end = text.indexOf(']', at)
          if (end < 0) fail("a `[` without its `]`")
          val name = text.substring(at + 1, end).trim()
          at = end + 1
          WffExpr.Source(name)
        }
        c == '\'' || c == '"' -> {
          val end = text.indexOf(c, at + 1)
          if (end < 0) fail("an unclosed quote")
          val value = text.substring(at + 1, end)
          at = end + 1
          WffExpr.Text(value)
        }
        c.isDigit() || c == '.' -> {
          val start = at
          while (at < text.length && (text[at].isDigit() || text[at] == '.')) at++
          // An exponent, `1e3` or `2.5E-2`.
          if (at < text.length && (text[at] == 'e' || text[at] == 'E')) {
            val mark = at
            at++
            if (at < text.length && (text[at] == '+' || text[at] == '-')) at++
            if (at < text.length && text[at].isDigit()) {
              while (at < text.length && text[at].isDigit()) at++
            } else {
              at = mark
            }
          }
          WffExpr.Num(text.substring(start, at).toDoubleOrNull() ?: fail("a bad number"))
        }
        c.isLetter() || c == '_' -> {
          val start = at
          while (at < text.length && (text[at].isLetterOrDigit() || text[at] == '_')) at++
          val name = text.substring(start, at)
          if (peek() != '(') {
            return when (name.lowercase()) {
              "true" -> WffExpr.Num(1.0)
              "false" -> WffExpr.Num(0.0)
              else -> fail("`$name` is neither a function call nor a source")
            }
          }
          at++
          val args = mutableListOf<WffExpr>()
          if (!match(")")) {
            while (true) {
              args += ternary()
              if (match(",")) continue
              if (match(")")) break
              fail("a call to $name without its `)`")
            }
          }
          WffExpr.Call(name, args)
        }
        else -> fail("unexpected `$c`")
      }
    }
  }
}

/** What an expression evaluates to, as Remote Compose plays it. */
internal sealed interface WffLive {
  /** A number. */
  class Num(val value: RemoteFloat) : WffLive

  /** A condition. */
  class Bool(val value: RemoteBoolean) : WffLive

  /** Text: a literal ([constant]) or a string the player computes. */
  class Text(val value: RemoteString, val constant: String? = null) : WffLive

  /**
   * A list configuration: its selected option's [index] into [options], the option ids, so `==
   * "dark"` compares the index with the option's.
   */
  class Choice(val index: RemoteFloat, val options: List<String>) : WffLive
}

/**
 * Compiles [WffExpr]s to Remote Compose expressions the player evaluates every frame. [sources]
 * resolves a bracketed data source (without brackets), or returns null for one Remote Compose has
 * no value for.
 */
internal class WffExpressionCompiler(private val sources: (String) -> WffLive?) {
  /** [text] as a number, or a [WffExpressionException] saying why it cannot be played. */
  fun number(text: String): RemoteFloat = number(compile(WffExpressionParser.parse(text)))

  /** [text] as a condition. */
  fun condition(text: String): RemoteBoolean = bool(compile(WffExpressionParser.parse(text)))

  /** [text] as whatever it evaluates to. */
  fun value(text: String): WffLive = compile(WffExpressionParser.parse(text))

  fun compile(expr: WffExpr): WffLive =
    when (expr) {
      is WffExpr.Num -> WffLive.Num(expr.value.toFloat().rf)
      is WffExpr.Text -> text(expr.value)
      is WffExpr.Source ->
        sources(expr.name)
          ?: throw WffExpressionException("source [${expr.name}] is not played by Remote Compose")
      is WffExpr.Unary -> unary(expr)
      is WffExpr.Binary -> binary(expr)
      is WffExpr.Ternary -> {
        val condition = bool(compile(expr.condition))
        val then = compile(expr.then)
        val otherwise = compile(expr.otherwise)
        if (then is WffLive.Text && otherwise is WffLive.Text) {
          WffLive.Text(condition.select(then.value, otherwise.value))
        } else {
          WffLive.Num(condition.select(number(then), number(otherwise)))
        }
      }
      is WffExpr.Call -> call(expr)
    }

  private fun text(value: String) = WffLive.Text(rsOf(value), value)

  private fun unary(expr: WffExpr.Unary): WffLive {
    val operand = compile(expr.operand)
    return when (expr.op) {
      "-" -> WffLive.Num(-number(operand))
      "!" -> WffLive.Bool(bool(operand).not())
      "~" -> WffLive.Num(number(operand).toRemoteInt().inv().toRemoteFloat())
      else -> throw WffExpressionException("`${expr.op}` is not an operator Remote Compose plays")
    }
  }

  private fun binary(expr: WffExpr.Binary): WffLive {
    val left = compile(expr.left)
    val right = compile(expr.right)
    return when (expr.op) {
      "+" ->
        if (left is WffLive.Text || right is WffLive.Text) {
          // `+` with text joins, as in WFF.
          val a = asText(left)
          val b = asText(right)
          if (a.constant != null && b.constant != null) text(a.constant + b.constant)
          else WffLive.Text(a.value + b.value)
        } else {
          WffLive.Num(number(left) + number(right))
        }
      "-" -> WffLive.Num(number(left) - number(right))
      "*" -> WffLive.Num(number(left) * number(right))
      "/" -> WffLive.Num(number(left) / number(right))
      "%" -> WffLive.Num(number(left) % number(right))
      "<" -> WffLive.Bool(number(left).isLessThan(number(right)))
      "<=" -> WffLive.Bool(number(left).isLessThanOrEqualTo(number(right)))
      ">" -> WffLive.Bool(number(left).isGreaterThan(number(right)))
      ">=" -> WffLive.Bool(number(left).isGreaterThanOrEqualTo(number(right)))
      "==" -> WffLive.Bool(equal(left, right))
      "!=" -> WffLive.Bool(equal(left, right).not())
      "&&" -> WffLive.Bool(bool(left).and(bool(right)))
      "||" -> WffLive.Bool(bool(left).or(bool(right)))
      // Bitwise on the operands' whole parts, as WFF's integers.
      "&" -> bitwise(left, right) { a, b -> a and b }
      "|" -> bitwise(left, right) { a, b -> a or b }
      "^" -> bitwise(left, right) { a, b -> a xor b }
      "<<" -> bitwise(left, right) { a, b -> a shl b }
      ">>" -> bitwise(left, right) { a, b -> a shr b }
      else -> throw WffExpressionException("`${expr.op}` is not an operator Remote Compose plays")
    }
  }

  private fun bitwise(
    left: WffLive,
    right: WffLive,
    op: (RemoteInt, RemoteInt) -> RemoteInt,
  ): WffLive =
    WffLive.Num(op(number(left).toRemoteInt(), number(right).toRemoteInt()).toRemoteFloat())

  /**
   * Equal as numbers; a list configuration against an option id by that option's index; anything
   * against `true` / `false` (or `TRUE`, a boolean setting's value) by truth; two texts as text.
   */
  private fun equal(a: WffLive, b: WffLive): RemoteBoolean {
    if (a is WffLive.Choice && b is WffLive.Text && b.constant != null) return chose(a, b.constant)
    if (b is WffLive.Choice && a is WffLive.Text && a.constant != null) return chose(b, a.constant)
    val aBool = (a as? WffLive.Text)?.constant?.let(::truth)
    val bBool = (b as? WffLive.Text)?.constant?.let(::truth)
    if (aBool != null && b !is WffLive.Text) return bool(b).isEqualTo(aBool.rb)
    if (bBool != null && a !is WffLive.Text) return bool(a).isEqualTo(bBool.rb)
    if (a is WffLive.Text && b is WffLive.Text) {
      if (a.constant != null && b.constant != null) {
        return a.constant.equals(b.constant, ignoreCase = true).rb
      }
      throw WffExpressionException("comparing computed text is not played by Remote Compose")
    }
    return number(a).isEqualTo(number(b))
  }

  private fun chose(choice: WffLive.Choice, option: String): RemoteBoolean {
    val index = choice.options.indexOf(option)
    if (index < 0) return false.rb
    return choice.index.isEqualTo(index.toFloat().rf)
  }

  private fun truth(text: String): Boolean? =
    when {
      text.equals("true", ignoreCase = true) -> true
      text.equals("false", ignoreCase = true) -> false
      else -> null
    }

  fun number(value: WffLive): RemoteFloat =
    when (value) {
      is WffLive.Num -> value.value
      is WffLive.Bool -> value.value.select(1f.rf, 0f.rf)
      is WffLive.Choice -> value.index
      is WffLive.Text ->
        value.constant?.let { text ->
          text.trim().toFloatOrNull()?.rf ?: truth(text)?.let { if (it) 1f.rf else 0f.rf }
        } ?: throw WffExpressionException("text is not a number Remote Compose can play")
    }

  fun bool(value: WffLive): RemoteBoolean =
    when (value) {
      is WffLive.Bool -> value.value
      is WffLive.Num -> value.value.isNotEqualTo(0f.rf)
      is WffLive.Choice -> value.index.isNotEqualTo(0f.rf)
      is WffLive.Text ->
        value.constant
          ?.let { text -> truth(text) ?: text.trim().toFloatOrNull()?.let { it != 0f } }
          ?.rb ?: throw WffExpressionException("text is not a condition Remote Compose can play")
    }

  fun asText(value: WffLive): WffLive.Text =
    when (value) {
      is WffLive.Text -> value
      else -> {
        val n = number(value)
        val constant = n.constantValueOrNull
        if (constant != null) text(numberText(constant))
        else WffLive.Text(WatchFaceTime.digits(n, 1))
      }
    }

  private fun call(expr: WffExpr.Call): WffLive {
    val name = expr.name.lowercase()
    if (name in TEXT_FUNCTIONS) return textCall(name, expr.args)
    val arity =
      ARITY[name] ?: throw WffExpressionException("$name() is not a function Remote Compose plays")
    if (expr.args.size != arity) {
      throw WffExpressionException("$name() takes $arity argument(s), not ${expr.args.size}")
    }
    val a = expr.args.map { number(compile(it)) }
    val result: RemoteFloat =
      when (name) {
        "round" -> round(a[0])
        "floor" -> floor(a[0])
        "ceil" -> ceil(a[0])
        "fract" -> a[0] - floor(a[0])
        "abs" -> abs(a[0])
        "sign" -> sign(a[0])
        "sqrt" -> sqrt(a[0])
        "cbrt" -> cbrt(a[0])
        "exp" -> exp(a[0])
        "expm1" -> exp(a[0]) - 1f
        // WFF's log is the natural logarithm, as Java's Math.log.
        "log" -> ln(a[0])
        "log2" -> ln(a[0]) / LN_2
        "log10" -> ln(a[0]) / LN_10
        "sin" -> sin(a[0])
        "cos" -> cos(a[0])
        "tan" -> tan(a[0])
        "asin" -> asin(a[0])
        "acos" -> acos(a[0])
        "atan" -> atan(a[0])
        "atan2" -> atan2(a[0], a[1])
        "deg" -> toDeg(a[0])
        "rad" -> toRad(a[0])
        "pow" -> pow(a[0], a[1])
        "min" -> min(a[0], a[1])
        "max" -> max(a[0], a[1])
        "clamp" -> clamp(a[0], a[1], a[2])
        else -> randRange(a[0], a[1]) // rand
      }
    return WffLive.Num(result)
  }

  /** WFF's text functions: text the player computes, or `textLength`'s number. */
  private fun textCall(name: String, args: List<WffExpr>): WffLive {
    fun arity(n: Int) {
      if (args.size != n) {
        throw WffExpressionException("$name() takes $n argument(s), not ${args.size}")
      }
    }
    fun pattern(index: Int): String =
      (compile(args[index]) as? WffLive.Text)?.constant
        ?: throw WffExpressionException("$name() needs a literal text pattern to be played")
    return when (name) {
      "subtext" -> {
        arity(3)
        val text = asText(compile(args[0]))
        val start = number(compile(args[1]))
        val end = number(compile(args[2]))
        val constant = text.constant
        val s = start.constantValueOrNull
        val e = end.constantValueOrNull
        if (constant != null && s != null && e != null) {
          val from = s.toInt().coerceIn(0, constant.length)
          text(constant.substring(from, e.toInt().coerceIn(from, constant.length)))
        } else {
          // Kept within the text, as the player cannot throw.
          val length = text.value.length.toRemoteFloat()
          val from = clamp(start, 0f.rf, length)
          val to = clamp(end, from, length)
          WffLive.Text(text.value.substring(from.toRemoteInt(), to.toRemoteInt()))
        }
      }
      "textlength" -> {
        arity(1)
        val text = asText(compile(args[0]))
        WffLive.Num(
          text.constant?.length?.toFloat()?.rf ?: text.value.length.toRemoteFloat(),
        )
      }
      "numberformat" -> {
        arity(2)
        WffLive.Text(wffNumberFormat(pattern(0), number(compile(args[1]))))
      }
      "icutext",
      "icubesttext" -> {
        if (args.size == 2) {
          throw WffExpressionException(
            "$name() of a timestamp is not played: Remote Compose has no epoch time in milliseconds",
          )
        }
        arity(1)
        val pattern = pattern(0)
        WffLive.Text(if (name == "icutext") wffIcuText(pattern) else wffIcuBestText(pattern))
      }
      else -> throw WffExpressionException("$name() is not a WFF function Remote Compose plays")
    }
  }

  companion object {
    private const val LN_2 = 0.6931472f
    private const val LN_10 = 2.3025851f

    /** The numeric functions Remote Compose plays, with how many arguments each takes. */
    private val ARITY: Map<String, Int> =
      listOf(
          "round",
          "floor",
          "ceil",
          "fract",
          "abs",
          "sign",
          "sqrt",
          "cbrt",
          "exp",
          "expm1",
          "log",
          "log2",
          "log10",
          "sin",
          "cos",
          "tan",
          "asin",
          "acos",
          "atan",
          "deg",
          "rad",
        )
        .associateWith { 1 } +
        listOf("atan2", "pow", "min", "max", "rand").associateWith { 2 } +
        ("clamp" to 3)

    /** WFF's text functions, compiled by [textCall]. */
    val TEXT_FUNCTIONS = setOf("numberformat", "icutext", "icubesttext", "subtext", "textlength")
  }
}

/** A literal string as a [RemoteString]. */
private fun rsOf(value: String): RemoteString = value.rs

/** [value] as WFF prints a number: whole numbers without a point. */
internal fun numberText(value: Float): String =
  if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e9f) value.toLong().toString()
  else value.toString()
