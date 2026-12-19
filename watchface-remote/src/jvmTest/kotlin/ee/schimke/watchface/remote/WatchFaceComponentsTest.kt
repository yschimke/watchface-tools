package ee.schimke.watchface.remote

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class WatchFaceComponentsTest {
  @Test
  fun theCatalogIsASupersetOfTheWffCatalog() {
    val builder =
      Json.parseToJsonElement(catalogDir.resolve("ui-builder.json").readText()).jsonObject
    val wffIds = builder.getValue("statusSemantics").jsonObject.getValue("builtins").jsonObject.keys
    val missing = wffIds - WatchFaceComponents.all.map { it.id }.toSet()
    assertTrue(
      missing.isEmpty(),
      "the wff-watchface catalog has components this one lacks: $missing",
    )
    assertEquals(
      wffIds,
      WatchFaceComponents.wff.map { it.id }.toSet(),
      "every wff/ entry here is a wff-watchface builtin",
    )
  }

  @Test
  fun theRegistryIsExactlyTheRemoteCatalog() {
    val builder =
      Json.parseToJsonElement(remoteCatalogDir.resolve("ui-builder.json").readText()).jsonObject
    val ids = builder.getValue("statusSemantics").jsonObject.getValue("builtins").jsonObject.keys
    assertEquals(ids, WatchFaceComponents.all.map { it.id }.toSet())
  }

  @Test
  fun idsAreUniqueAndPrefixedBySupport() {
    val ids = WatchFaceComponents.all.map { it.id }
    assertEquals(ids.size, ids.toSet().size)
    WatchFaceComponents.all.forEach {
      val remoteOnly =
        it.support == WatchFaceComponents.Support.REMOTE_ONLY ||
          it.support == WatchFaceComponents.Support.REMOTE_ONLY_DROPPED_IN_WFF
      assertEquals(remoteOnly, it.id.startsWith(WatchFaceComponents.REMOTE_PREFIX), it.id)
      assertEquals(remoteOnly, it.wffElement == null, it.id)
    }
  }

  @Test
  fun aFaceWithARemoteOnlyComponentNoLongerExportsToWff() {
    assertTrue(WatchFaceComponents.exportsToWff(listOf("wff/scene", "wff/part-draw")))
    assertFalse(WatchFaceComponents.exportsToWff(listOf("wff/scene", "rc/progress-ring")))
  }

  @Test
  fun aFaceWithLayoutStatesStillExportsToWffAtRest() {
    assertTrue(
      WatchFaceComponents.exportsToWff(
        listOf("wff/scene", "wff/group", "rc/layout-states", "rc/state-variant"),
      ),
    )
  }
}
