package org.cubexmc.commands.sub;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.cubexmc.manager.GemManager;
import org.cubexmc.manager.LanguageManager;
import org.cubexmc.manager.RedeemOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** 被拒绝的兑换已经说明过原因，命令不能再补一句"兑换成功"。 */
class RedeemCommandMessagesTest {

    private final GemManager gemManager = mock(GemManager.class);
    private final LanguageManager languageManager = mock(LanguageManager.class);
    private final Player player = mock(Player.class);

    @BeforeEach
    void setUp() {
        PlayerInventory inventory = mock(PlayerInventory.class);
        ItemStack gem = mock(ItemStack.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(gem);
        when(gem.getType()).thenReturn(Material.DIAMOND_BLOCK);
        when(gemManager.isRuleGem(gem)).thenReturn(true);
    }

    @ParameterizedTest
    @CsvSource({"REDEEMED,success", "NOT_READY,failed", "REJECTED,"})
    void eachOutcomeGetsAtMostOneMessage(RedeemOutcome outcome, String message) {
        when(gemManager.redeemGemInHand(player)).thenReturn(outcome);
        when(gemManager.redeemAll(player)).thenReturn(outcome);

        new RedeemSubCommand(gemManager, languageManager).execute(player, new String[0]);
        new RedeemAllSubCommand(gemManager, languageManager).execute(player, new String[0]);

        if (message != null) {
            verify(languageManager).sendMessage(player, "command.redeem." + message);
            verify(languageManager).sendMessage(player, "command.redeemall." + message);
        }
        verifyNoMoreInteractions(languageManager);
    }
}
