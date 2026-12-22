package org.cubexmc.commands

import java.util.Locale
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.cubexmc.RuleGems
import org.cubexmc.commands.sub.AppointSubCommand
import org.cubexmc.commands.sub.AppointeesSubCommand
import org.cubexmc.commands.sub.DismissSubCommand
import org.cubexmc.commands.sub.HistorySubCommand
import org.cubexmc.commands.sub.PlaceSubCommand
import org.cubexmc.commands.sub.RemoveAltarSubCommand
import org.cubexmc.commands.sub.RevokePowerSubCommand
import org.cubexmc.commands.sub.RevokeSubCommand
import org.cubexmc.commands.sub.SetAltarSubCommand
import org.cubexmc.commands.sub.TpSubCommand
import org.cubexmc.commands.sub.TransferReviewSubCommand
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.cubexmc.manager.RuleGemsDoctor
import org.cubexmc.rulegems.gui.GUIManager

/** `/rulegems` through plain Bukkit, for servers Cloud does not support (yet). */
internal class BukkitFallbackCommand(
    private val plugin: RuleGems,
    private val gemManager: GemManager,
    gameplayConfig: GameplayConfig,
    private val languageManager: LanguageManager,
    private val guiManager: GUIManager?,
    private val help: RuleGemsCommandHelp,
) {
    private class Handler(
        val permission: String?,
        val playerOnly: Boolean,
        val run: (CommandSender, Array<String>) -> Unit,
    )

    private val actions = BukkitFallbackActions(plugin, gemManager, gameplayConfig, languageManager, guiManager)
    private val handlers: Map<String, Handler> = playerHandlers() + infoHandlers() + adminHandlers()

    fun execute(sender: CommandSender, args: Array<String>): Boolean {
        val root = args.firstOrNull()?.lowercase(Locale.ROOT)
        val handler = handlers[root]
        when {
            root == null && sender is Player && guiManager != null -> actions.openMenu(sender)
            root == null -> help.sendHelp(sender)
            handler == null -> help.explain(sender, args.toList())
            handler.permission != null && !sender.hasPermission(handler.permission) ->
                send(sender, "command.no_permission")
            handler.playerOnly && sender !is Player -> send(sender, "command.player_only")
            else -> handler.run(sender, args.copyOfRange(1, args.size))
        }
        return true
    }

    private fun playerHandlers(): Map<String, Handler> {
        val gui = forPlayers(null) { player, _ -> actions.openMenu(player) }
        val profile = forPlayers("rulegems.profile") { player, _ -> actions.openProfile(player) }
        return mapOf(
            "gui" to gui,
            "menu" to gui,
            "profile" to profile,
            "status" to profile,
            "cabinet" to forPlayers(null) { player, _ -> actions.openCabinet(player) },
            "redeem" to forPlayers("rulegems.redeem") { player, args -> actions.redeem(player, args) },
            "redeemall" to forPlayers("rulegems.redeemall") { player, _ -> actions.redeemAll(player) },
            "appoint" to forPlayers(null, AppointSubCommand(plugin, gemManager, languageManager)),
            "dismiss" to forPlayers(null, DismissSubCommand(plugin, gemManager, languageManager)),
            "revoke-power" to forAll("rulegems.revoke", RevokePowerSubCommand(plugin, languageManager)),
        )
    }

    private fun infoHandlers(): Map<String, Handler> = mapOf(
        "help" to Handler("rulegems.help", false) { sender, args -> help.sendHelp(sender, args.toList()) },
        "gems" to Handler("rulegems.gems", false) { sender, _ -> actions.showGems(sender) },
        "rulers" to Handler("rulegems.rulers", false) { sender, _ -> actions.showRulers(sender) },
        "history" to forAll(null, HistorySubCommand(plugin, languageManager)),
        "transfer-review" to forAll(null, TransferReviewSubCommand(plugin, languageManager)),
    )

    private fun adminHandlers(): Map<String, Handler> = mapOf(
        "appointees" to forAll(ADMIN, AppointeesSubCommand(plugin, gemManager, languageManager)),
        "place" to forPlayers(ADMIN, PlaceSubCommand(gemManager, languageManager)),
        "tp" to forPlayers(ADMIN, TpSubCommand(plugin, gemManager, languageManager)),
        "revoke" to forAll(ADMIN, RevokeSubCommand(gemManager, languageManager)),
        "setaltar" to forPlayers(ADMIN, SetAltarSubCommand(gemManager, languageManager)),
        "removealtar" to forPlayers(ADMIN, RemoveAltarSubCommand(gemManager, languageManager)),
        "scatter" to Handler(ADMIN, false) { sender, _ ->
            send(sender, if (gemManager.scatterGems(sender)) "command.scatter_success" else "command.operation_busy")
        },
        "doctor" to Handler(ADMIN, false) { sender, _ -> RuleGemsDoctor(plugin).sendReport(sender) },
        "reload" to Handler(ADMIN, false) { sender, _ -> actions.reload(sender) },
    )

    private fun forAll(permission: String?, command: SubCommand) =
        Handler(permission, false) { sender, args -> command.execute(sender, args) }

    private fun forPlayers(permission: String?, command: SubCommand) =
        Handler(permission, true) { sender, args -> command.execute(sender, args) }

    private fun forPlayers(permission: String?, run: (Player, Array<String>) -> Unit) =
        Handler(permission, true) { sender, args -> run(sender as Player, args) }

    private fun send(sender: CommandSender, key: String) = languageManager.sendMessage(sender, key)

    private companion object {
        const val ADMIN = "rulegems.admin"
    }
}
