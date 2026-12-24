package org.cubexmc.manager;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.cubexmc.RuleGems;
import org.cubexmc.event.GemRedeemEvent;
import org.cubexmc.model.GemDefinition;
import org.cubexmc.model.PowerStructure;
import org.cubexmc.model.RedeemIngredient;
import org.cubexmc.model.RedeemRecipe;
import org.cubexmc.model.RedeemRequirements;
import org.cubexmc.utils.EffectUtils;
import org.cubexmc.utils.SchedulerUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GemManagerTest {
    private static final UUID WORLD_ID = UUID.fromString("30000000-0000-0000-0000-000000000003");

    private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID PREVIOUS_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");
    private static final UUID GEM_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID ICE_GEM_ID = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID OATH_GEM_ID = UUID.fromString("10000000-0000-0000-0000-000000000003");
    private static final UUID FIRE_GEM_ID_2 = UUID.fromString("10000000-0000-0000-0000-000000000004");
    private static final UUID FIRE_GEM_ID_3 = UUID.fromString("10000000-0000-0000-0000-000000000005");

    @Mock
    private RuleGems plugin;
    @Mock
    private ConfigManager configManager;
    @Mock
    private GemDefinitionParser gemParser;
    @Mock
    private GameplayConfig gameplayConfig;
    @Mock
    private EffectUtils effectUtils;
    @Mock
    private LanguageManager languageManager;
    @Mock
    private org.bukkit.entity.Player player;
    @Mock
    private Block block;
    @Mock
    private BlockPlaceEvent blockPlaceEvent;
    @Mock
    private PluginManager pluginManager;

    private MockedStatic<Bukkit> mockedBukkit;
    private MockedStatic<SchedulerUtil> mockedSchedulerUtil;
    private World world;
    private Location altarLocation;
    private GemDefinition fireGem;
    private GemDefinition iceGem;

    @BeforeEach
    void setUp() {
        mockedBukkit = mockStatic(Bukkit.class);
        mockedSchedulerUtil = mockStatic(SchedulerUtil.class);

        lenient().when(plugin.getName()).thenReturn("RuleGems");
        lenient().when(plugin.getLogger()).thenReturn(Logger.getLogger("RuleGemsTest"));
        lenient().when(plugin.getPowerStructureManager()).thenReturn(null);

        world = mock(World.class);
        lenient().when(world.getUID()).thenReturn(WORLD_ID);
        lenient().when(world.getName()).thenReturn("world");
        altarLocation = new Location(world, 10, 64, 10);
        fireGem = new GemDefinition.Builder("fire")
                .material(Material.DIAMOND_BLOCK)
                .displayName("Fire Gem")
                .powerStructure(new PowerStructure())
                .mutualExclusive(Collections.singletonList("ice"))
                .altarLocation(altarLocation)
                .randomPlaceCorner1(new Location(world, 20, 64, 20))
                .randomPlaceCorner2(new Location(world, 22, 64, 22))
                .build();
        iceGem = new GemDefinition.Builder("ice")
                .material(Material.EMERALD_BLOCK)
                .displayName("Ice Gem")
                .powerStructure(new PowerStructure())
                .randomPlaceCorner1(new Location(world, 30, 64, 30))
                .randomPlaceCorner2(new Location(world, 32, 64, 32))
                .build();

        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        lenient().when(gameplayConfig.isRedeemEnabled()).thenReturn(true);
        lenient().when(gameplayConfig.isPlaceRedeemEnabled()).thenReturn(true);
        lenient().when(gameplayConfig.getPlaceRedeemRadius()).thenReturn(3);

        lenient().when(player.getUniqueId()).thenReturn(PLAYER_ID);
        lenient().when(player.getName()).thenReturn("Tester");
        lenient().when(player.getLocation()).thenReturn(altarLocation);
        lenient().when(block.getLocation()).thenReturn(altarLocation);

        mockedBukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
        mockedBukkit.when(() -> Bukkit.getWorld(WORLD_ID)).thenReturn(world);
        mockedBukkit.when(() -> Bukkit.getWorld("world")).thenReturn(world);
        mockedBukkit.when(() -> Bukkit.getPlayer(any(UUID.class))).thenReturn(null);
        mockedBukkit.when(Bukkit::getOnlinePlayers).thenReturn(Collections.emptyList());
    }

    @AfterEach
    void tearDown() {
        if (mockedSchedulerUtil != null) {
            mockedSchedulerUtil.close();
        }
        if (mockedBukkit != null) {
            mockedBukkit.close();
        }
    }

    @Test
    void closeAfterFailedInitialLoadDoesNotSaveAnEmptyRuntime() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils, languageManager);
        when(configManager.readGemsData()).thenReturn(
                org.cubexmc.storage.StorageLoadResult.failure(new IllegalStateException("unreadable")));
        assertFalse(manager.loadGems());

        manager.close();
        manager.close();

        verify(configManager, never()).saveGemData(any());
        verify(configManager, never()).saveEmergencyGemData(any());
    }

    @Test
    void closeAfterSuccessfulLoadSavesOnlyOnce() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils, languageManager);
        when(configManager.readGemsData()).thenReturn(org.cubexmc.storage.StorageLoadResult.notFound(
                new org.bukkit.configuration.file.YamlConfiguration()));
        when(configManager.saveGemData(any())).thenReturn(org.cubexmc.storage.StorageSaveResult.success());
        when(configManager.getGemsData()).thenReturn(new org.bukkit.configuration.file.YamlConfiguration());
        assertTrue(manager.loadGems());

        manager.close();
        manager.close();

        verify(configManager).saveGemData(any());
    }

    @Test
    void altarRedeemConflictCancelsOriginalBlockPlaceAndKeepsStateUnchanged() {
        GemManager manager = createManagerWithHeldFireGem();
        manager.getPermissionManager().getPlayerUuidToRedeemedKeys().put(PLAYER_ID, Set.of("ice"));

        manager.handleGemBlockPlace(player, ruleGemItem(), block, blockPlaceEvent);

        verify(blockPlaceEvent).setCancelled(true);
        verify(pluginManager, never()).callEvent(any(Event.class));
        assertFalse(manager.getPermissionManager().getGemIdToRedeemer().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void cancelledAltarRedeemEventCancelsOriginalBlockPlaceAndKeepsStateUnchanged() {
        GemManager manager = createManagerWithHeldFireGem();
        doAnswer(invocation -> {
            GemRedeemEvent event = invocation.getArgument(0);
            event.setCancelled(true);
            return null;
        }).when(pluginManager).callEvent(any(GemRedeemEvent.class));

        manager.handleGemBlockPlace(player, ruleGemItem(), block, blockPlaceEvent);

        verify(blockPlaceEvent).setCancelled(true);
        assertFalse(manager.getPermissionManager().getGemIdToRedeemer().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void successfulAltarRedeemCancelsOriginalBlockPlaceBeforeManualStateMigration() {
        GemManager manager = createManagerWithHeldFireGem();

        manager.handleGemBlockPlace(player, ruleGemItem(), block, blockPlaceEvent);

        verify(blockPlaceEvent).setCancelled(true);
        assertEquals(PLAYER_ID, manager.getPermissionManager().getGemIdToRedeemer().get(GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void redeemAllCancelledEventLeavesFullSetStateUnchanged() {
        GemManager manager = createManagerWithHeldFullSet();
        UUID previousOwner = UUID.fromString("00000000-0000-0000-0000-000000000099");
        manager.getPermissionManager().setFullSetOwner(previousOwner);
        doAnswer(invocation -> {
            GemRedeemEvent event = invocation.getArgument(0);
            if (event.getContext() == GemRedeemEvent.RedeemContext.FULL_SET && "ice".equals(event.getGemKey())) {
                event.setCancelled(true);
            }
            return null;
        }).when(pluginManager).callEvent(any(GemRedeemEvent.class));

        assertEquals(RedeemOutcome.REJECTED, manager.redeemAll(player));

        assertEquals(previousOwner, manager.getPermissionManager().getFullSetOwner());
        assertTrue(manager.getPermissionManager().getGemIdToRedeemer().isEmpty());
        assertFalse(manager.getPermissionManager().getPlayerUuidToRedeemedKeys().containsKey(PLAYER_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(ICE_GEM_ID));
    }

    @Test
    void redeemAllCommitsOnlyAfterAllEventsPass() {
        GemManager manager = createManagerWithHeldFullSet();

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemAll(player));

        assertEquals(PLAYER_ID, manager.getPermissionManager().getFullSetOwner());
        assertEquals(PLAYER_ID, manager.getPermissionManager().getGemIdToRedeemer().get(GEM_ID));
        assertEquals(PLAYER_ID, manager.getPermissionManager().getGemIdToRedeemer().get(ICE_GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(ICE_GEM_ID));
        assertTrue(manager.getPermissionManager().getPlayerUuidToRedeemedKeys().get(PLAYER_ID).contains("fire"));
        assertTrue(manager.getPermissionManager().getPlayerUuidToRedeemedKeys().get(PLAYER_ID).contains("ice"));
    }

    @Test
    void handRedeemMissingHeldRequirementRejectsBeforeEvent() {
        fireGem = fireGemWithRequirements(new RedeemRequirements(
                List.of("oath"), List.of(), List.of(), List.of(), 0, List.of(), false, null));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID));
        GemManager manager = createManagerWithHeldFireGem();

        assertEquals(RedeemOutcome.REJECTED, manager.redeemGemInHand(player));

        verify(languageManager).sendMessage(eq(player), eq("command.redeem.requirements_missing_held"), anyMap());
        verify(pluginManager, never()).callEvent(any(GemRedeemEvent.class));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void handRedeemConsumesRequirementGemOnlyAfterEventPasses() {
        fireGem = fireGemWithRequirements(new RedeemRequirements(
                List.of(), List.of(), List.of("oath"), List.of(), 0, List.of(), false, null));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(OATH_GEM_ID));
        GemManager manager = createManagerWithHeldFireGem();
        manager.getStateManager().getGemUuidToKey().put(OATH_GEM_ID, "oath");
        manager.getStateManager().setGemHolder(OATH_GEM_ID, player);

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemGemInHand(player));

        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(OATH_GEM_ID));
    }

    @Test
    void cancelledRedeemEventDoesNotConsumeRequirementGem() {
        fireGem = fireGemWithRequirements(new RedeemRequirements(
                List.of(), List.of(), List.of("oath"), List.of(), 0, List.of(), false, null));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(OATH_GEM_ID));
        GemManager manager = createManagerWithHeldFireGem();
        manager.getStateManager().getGemUuidToKey().put(OATH_GEM_ID, "oath");
        manager.getStateManager().setGemHolder(OATH_GEM_ID, player);
        doAnswer(invocation -> {
            GemRedeemEvent event = invocation.getArgument(0);
            event.setCancelled(true);
            return null;
        }).when(pluginManager).callEvent(any(GemRedeemEvent.class));

        assertEquals(RedeemOutcome.REJECTED, manager.redeemGemInHand(player));

        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(OATH_GEM_ID));
    }

    @Test
    void selfConsumeAmountCountsTargetGemAndConsumesOnlyExtraInstances() {
        fireGem = fireGemWithRequirements(requirementsWithRecipes(List.of(new RedeemRecipe(
                List.of(), List.of(new RedeemIngredient("fire", 3)), List.of(), List.of(), 0, List.of()))));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(FIRE_GEM_ID_2), ruleGemItem(FIRE_GEM_ID_3));
        GemManager manager = createManagerWithHeldFireGem();
        addHeldGem(manager, FIRE_GEM_ID_2, "fire");
        addHeldGem(manager, FIRE_GEM_ID_3, "fire");

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemGemInHand(player));

        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(FIRE_GEM_ID_2));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(FIRE_GEM_ID_3));
    }

    @Test
    void selfConsumeAmountRejectsWhenTargetPlusInventoryIsTooSmall() {
        fireGem = fireGemWithRequirements(requirementsWithRecipes(List.of(new RedeemRecipe(
                List.of(), List.of(new RedeemIngredient("fire", 3)), List.of(), List.of(), 0, List.of()))));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(FIRE_GEM_ID_2));
        GemManager manager = createManagerWithHeldFireGem();
        addHeldGem(manager, FIRE_GEM_ID_2, "fire");

        assertEquals(RedeemOutcome.REJECTED, manager.redeemGemInHand(player));

        verify(languageManager).sendMessage(eq(player), eq("command.redeem.requirements_missing_consumed"), anyMap());
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(FIRE_GEM_ID_2));
    }

    @Test
    void anyOfUsesFirstSatisfiableRecipe() {
        fireGem = fireGemWithRequirements(requirementsWithRecipes(List.of(
                new RedeemRecipe(List.of(), List.of(new RedeemIngredient("fire", 3)), List.of(), List.of(), 0,
                        List.of()),
                new RedeemRecipe(List.of(), List.of(new RedeemIngredient("fire", 1),
                        new RedeemIngredient("oath", 1)), List.of(), List.of(), 0, List.of()))));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(OATH_GEM_ID));
        GemManager manager = createManagerWithHeldFireGem();
        addHeldGem(manager, OATH_GEM_ID, "oath");

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemGemInHand(player));

        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(OATH_GEM_ID));
    }

    @Test
    void requiresRedeemedAmountUsesOwnerKeyCounts() {
        fireGem = fireGemWithRequirements(requirementsWithRecipes(List.of(new RedeemRecipe(
                List.of(), List.of(), List.of(new RedeemIngredient("ice", 2)), List.of(), 0, List.of()))));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        setInventory(ruleGemItem(GEM_ID));
        GemManager manager = createManagerWithHeldFireGem();
        manager.getPermissionManager().getOwnerKeyCount().put(PLAYER_ID, new java.util.HashMap<>(Map.of("ice", 2)));

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemGemInHand(player));

        assertFalse(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void redeemAllDoesNotBypassGemRequirementsByDefault() {
        fireGem = fireGemWithRequirements(new RedeemRequirements(
                List.of("oath"), List.of(), List.of(), List.of(), 0, List.of(), false, null));
        lenient().when(gemParser.getGemDefinitions()).thenReturn(List.of(fireGem, iceGem));
        GemManager manager = createManagerWithHeldFullSet();

        assertEquals(RedeemOutcome.REJECTED, manager.redeemAll(player));

        verify(languageManager).sendMessage(eq(player), eq("command.redeem.requirements_redeemall_blocked"), anyMap());
        assertFalse(manager.getPermissionManager().getPlayerUuidToRedeemedKeys().containsKey(PLAYER_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(ICE_GEM_ID));
    }

    @Test
    void rightClickGemInteractionDeniedByProtectionAllowsBlockButLeavesItemInHand() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        Location gemLoc = new Location(world, 5, 64, 5);
        manager.getStateManager().bindPlacedGem(gemLoc, GEM_ID);

        Block gemBlock = mock(Block.class);
        when(gemBlock.getLocation()).thenReturn(gemLoc);
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getClickedBlock()).thenReturn(gemBlock);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DENY);

        manager.handleGemBlockInteract(event);

        verify(event).setUseInteractedBlock(Event.Result.ALLOW);
        verify(event, never()).setUseItemInHand(any());
    }

    @Test
    void leftClickPickupOnGemBlockForcesBothResultsAllow() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        Location gemLoc = new Location(world, 5, 64, 5);
        manager.getStateManager().bindPlacedGem(gemLoc, GEM_ID);

        Block gemBlock = mock(Block.class);
        when(gemBlock.getLocation()).thenReturn(gemLoc);
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getClickedBlock()).thenReturn(gemBlock);
        when(event.getAction()).thenReturn(Action.LEFT_CLICK_BLOCK);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DENY);
        when(event.useItemInHand()).thenReturn(Event.Result.DENY);

        manager.handleGemBlockInteract(event);

        verify(event).setUseInteractedBlock(Event.Result.ALLOW);
        verify(event).setUseItemInHand(Event.Result.ALLOW);
    }

    @Test
    void nonGemBlockInteractionIsLeftUnchanged() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);

        Block normalBlock = mock(Block.class);
        when(normalBlock.getLocation()).thenReturn(new Location(world, 7, 64, 7));
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getClickedBlock()).thenReturn(normalBlock);

        manager.handleGemBlockInteract(event);

        verify(event, never()).setUseInteractedBlock(any());
    }

    @Test
    void placedGemInteractionAllowedByProtectionIsLeftUnchanged() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        Location gemLoc = new Location(world, 5, 64, 5);
        manager.getStateManager().bindPlacedGem(gemLoc, GEM_ID);

        Block gemBlock = mock(Block.class);
        when(gemBlock.getLocation()).thenReturn(gemLoc);
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getClickedBlock()).thenReturn(gemBlock);
        when(event.useInteractedBlock()).thenReturn(Event.Result.ALLOW);

        manager.handleGemBlockInteract(event);

        verify(event, never()).setUseInteractedBlock(any());
    }

    @Test
    void holdingAGemDeniesTheBlockFromConsumingIt() {
        // 反转白名单：不枚举容器材质，因此置物架、饰纹陶罐等新方块无需改代码就被覆盖。
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);

        ItemStack heldGem = heldRuleGem();
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getItem()).thenReturn(heldGem);

        manager.handleGemBlockInteract(event);

        // 不看方块材质就直接拒绝，这正是它对未来版本新方块也有效的原因。
        verify(event).setUseInteractedBlock(Event.Result.DENY);
        // useItemInHand 必须保持不变：放置宝石方块、祭坛兑换、长按兑换都走它。
        verify(event, never()).setUseItemInHand(any());
    }

    @Test
    void holdingAGemDeniesEvenAGemBlockFromConsumingIt() {
        // 材质恰好是箱子/木桶的宝石，不能因为"绕过领地保护"的强制 ALLOW 变成一个可以塞宝石的容器。
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        Location gemLoc = new Location(world, 5, 64, 5);
        manager.getStateManager().bindPlacedGem(gemLoc, GEM_ID);

        Block gemBlock = mock(Block.class);
        ItemStack heldGem = heldRuleGem();
        lenient().when(gemBlock.getLocation()).thenReturn(gemLoc);
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        lenient().when(event.getClickedBlock()).thenReturn(gemBlock);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_BLOCK);
        when(event.getItem()).thenReturn(heldGem);

        manager.handleGemBlockInteract(event);

        verify(event).setUseInteractedBlock(Event.Result.DENY);
        verify(event, never()).setUseInteractedBlock(Event.Result.ALLOW);
    }

    @Test
    void leftClickMiningStillBypassesProtectionWhileHoldingAGem() {
        // 左键挖掘是设计内的拾取路径，不能被上面的右键规则误伤。
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        Location gemLoc = new Location(world, 5, 64, 5);
        manager.getStateManager().bindPlacedGem(gemLoc, GEM_ID);

        Block gemBlock = mock(Block.class);
        ItemStack heldGem = heldRuleGem();
        when(gemBlock.getLocation()).thenReturn(gemLoc);
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getClickedBlock()).thenReturn(gemBlock);
        when(event.getAction()).thenReturn(Action.LEFT_CLICK_BLOCK);
        lenient().when(event.getItem()).thenReturn(heldGem);
        when(event.useInteractedBlock()).thenReturn(Event.Result.DENY);
        when(event.useItemInHand()).thenReturn(Event.Result.DENY);

        manager.handleGemBlockInteract(event);

        verify(event).setUseInteractedBlock(Event.Result.ALLOW);
        verify(event).setUseItemInHand(Event.Result.ALLOW);
    }

    @Test
    void aDroppedItemEntityCanScheduleCustodyRecoveryOnlyOnce() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        UUID entityId = UUID.fromString("70000000-0000-0000-0000-000000000007");

        assertTrue(manager.claimItemCustody(entityId));
        assertFalse(manager.claimItemCustody(entityId));
    }

    @Test
    void redeemingAConflictingGemIsRejectedNotReportedAsDone() {
        PlayerInventory inventory = mock(PlayerInventory.class);
        ItemStack heldGem = ruleGemItem(GEM_ID);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItemInMainHand()).thenReturn(heldGem);
        GemManager manager = createManagerWithHeldFireGem();
        manager.getPermissionManager().getPlayerUuidToRedeemedKeys()
                .put(PLAYER_ID, new java.util.HashSet<>(Set.of("ice")));

        assertEquals(RedeemOutcome.REJECTED, manager.redeemGemInHand(player));

        verify(languageManager).sendMessage(player, "command.redeem.conflict");
        assertTrue(manager.getStateManager().getGemUuidToHolder().containsKey(GEM_ID));
    }

    @Test
    void anIncompleteSetIsNotReady() {
        GemManager manager = createManagerWithHeldFullSet();
        manager.getStateManager().getGemUuidToKey().remove(ICE_GEM_ID);

        assertEquals(RedeemOutcome.NOT_READY, manager.redeemAll(player));
    }

    @Test
    void turningAPowerBackOnIsWrittenToStorage() {
        org.bukkit.configuration.file.YamlConfiguration stored = stubStorage();
        GemManager manager = createManagerWithHeldFireGem();

        manager.getPermissionManager().toggleGemPower(player, "fire", false);
        assertTrue(manager.saveGemsSync());
        assertEquals(List.of("fire"), stored.getStringList("toggled_off_gems." + PLAYER_ID));

        manager.getPermissionManager().toggleGemPower(player, "fire", true);
        assertTrue(manager.saveGemsSync());
        assertFalse(stored.contains("toggled_off_gems"));
    }

    @Test
    void savingDropsTheLegacyPlacedGemSection() {
        org.bukkit.configuration.file.YamlConfiguration stored = stubStorage();
        stored.set("placed-gams." + GEM_ID + ".world", "world");

        assertTrue(createManagerWithHeldFireGem().saveGemsSync());

        assertFalse(stored.contains("placed-gams"));
    }

    @Test
    void joiningAppliesQueuedRevokesBeforeRestoringOwnedPowers() {
        PowerStructureManager psm = mock(PowerStructureManager.class);
        when(plugin.getPowerStructureManager()).thenReturn(psm);
        org.cubexmc.provider.PermissionProvider provider = mock(org.cubexmc.provider.PermissionProvider.class);
        when(plugin.getPermissionProvider()).thenReturn(provider);
        when(gameplayConfig.getGemCollectThresholdGroups()).thenReturn(Map.of(1, "noble"));
        mockedBukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        stubStorage();
        setInventory();
        GemManager manager = createManagerWithHeldFireGem();
        GemPermissionManager permissions = manager.getPermissionManager();
        permissions.incrementOwnerKeyCount(PLAYER_ID, "fire", fireGem);
        permissions.queueOfflineRevokes(PLAYER_ID, List.of("shared.node"), List.of("noble"));

        manager.handlePlayerJoin(player);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(provider, psm);
        order.verify(provider).removePermission(player, "shared.node");
        order.verify(provider).removeGroup(player, "noble");
        order.verify(psm).applyStructure(player, fireGem.getPowerStructure(), "gem_redeem", "fire", false);
        order.verify(provider).addGroup(player, "noble");
        order.verifyNoMoreInteractions();
    }

    @Test
    void aNewFullSetOwnerTakesTheExtrasFromAnOnlinePreviousOwner() {
        PowerStructure extras = redeemAllExtras();
        PowerStructureManager psm = mock(PowerStructureManager.class);
        when(plugin.getPowerStructureManager()).thenReturn(psm);
        org.bukkit.entity.Player previous = mock(org.bukkit.entity.Player.class);
        when(previous.isOnline()).thenReturn(true);
        mockedBukkit.when(() -> Bukkit.getPlayer(PREVIOUS_ID)).thenReturn(previous);
        GemManager manager = createManagerWithHeldFullSet();
        manager.getPermissionManager().setFullSetOwner(PREVIOUS_ID);
        manager.getAllowanceManager().getPlayerGlobalAllowedUses()
                .put(PREVIOUS_ID, new java.util.HashMap<>(Map.of("fly", 3)));

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemAll(player));

        verify(psm).removeStructure(previous, extras, "gem_redeem_all", "full_set");
        assertFalse(manager.getAllowanceManager().hasAnyAllowed(PREVIOUS_ID, "fly"));
        assertTrue(manager.getAllowanceManager().hasAnyAllowed(PLAYER_ID, "fly"));
    }

    @Test
    void aNewFullSetOwnerQueuesTheExtrasOfAnOfflinePreviousOwner() {
        redeemAllExtras();
        stubStorage();
        GemManager manager = createManagerWithHeldFullSet();
        manager.getPermissionManager().setFullSetOwner(PREVIOUS_ID);
        manager.getAllowanceManager().getPlayerGlobalAllowedUses()
                .put(PREVIOUS_ID, new java.util.HashMap<>(Map.of("fly", 3)));

        assertEquals(RedeemOutcome.REDEEMED, manager.redeemAll(player));

        assertTrue(manager.getPermissionManager().getPendingPermRevokes().get(PREVIOUS_ID).contains("crown.extra"));
        assertTrue(manager.getPermissionManager().getPendingGroupRevokes().get(PREVIOUS_ID).contains("emperor"));
        assertFalse(manager.getAllowanceManager().hasAnyAllowed(PREVIOUS_ID, "fly"));
    }

    private org.bukkit.configuration.file.YamlConfiguration stubStorage() {
        org.bukkit.configuration.file.YamlConfiguration stored = new org.bukkit.configuration.file.YamlConfiguration();
        when(configManager.getGemsData()).thenReturn(stored);
        when(configManager.saveGemData(any())).thenReturn(org.cubexmc.storage.StorageSaveResult.success());
        return stored;
    }

    private PowerStructure redeemAllExtras() {
        PowerStructure extras = new PowerStructure();
        extras.setPermissions(new java.util.ArrayList<>(List.of("crown.extra")));
        extras.setVaultGroups(new java.util.ArrayList<>(List.of("emperor")));
        extras.setAllowedCommands(List.of(new org.cubexmc.model.AllowedCommand("fly", 3, null, 0)));
        when(gameplayConfig.getRedeemAllPowerStructure()).thenReturn(extras);
        lenient().when(gameplayConfig.getRedeemAllSound()).thenReturn("NOT_A_SOUND");
        lenient().when(player.addAttachment(plugin))
                .thenReturn(mock(org.bukkit.permissions.PermissionAttachment.class));
        return extras;
    }

    private GemManager createManagerWithHeldFireGem() {
        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        manager.getStateManager().getGemUuidToKey().put(GEM_ID, "fire");
        manager.getStateManager().setGemHolder(GEM_ID, player);
        return manager;
    }

    private GemManager createManagerWithHeldFullSet() {
        setInventory(ruleGemItem(GEM_ID), ruleGemItem(ICE_GEM_ID));
        when(gameplayConfig.isFullSetGrantsAllEnabled()).thenReturn(true);

        GemManager manager = new GemManager(plugin, configManager, gemParser, gameplayConfig, effectUtils,
                languageManager);
        manager.getStateManager().getGemUuidToKey().put(GEM_ID, "fire");
        manager.getStateManager().getGemUuidToKey().put(ICE_GEM_ID, "ice");
        manager.getStateManager().setGemHolder(GEM_ID, player);
        manager.getStateManager().setGemHolder(ICE_GEM_ID, player);
        return manager;
    }

    private void setInventory(ItemStack... contents) {
        ItemStack[] mutableContents = contents.clone();
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        lenient().when(inventory.getItemInOffHand()).thenReturn(null);
        when(inventory.getContents()).thenAnswer(invocation -> mutableContents);
        lenient().when(inventory.getItemInMainHand()).thenReturn(mutableContents.length == 0 ? null : mutableContents[0]);
        lenient().doAnswer(invocation -> {
            int slot = invocation.getArgument(0);
            mutableContents[slot] = null;
            return null;
        }).when(inventory).setItem(anyInt(), any(ItemStack.class));
    }

    private GemDefinition fireGemWithRequirements(RedeemRequirements requirements) {
        return new GemDefinition.Builder("fire")
                .material(Material.DIAMOND_BLOCK)
                .displayName("Fire Gem")
                .powerStructure(new PowerStructure())
                .mutualExclusive(Collections.singletonList("ice"))
                .altarLocation(altarLocation)
                .randomPlaceCorner1(new Location(world, 20, 64, 20))
                .randomPlaceCorner2(new Location(world, 22, 64, 22))
                .redeemRequirements(requirements)
                .build();
    }

    private RedeemRequirements requirementsWithRecipes(List<RedeemRecipe> recipes) {
        return new RedeemRequirements(recipes, false, null);
    }

    private void addHeldGem(GemManager manager, UUID gemId, String gemKey) {
        manager.getStateManager().getGemUuidToKey().put(gemId, gemKey);
        manager.getStateManager().setGemHolder(gemId, player);
    }

    /** 只关心"这是一颗宝石"的场景用它：不预设 UUID 读取，避免多余打桩。 */
    private ItemStack heldRuleGem() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer pdc = mock(PersistentDataContainer.class);
        lenient().when(item.hasItemMeta()).thenReturn(true);
        lenient().when(item.getItemMeta()).thenReturn(meta);
        lenient().when(meta.getPersistentDataContainer()).thenReturn(pdc);
        lenient().when(pdc.has(any(NamespacedKey.class), eq(PersistentDataType.BYTE))).thenReturn(true);
        return item;
    }

    private ItemStack ruleGemItem() {
        return ruleGemItem(GEM_ID);
    }

    private ItemStack ruleGemItem(UUID gemId) {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer pdc = mock(PersistentDataContainer.class);

        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(pdc);
        when(pdc.has(any(NamespacedKey.class), eq(PersistentDataType.BYTE))).thenReturn(true);
        when(pdc.get(any(NamespacedKey.class), eq(PersistentDataType.STRING))).thenReturn(gemId.toString());
        return item;
    }
}
