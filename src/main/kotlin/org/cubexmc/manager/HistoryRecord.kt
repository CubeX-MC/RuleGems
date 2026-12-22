package org.cubexmc.manager

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser

/** Coordinates are stored separately from display fields, never recovered from legacy prose. */
data class HistoryRecord(
    val activity: String,
    val occurredAt: Long,
    val fields: Map<String, String>,
    val coordinates: Map<String, String>,
) {
    fun matchesPlayer(playerName: String?): Boolean = playerName == null ||
        fields["player"].equals(playerName, ignoreCase = true) ||
        fields["player_name"].equals(playerName, ignoreCase = true)

    fun encode(): String = JsonObject().apply {
        addProperty("schema", SCHEMA)
        addProperty("activity", activity)
        addProperty("occurred_at", occurredAt)
        add("fields", jsonMap(fields))
        add("coordinates", jsonMap(coordinates))
    }.toString()

    companion object {
        private const val SCHEMA = 1
        val COORDINATE_KEYS = setOf("location", "from", "to")

        fun decode(line: String): HistoryRecord? = try {
            val root = JsonParser().parse(line).asJsonObject
            require(root["schema"].toString() == SCHEMA.toString())
            val activityValue = root["activity"]
            require(activityValue.isJsonPrimitive && activityValue.asJsonPrimitive.isString)
            val activity = activityValue.asString
            require(activity in PublicHistoryPolicy.ACTIVITY_KEYS)
            val timestamp = root["occurred_at"].toString().toLong()
            require(timestamp >= 0)
            val fields = readMap(root["fields"].asJsonObject)
            val coordinates = readMap(root["coordinates"].asJsonObject)
            require(fields.keys.none { it in COORDINATE_KEYS })
            require(coordinates.keys.all { it in COORDINATE_KEYS })
            HistoryRecord(activity, timestamp, fields, coordinates)
        } catch (_: JsonParseException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: NullPointerException) {
            null
        }

        private fun jsonMap(values: Map<String, String>): JsonObject = JsonObject().apply {
            values.forEach { (key, value) -> addProperty(key, value) }
        }

        private fun readMap(value: JsonObject): Map<String, String> = value.entrySet().associate { (key, item) ->
            require(item.isJsonPrimitive && item.asJsonPrimitive.isString)
            key to item.asString
        }
    }
}
