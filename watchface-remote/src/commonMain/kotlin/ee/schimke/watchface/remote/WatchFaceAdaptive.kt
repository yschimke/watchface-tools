package ee.schimke.watchface.remote

/**
 * What a face tells its host about its layout states (`adaptive.json`, published beside the
 * document): whether it takes part in editing and the settings an editor steps through, the insets
 * it moves out of the way of, the complication slots it may expand, and the named values it reads,
 * highest priority first. A host reads it to know which slots it may expand and the largest inset
 * the face makes room for. A larger inset is still allowed; the system's strip then covers content,
 * as it does on a face with no layout states.
 *
 * See `docs/design/adaptive-layout.md` §3.2.
 */
public class WatchFaceAdaptive(
  /** The bottom inset the face makes room for, or null when nothing moves for it. */
  public val insetBottom: Inset? = null,
  /** The complication slots the face may expand, by slot id. */
  public val expandable: List<Expandable> = emptyList(),
  /** How the face takes part in editing, or null when nothing changes for it. */
  public val editing: Editing? = null,
) {
  /**
   * The face's editing poses: [settings] are the user-style settings an editor steps through, each
   * at its index in `watchface.editing.setting`, moved into in [durationMs].
   */
  public data class Editing(public val settings: List<String>, public val durationMs: Int)

  /** An inset the face's poses are [authored] for, in face pixels, moved in [durationMs]. */
  public data class Inset(public val authored: Float, public val durationMs: Int) {
    /** The largest inset the face makes room for: its poses land at [authored]. */
    public val max: Float
      get() = authored
  }

  /** A complication [slot] the host may expand, moved into its expanded pose in [durationMs]. */
  public data class Expandable(public val slot: Int, public val durationMs: Int)

  /**
   * The channels the face reads, highest priority first: editing (the session, the focused slot and
   * the setting), the inset, then slots by slot id.
   */
  public val channels: List<String>
    get() =
      (if (editing != null) listOf("editing", "editing.slot", "editing.setting") else emptyList()) +
        listOfNotNull(insetBottom?.let { WatchFaceStates.INSET_BOTTOM_ID }) +
        expandable.map { WatchFaceStates.expandedId(it.slot) }

  /** True when the face has no layout state a host can drive. */
  public val isEmpty: Boolean
    get() = insetBottom == null && expandable.isEmpty() && editing == null

  /** `adaptive.json`: keys in a fixed order, so the file diffs cleanly. */
  public fun toJson(): String = buildString {
    append("{\n")
    val entries = mutableListOf<String>()
    insetBottom?.let {
      entries +=
        "  \"insets\": { \"bottom\": { \"authored\": ${number(it.authored)}, " +
          "\"max\": ${number(it.max)}, \"durationMs\": ${it.durationMs} } }"
    }
    if (expandable.isNotEmpty()) {
      entries +=
        expandable.joinToString(", ", "  \"expandable\": [ ", " ]") {
          "{ \"slot\": ${it.slot}, \"durationMs\": ${it.durationMs} }"
        }
    }
    editing?.let {
      entries +=
        "  \"editing\": { \"settings\": " +
          it.settings.joinToString(", ", "[", "]") { name -> "\"${escape(name)}\"" } +
          ", \"durationMs\": ${it.durationMs} }"
    }
    entries += channels.joinToString(", ", "  \"channels\": [", "]") { "\"$it\"" }
    append(entries.joinToString(",\n"))
    append("\n}\n")
  }

  override fun equals(other: Any?): Boolean =
    other is WatchFaceAdaptive &&
      other.insetBottom == insetBottom &&
      other.expandable == expandable &&
      other.editing == editing

  override fun hashCode(): Int =
    (31 * insetBottom.hashCode() + expandable.hashCode()) * 31 + editing.hashCode()

  override fun toString(): String =
    "WatchFaceAdaptive(insetBottom=$insetBottom, expandable=$expandable, editing=$editing)"

  public companion object {
    /**
     * The metadata for a design [scene]: each layout state an `rc/state-variant` names, with the
     * heights and durations its `rc/layout-states` sets. States this build does not know are left
     * out, as the player leaves them at rest.
     */
    public fun of(scene: WatchFaceNode): WatchFaceAdaptive {
      val declared = DeclaredStates.of(scene)
      val ids = declared.ids.toSet()
      return WatchFaceAdaptive(
        insetBottom =
          if (WatchFaceStates.INSET_BOTTOM_ID in ids) {
            Inset(declared.insetBottom, declared.insetDurationMillis)
          } else null,
        expandable =
          ids.mapNotNull(WatchFaceStates::expandedSlot).distinct().sorted().map {
            Expandable(it, declared.expandedDurationMillis)
          },
        editing =
          if (declared.editable) Editing(declared.editingSettings, declared.editingDurationMillis)
          else null,
      )
    }

    /** [text] inside a JSON string. */
    private fun escape(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")

    /** A whole number without its `.0`, as a design writes it. */
    private fun number(value: Float): String =
      if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
  }
}
