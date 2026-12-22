package org.cubexmc.model

import java.util.Locale
import org.bukkit.potion.PotionEffectType

/** Finds a potion effect by the name written in the config, on old and new servers alike. */
object PotionEffectNames {
    /** Current names (used by the bundled powers) to the names Bukkit used before 1.20.5. */
    private val BEFORE_1_20_5 = mapOf(
        "HASTE" to "FAST_DIGGING",
        "INSTANT_DAMAGE" to "HARM",
        "INSTANT_HEALTH" to "HEAL",
        "JUMP_BOOST" to "JUMP",
        "MINING_FATIGUE" to "SLOW_DIGGING",
        "NAUSEA" to "CONFUSION",
        "RESISTANCE" to "DAMAGE_RESISTANCE",
        "SLOWNESS" to "SLOW",
        "STRENGTH" to "INCREASE_DAMAGE",
    )

    /** The names to try, best first. */
    fun candidates(name: String): List<String> {
        val wanted = name.trim().uppercase(Locale.ROOT)
        return listOfNotNull(wanted, BEFORE_1_20_5[wanted])
    }

    fun resolve(name: String): PotionEffectType? =
        candidates(name).firstNotNullOfOrNull { PotionEffectType.getByName(it) }
}
