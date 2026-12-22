package org.cubexmc.integration

import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.BlockState
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.cubexmc.RuleGems
import java.util.concurrent.atomic.AtomicReference

/** CoreProtect exposes getAPI(), rather than a Bukkit service. Resolve it anew through its own loader. */
// A third-party provider or Bukkit snapshot can throw arbitrary runtime failures; audit must not break gameplay.
@Suppress("TooGenericExceptionCaught")
class CoreProtectBridge(private val plugin: RuleGems) {
    private val status = AtomicReference<String>()

    fun snapshot(block: Block): BlockState? = try {
        block.state
    } catch (failure: RuntimeException) {
        reportFailure(failure)
        null
    } catch (failure: LinkageError) {
        reportFailure(failure)
        null
    }

    fun logPlacement(actor: String, block: Block) {
        snapshot(block)?.let { logBlock("logPlacement", actor, it) }
    }

    fun logRemoval(actor: String, snapshot: BlockState) = logBlock("logRemoval", actor, snapshot)

    fun logInteraction(actor: String, location: Location) {
        invoke("logInteraction", arrayOf(String::class.java, Location::class.java), arrayOf(actor, location.clone()))
    }

    private fun logBlock(method: String, actor: String, snapshot: BlockState) {
        try {
            if (snapshot.type.isAir) return
            invoke(
                method,
                arrayOf(String::class.java, Location::class.java, Material::class.java, BlockData::class.java),
                arrayOf(actor, snapshot.location.clone(), snapshot.type, snapshot.blockData.clone()),
            )
        } catch (failure: RuntimeException) {
            reportFailure(failure)
        } catch (failure: LinkageError) {
            reportFailure(failure)
        }
    }

    // Reflection's vararg signatures require spreading these short arrays.
    @Suppress("SpreadOperator")
    private fun invoke(method: String, types: Array<Class<*>>, arguments: Array<Any>) {
        try {
            val connection = resolveApi() ?: return
            if (connection.type.getMethod(method, *types).invoke(connection.instance, *arguments) != true) {
                report(
                    "rejected", "CoreProtect rejected a RuleGems record; check CoreProtect logging settings. " +
                        "RuleGems history remains available.",
                )
            } else if (status.getAndSet("active") != "active") {
                plugin.logger.info("CoreProtect gem logging active (API ${connection.version}).")
            }
        } catch (failure: ReflectiveOperationException) {
            reportFailure(failure)
        } catch (failure: RuntimeException) {
            reportFailure(failure)
        } catch (failure: LinkageError) {
            reportFailure(failure)
        }
    }

    private fun resolveApi(): ApiConnection? {
        val provider = plugin.server.pluginManager.getPlugin("CoreProtect") ?: return null
        return if (!provider.isEnabled) {
            report("disabled", "CoreProtect is disabled; RuleGems history remains available.")
            null
        } else {
            val type = Class.forName("net.coreprotect.CoreProtectAPI", false, provider.javaClass.classLoader)
            val api = provider.javaClass.getMethod("getAPI").invoke(provider)
            val enabled = type.isInstance(api) && type.getMethod("isEnabled").invoke(api) == true
            val version = if (enabled) (type.getMethod("APIVersion").invoke(api) as Number).toInt() else 0
            if (!enabled || version < MIN_API_VERSION) {
                report(
                    "unsupported", "CoreProtect API is disabled or incompatible (requires API 7+); " +
                        "RuleGems history remains available.",
                )
                null
            } else {
                ApiConnection(type, api, version)
            }
        }
    }

    private fun reportFailure(failure: Throwable) {
        report(
            "failed", "CoreProtect gem logging failed: ${failure.cause?.message ?: failure.message}. " +
                "RuleGems history remains available.",
        )
    }

    private fun report(key: String, message: String) {
        if (status.getAndSet(key) != key) plugin.logger.warning(message)
    }

    private data class ApiConnection(val type: Class<*>, val instance: Any, val version: Int)

    companion object {
        private const val MIN_API_VERSION = 7
        const val SCATTER_ACTOR = "#rulegems-scatter"
        const val ESCAPE_ACTOR = "#rulegems-escape"
        const val RECOLLECT_ACTOR = "#rulegems-recollect"
    }
}
