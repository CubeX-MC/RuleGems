package org.cubexmc.manager

import org.bukkit.entity.Player
import org.bukkit.Location
import org.cubexmc.RuleGems
import org.cubexmc.core.CubexText
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.nio.charset.StandardCharsets
import java.nio.file.StandardOpenOption
import java.util.Locale
import java.util.UUID
import java.time.Instant
import java.time.ZoneId

class HistoryLogger(
    private val plugin: RuleGems,
    private val languageManager: LanguageManager?,
) {
    private val logsDirectory = File(plugin.dataFolder, "history")
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val fileNameFormat = DateTimeFormatter.ofPattern("yyyy-MM")
    private val reader = HistoryFileReader(logsDirectory, plugin.logger)

    init {
        if (!logsDirectory.exists()) {
            logsDirectory.mkdirs()
        }
    }

    fun logGemRedeem(
        player: Player,
        gemKey: String,
        gemDisplayName: String?,
        permissions: List<String>?,
        vaultGroup: String?,
        previousOwner: String?,
    ) {
        val timestamp = LocalDateTime.now().format(dateFormat)
        val placeholders: MutableMap<String, String> = HashMap()
        placeholders["player"] = player.name
        placeholders["player_uuid"] = player.uniqueId.toString()
        val gemName = gemDisplayName ?: gemKey
        placeholders["gem_name"] = gemName
        placeholders["gem_key"] = gemKey

        var previousOwnerSection = ""
        if (!previousOwner.isNullOrEmpty()) {
            previousOwnerSection = formatHistoryMessage(
                "history.redeem.previous_owner",
                mapOf("previous_owner" to previousOwner),
            )
            if (previousOwnerSection.isEmpty()) {
                previousOwnerSection = " | 前任: $previousOwner"
            }
        }

        var permissionsSection = ""
        if (!permissions.isNullOrEmpty()) {
            val joined = permissions.joinToString(", ")
            permissionsSection = formatHistoryMessage("history.redeem.permissions", mapOf("permissions" to joined))
            if (permissionsSection.isEmpty()) {
                permissionsSection = " | Permissions: [$joined]"
            }
        }

        var vaultGroupSection = ""
        if (!vaultGroup.isNullOrEmpty()) {
            vaultGroupSection = formatHistoryMessage("history.redeem.vault_group", mapOf("vault_group" to vaultGroup))
            if (vaultGroupSection.isEmpty()) {
                vaultGroupSection = " | Vault group: $vaultGroup"
            }
        }

        placeholders["previous_owner_section"] = previousOwnerSection
        placeholders["permissions_section"] = permissionsSection
        placeholders["vault_group_section"] = vaultGroupSection

        var message = formatHistoryMessage("history.redeem.entry", placeholders)
        if (message.isEmpty()) {
            message = buildFallbackRedeem(player, gemKey, gemDisplayName, permissions, vaultGroup, previousOwner)
        }

        writeEvent("[$timestamp] $message", "redeem", placeholders)
    }

    fun logPermissionRevoke(
        playerUuid: String,
        playerName: String?,
        gemKey: String,
        gemDisplayName: String?,
        permissions: List<String>?,
        vaultGroup: String?,
        reason: String?,
    ) {
        val timestamp = LocalDateTime.now().format(dateFormat)
        val placeholders: MutableMap<String, String> = HashMap()
        placeholders["player_name"] = playerName ?: "Unknown"
        placeholders["player_uuid"] = playerUuid
        val gemName = gemDisplayName ?: gemKey
        placeholders["gem_name"] = gemName
        placeholders["gem_key"] = gemKey

        var reasonSection = ""
        if (!reason.isNullOrEmpty()) {
            reasonSection = formatHistoryMessage("history.revoke.reason", mapOf("reason" to reason))
            if (reasonSection.isEmpty()) {
                reasonSection = " | 原因: $reason"
            }
        }

        var permissionsSection = ""
        if (!permissions.isNullOrEmpty()) {
            val joined = permissions.joinToString(", ")
            permissionsSection = formatHistoryMessage("history.revoke.permissions", mapOf("permissions" to joined))
            if (permissionsSection.isEmpty()) {
                permissionsSection = " | Revoked permissions: [$joined]"
            }
        }

        var vaultGroupSection = ""
        if (!vaultGroup.isNullOrEmpty()) {
            vaultGroupSection = formatHistoryMessage("history.revoke.vault_group", mapOf("vault_group" to vaultGroup))
            if (vaultGroupSection.isEmpty()) {
                vaultGroupSection = " | Revoked group: $vaultGroup"
            }
        }

        placeholders["reason_section"] = reasonSection
        placeholders["permissions_section"] = permissionsSection
        placeholders["vault_group_section"] = vaultGroupSection

        var message = formatHistoryMessage("history.revoke.entry", placeholders)
        if (message.isEmpty()) {
            message = buildFallbackRevoke(playerUuid, playerName, gemKey, gemDisplayName, permissions, vaultGroup, reason)
        }

        writeEvent("[$timestamp] $message", "revoke", placeholders)
    }

    fun logFullSetRedeem(player: Player, gemCount: Int, permissions: List<String>?, previousFullSetOwner: String?) {
        val timestamp = LocalDateTime.now().format(dateFormat)
        val placeholders: MutableMap<String, String> = HashMap()
        placeholders["player"] = player.name
        placeholders["player_uuid"] = player.uniqueId.toString()
        placeholders["gem_count"] = gemCount.toString()

        var previousOwnerSection = ""
        if (!previousFullSetOwner.isNullOrEmpty()) {
            previousOwnerSection = formatHistoryMessage(
                "history.full_set.previous_owner",
                mapOf("previous_owner" to previousFullSetOwner),
            )
            if (previousOwnerSection.isEmpty()) {
                previousOwnerSection = " | 前任统治者: $previousFullSetOwner"
            }
        }

        var permissionsSection = ""
        if (!permissions.isNullOrEmpty()) {
            val joined = permissions.joinToString(", ")
            permissionsSection = formatHistoryMessage("history.full_set.permissions", mapOf("permissions" to joined))
            if (permissionsSection.isEmpty()) {
                permissionsSection = " | Total permissions: [$joined]"
            }
        }

        placeholders["previous_owner_section"] = previousOwnerSection
        placeholders["permissions_section"] = permissionsSection

        var message = formatHistoryMessage("history.full_set.entry", placeholders)
        if (message.isEmpty()) {
            message = buildFallbackFullSet(player, gemCount, permissions, previousFullSetOwner)
        }

        writeEvent("[$timestamp] $message", "full_set", placeholders)
    }

    fun logGemPlace(player: Player, gemKey: String, location: String) {
        val timestamp = LocalDateTime.now().format(dateFormat)
        val placeholders = mapOf(
            "player" to player.name,
            "player_uuid" to player.uniqueId.toString(),
            "gem_key" to gemKey,
            "location" to location,
        )
        var message = formatHistoryMessage("history.place.entry", placeholders)
        if (message.isEmpty()) {
            message = buildFallbackPlace(player, gemKey, location)
        }
        writeEvent("[$timestamp] $message", "place", placeholders)
    }

    fun logGemBreak(player: Player, gemKey: String, location: String) {
        val timestamp = LocalDateTime.now().format(dateFormat)
        val placeholders = mapOf(
            "player" to player.name,
            "player_uuid" to player.uniqueId.toString(),
            "gem_key" to gemKey,
            "location" to location,
        )
        var message = formatHistoryMessage("history.break.entry", placeholders)
        if (message.isEmpty()) {
            message = buildFallbackBreak(player, gemKey, location)
        }
        writeEvent("[$timestamp] $message", "break", placeholders)
    }

    fun logGemScatter(gemId: UUID, gemKey: String, location: Location, context: GemPlacementContext) {
        logGemActivity(
            "scatter", gemId, gemKey, location, context,
        )
    }

    fun logGemPickup(player: Player, gemId: UUID, gemKey: String, location: Location) {
        logGemActivity(
            "pickup", gemId, gemKey, null, GemPlacementContext("pickup", player.name, player.uniqueId, location),
        )
    }

    fun logGemEscape(gemId: UUID, gemKey: String, from: Location, to: Location, mode: GemEscapeMode) {
        logGemActivity(
            "escape", gemId, gemKey, to, GemPlacementContext(mode.name.lowercase(Locale.ROOT), origin = from),
        )
    }

    private fun logGemActivity(
        action: String,
        gemId: UUID,
        gemKey: String,
        to: Location?,
        context: GemPlacementContext,
    ) {
        val playerName = context.playerName
        val playerUuid = context.playerUuid
        val reason = context.reason
        val from = context.origin
        val placeholders = mapOf(
            "gem_uuid" to gemId.toString(), "gem_key" to gemKey,
            "player" to playerName, "player_uuid" to (playerUuid?.toString() ?: "-"),
            "from" to formatLocation(from), "to" to formatLocation(to), "reason" to reason,
        )
        val message = formatHistoryMessage("history.$action.entry", placeholders).ifEmpty {
            "[Gem $action] Player: $playerName (${placeholders["player_uuid"]}) | Gem: $gemKey ($gemId) " +
                "| From: ${placeholders["from"]} | To: ${placeholders["to"]} | Reason: $reason"
        }
        writeEvent("[${LocalDateTime.now().format(dateFormat)}] $message", action, placeholders)
    }

    private fun formatLocation(location: Location?): String = if (location == null) "-" else
        "${location.world?.name ?: "unknown"} (${location.blockX}, ${location.blockY}, ${location.blockZ})"

    private fun formatHistoryMessage(key: String, placeholders: Map<String, String>?): String {
        val manager = languageManager ?: return ""
        var template = manager.getMessage(key)
        if (template.startsWith("Missing message")) {
            return ""
        }
        if (!placeholders.isNullOrEmpty()) {
            template = manager.formatText(template, placeholders) ?: ""
        }
        return CubexText.translateColorCodes(template) ?: ""
    }

    private fun buildFallbackRedeem(
        player: Player,
        gemKey: String,
        gemDisplayName: String?,
        permissions: List<String>?,
        vaultGroup: String?,
        previousOwner: String?,
    ): String {
        val builder = StringBuilder("§e[Gem Redeem] ")
        builder.append("Player: ").append(player.name).append(" (").append(player.uniqueId).append(") ")
        builder.append("| Gem: ").append(gemDisplayName ?: gemKey).append(" (").append(gemKey).append(")")
        if (!previousOwner.isNullOrEmpty()) {
            builder.append(" | Previous: ").append(previousOwner)
        }
        if (!permissions.isNullOrEmpty()) {
            builder.append(" | Permissions: [").append(permissions.joinToString(", ")).append("]")
        }
        if (!vaultGroup.isNullOrEmpty()) {
            builder.append(" | Vault group: ").append(vaultGroup)
        }
        return builder.toString()
    }

    private fun buildFallbackRevoke(
        playerUuid: String,
        playerName: String?,
        gemKey: String,
        gemDisplayName: String?,
        permissions: List<String>?,
        vaultGroup: String?,
        reason: String?,
    ): String {
        val builder = StringBuilder("§c[Permission Revoke] ")
        builder.append("Player: ").append(playerName ?: "Unknown").append(" (").append(playerUuid).append(") ")
        builder.append("| Gem: ").append(gemDisplayName ?: gemKey).append(" (").append(gemKey).append(")")
        if (!reason.isNullOrEmpty()) {
            builder.append(" | Reason: ").append(reason)
        }
        if (!permissions.isNullOrEmpty()) {
            builder.append(" | Revoked permissions: [").append(permissions.joinToString(", ")).append("]")
        }
        if (!vaultGroup.isNullOrEmpty()) {
            builder.append(" | Revoked group: ").append(vaultGroup)
        }
        return builder.toString()
    }

    private fun buildFallbackFullSet(player: Player, gemCount: Int, permissions: List<String>?, previousFullSetOwner: String?): String {
        val builder = StringBuilder("§6[Full Set Redeem] ")
        builder.append("Player: ").append(player.name).append(" (").append(player.uniqueId).append(") ")
        builder.append("| Gem count: ").append(gemCount)
        if (!previousFullSetOwner.isNullOrEmpty()) {
            builder.append(" | Previous ruler: ").append(previousFullSetOwner)
        }
        if (!permissions.isNullOrEmpty()) {
            builder.append(" | Total permissions: [").append(permissions.joinToString(", ")).append("]")
        }
        return builder.toString()
    }

    private fun buildFallbackPlace(player: Player, gemKey: String, location: String): String =
        "§a[Gem Placed] Player: " + player.name + " | Gem: " + gemKey + " | Location: " + location

    private fun buildFallbackBreak(player: Player, gemKey: String, location: String): String =
        "§c[Gem Broken] Player: " + player.name + " | Gem: " + gemKey + " | Location: " + location

    @Synchronized
    private fun writeEvent(logEntry: String, activity: String, placeholders: Map<String, String>) {
        val record = HistoryRecord(
            activity, System.currentTimeMillis(),
            placeholders.filterKeys { it !in HistoryRecord.COORDINATE_KEYS },
            placeholders.filterKeys { it in HistoryRecord.COORDINATE_KEYS },
        )
        val fileName = LocalDateTime.now().format(fileNameFormat)
        // Publish the public-view source only after the complete audit entry was written.
        if (writeLine(File(logsDirectory, "$fileName.log"), cleanLine(logEntry))) {
            writeLine(File(logsDirectory, "$fileName.jsonl"), record.encode())
        }
    }

    private fun writeLine(logFile: File, entry: String): Boolean {
        try {
            Files.newBufferedWriter(
                logFile.toPath(), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND,
            ).use { writer ->
                writer.write(entry)
                writer.newLine()
            }
            return true
        } catch (e: IOException) {
            plugin.logger.warning("Failed to write history log ${logFile.name}: " + e.message)
            return false
        }
    }

    private fun cleanLine(value: String): String = value.replace(Regex("§[0-9a-fk-or]"), "")
        .replace('\n', ' ').replace('\r', ' ')

    @Synchronized
    fun getPublicHistoryPage(
        page: Int,
        pageSize: Int,
        policy: PublicHistoryPolicy,
        playerName: String?,
        nowMillis: Long,
    ): HistoryPage {
        val cutoff = nowMillis - policy.delayMillis
        return reader.readMapped(page, pageSize, ".jsonl") { line ->
            val record = HistoryRecord.decode(line)
            if (record == null || record.occurredAt > cutoff || !record.matchesPlayer(playerName)) {
                null
            } else {
                renderPublicRecord(record, policy.visibility(record.activity))
            }
        }
    }

    private fun renderPublicRecord(record: HistoryRecord, mode: HistoryVisibility): String? {
        if (mode == HistoryVisibility.HIDDEN) return null
        val hidden = languageManager?.getMessage("history.public.coordinates_hidden") ?: "[coordinates hidden]"
        val coordinates = if (mode == HistoryVisibility.FULL) record.coordinates else
            record.coordinates.mapValues { hidden }
        val placeholders = record.fields + coordinates
        val key = "history.${record.activity}.entry"
        val formatted = formatHistoryMessage(key, placeholders).takeUnless { it.isEmpty() || it == key }
            ?: ("[Gem ${record.activity}] " + placeholders.entries.joinToString(" | ") { "${it.key}: ${it.value}" })
        val timestamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(record.occurredAt), ZoneId.systemDefault())
        return cleanLine("[${timestamp.format(dateFormat)}] $formatted")
    }

    @Synchronized
    fun getRecentHistoryPage(page: Int, pageSize: Int): HistoryPage = reader.read(page, pageSize) { true }

    @Synchronized
    fun getPlayerHistoryPage(playerName: String, page: Int, pageSize: Int): HistoryPage {
        val lowerPlayer = playerName.lowercase(Locale.ROOT)
        return reader.read(page, pageSize) { lineMatchesPlayer(it, lowerPlayer) }
    }

    fun getRecentHistory(lines: Int): List<String> = getRecentHistoryPage(1, maxOf(1, lines)).entries

    fun getPlayerHistory(playerName: String, lines: Int): List<String> = getPlayerHistoryPage(playerName, 1, maxOf(1, lines)).entries

    private fun lineMatchesPlayer(line: String?, lowerPlayer: String): Boolean {
        if (line.isNullOrEmpty()) {
            return false
        }
        val lowerLine = line.lowercase(Locale.ROOT)
        return lowerLine.contains("player: $lowerPlayer") ||
            lowerLine.contains("$lowerPlayer (") ||
            lowerLine.contains("| $lowerPlayer |") ||
            lowerLine.contains("玩家: $lowerPlayer")
    }

    class HistoryPage(val entries: List<String>, val totalCount: Int)
}
