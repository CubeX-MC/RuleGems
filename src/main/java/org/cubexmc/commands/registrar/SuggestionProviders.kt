package org.cubexmc.commands.registrar

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.cubexmc.RuleGems
import org.cubexmc.commands.RuleGemsCommandActor
import org.incendo.cloud.suggestion.Suggestion
import org.incendo.cloud.suggestion.SuggestionProvider
import java.util.Locale

/** Argument values offered by completion, for Cloud and for the Bukkit fallback alike. */
class SuggestionProviders(private val plugin: RuleGems) {
    fun permSetSuggestions(): SuggestionProvider<RuleGemsCommandActor> = provider { permSets(it) }

    fun allPermSetSuggestions(): SuggestionProvider<RuleGemsCommandActor> = provider { allPermSets() }

    fun gemKeySuggestions(): SuggestionProvider<RuleGemsCommandActor> = provider { gemKeys() }

    fun onlinePlayerSuggestions(): SuggestionProvider<RuleGemsCommandActor> = provider { onlinePlayers() }

    fun revokeRuleSuggestions(): SuggestionProvider<RuleGemsCommandActor> = provider { revokeRules() }

    /** Only the positions [sender] is allowed to hand out. */
    internal fun permSets(sender: CommandSender): List<String> = allPermSets().filter { key ->
        sender.hasPermission("rulegems.appoint." + key.lowercase(Locale.ROOT)) ||
            sender.hasPermission("rulegems.appoint.$key") ||
            sender.hasPermission("rulegems.admin")
    }

    internal fun allPermSets(): List<String> =
        plugin.featureManager?.appointFeature?.getAppointDefinitions()?.keys?.toList().orEmpty()

    internal fun gemKeys(): List<String> = plugin.gemParser.gemDefinitions
        .mapNotNull { definition -> definition?.gemKey?.takeIf(String::isNotBlank) }
        .distinct()
        .sortedWith(String.CASE_INSENSITIVE_ORDER)

    internal fun onlinePlayers(): List<String> = Bukkit.getOnlinePlayers().map { it.name }

    internal fun revokeRules(): List<String> = plugin.featureManager?.revokeFeature?.rules?.keys?.toList().orEmpty()
}

private fun provider(values: (CommandSender) -> List<String>): SuggestionProvider<RuleGemsCommandActor> =
    SuggestionProvider.blocking { ctx, _ -> values(ctx.sender().sender()).map { Suggestion.suggestion(it) } }
