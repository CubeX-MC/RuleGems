package org.cubexmc.commands

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.TabCompleter
import org.cubexmc.RuleGems
import org.cubexmc.commands.registrar.AdminCommandsRegistrar
import org.cubexmc.commands.registrar.AppointCommandsRegistrar
import org.cubexmc.commands.registrar.CommandRegistrar
import org.cubexmc.commands.registrar.GuiCommandsRegistrar
import org.cubexmc.commands.registrar.InfoCommandsRegistrar
import org.cubexmc.commands.registrar.RedeemCommandsRegistrar
import org.cubexmc.commands.registrar.SuggestionProviders
import org.cubexmc.rulegems.gui.GUIManager
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.LanguageManager
import org.incendo.cloud.CommandManager
import org.incendo.cloud.SenderMapper
import org.incendo.cloud.execution.ExecutionCoordinator
import org.incendo.cloud.paper.LegacyPaperCommandManager
import java.util.logging.Level

/**
 * Registers all /rulegems sub-commands via the Incendo Cloud 2.0 framework.
 * Command registration is delegated to individual Registrar classes.
 */
class CloudCommandManager(
    private val plugin: RuleGems,
    private val gemManager: GemManager,
    private val gameplayConfig: GameplayConfig,
    private val languageManager: LanguageManager,
    private val guiManager: GUIManager?,
) {
    private val suggestionProviders = SuggestionProviders(plugin)
    private val help = RuleGemsCommandHelp(plugin, gameplayConfig, languageManager)
    private val fallback =
        BukkitFallbackCommand(plugin, gemManager, gameplayConfig, languageManager, guiManager, help)
    private val completion = BukkitFallbackCompletion(plugin, languageManager, help)
    private val registrars: List<CommandRegistrar> = listOf(
        GuiCommandsRegistrar(plugin, guiManager, languageManager),
        InfoCommandsRegistrar(gemManager, guiManager, languageManager, help),
        RedeemCommandsRegistrar(gemManager, gameplayConfig, languageManager),
        AdminCommandsRegistrar(plugin, gemManager, languageManager, suggestionProviders),
        AppointCommandsRegistrar(plugin, gemManager, languageManager, suggestionProviders),
    )
    private var bootstrapFailure: Throwable? = null

    fun registerAll() {
        installBukkitCompatibilityBridge()

        val modernManager = tryCreateModernManager()
        if (modernManager != null) {
            configureManager(modernManager)
            plugin.logger.info("Using modern Paper command manager for /rulegems.")
            return
        }

        val legacyManager = tryCreateLegacyManager()
        if (legacyManager != null) {
            configureLegacyCapabilities(legacyManager)
            configureManager(legacyManager)
            plugin.logger.info("Using legacy Paper command manager for /rulegems.")
            return
        }

        val reason = bootstrapFailure?.let { rootCause(it) }?.toString() ?: "no command manager"
        plugin.logger.info(
            "The Cloud command library does not support this server version yet ($reason); " +
                "/rulegems uses the built-in Bukkit commands instead. All subcommands work.",
        )
    }

    private fun tryCreateModernManager(): CommandManager<RuleGemsCommandActor>? {
        if (!isModernPaperApiAvailable()) {
            return null
        }

        try {
            val senderMapper = createModernSenderMapper()
            val managerClass = Class.forName("org.incendo.cloud.paper.PaperCommandManager")
            val builderMethod = managerClass.getMethod("builder", SenderMapper::class.java)
            val builder = builderMethod.invoke(null, senderMapper)
            val executionCoordinator = builder.javaClass.getMethod("executionCoordinator", ExecutionCoordinator::class.java)
            val coordinatedBuilder = executionCoordinator.invoke(builder, ExecutionCoordinator.simpleCoordinator<RuleGemsCommandActor>())
            val buildOnEnable = coordinatedBuilder.javaClass.getMethod("buildOnEnable", org.bukkit.plugin.Plugin::class.java)
            @Suppress("UNCHECKED_CAST")
            return buildOnEnable.invoke(coordinatedBuilder, plugin) as CommandManager<RuleGemsCommandActor>
        } catch (failure: Throwable) {
            // Expected on Minecraft versions newer than Cloud; registerAll() reports the outcome once.
            plugin.logger.log(Level.FINE, "Modern Cloud command manager is unavailable.", failure)
            return null
        }
    }

    private fun tryCreateLegacyManager(): LegacyPaperCommandManager<RuleGemsCommandActor>? {
        try {
            return LegacyPaperCommandManager(
                plugin,
                ExecutionCoordinator.simpleCoordinator<RuleGemsCommandActor>(),
                SenderMapper.create(
                    { sender -> RuleGemsCommandActor.legacy(sender) },
                    { actor -> actor.sender() },
                ),
            )
        } catch (failure: Throwable) {
            plugin.logger.log(Level.FINE, "Legacy Cloud command manager is unavailable.", failure)
            bootstrapFailure = failure
            return null
        }
    }

    private fun configureLegacyCapabilities(manager: LegacyPaperCommandManager<RuleGemsCommandActor>) {
        try {
            if (manager.hasCapability(org.incendo.cloud.bukkit.CloudBukkitCapabilities.BRIGADIER)) {
                manager.registerBrigadier()
            }
            if (manager.hasCapability(org.incendo.cloud.bukkit.CloudBukkitCapabilities.ASYNCHRONOUS_COMPLETION)) {
                manager.registerAsynchronousCompletions()
            }
        } catch (capabilityFailure: Exception) {
            plugin.logger.warning(
                "Legacy Paper command manager initialized, but optional capability setup failed: " +
                    capabilityFailure.javaClass.simpleName + " - " +
                    capabilityFailure.message,
            )
        }
    }

    internal fun configureManager(manager: CommandManager<RuleGemsCommandActor>) {
        CloudCommandErrors(languageManager, help).install(manager)

        for (registrar in registrars) {
            registrar.register(manager)
        }
    }

    private fun isModernPaperApiAvailable(): Boolean =
        try {
            Class.forName("io.papermc.paper.command.brigadier.CommandSourceStack")
            true
        } catch (_: ClassNotFoundException) {
            false
        } catch (_: NoClassDefFoundError) {
            false
        }

    private fun createModernSenderMapper(): SenderMapper<*, RuleGemsCommandActor> =
        SenderMapper.create(
            { source -> RuleGemsCommandActor.modern(extractBukkitSender(source), source) },
            { actor -> (actor as RuleGemsCommandActor).nativeSender() },
        )

    private fun extractBukkitSender(sourceStack: Any): CommandSender {
        try {
            val getSender = sourceStack.javaClass.getMethod("getSender")
            val sender = getSender.invoke(sourceStack)
            if (sender is CommandSender) {
                return sender
            }
        } catch (e: ReflectiveOperationException) {
            throw IllegalStateException("Failed to unwrap CommandSender from modern Paper source stack", e)
        }
        throw IllegalStateException("Modern Paper source stack did not provide a Bukkit CommandSender")
    }

    private fun rootCause(failure: Throwable): Throwable =
        generateSequence(failure) { it.cause }.take(MAX_CAUSE_DEPTH).last()

    internal fun installBukkitCompatibilityBridge() {
        val command = plugin.getCommand("rulegems")
        if (command == null) {
            plugin.logger.severe("Bukkit fallback command is missing from plugin.yml; /rulegems is unavailable.")
            return
        }
        command.setExecutor(
            CommandExecutor { sender: CommandSender, _: Command, _: String, args: Array<String> ->
                fallback.execute(sender, args)
            },
        )
        command.tabCompleter =
            TabCompleter { sender: CommandSender, _: Command, _: String, args: Array<String> ->
                completion.complete(sender, args)
            }
    }

    private companion object {
        const val MAX_CAUSE_DEPTH = 10
    }
}
