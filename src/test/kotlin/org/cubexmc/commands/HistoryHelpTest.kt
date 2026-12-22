package org.cubexmc.commands

import org.bukkit.command.CommandSender
import org.cubexmc.RuleGems
import org.cubexmc.commands.sub.HistorySubCommand
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.LanguageManager
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyMap
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.bukkit.configuration.file.YamlConfiguration

class HistoryHelpTest {
    @Test
    fun `help exposes public history without advertising admin operations`() {
        val plugin = mock(RuleGems::class.java)
        val language = mock(LanguageManager::class.java)
        val sender = mock(CommandSender::class.java)
        `when`(plugin.config).thenReturn(YamlConfiguration())
        `when`(language.formatMessage(anyString(), anyMap())).thenAnswer { it.getArgument<String>(0) }
        `when`(language.translateColorCodes(anyString())).thenAnswer { it.getArgument<String>(0) }
        val help = RuleGemsCommandHelp(plugin, mock(GameplayConfig::class.java), language)
        help.sendHelp(sender)
        assertFalse(messageKeys(language).any { it.endsWith("history_public") || it.endsWith(".history") })
        clearInvocations(language)
        `when`(sender.hasPermission(HistorySubCommand.PUBLIC)).thenReturn(true)
        help.sendHelp(sender)
        assertTrue("messages.command.help.history_public" in messageKeys(language))
        assertFalse("messages.command.help.tp" in messageKeys(language))
        clearInvocations(language)
        `when`(sender.hasPermission(HistorySubCommand.AUDIT)).thenReturn(true)
        help.sendHelp(sender)
        assertTrue("messages.command.help.history" in messageKeys(language))
        assertFalse("messages.command.help.history_public" in messageKeys(language))
    }

    private fun messageKeys(language: LanguageManager): List<String> = mockingDetails(language).invocations
        .filter { it.method.name == "formatMessage" }
        .map { it.arguments[0] as String }
}
