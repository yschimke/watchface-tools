@file:Suppress("RestrictedApi")

package ee.schimke.watchface.remote

import ee.schimke.composeai.rccreation.compose.state.RemoteColor
import ee.schimke.composeai.rccreation.compose.state.RemoteFloat
import ee.schimke.composeai.rccreation.compose.state.rf
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * A design's user configurations, played live: each is a named value a host sets
 * ([WatchFaceData.configuration]) whose default is the declared default, so a host switches a theme
 * or a layout without capturing the face again.
 *
 * - a list configuration is its selected option's index, 0 for the first option;
 * - a boolean configuration is 1 or 0;
 * - a colour configuration is its selected option's index too, and each of its colours
 *   `[CONFIGURATION.<id>.<n>]` a named colour ([WatchFaceData.configurationColor]) that follows the
 *   index until the host sets the colour itself.
 */
internal class Configurations(private val declared: Map<String, Declaration>) {
  enum class Kind {
    LIST,
    BOOLEAN,
    COLOR,
    PHOTOS,
  }

  /** One declared configuration: its option ids in order and the default's index among them. */
  class Declaration(
    val id: String,
    val kind: Kind,
    val options: List<String>,
    val defaultIndex: Int,
    /** A colour configuration's colours, per option. */
    val colors: List<List<Long>> = emptyList(),
  ) {
    val defaultOption: String?
      get() = options.getOrNull(defaultIndex)
  }

  operator fun get(id: String): Declaration? = declared[id]

  /** Colour [index] of [configuration]'s default option, as the canvas shows it. */
  fun color(configuration: String, index: Int): Long? =
    declared[configuration]?.let { it.colors.getOrNull(it.defaultIndex)?.getOrNull(index) }

  /** The id of [configuration]'s default option (`TRUE` / `FALSE` for a boolean). */
  fun default(configuration: String): String? = declared[configuration]?.defaultOption

  /** The named value [id] plays from, or null for an undeclared configuration. */
  fun value(id: String): RemoteFloat? {
    val declaration = declared[id] ?: return null
    if (declaration.kind == Kind.PHOTOS) return null
    return RemoteFloat.createNamedRemoteFloat(
      WatchFaceData.configuration(id),
      declaration.defaultIndex.toFloat(),
    )
  }

  /** Whether [option] of configuration [id] is the selected one, as a condition. */
  fun selected(
    id: String,
    option: String,
  ): ee.schimke.composeai.rccreation.compose.state.RemoteBoolean? =
    declared[id]?.let { declaration ->
      val value = value(id) ?: return null
      when (declaration.kind) {
        Kind.BOOLEAN ->
          if (option.equals("TRUE", ignoreCase = true)) value.isGreaterThan(0.5f.rf)
          else value.isLessThanOrEqualTo(0.5f.rf)
        else -> {
          val index = declaration.options.indexOf(option)
          if (index < 0) null else value.isEqualTo(index.toFloat().rf)
        }
      }
    }

  /** `[CONFIGURATION.<id>]` in an expression. */
  fun live(id: String): WffLive? {
    val declaration = declared[id] ?: return null
    val value = value(id) ?: return null
    return when (declaration.kind) {
      Kind.BOOLEAN -> WffLive.Bool(value.isGreaterThan(0.5f.rf))
      else -> WffLive.Choice(value, declaration.options)
    }
  }

  /**
   * Colour [index] of colour configuration [id], a named colour that follows the selected option,
   * or null when [id] declares no such colour.
   */
  fun remoteColor(id: String, index: Int): RemoteColor? {
    val declaration = declared[id]?.takeIf { it.kind == Kind.COLOR } ?: return null
    val colors = declaration.colors.map { option -> option.getOrNull(index) ?: option.lastOrNull() }
    val fallback = colors.getOrNull(declaration.defaultIndex) ?: return null
    val selected = value(id)!!
    // The selected option's colour; the default's for an index no option has.
    val following =
      colors.indices.fold(RemoteColor(fallback.toInt())) { acc, option ->
        val color = colors[option] ?: return@fold acc
        selected.isEqualTo(option.toFloat().rf).select(RemoteColor(color.toInt()), acc)
      }
    return RemoteColor.createNamedRemoteColor(
      WatchFaceData.configurationColor(id, index),
      following,
    )
  }

  companion object {
    /** The configurations [scene] declares outside its drawing (`face`, `faceAfter`, …). */
    fun from(scene: WatchFaceNode): Configurations {
      val declared = mutableMapOf<String, Declaration>()
      fun visit(node: WatchFaceNode) {
        val id = node.properties["id"]
        val stated = node.properties["defaultValue"]?.takeIf { it.isNotBlank() }
        fun indexOf(options: List<String>) = stated?.let(options::indexOf)?.takeIf { it >= 0 } ?: 0
        when (node.component) {
          "wff/list-configuration" -> {
            val options =
              node.slots["options"]
                .orEmpty()
                .filter { it.component == "wff/list-option" }
                .mapNotNull { it.properties["id"] }
            if (id != null) declared[id] = Declaration(id, Kind.LIST, options, indexOf(options))
          }
          "wff/boolean-configuration" ->
            if (id != null) {
              // An omitted default is TRUE.
              val default = if (stated.equals("FALSE", ignoreCase = true)) 0 else 1
              declared[id] = Declaration(id, Kind.BOOLEAN, listOf("FALSE", "TRUE"), default)
            }
          "wff/color-configuration" ->
            if (id != null) {
              val options = node.slots["options"].orEmpty().filter { it.properties["id"] != null }
              val ids = options.map { it.properties["id"]!! }
              val colors = options.map { option ->
                option.properties["colors"]
                  ?.split(' ')
                  ?.filter { it.isNotBlank() }
                  ?.mapNotNull(::parseColor)
                  .orEmpty()
              }
              declared[id] = Declaration(id, Kind.COLOR, ids, indexOf(ids), colors)
            }
          "wff/photos-configuration" ->
            if (id != null) declared[id] = Declaration(id, Kind.PHOTOS, emptyList(), 0)
        }
        node.slots.values.flatten().forEach(::visit)
      }
      scene.slots.filterKeys { it != "content" }.values.flatten().forEach(::visit)
      return Configurations(declared)
    }
  }
}

/**
 * Colours that name a configuration's colour, for the `rc/…` components: they take their colours as
 * plain ARGB `Long`s, so a `[CONFIGURATION.<id>.<n>]` colour reaches them as a token, the colour's
 * default ARGB in the low 32 bits with a flag and an id above them. [paint] turns a token back into
 * the named colour, so every component that paints through it follows the setting. A component that
 * works on the ARGB itself goes through [derived] ([shade], [withAlpha], [fade]): an ambient blend
 * re-blends the derived colours, so it stays live; a configuration's colour keeps its default.
 */
internal object ConfigurationColors {
  private const val FLAG = 1L shl 62
  private const val ID_MASK = 0x3FFF_FFFFL

  /** Every registration, as one immutable value swapped whole, so ids and closures agree. */
  private class Registry(
    val byName: Map<String, Int> = emptyMap(),
    val entries: List<Entry> = emptyList(),
  )

  /** A token's colour, and how to derive a token from it by an ARGB operation, if it can. */
  private class Entry(val make: () -> RemoteColor, val derive: (((Long) -> Long) -> Long)?)

  // Captures run concurrently: a registration publishes its id and closure in one compare-and-set.
  @OptIn(ExperimentalAtomicApi::class) private val registry = AtomicReference(Registry())

  /**
   * The token for the named colour [make] builds, its static default [argb]. [derive] makes the
   * token of the colour an ARGB operation turns it into; without it the operation applies to
   * [argb].
   */
  @OptIn(ExperimentalAtomicApi::class)
  fun token(
    name: String,
    argb: Long,
    derive: (((Long) -> Long) -> Long)? = null,
    make: () -> RemoteColor,
  ): Long {
    var id: Int
    while (true) {
      val current = registry.load()
      id = current.byName[name] ?: current.entries.size
      if (name in current.byName) break
      val next = Registry(current.byName + (name to id), current.entries + Entry(make, derive))
      if (registry.compareAndSet(current, next)) break
    }
    return FLAG or ((id.toLong() and ID_MASK) shl 32) or (argb and 0xFFFFFFFFL)
  }

  /** [color] as paint takes it: the named colour for a token, else the constant. */
  @OptIn(ExperimentalAtomicApi::class)
  fun remote(color: Long): RemoteColor {
    if (color and FLAG == 0L) return RemoteColor(color.toInt())
    val id = ((color ushr 32) and ID_MASK).toInt()
    return registry.load().entries.getOrNull(id)?.make?.invoke() ?: RemoteColor(color.toInt())
  }

  /**
   * [color] changed by [op], an operation on ARGB: for a token that can derive, the token of the
   * changed colour (an ambient blend of both sides changed), else [op] of its ARGB.
   */
  @OptIn(ExperimentalAtomicApi::class)
  fun derived(color: Long, op: (Long) -> Long): Long {
    if (color and FLAG == 0L) return op(color)
    val id = ((color ushr 32) and ID_MASK).toInt()
    val derive = registry.load().entries.getOrNull(id)?.derive
    return derive?.invoke(op) ?: op(color and 0xFFFFFFFFL)
  }
}
