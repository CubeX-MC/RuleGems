package org.cubexmc.commands

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.cubexmc.RuleGems
import org.cubexmc.commands.sub.RedeemSubCommand
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.cubexmc.rulegems.gui.GUIManager

/** What the menu-like `/rulegems` commands do once permission and sender have been checked. */
internal class BukkitFallbackActions(
    private val plugin: RuleGems,
    private val gemManager: GemManager,
    private val gameplayConfig: GameplayConfig,
    private val languageManager: LanguageManager,
    private val guiManager: GUIManager?,
) {
    fun openMenu(player: Player) {
        guiManager?.openMainMenu(player, isAdmin(player))
    }

    fun openProfile(player: Player) {
        guiManager?.openProfileGUI(player)
    }

    fun openCabinet(player: Player) {
        val appointFeature = plugin.featureManager?.appointFeature
        when {
            appointFeature == null || !appointFeature.isEnabled -> send(player, "command.appoint.disabled")
            guiManager == null || !guiManager.canOpenCabinet(player) -> send(player, "command.no_permission")
            else -> guiManager.openCabinetGUI(player)
        }
    }

    fun redeem(player: Player, args: Array<String>) {
        if (gameplayConfig.isRedeemEnabled) {
            RedeemSubCommand(gemManager, languageManager).execute(player, args)
        } else {
            send(player, "command.redeem.disabled")
        }
    }

    fun redeemAll(player: Player) = send(
        player,
        when {
            !gameplayConfig.isFullSetGrantsAllEnabled -> "command.redeemall.disabled"
            gemManager.redeemAll(player) -> "command.redeemall.success"
            else -> "command.redeemall.failed"
        },
    )

    fun showGems(sender: CommandSender) {
        if (sender is Player && guiManager != null) {
            guiManager.openGemsGUI(sender, isAdmin(sender))
        } else {
            gemManager.gemStatus(sender)
        }
    }

    fun showRulers(sender: CommandSender) {
        if (sender is Player && guiManager != null) {
            guiManager.openRulersGUI(sender, isAdmin(sender))
            return
        }
        val holders = gemManager.currentRulers
        if (holders.isEmpty()) send(sender, "command.no_rulers")
        for ((uuid, keys) in holders) {
            val powers = if (keys.contains("ALL")) "ALL" else keys.joinToString(",")
            val name = gemManager.getCachedPlayerName(uuid)
            languageManager.sendMessage(sender, "command.rulers_status", mapOf("player" to "$name ($powers)"))
        }
    }

    fun reload(sender: CommandSender) = when (plugin.reloadFromCommand()) {
        RuleGems.ReloadResult.SUCCESS -> send(sender, "command.reload_success")
        RuleGems.ReloadResult.BUSY -> send(sender, "command.operation_busy")
        RuleGems.ReloadResult.FAILED -> languageManager.sendMessage(
            sender,
            "command.reload_failed_stage",
            mapOf("stages" to plugin.reloadFailureStages),
        )
    }

    private fun isAdmin(sender: CommandSender) = sender.hasPermission("rulegems.admin")

    private fun send(sender: CommandSender, key: String) = languageManager.sendMessage(sender, key)
}
