package org.cubexmc.commands

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.cubexmc.RuleGems
import org.cubexmc.command.CommandTopic
import org.cubexmc.commands.sub.HistorySubCommand
import org.cubexmc.commands.sub.TransferReviewSubCommand
import org.cubexmc.manager.GameplayConfig
import java.util.Locale

/** Every `/rulegems` command with the check that decides who sees it: the same one that guards running it. */
internal class RuleGemsCommandTopics(private val plugin: RuleGems, private val gameplayConfig: GameplayConfig) {
    val playerTopics = listOf(
        playerTopic("gui") { true },
        topic("gems") { it.hasPermission("rulegems.gems") },
        topic("rulers") { it.hasPermission("rulegems.rulers") },
        playerTopic("profile") { it.hasPermission("rulegems.profile") },
        playerTopic("redeem") { gameplayConfig.isRedeemEnabled && it.hasPermission("rulegems.redeem") },
        playerTopic("redeemall") {
            gameplayConfig.isFullSetGrantsAllEnabled && it.hasPermission("rulegems.redeemall")
        },
        playerTopic("cabinet", visible = { mayAppoint(it) }),
        playerTopic("appoint", arguments = true, visible = { mayAppoint(it) }),
        playerTopic("dismiss", arguments = true, visible = { mayAppoint(it) }),
        playerTopic("revoke-power", "revoke_power", arguments = true) {
            plugin.featureManager?.revokeFeature?.isEnabled == true && it.hasPermission("rulegems.revoke")
        },
    )

    val adminTopics = listOf(
        playerTopic("place", arguments = true, visible = { isAdmin(it) }),
        playerTopic("tp", arguments = true, visible = { isAdmin(it) }),
        topic("revoke", arguments = true, visible = { isAdmin(it) }),
        topic("scatter", visible = { isAdmin(it) }),
        playerTopic("setaltar", arguments = true, visible = { isAdmin(it) }),
        playerTopic("removealtar", arguments = true, visible = { isAdmin(it) }),
        topic("appointees", visible = { isAdmin(it) }),
        topic("doctor", visible = { isAdmin(it) }),
        topic("reload", visible = { isAdmin(it) }),
        topic("transfer-review list", "transfer_review") { it.hasPermission(TransferReviewSubCommand.REVIEW) },
        topic("transfer-review resolve", "transfer_resolve", arguments = true) {
            it.hasPermission(TransferReviewSubCommand.RESOLVE)
        },
    )

    val moreTopics = listOf(
        topic("history") { HistorySubCommand.canAudit(it) },
        topic("history", "history_public") { HistorySubCommand.canView(it) && !HistorySubCommand.canAudit(it) },
        topic("help") { it.hasPermission("rulegems.help") },
    )

    val all = playerTopics + adminTopics + moreTopics

    /** Things players do without a command, listed only while the server has them switched on. */
    fun playerHints(sender: CommandSender): List<String> = buildList {
        val redeemsByHand = gameplayConfig.isHoldToRedeemEnabled && gameplayConfig.isRedeemEnabled
        if (redeemsByHand && sender.hasPermission("rulegems.redeem")) {
            add(if (gameplayConfig.isSneakToRedeem) "hold_redeem_sneak" else "hold_redeem_normal")
        }
        if (gameplayConfig.isPlaceRedeemEnabled) add("place_redeem")
        val navigator = plugin.featureManager?.getNavigator()
        if (navigator?.isEnabled == true && sender.hasPermission("rulegems.navigate")) add("navigate")
    }

    private fun mayAppoint(sender: CommandSender): Boolean {
        val feature = plugin.featureManager?.appointFeature?.takeIf { it.isEnabled } ?: return false
        return isAdmin(sender) || feature.getAppointDefinitions().keys.any { key ->
            sender.hasPermission("rulegems.appoint.$key") ||
                sender.hasPermission("rulegems.appoint." + key.lowercase(Locale.ROOT))
        }
    }

    private fun isAdmin(sender: CommandSender): Boolean = sender.hasPermission("rulegems.admin")

    companion object {
        const val HELP_KEY = "command.help"

        private fun topic(
            path: String,
            text: String = path,
            arguments: Boolean = false,
            visible: (CommandSender) -> Boolean,
        ) = CommandTopic(path, "$HELP_KEY.$text", arguments, visible = visible)

        private fun playerTopic(
            path: String,
            text: String = path,
            arguments: Boolean = false,
            visible: (CommandSender) -> Boolean,
        ) = topic(path, text, arguments) { it is Player && visible(it) }
    }
}
