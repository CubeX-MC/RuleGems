package org.cubexmc.listeners;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.cubexmc.RuleGems;
import org.cubexmc.manager.GameplayConfig;
import org.cubexmc.manager.GemManager;
import org.cubexmc.manager.LanguageManager;
import org.cubexmc.utils.SchedulerUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class GemConsumeListenerTest {

    private final GemManager gemManager = mock(GemManager.class);
    private final GameplayConfig gameplayConfig = mock(GameplayConfig.class);
    private final Player player = mock(Player.class);
    private final ItemStack gem = mock(ItemStack.class);
    private GemConsumeListener listener;
    private MockedStatic<SchedulerUtil> scheduler;

    @BeforeEach
    void setUp() {
        scheduler = mockStatic(SchedulerUtil.class);
        when(gameplayConfig.isHoldToRedeemEnabled()).thenReturn(true);
        when(gameplayConfig.isRedeemEnabled()).thenReturn(true);
        when(gameplayConfig.isSneakToRedeem()).thenReturn(true);
        when(player.getUniqueId()).thenReturn(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        when(player.getLocation()).thenReturn(mock(Location.class));
        when(player.isSneaking()).thenReturn(true);
        when(player.hasPermission("rulegems.redeem")).thenReturn(true);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(gem);
        when(gem.clone()).thenReturn(gem);
        when(gemManager.isRuleGem(gem)).thenReturn(true);
        listener = new GemConsumeListener(mock(RuleGems.class), gemManager, gameplayConfig, mock(LanguageManager.class));
    }

    @AfterEach
    void tearDown() {
        scheduler.close();
    }

    /** 按住右键时客户端每 4 tick 重发一次交互；只拦第一次的话，第二次就会把宝石放到地上。 */
    @Test
    void everyClickOfAHeldRedeemOnABlockIsBlockedFromPlacingTheGem() {
        for (int click = 0; click < 3; click++) {
            assertEquals(Event.Result.DENY, rightClickBlock().useItemInHand(), "click " + click);
        }
    }

    @Test
    void standingPlayerCanStillPlaceTheGem() {
        when(player.isSneaking()).thenReturn(false);

        assertEquals(Event.Result.DEFAULT, rightClickBlock().useItemInHand());
    }

    private PlayerInteractEvent rightClickBlock() {
        PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, gem, mock(Block.class),
                org.bukkit.block.BlockFace.UP, EquipmentSlot.HAND);
        listener.onPlayerInteract(event);
        return event;
    }
}
