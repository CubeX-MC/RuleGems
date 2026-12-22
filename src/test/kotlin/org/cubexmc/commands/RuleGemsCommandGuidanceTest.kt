package org.cubexmc.commands

import java.io.InputStreamReader
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.PluginCommand
import org.bukkit.command.TabCompleter
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.cubexmc.RuleGems
import org.cubexmc.features.FeatureManager
import org.cubexmc.features.appoint.AppointFeature
import org.cubexmc.features.revoke.RevokeFeature
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.GemDefinitionParser
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.cubexmc.model.AppointDefinition
import org.incendo.cloud.CommandManager
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.internal.CommandRegistrationHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.anyMap
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

/** `/rulegems` as a user meets it, through both the Bukkit fallback and Cloud. */
class RuleGemsCommandGuidanceTest {
    private val sent = ArrayList<String>()
    private val logged = ArrayList<LogRecord>()
    private val nobody = mock(CommandSender::class.java)
    private val gameplay = mock(GameplayConfig::class.java)
    private val language = mock(LanguageManager::class.java)
    private val pluginCommand = mock(PluginCommand::class.java)
    private val plugin = mockPlugin()
    private val commands = CloudCommandManager(plugin, mock(GemManager::class.java), gameplay, language, null)

    @Test
    fun `an unknown subcommand gets one correction instead of the whole help`() {
        run(console(ADMIN), "relaod")
        assertEquals(
            listOf("command.guide.unknown{input=relaod}", "command.guide.did_you_mean{command=/rg reload}"),
            sent,
        )
    }

    @Test
    fun `an unknown subcommand never reveals commands the sender may not run`() {
        run(console(), "relaod")
        assertEquals("command.guide.did_you_mean{command=/rg help}", sent.last())
    }

    @Test
    fun `help of one command shows only that command`() {
        run(player(ADMIN, HELP), "help", "tp")
        assertEquals(listOf("command.help.tp"), sent.filter { it.startsWith("command.help") })
        assertFalse("command.guide.usage" in sent)
    }

    @Test
    fun `help lists what the sender can use and nothing else`() {
        run(player(HELP), "help")
        assertTrue("command.help.gui" in sent)
        assertFalse(sent.any { it.endsWith(".reload") || it.endsWith(".section_admin") || it.endsWith(".redeem") })

        sent.clear()
        run(console(ADMIN, HELP), "help")
        assertTrue("command.help.reload" in sent)
        assertFalse("command.help.tp" in sent, "console cannot teleport")
    }

    @Test
    fun `completion follows permissions at every depth`() {
        val visitor = player(HELP)
        assertEquals(listOf("gui", "help"), complete(visitor, "").sorted())
        assertEquals(emptyList<String>(), complete(visitor, "revoke-power", ""))
        assertEquals(emptyList<String>(), complete(visitor, "appoint", ""))

        val lord = player("rulegems.appoint.knight")
        assertTrue("appoint" in complete(lord, ""))
        assertEquals(listOf("knight"), complete(lord, "appoint", ""))
        assertEquals(listOf("knight", "minister"), complete(player(ADMIN), "appoint", ""))
    }

    @Test
    fun `cloud answers mistakes like the fallback does`() {
        val manager = TestCommandManager()
        commands.configureManager(manager)
        val expected = mapOf(
            "rg relaod" to "command.guide.did_you_mean{command=/rg reload}",
            "rg revoke" to "command.help.revoke",
            "rg place" to "command.player_only",
            "rg help reload" to "command.help.reload",
        )
        for ((input, last) in expected) {
            sent.clear()
            execute(manager, console(ADMIN, HELP, PUBLIC_HISTORY), input)
            assertEquals(last, sent.lastOrNull(), input)
        }
        sent.clear()
        execute(manager, console(ADMIN, HELP, PUBLIC_HISTORY), "rg history soon")
        assertEquals("command.guide.invalid_number{input=soon}", sent.first())
        sent.clear()
        execute(manager, console(), "rg reload")
        assertEquals(listOf("command.no_permission"), sent)
    }

    @Test
    fun `every cloud command is documented in both languages`() {
        val manager = TestCommandManager()
        commands.configureManager(manager)
        val help = RuleGemsCommandHelp(plugin, gameplay, language)
        val admin = player(
            ADMIN, HELP, PUBLIC_HISTORY, "rulegems.gems", "rulegems.rulers", "rulegems.profile", "rulegems.redeem",
            "rulegems.redeemall", "rulegems.revoke", "rulegems.transfer.review",
        )
        `when`(gameplay.isRedeemEnabled).thenReturn(true)
        `when`(gameplay.isFullSetGrantsAllEnabled).thenReturn(true)
        val roots = manager.commands().mapNotNull { it.components().getOrNull(1)?.name() }.toSet()
        assertTrue(roots.size > 20, roots.toString())
        assertEquals(emptyList<String>(), roots.filterNot { help.isVisible(admin, it) })

        help.sendHelp(admin)
        for (locale in listOf("zh_CN", "en_US")) {
            val bundled = requireNotNull(javaClass.classLoader.getResourceAsStream("lang/$locale.yml"))
            val texts = InputStreamReader(bundled, Charsets.UTF_8).use { YamlConfiguration.loadConfiguration(it) }
            val guide = listOf("unknown", "did_you_mean", "usage", "click_hint", "page", "invalid_number")
                .map { "command.guide.$it" }
            for (key in sent.map { it.substringBefore('{') } + guide) {
                assertTrue(texts.isString("messages.$key"), "$locale $key")
            }
        }
    }

    @Test
    fun `an unsupported server costs one calm log line`() {
        commands.registerAll()
        val visible = logged.filter { it.level.intValue() >= Level.INFO.intValue() }
        assertEquals(1, visible.size, visible.joinToString { it.message })
        assertEquals(Level.INFO, visible.single().level)
        assertTrue(visible.single().message.contains("All subcommands work"))
    }

    private fun mockPlugin(): RuleGems {
        // Renders as "key{placeholders}", so assertions name the message instead of its wording.
        fun shown(key: String, values: Map<*, *>?) =
            key.removePrefix("messages.") + if (values.isNullOrEmpty() || "docs" in values) "" else values.toString()
        `when`(language.formatMessage(anyString(), anyMap())).thenAnswer {
            val key = it.getArgument<String>(0)
            if (key.endsWith("item_marker")) "" else shown(key, it.getArgument(1))
        }
        `when`(language.translateColorCodes(anyString())).thenAnswer { it.getArgument<String>(0) }
        org.mockito.Mockito.doAnswer { sent.add(it.getArgument(1)); null }
            .`when`(language).sendMessage(anySender(), anyString())
        org.mockito.Mockito.doAnswer { sent.add(shown(it.getArgument(1), it.getArgument(2))); null }
            .`when`(language).sendMessage(anySender(), anyString(), anyMap())

        val appoint = mock(AppointFeature::class.java)
        `when`(appoint.isEnabled).thenReturn(true)
        `when`(appoint.getAppointDefinitions())
            .thenReturn(listOf("knight", "minister").associateWithTo(LinkedHashMap()) { AppointDefinition(it) })
        val revoke = mock(RevokeFeature::class.java)
        `when`(revoke.isEnabled).thenReturn(true)
        val features = mock(FeatureManager::class.java)
        `when`(features.appointFeature).thenReturn(appoint)
        `when`(features.revokeFeature).thenReturn(revoke)
        val plugin = mock(RuleGems::class.java)
        `when`(plugin.featureManager).thenReturn(features)
        `when`(plugin.gemParser).thenReturn(GemDefinitionParser(Logger.getAnonymousLogger(), null))
        `when`(plugin.config).thenReturn(YamlConfiguration())
        `when`(plugin.getCommand("rulegems")).thenReturn(pluginCommand)
        `when`(plugin.logger).thenReturn(recordingLogger())
        return plugin
    }

    private fun recordingLogger(): Logger = Logger.getAnonymousLogger().apply {
        useParentHandlers = false
        addHandler(object : Handler() {
            override fun publish(entry: LogRecord) { logged.add(entry) }
            override fun flush() = Unit
            override fun close() = Unit
        })
    }

    /** Mockito's `any()` returns null, which Kotlin's non-null parameters refuse. */
    private fun anySender(): CommandSender = org.mockito.ArgumentMatchers.any<CommandSender>() ?: nobody

    private fun run(sender: CommandSender, vararg args: String) {
        commands.installBukkitCompatibilityBridge()
        val executor = ArgumentCaptor.forClass(CommandExecutor::class.java)
        verify(pluginCommand, org.mockito.Mockito.atLeastOnce()).setExecutor(executor.capture())
        executor.value.onCommand(sender, mock(Command::class.java), "rg", arrayOf(*args))
    }

    private fun complete(sender: CommandSender, vararg args: String): List<String> {
        commands.installBukkitCompatibilityBridge()
        val completer = ArgumentCaptor.forClass(TabCompleter::class.java)
        verify(pluginCommand, org.mockito.Mockito.atLeastOnce()).setTabCompleter(completer.capture())
        return completer.value.onTabComplete(sender, mock(Command::class.java), "rg", arrayOf(*args)).orEmpty()
    }

    private fun execute(manager: TestCommandManager, sender: CommandSender, input: String) {
        manager.commandExecutor().executeCommand(RuleGemsCommandActor.legacy(sender), input)
            .exceptionally { null }
            .join()
    }

    private fun console(vararg permissions: String): CommandSender =
        mock(CommandSender::class.java).record(permissions)

    private fun player(vararg permissions: String): Player {
        val player = mock(Player::class.java).record(permissions)
        val chat = mock(Player.Spigot::class.java)
        org.mockito.Mockito.doAnswer { call ->
            sent.add(call.getArgument<net.md_5.bungee.api.chat.BaseComponent>(0).toPlainText()); null
        }.`when`(chat).sendMessage(org.mockito.ArgumentMatchers.any<net.md_5.bungee.api.chat.BaseComponent>())
        `when`(player.spigot()).thenReturn(chat)
        return player
    }

    private fun <T : CommandSender> T.record(permissions: Array<out String>): T = also { sender ->
        permissions.forEach { `when`(sender.hasPermission(it)).thenReturn(true) }
        `when`(sender.sendMessage(anyString())).thenAnswer { sent.add(it.getArgument(0)); null }
    }

    private class TestCommandManager : CommandManager<RuleGemsCommandActor>(
        ExecutionCoordinator.simpleCoordinator(),
        CommandRegistrationHandler.nullCommandRegistrationHandler(),
    ) {
        override fun hasPermission(sender: RuleGemsCommandActor, permission: String): Boolean =
            permission.isEmpty() || sender.sender().hasPermission(permission)
    }

    private companion object {
        const val ADMIN = "rulegems.admin"
        const val HELP = "rulegems.help"
        const val PUBLIC_HISTORY = "rulegems.history.public"
    }
}
