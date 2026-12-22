package org.cubexmc.manager;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.cubexmc.RuleGems;
import org.cubexmc.integration.CoreProtectBridge;
import org.cubexmc.utils.SchedulerUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GemPlacementLoggingTest {
    @Test
    void retriesWriteOnlyOneSuccessfulScatterAtTheFinalLocation() {
        RuleGems plugin = mock(RuleGems.class);
        when(plugin.getName()).thenReturn("RuleGems");
        GemDefinitionParser parser = mock(GemDefinitionParser.class);
        GameplayConfig config = mock(GameplayConfig.class);
        LanguageManager language = mock(LanguageManager.class);
        GemStateManager state = mock(GemStateManager.class);
        GemBoundsService bounds = mock(GemBoundsService.class);
        HistoryLogger history = mock(HistoryLogger.class);
        UUID gem = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        World world = mock(World.class);
        WorldBorder border = mock(WorldBorder.class);
        Block block = mock(Block.class);
        Location column = new Location(world, 10, 0, 20);
        Location target = new Location(world, 10, 65, 20);
        Location origin = new Location(world, -5, 80, 2);
        when(bounds.boundsFor(gem)).thenReturn(mock(GemBoundsService.Bounds.class));
        when(bounds.randomColumn(eq(gem), any())).thenReturn(column);
        when(world.getHighestBlockYAt(10, 20)).thenThrow(new IllegalStateException("chunk unavailable")).thenReturn(64);
        when(world.getMinHeight()).thenReturn(0);
        when(world.getMaxHeight()).thenReturn(256);
        when(world.getWorldBorder()).thenReturn(border);
        when(border.isInside(any(Location.class))).thenReturn(true);
        when(world.getBlockAt(any(Location.class))).thenReturn(block);
        when(block.getLocation()).thenReturn(target);
        when(block.getType()).thenReturn(Material.AIR);
        when(state.getLocationToGemUuid()).thenReturn(new HashMap<>());
        when(state.getGemKey(gem)).thenReturn("fire");
        when(state.getGemMaterial(gem)).thenReturn(Material.DIAMOND_BLOCK);

        try (var presentation = mockConstruction(GemPresentationManager.class);
             var coordinator = mockConstruction(GemEscapeCoordinator.class);
             var scheduler = mockStatic(SchedulerUtil.class)) {
            scheduler.when(() -> SchedulerUtil.regionRun(eq(plugin), any(Location.class), any(Runnable.class), eq(0L), eq(-1L)))
                    .thenAnswer(call -> { call.<Runnable>getArgument(2).run(); return new Object(); });
            GemPlacementManager manager = new GemPlacementManager(plugin, parser, config, language, state, bounds);
            manager.setHistoryLogger(history);
            GemPlacementContext context = new GemPlacementContext("player_drop", "Angus", player, origin);
            manager.randomPlaceGem(gem, context);

            verify(history, times(1)).logGemScatter(gem, "fire", target, context);
            verify(presentation.constructed().get(0)).renderPlacedGem(gem, target, Material.DIAMOND_BLOCK, CoreProtectBridge.SCATTER_ACTOR);
            verify(state, times(1)).bindPlacedGem(target, gem);
        }
    }

    @Test
    void escapeHistoryIgnoresBroadcastSettingAndFailedOrStaleAttempts() {
        RuleGems plugin = mock(RuleGems.class);
        when(plugin.getName()).thenReturn("RuleGems");
        GemStateManager state = mock(GemStateManager.class);
        HistoryLogger history = mock(HistoryLogger.class);
        GameplayConfig config = mock(GameplayConfig.class);
        UUID gem = UUID.randomUUID();
        World world = mock(World.class);
        Location from = new Location(world, 1, 65, 1);
        Location to = new Location(world, 30, 65, 30);
        when(state.getGemKey(gem)).thenReturn("fire");
        AtomicReference<GemEscapeSuccessListener> success = new AtomicReference<>();
        try (var presentation = mockConstruction(GemPresentationManager.class);
             var coordinator = mockConstruction(GemEscapeCoordinator.class, (mock, context) ->
                     success.set((GemEscapeSuccessListener) context.arguments().get(5)));
             var scheduler = mockStatic(SchedulerUtil.class)) {
            GemPlacementManager manager = new GemPlacementManager(plugin, mock(GemDefinitionParser.class), config,
                    mock(LanguageManager.class), state, mock(GemBoundsService.class));
            manager.setHistoryLogger(history);
            for (GemEscapeMode mode : GemEscapeMode.values()) {
                GemEscapeRequest request = new GemEscapeRequest(gem, from, mode, 0, 1);
                success.get().onSuccess(request, new GemEscapeRelocationResult(GemEscapeRelocationStatus.FAILED, null));
                success.get().onSuccess(request, new GemEscapeRelocationResult(GemEscapeRelocationStatus.STALE, null));
                success.get().onSuccess(request, new GemEscapeRelocationResult(GemEscapeRelocationStatus.SUCCESS, to));
                verify(history).logGemEscape(gem, "fire", from, to, mode);
            }
            verifyNoMoreInteractions(history);
            assertFalse(config.isGemEscapeBroadcast());
        }
    }
}
