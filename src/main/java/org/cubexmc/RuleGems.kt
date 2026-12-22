package org.cubexmc

import net.milkbowl.vault.permission.Permission
import org.bukkit.Bukkit
import org.bukkit.Particle
import org.bukkit.command.Command
import org.bukkit.command.CommandMap
import org.bukkit.command.SimpleCommandMap
import org.cubexmc.command.CommandMaps
import org.cubexmc.commands.AllowedCommandProxy
import org.cubexmc.commands.CloudCommandManager
import org.cubexmc.config.LegacyTextToMiniMessageStep
import org.cubexmc.config.MigrationException
import org.cubexmc.config.MigrationPlan
import org.cubexmc.config.MigrationRunner
import org.cubexmc.config.NoOpMigrationStep
import org.cubexmc.config.ResourceFiles
import org.cubexmc.config.ReloadChain
import org.cubexmc.config.ReloadFailurePolicy
import org.cubexmc.config.ReloadReport
import org.cubexmc.core.CubexPlugin
import org.cubexmc.features.FeatureManager
import org.cubexmc.features.appoint.AppointFeature
import org.cubexmc.economy.VaultTransfers
import org.cubexmc.rulegems.gui.GUIManager
import org.cubexmc.listeners.CommandAllowanceListener
import org.cubexmc.listeners.GemBlockProtectionListener
import org.cubexmc.listeners.GemConsumeListener
import org.cubexmc.listeners.GemCustodyListener
import org.cubexmc.listeners.GemDisplayListener
import org.cubexmc.listeners.GemInventoryListener
import org.cubexmc.listeners.GemPlaceListener
import org.cubexmc.listeners.PlayerEventListener
import org.cubexmc.listeners.QuickShopHikariBridge
import org.cubexmc.listeners.QuickShopIntegrationHealth
import org.cubexmc.listeners.WorldLoadListener
import org.cubexmc.manager.ConfigManager
import org.cubexmc.manager.CustomCommandExecutor
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.GemDefinitionParser
import org.cubexmc.manager.GemManager
import org.cubexmc.manager.GlobalOperation
import org.cubexmc.manager.HistoryLogger
import org.cubexmc.manager.LanguageManager
import org.cubexmc.manager.PowerStructureManager
import org.cubexmc.manager.RuleGemsDoctor
import org.cubexmc.manager.RuleGemsReloadCoordinator
import org.cubexmc.manager.TransferExecutionCoordinator
import org.cubexmc.storage.TransferOperationStore
import java.io.File
import org.bukkit.configuration.file.YamlConfiguration
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import org.cubexmc.manager.TransferMessageMigrationStep
import java.util.function.BooleanSupplier
import org.cubexmc.metrics.Metrics
import org.cubexmc.model.AppointDefinition
import org.cubexmc.model.PowerStructure
import org.cubexmc.provider.BukkitPermissionProvider
import org.cubexmc.provider.LuckPermsPermissionProvider
import org.cubexmc.provider.PermissionProvider
import org.cubexmc.provider.VaultPermissionProvider
import org.cubexmc.utils.EffectUtils
import org.cubexmc.utils.SchedulerUtil
import org.cubexmc.update.OfficialLinkMigrationStep
import org.cubexmc.update.RuleGemsLinks
import java.lang.reflect.Field
import java.util.Collections
import java.util.Locale
import java.util.logging.Level

class RuleGems : CubexPlugin() {
    lateinit var configManager: ConfigManager
        private set
    lateinit var gemParser: GemDefinitionParser
        private set
    lateinit var gameplayConfig: GameplayConfig
        private set
    lateinit var gemManager: GemManager
        private set
    lateinit var effectUtils: EffectUtils
        private set
    lateinit var languageManager: LanguageManager
        private set
    lateinit var historyLogger: HistoryLogger
        private set
    lateinit var customCommandExecutor: CustomCommandExecutor
        private set
    lateinit var guiManager: GUIManager
        private set
    lateinit var featureManager: FeatureManager
        private set
    lateinit var powerStructureManager: PowerStructureManager
        private set
    lateinit var transferOperations: TransferOperationStore
        private set
    var permissionProvider: PermissionProvider? = null
        private set
    var economyProvider: VaultTransfers? = null
        private set
    var quickShopIntegrationHealth: QuickShopIntegrationHealth = QuickShopIntegrationHealth.absent()
        private set

    @Suppress("unused")
    private var metrics: Metrics? = null
    private var commandAllowanceListener: CommandAllowanceListener? = null
    private var gemConsumeListener: GemConsumeListener? = null
    private val proxyCommands: MutableMap<String, AllowedCommandProxy> = HashMap()
    private var cachedCommandMap: CommandMap? = null

    private var lastReloadReport: ReloadReport? = null

    val reloadFailureStages: String
        get() = lastReloadReport?.failures()?.joinToString(", ") { it.stage() } ?: "save"

    override fun enablePlugin() {
        languageManager = LanguageManager(this)
        bind { languageManager.logMessage("plugin_disabled") }
        configManager = ConfigManager(this, languageManager)
        gemParser = configManager.gemParser
        gameplayConfig = configManager.gameplayConfig
        effectUtils = EffectUtils(this)
        powerStructureManager = PowerStructureManager(this)
        bind { powerStructureManager.stopEffectRefreshTask() }
        historyLogger = HistoryLogger(this, languageManager)
        economyProvider = VaultTransfers.hook(this)
        if (economyProvider != null) {
            logger.info("Vault economy hooked. Built-in transfer: directives remain controlled by config.")
        } else {
            logger.info("Vault economy not found; transfer: directives will be unavailable.")
        }
        customCommandExecutor = CustomCommandExecutor(this, languageManager, gameplayConfig, economyProvider)
        gemManager = bind(GemManager(this, configManager, gemParser, gameplayConfig, effectUtils, languageManager))
        gemManager.setHistoryLogger(historyLogger)
        transferOperations = bind(TransferOperationStore(File(dataFolder, "data/transfer-operations.yml")))
        guiManager = bind(GUIManager(this, gemManager, languageManager))
        bind { cachedCommandMap?.let { unregisterProxyCommands(it) } }

        metrics = Metrics(this, 27483)
        bind { metrics?.shutdown() }
        initializePermissionProvider()
        featureManager = bind(FeatureManager(this, gemManager))
        check(loadPlugin()) { "RuleGems initialization failed during $reloadFailureStages; see the preceding log." }

        val currentGemManager = gemManager
        val currentGameplayConfig = gameplayConfig
        val currentLanguageManager = languageManager
        val currentGuiManager = guiManager

        CloudCommandManager(this, currentGemManager, currentGameplayConfig, currentLanguageManager, currentGuiManager).registerAll()
        Bukkit.getPluginManager().registerEvents(GemPlaceListener(currentGemManager), this)
        Bukkit.getPluginManager().registerEvents(GemDisplayListener(currentGemManager), this)
        Bukkit.getPluginManager().registerEvents(GemInventoryListener(currentGemManager, currentLanguageManager), this)
        Bukkit.getPluginManager().registerEvents(GemBlockProtectionListener(currentGemManager), this)
        Bukkit.getPluginManager().registerEvents(GemCustodyListener(currentGemManager, currentLanguageManager), this)
        Bukkit.getPluginManager().registerEvents(PlayerEventListener(this, currentGemManager), this)
        Bukkit.getPluginManager().registerEvents(WorldLoadListener(currentGemManager), this)
        quickShopIntegrationHealth =
            QuickShopHikariBridge(this, currentGemManager, currentLanguageManager).register()
        if (quickShopIntegrationHealth.releaseBlocking) {
            throw IllegalStateException(
                "QuickShop-Hikari is installed without active RuleGems trade protection: " +
                    quickShopIntegrationHealth.detail,
            )
        }
        currentGemManager.custodyAuditor.start()

        val consumeListener = GemConsumeListener(this, currentGemManager, currentGameplayConfig, currentLanguageManager)
        gemConsumeListener = consumeListener
        if (currentGameplayConfig.isHoldToRedeemEnabled) {
            Bukkit.getPluginManager().registerEvents(consumeListener, this)
        }

        val allowanceListener = CommandAllowanceListener(
            currentGemManager.allowanceManager,
            currentLanguageManager,
            customCommandExecutor,
            currentGameplayConfig,
            TransferExecutionCoordinator(
                transferOperations,
                currentGemManager.allowanceManager,
                customCommandExecutor,
                BooleanSupplier { currentGemManager.saveGemsSync() },
                logger,
            ),
        )
        commandAllowanceListener = allowanceListener
        Bukkit.getPluginManager().registerEvents(allowanceListener, this)

        if (currentGameplayConfig.isOpEscalationAllowed) {
            logger.warning("========================================")
            logger.warning("allow_op_escalation is ENABLED!")
            logger.warning("This temporarily grants OP to players when executing allowed commands.")
            logger.warning("This is a security risk. Consider using 'console:' executor prefix instead.")
            logger.warning("========================================")
        }

        RuleGemsDoctor(this).logWarnings()

        SchedulerUtil.globalRun(
            this,
            { currentGemManager.checkPlayersNearRuleGems() },
            PROXIMITY_CHECK_INTERVAL,
            PROXIMITY_CHECK_INTERVAL,
        )

        currentGemManager.startParticleEffectTask(Particle.FLAME)

        SchedulerUtil.globalRun(
            this,
            { currentGemManager.saveGems() },
            AUTO_SAVE_INTERVAL,
            AUTO_SAVE_INTERVAL,
        )

        powerStructureManager.startEffectRefreshTask()

        refreshAllowedCommandProxies()

        currentLanguageManager.logMessage("plugin_enabled")
        currentLanguageManager.logMessage("documentation", linkPlaceholders())
    }

    private fun initializePermissionProvider() {
        val luckPermsProvider = LuckPermsPermissionProvider(this)
        if (luckPermsProvider.isAvailable()) {
            permissionProvider = luckPermsProvider
            logger.info("Using LuckPerms permission provider.")
            return
        }

        if (server.pluginManager.isPluginEnabled("Vault")) {
            try {
                val rsp = server.servicesManager.getRegistration(Permission::class.java)
                if (rsp != null) {
                    permissionProvider = VaultPermissionProvider(this, rsp.provider)
                    logger.info("Using Vault permission provider.")
                    return
                }
            } catch (e: Exception) {
                logger.warning("Failed to initialize Vault permissions: " + e.message)
            }
        }

        permissionProvider = BukkitPermissionProvider()
        logger.info("Using Bukkit permission provider.")
    }

    override fun disablePlugin() {
    }

    fun loadPlugin(): Boolean {
        val report = ReloadChain.create()
            .failurePolicy(ReloadFailurePolicy.ABORT)
            .add("defaults") { saveDefaultResources() }
            .add("transfer-operations", transferOperations)
            .add("migrations") { migrateConfigAndLang() }
            .add("language-defaults") { languageManager.updateBundledLanguages() }
            .add("config-and-storage-validation", configManager)
            .add("language", languageManager)
            .add("rule-gate") {
                featureManager.prepareRuleGate()
                powerStructureManager.setRuleGateFeature(featureManager.ruleGateFeature)
                gemManager.allowanceManager.setRuleGateFeature(featureManager.ruleGateFeature)
            }
            .add("gem-data", gemManager)
            .add("runtime") { refreshRuntimeAfterLoad() }
            .addIf("features", { ::featureManager.isInitialized }) {
                featureManager.reload()
                configureAllowanceSourceLookups()
            }
            .add("economy") {
                economyProvider = VaultTransfers.hook(this)
                // Retain the executor so a config reload does not reset command cooldowns.
                customCommandExecutor.economyProvider = economyProvider
            }
            .run()
        lastReloadReport = report
        for (failure in report.failures()) {
            logger.log(Level.SEVERE, "RuleGems reload failed at " + failure.stage(), failure.cause())
        }
        return report.ok()
    }

    private fun refreshRuntimeAfterLoad() {
        if (gameplayConfig.isTransferDirectivesEnabled) {
            logger.warning(
                "economy.transfer_directives_enabled is true. Vault transfers use compensation, " +
                    "not a cross-account transaction; review uncertain results before retrying.",
            )
        }
        // 配置(含 effects.duration/refresh_interval)已刷新；若刷新任务在运行则用新间隔重启
        if (::powerStructureManager.isInitialized) {
            powerStructureManager.restartEffectRefreshTaskIfRunning()
        }
        gemManager.initializePlacedGemBlocks()
        gemManager.ensureConfiguredGemsPresent()

        val currentGemConsumeListener = gemConsumeListener
        if (currentGemConsumeListener != null) {
            org.bukkit.event.HandlerList.unregisterAll(currentGemConsumeListener)
            if (gameplayConfig.isHoldToRedeemEnabled) {
                Bukkit.getPluginManager().registerEvents(currentGemConsumeListener, this)
            }
        }

    }

    fun reloadFromCommand(): ReloadResult {
        val coordinator = RuleGemsReloadCoordinator(
            gemManager.globalOperationCoordinator,
            Runnable { guiManager.closeSessions() },
            Runnable { featureManager.appointFeature?.saveData() },
            BooleanSupplier { gemManager.saveGemsSync() },
            BooleanSupplier { loadPlugin() },
            Runnable { refreshAllowedCommandProxies() },
        )
        val result = coordinator.reload()
        // Startup logs the same findings itself, once every integration is known.
        if (result == ReloadResult.SUCCESS) RuleGemsDoctor(this).logWarnings()
        val report = coordinator.report
        if (report != null && report.failures().none { it.stage() == "load" }) {
            lastReloadReport = report
            for (failure in report.failures()) {
                logger.log(Level.SEVERE, "RuleGems reload failed at " + failure.stage(), failure.cause())
            }
        }
        return result
    }

    enum class ReloadResult {
        SUCCESS,
        FAILED,
        BUSY,
    }

    private fun configureAllowanceSourceLookups() {
        if (!::gemManager.isInitialized || !::featureManager.isInitialized) {
            return
        }
        val currentFeatureManager = featureManager
        val allowanceManager = gemManager.allowanceManager
        if (allowanceManager == null) {
            return
        }
        allowanceManager.setAppointmentPowerLookup { key ->
            val appointFeature: AppointFeature? = currentFeatureManager.appointFeature
            if (appointFeature == null || key == null) {
                return@setAppointmentPowerLookup null
            }
            var def: AppointDefinition? = appointFeature.getAppointDefinition(key)
            if (def == null) {
                for ((entryKey, entryValue) in appointFeature.getAppointDefinitions()) {
                    if (entryKey != null && entryKey.equals(key, ignoreCase = true)) {
                        def = entryValue
                        break
                    }
                }
            }
            def?.powerStructure
        }
    }

    private fun saveDefaultResources() {
        ResourceFiles(this).saveIfMissing(
            listOf(
                "config.yml",
                "lang/zh_CN.yml",
                "lang/en_US.yml",
            ),
        )
    }

    @Throws(MigrationException::class)
    private fun migrateConfigAndLang() {
        val migrations = MigrationRunner(this)
        migrations.run(
            MigrationPlan.yaml("RuleGems config", "config.yml")
                .versionKey("config-version")
                .targetVersion(CURRENT_CONFIG_VERSION)
                .addStep(
                    NoOpMigrationStep(
                        LEGACY_CONFIG_VERSION,
                        VERSIONED_CONFIG_VERSION,
                        "Add RuleGems config-version.",
                    ),
                )
                .addStep(OfficialLinkMigrationStep(VERSIONED_CONFIG_VERSION, CURRENT_CONFIG_VERSION)),
        )
        migrateLang(migrations, "zh_CN")
        migrateLang(migrations, "en_US")
    }

    @Throws(MigrationException::class)
    private fun migrateLang(migrations: MigrationRunner, locale: String) {
        val defaults = YamlConfiguration()
        requireNotNull(getResource("lang/$locale.yml")).use { stream ->
            defaults.load(InputStreamReader(stream, StandardCharsets.UTF_8))
        }
        migrations.run(
            MigrationPlan.yaml("RuleGems lang $locale", "lang/$locale.yml")
                .versionKey("lang-version")
                .targetVersion(TransferMessageMigrationStep.VERSION)
                .addStep(LegacyTextToMiniMessageStep(1, 2))
                .addStep(TransferMessageMigrationStep(defaults)),
        )
    }

    private fun linkPlaceholders(): Map<String, String> = RuleGemsLinks.placeholders(config)

    fun refreshAllowedCommandProxies() {
        val map = getCommandMapSafely()
        val listener = commandAllowanceListener
        if (map == null || listener == null) {
            return
        }
        unregisterProxyCommands(map)
        val configuredLabels = configManager.collectAllowedCommandLabels() ?: Collections.emptySet()

        val registered: MutableSet<String> = HashSet()
        val known = CommandMaps.knownCommands(map, logger)
        for (label in configuredLabels) {
            if (label.isNullOrEmpty()) {
                continue
            }
            val normalized = label.lowercase(Locale.ROOT)
            val existing = map.getCommand(normalized)
            if (existing != null && existing !is AllowedCommandProxy) {
                logger.warning(
                    "Skipping proxy registration for /$normalized because another plugin already provides it. " +
                        "RuleGems will still intercept this command for players with matching allowed-command uses.",
                )
                continue
            }

            val proxy = AllowedCommandProxy(normalized, this, listener)
            map.register("rulegems", proxy)
            proxyCommands[normalized] = proxy
            registered.add(normalized)
            if (known != null) {
                known[normalized] = proxy
                known["rulegems:$normalized"] = proxy
            }
        }
        listener.updateProxyLabels(registered)
    }

    private fun unregisterProxyCommands(map: CommandMap) {
        if (proxyCommands.isEmpty()) {
            return
        }
        // Removes by identity, so a label another plugin won is never deleted out from under it.
        for (proxy in proxyCommands.values) {
            CommandMaps.unregister(map, proxy, logger)
        }
        proxyCommands.clear()
    }

    private fun getCommandMapSafely(): CommandMap? {
        cachedCommandMap?.let { return it }
        return CommandMaps.resolve(server, logger).also { cachedCommandMap = it }
    }


    companion object {
        private const val LEGACY_CONFIG_VERSION = 1
        private const val VERSIONED_CONFIG_VERSION = 2
        private const val CURRENT_CONFIG_VERSION = 3
        private const val TICKS_PER_SECOND = 20L
        private const val PROXIMITY_CHECK_INTERVAL = TICKS_PER_SECOND
        private const val AUTO_SAVE_INTERVAL = TICKS_PER_SECOND * 60 * 60
    }
}
