package org.cubexmc.commands

import java.util.Locale
import org.bukkit.command.CommandSender
import org.cubexmc.RuleGems
import org.cubexmc.commands.registrar.SuggestionProviders
import org.cubexmc.commands.sub.TransferReviewSubCommand
import org.cubexmc.core.CubexCommandSuggestions
import org.cubexmc.manager.LanguageManager

/** Tab completion of [BukkitFallbackCommand]: offers only commands and values the sender can use. */
internal class BukkitFallbackCompletion(
    private val plugin: RuleGems,
    private val languageManager: LanguageManager,
    private val help: RuleGemsCommandHelp,
) {
    private val values = SuggestionProviders(plugin)

    fun complete(sender: CommandSender, args: Array<String>): List<String> {
        val roots = CubexCommandSuggestions.root(args, help.visibleNames(sender))
        return when {
            roots != null -> roots
            help.isVisible(sender, args[0]) -> completeArguments(sender, args[0].lowercase(Locale.ROOT), args)
            else -> emptyList()
        }
    }

    private fun completeArguments(sender: CommandSender, sub: String, args: Array<String>): List<String> {
        if (sub == "transfer-review") {
            return TransferReviewSubCommand(plugin, languageManager).suggest(sender, args.drop(1).toTypedArray())
        }
        val options = argumentValues(sender, sub).getOrNull(args.size - 2)?.invoke().orEmpty()
        return CubexCommandSuggestions.matching(options, args.last()).sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    /** What may stand at each position after the subcommand. */
    private fun argumentValues(sender: CommandSender, sub: String): List<() -> List<String>> = when (sub) {
        "help" -> listOf({ help.visibleNames(sender) })
        "appoint", "dismiss" -> listOf({ values.permSets(sender) }, { values.onlinePlayers() })
        "appointees" -> listOf({ values.allPermSets() })
        "place", "tp", "setaltar", "removealtar" -> listOf({ values.gemKeys() })
        "revoke" -> listOf({ values.onlinePlayers() }, { values.gemKeys() })
        "revoke-power" -> listOf(
            { listOf("list", "confirm", "cancel") + values.revokeRules() },
            { values.onlinePlayers() },
            { values.gemKeys() },
        )
        "history" -> listOf({ emptyList() }, { values.onlinePlayers() })
        else -> emptyList()
    }
}
