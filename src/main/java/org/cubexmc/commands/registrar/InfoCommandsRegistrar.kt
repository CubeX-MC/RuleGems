package org.cubexmc.commands.registrar

import org.cubexmc.commands.RuleGemsCommandActor
import org.cubexmc.commands.RuleGemsCommandHelp
import org.cubexmc.rulegems.gui.GUIManager
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.incendo.cloud.CommandManager
import org.incendo.cloud.parser.standard.StringParser
import org.incendo.cloud.suggestion.Suggestion
import org.incendo.cloud.suggestion.SuggestionProvider
import java.util.UUID

class InfoCommandsRegistrar(
    private val gemManager: GemManager,
    private val guiManager: GUIManager?,
    private val languageManager: LanguageManager,
    private val help: RuleGemsCommandHelp,
) : CommandRegistrar {
    override fun register(manager: CommandManager<RuleGemsCommandActor>) {
        manager.command(
            manager.commandBuilder("rulegems", "rg")
                .handler { ctx ->
                    val sender = ctx.sender().sender()
                    val player = ctx.sender().player()
                    if (player != null && guiManager != null) {
                        guiManager.openMainMenu(player, player.hasPermission("rulegems.admin"))
                        return@handler
                    }
                    help.sendHelp(sender)
                },
        )
        registerHelp(manager)
        manager.command(
            manager.commandBuilder("rulegems", "rg")
                .literal("gems")
                .permission("rulegems.gems")
                .handler { ctx ->
                    val sender = ctx.sender().sender()
                    val player = ctx.sender().player()
                    if (player != null && guiManager != null) {
                        guiManager.openGemsGUI(player, sender.hasPermission("rulegems.admin"))
                    } else {
                        gemManager.gemStatus(sender)
                    }
                },
        )
        manager.command(
            manager.commandBuilder("rulegems", "rg")
                .literal("rulers")
                .permission("rulegems.rulers")
                .handler { ctx ->
                    val sender = ctx.sender().sender()
                    val player = ctx.sender().player()
                    if (player != null && guiManager != null) {
                        guiManager.openRulersGUI(player, sender.hasPermission("rulegems.admin"))
                    } else {
                        val holders: Map<UUID, Set<String>> = gemManager.currentRulers
                        if (holders.isEmpty()) {
                            languageManager.sendMessage(sender, "command.no_rulers")
                            return@handler
                        }
                        for ((uuid, keys) in holders) {
                            val name = gemManager.getCachedPlayerName(uuid)
                            val extra = if (keys.contains("ALL")) "ALL" else keys.joinToString(",")
                            val placeholders = HashMap<String, String>()
                            placeholders["player"] = "$name ($extra)"
                            languageManager.sendMessage(sender, "command.rulers_status", placeholders)
                        }
                    }
                },
        )
    }

    private fun registerHelp(manager: CommandManager<RuleGemsCommandActor>) {
        manager.command(
            manager.commandBuilder("rulegems", "rg")
                .literal("help")
                .permission("rulegems.help")
                .optional("command", StringParser.greedyStringParser(), helpTopics())
                .handler { ctx ->
                    val words = if (ctx.contains("command")) ctx.get<String>("command").split(' ') else emptyList()
                    help.sendHelp(ctx.sender().sender(), words.filter(String::isNotEmpty))
                },
        )
    }

    private fun helpTopics(): SuggestionProvider<RuleGemsCommandActor> =
        SuggestionProvider.blocking { ctx, _ ->
            help.visibleNames(ctx.sender().sender()).map { Suggestion.suggestion(it) }
        }
}
