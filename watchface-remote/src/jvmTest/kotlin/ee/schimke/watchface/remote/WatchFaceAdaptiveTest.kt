package ee.schimke.watchface.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatchFaceAdaptiveTest {
  private fun scene(vararg content: WatchFaceNode) =
    WatchFaceNode("scene", "wff/scene", emptyMap(), mapOf("content" to content.toList()))

  private fun variant(state: String) =
    WatchFaceNode("v-$state", "rc/state-variant", mapOf("state" to state, "y" to "0"))

  private fun group(vararg variants: WatchFaceNode) =
    WatchFaceNode("g", "wff/group", emptyMap(), mapOf("content" to variants.toList()))

  @Test
  fun aFaceWithoutStatesHasNothingForTheHost() {
    val adaptive = WatchFaceAdaptive.of(scene(group()))
    assertTrue(adaptive.isEmpty)
    assertEquals("{\n  \"channels\": []\n}\n", adaptive.toJson())
  }

  @Test
  fun itListsTheStatesTheVariantsNameWithTheirDeclaredTimings() {
    val adaptive =
      WatchFaceAdaptive.of(
        scene(
          WatchFaceNode(
            "states",
            "rc/layout-states",
            mapOf(
              "insetBottom" to "120",
              "insetDurationMs" to "200",
              "expandedDurationMs" to "500",
            ),
          ),
          group(variant("complication.3.expanded"), variant("inset.bottom")),
          group(variant("complication.1.expanded"), variant("complication.3.expanded")),
          group(variant("inset.top")), // not a state this build reads: left out
        ),
      )
    assertEquals(
      WatchFaceAdaptive(
        WatchFaceAdaptive.Inset(120f, 200),
        listOf(WatchFaceAdaptive.Expandable(1, 500), WatchFaceAdaptive.Expandable(3, 500)),
      ),
      adaptive,
    )
    assertEquals(
      """
      {
        "insets": { "bottom": { "authored": 120, "max": 120, "durationMs": 200 } },
        "expandable": [ { "slot": 1, "durationMs": 500 }, { "slot": 3, "durationMs": 500 } ],
        "channels": ["inset.bottom", "complication.1.expanded", "complication.3.expanded"]
      }
      """
        .trimIndent() + "\n",
      adaptive.toJson(),
    )
  }

  @Test
  fun aDeclarationWithoutVariantsClaimsNoInset() {
    val adaptive =
      WatchFaceAdaptive.of(
        scene(WatchFaceNode("states", "rc/layout-states", mapOf("insetBottom" to "150"))),
      )
    assertTrue(adaptive.isEmpty)
  }

  @Test
  fun theAdaptiveTemplateDeclaresItsBottomInset() {
    val design = designTree(remoteCatalogDir.resolve("ui-builder/designs/adaptive-watch-face.json"))
    assertEquals(
      WatchFaceAdaptive(WatchFaceAdaptive.Inset(150f, 250)),
      WatchFaceAdaptive.of(design),
    )
  }

  @Test
  fun anEditableFacePublishesItsSettingsAndReadsTheEditingChannelsFirst() {
    val adaptive =
      WatchFaceAdaptive.of(
        scene(
          WatchFaceNode(
            "states",
            "rc/layout-states",
            mapOf(
              "editingSettings" to "style, accent colour, complications",
              "editingDurationMs" to "280",
            ),
          ),
          group(variant("editing.setting.2"), variant("inset.bottom")),
        ),
      )
    assertEquals(
      WatchFaceAdaptive.Editing(listOf("style", "accent colour", "complications"), 280),
      adaptive.editing,
    )
    assertEquals(
      """
      {
        "insets": { "bottom": { "authored": 150, "max": 150, "durationMs": 250 } },
        "editing": { "settings": ["style", "accent colour", "complications"], "durationMs": 280 },
        "channels": ["editing", "editing.slot", "editing.setting", "inset.bottom"]
      }
      """
        .trimIndent() + "\n",
      adaptive.toJson(),
    )
  }
}
