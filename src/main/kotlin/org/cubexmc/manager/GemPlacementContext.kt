package org.cubexmc.manager

import org.bukkit.Location
import java.util.UUID

/** Captured before scheduling, so retries retain the original cause and actor. */
data class GemPlacementContext @JvmOverloads constructor(
    val reason: String = "random_scatter",
    val playerName: String = "RuleGems",
    val playerUuid: UUID? = null,
    val origin: Location? = null,
)
