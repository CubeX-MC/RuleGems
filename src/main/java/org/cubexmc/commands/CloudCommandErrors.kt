package org.cubexmc.commands

import org.cubexmc.manager.LanguageManager
import org.incendo.cloud.CommandManager
import org.incendo.cloud.context.CommandContext
import org.incendo.cloud.exception.ArgumentParseException
import org.incendo.cloud.exception.InvalidSyntaxException
import org.incendo.cloud.exception.NoPermissionException
import org.incendo.cloud.exception.NoSuchCommandException
import org.incendo.cloud.exception.parsing.NumberParseException

/** Replaces Cloud's built-in English errors with the plugin's own texts and command guide. */
internal class CloudCommandErrors(
    private val languageManager: LanguageManager,
    private val help: RuleGemsCommandHelp,
) {
    fun install(manager: CommandManager<RuleGemsCommandActor>) {
        val errors = manager.exceptionController()
        errors.registerHandler(NoSuchCommandException::class.java) { explain(it.context()) }
        errors.registerHandler(InvalidSyntaxException::class.java) { explain(it.context()) }
        errors.registerHandler(ArgumentParseException::class.java) { failure ->
            val cause = failure.exception().cause
            if (cause is NumberParseException) {
                val sender = failure.context().sender().sender()
                languageManager.sendMessage(sender, "command.guide.invalid_number", mapOf("input" to cause.input()))
            }
            explain(failure.context())
        }
        errors.registerHandler(NoPermissionException::class.java) {
            languageManager.sendMessage(it.context().sender().sender(), "command.no_permission")
        }
    }

    private fun explain(context: CommandContext<RuleGemsCommandActor>) {
        val words = context.rawInput().input().trim().split(' ').filter(String::isNotEmpty)
        help.explain(context.sender().sender(), words.drop(1))
    }
}
