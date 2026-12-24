package org.cubexmc.commands.sub

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.cubexmc.commands.SubCommand
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.cubexmc.manager.RedeemOutcome

class RedeemAllSubCommand(
    private val gemManager: GemManager,
    private val languageManager: LanguageManager,
) : SubCommand {
    override fun getPermission(): String = "rulegems.redeemall"

    override fun isPlayerOnly(): Boolean = true

    override fun execute(sender: CommandSender, args: Array<String>): Boolean {
        val player = sender as Player
        when (gemManager.redeemAll(player)) {
            RedeemOutcome.REDEEMED -> languageManager.sendMessage(player, "command.redeemall.success")
            RedeemOutcome.NOT_READY -> languageManager.sendMessage(player, "command.redeemall.failed")
            RedeemOutcome.REJECTED -> Unit
        }
        return true
    }
}
