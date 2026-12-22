package org.cubexmc.commands

import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.cubexmc.RuleGems
import org.cubexmc.command.ClickableLine
import org.cubexmc.command.CommandGuide
import org.cubexmc.command.CommandGuideKeys
import org.cubexmc.command.CommandGuideView
import org.cubexmc.command.CommandTopic
import org.cubexmc.manager.GameplayConfig
import org.cubexmc.manager.LanguageManager
import org.cubexmc.update.RuleGemsLinks
import java.util.Locale

/** Help, usage hints, typo correction and root completion for `/rulegems`, all from one table. */
class RuleGemsCommandHelp(
    private val plugin: RuleGems,
    gameplayConfig: GameplayConfig,
    private val languageManager: LanguageManager,
) {
    private val topics = RuleGemsCommandTopics(plugin, gameplayConfig)
    private val guide = CommandGuide(LABEL, topics.all)
    private val view = CommandGuideView(guide, KEYS) { _, key, placeholders -> render(key, placeholders) }

    /** `/rg help [command]`: everything the sender can use, or just the named command. */
    @JvmOverloads
    fun sendHelp(sender: CommandSender, words: List<String> = emptyList()) {
        if (words.firstOrNull()?.toIntOrNull() != null) {
            sendOverview(sender)
        } else {
            answer(sender, words) { target, typed -> view.sendHelp(target, typed) }
        }
    }

    /** Answers a command that could not run as typed, with one short, specific message. */
    fun explain(sender: CommandSender, words: List<String>) =
        answer(sender, words) { target, typed -> view.sendUsage(target, typed) }

    private fun answer(
        sender: CommandSender,
        words: List<String>,
        describe: (CommandSender, List<String>) -> Unit,
    ) {
        val typed = words.toMutableList()
        typed.firstOrNull()?.lowercase(Locale.ROOT)?.let { typed[0] = ALIASES[it] ?: it }
        val root = typed.firstOrNull()
        when {
            root == null -> sendOverview(sender)
            topics.all.none { it.path.substringBefore(' ') == root } -> view.sendUnknown(sender, words)
            root !in guide.literals(sender) -> sendDenied(sender, root)
            else -> describe(sender, typed)
        }
    }

    /** Root words completion may offer: only what this sender can actually run. */
    fun visibleNames(sender: CommandSender): List<String> = guide.literals(sender)

    fun isVisible(sender: CommandSender, word: String): Boolean {
        val name = word.lowercase(Locale.ROOT)
        return (ALIASES[name] ?: name) in guide.literals(sender)
    }

    private fun sendDenied(sender: CommandSender, root: String) {
        val needsPlayer = sender !is Player && root in PLAYER_ONLY
        languageManager.sendMessage(sender, if (needsPlayer) "command.player_only" else "command.no_permission")
    }

    private fun sendOverview(sender: CommandSender) {
        listOf("title", "intro", "tip").forEach { sendLine(sender, it) }
        sendSection(sender, "section_player", topics.playerTopics, topics.playerHints(sender))
        sendSection(sender, "section_admin", topics.adminTopics)
        sendSection(sender, "section_more", topics.moreTopics, LINK_LINES)
        sendLine(sender, "footer")
    }

    private fun sendSection(
        sender: CommandSender,
        header: String,
        section: List<CommandTopic>,
        extraLines: List<String> = emptyList(),
    ) {
        val visible = section.filter { it.visible(sender) }
        if (visible.isEmpty() && extraLines.isEmpty()) return
        sendLine(sender, "spacer")
        sendLine(sender, header)
        val marker = render("$HELP_KEY.item_marker", emptyMap())
        for (topic in visible) {
            val command = guide.commandFor(topic)
            val hint = render("$GUIDE_KEY.click_hint", mapOf("command" to command.trimEnd()))
            ClickableLine.suggest(sender, marker + render(topic.textKey, emptyMap()), command, hint)
        }
        val links = RuleGemsLinks.placeholders(plugin.config)
        extraLines.forEach { sender.sendMessage(marker + render("$HELP_KEY.$it", links)) }
    }

    private fun sendLine(sender: CommandSender, key: String) =
        sender.sendMessage(render("$HELP_KEY.$key", emptyMap()))

    private fun render(key: String, placeholders: Map<String, String>): String =
        languageManager.translateColorCodes(languageManager.formatMessage("messages.$key", placeholders))

    companion object {
        private const val LABEL = "rg"
        private const val HELP_KEY = RuleGemsCommandTopics.HELP_KEY
        private const val GUIDE_KEY = "command.guide"
        private val ALIASES = mapOf("menu" to "gui", "status" to "profile")
        private val LINK_LINES = listOf("link_documentation", "link_discord", "link_qq")
        private val PLAYER_ONLY = setOf(
            "gui", "profile", "redeem", "redeemall", "cabinet", "appoint", "dismiss", "revoke-power",
            "place", "tp", "setaltar", "removealtar",
        )
        private val KEYS = CommandGuideKeys(
            header = null,
            unknown = "$GUIDE_KEY.unknown",
            didYouMean = "$GUIDE_KEY.did_you_mean",
            usage = "$GUIDE_KEY.usage",
            clickHint = "$GUIDE_KEY.click_hint",
            page = "$GUIDE_KEY.page",
        )
    }
}
