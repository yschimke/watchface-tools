package ee.schimke.watchface.remote

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The repository's UI Builder catalog directory, from this module's working directory. */
internal val catalogDir: File = File("../ui-builder-catalog").canonicalFile

/** The `rc-watchface` superset catalog, generated from [catalogDir]. */
internal val remoteCatalogDir: File = File("../ui-builder-catalog-remote").canonicalFile

/**
 * A UI Builder design document as a [WatchFaceNode] tree: what a host does to play a design as
 * Remote Compose without writing WFF XML.
 */
internal fun designTree(file: File): WatchFaceNode {
  val document = Json.parseToJsonElement(file.readText()).jsonObject
  val nodes = document.getValue("nodes").jsonObject
  fun build(id: String): WatchFaceNode {
    val node = nodes.getValue(id).jsonObject
    val properties =
      node["properties"]?.jsonObject.orEmpty().mapValues { (_, property) ->
        when (val value = (property as JsonObject)["value"]) {
          is JsonPrimitive -> value.content
          else -> value.toString()
        }
      }
    val slots =
      node["slots"]?.jsonObject.orEmpty().mapValues { (_, ids) ->
        ids.jsonArray.map { build(it.jsonPrimitive.content) }
      }
    return WatchFaceNode(id, node.getValue("componentId").jsonPrimitive.content, properties, slots)
  }
  return build(document.getValue("roots").jsonArray.single().jsonPrimitive.content)
}
