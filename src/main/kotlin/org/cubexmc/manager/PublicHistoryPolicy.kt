package org.cubexmc.manager

import org.bukkit.configuration.file.FileConfiguration
import java.math.BigDecimal
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class HistoryVisibility(val key: String) {
    FULL("full"), HIDE_COORDINATES("hide_coordinates"), HIDDEN("hidden");
}

/** Immutable query policy; missing activities remain private even after new event types are added. */
data class PublicHistoryPolicy(val delayMillis: Long, val activities: Map<String, HistoryVisibility>) {
    init {
        require(delayMillis >= 0) { "Public history delay must not be negative" }
    }
    fun visibility(activity: String): HistoryVisibility = activities[activity] ?: HistoryVisibility.HIDDEN

    companion object {
        const val DEFAULT_DELAY_MILLIS = 24 * 60 * 60 * 1000L
        val PRIVATE = PublicHistoryPolicy(DEFAULT_DELAY_MILLIS, emptyMap())
        val ACTIVITY_KEYS = setOf("scatter", "pickup", "escape", "place", "break", "redeem", "revoke", "full_set")

        fun parse(config: FileConfiguration): PublicHistoryPolicy {
            validateSection(config, "history")
            validateSection(config, "history.public")
            validateSection(config, "history.public.activities")
            val delay = parseDelay(config.get("history.public.delay") ?: "24h")
            val modes = HashMap<String, HistoryVisibility>()
            val section = config.getConfigurationSection("history.public.activities")
            for (key in section?.getKeys(false).orEmpty()) {
                require(key in ACTIVITY_KEYS) { "Unknown history.public.activities activity: $key" }
                val configured = section?.get(key)
                val mode = HistoryVisibility.entries.firstOrNull { it.key == configured }
                require(mode != null) { "history.public.activities.$key must be full, hide_coordinates or hidden" }
                modes[key] = mode
            }
            return PublicHistoryPolicy(delay, Collections.unmodifiableMap(modes))
        }

        private fun validateSection(config: FileConfiguration, path: String) {
            require(!config.isSet(path) || config.isConfigurationSection(path)) { "$path must be a YAML section" }
        }

        private fun parseDelay(value: Any): Long {
            val input = (value as? String)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val match = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*([smhd])").matchEntire(input)
            require(match != null) { "history.public.delay must be a non-negative duration such as 24h or 0s" }
            val multiplier = when (match.groupValues[2]) {
                "s" -> TimeUnit.SECONDS.toMillis(1)
                "m" -> TimeUnit.MINUTES.toMillis(1)
                "h" -> TimeUnit.HOURS.toMillis(1)
                else -> TimeUnit.DAYS.toMillis(1)
            }
            return try {
                BigDecimal(match.groupValues[1]).multiply(BigDecimal.valueOf(multiplier)).longValueExact()
            } catch (failure: ArithmeticException) {
                throw IllegalArgumentException(
                    "history.public.delay is too large or has sub-millisecond precision", failure,
                )
            }
        }
    }
}
