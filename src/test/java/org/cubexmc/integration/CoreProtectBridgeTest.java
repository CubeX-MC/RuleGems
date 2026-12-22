package org.cubexmc.integration;

import net.coreprotect.CoreProtectAPI;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.cubexmc.RuleGems;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CoreProtectBridgeTest {
    public abstract static class Provider extends JavaPlugin {
        public abstract CoreProtectAPI getAPI();
    }

    private RuleGems plugin;
    private PluginManager plugins;
    private CoreProtectBridge bridge;
    private Provider provider;
    private CoreProtectAPI api;
    private Logger logger;
    private World world;
    private Location location;

    @BeforeEach
    void setup() {
        plugin = mock(RuleGems.class);
        Server server = mock(Server.class);
        plugins = mock(PluginManager.class);
        logger = mock(Logger.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(plugins);
        lenient().when(plugin.getLogger()).thenReturn(logger);
        provider = mock(Provider.class);
        api = mock(CoreProtectAPI.class);
        world = mock(World.class);
        location = new Location(world, 3, 64, -8);
        bridge = new CoreProtectBridge(plugin);
    }

    private void enable() {
        when(plugins.getPlugin("CoreProtect")).thenReturn(provider);
        when(provider.isEnabled()).thenReturn(true);
        when(provider.getAPI()).thenReturn(api);
        when(api.isEnabled()).thenReturn(true);
        when(api.APIVersion()).thenReturn(7);
    }

    @Test
    void missingAndDisabledProvidersLeaveGameplayAvailable() {
        assertDoesNotThrow(() -> bridge.logInteraction("Angus", location));
        when(plugins.getPlugin("CoreProtect")).thenReturn(provider);
        when(provider.isEnabled()).thenReturn(false);
        assertDoesNotThrow(() -> bridge.logInteraction("Angus", location));
        verify(provider, never()).getAPI();
    }

    @Test
    void logsCapturedMaterialAndBlockDataAndUsesCurrentProviderAfterReplacement() {
        enable();
        BlockState before = mock(BlockState.class);
        BlockData data = mock(BlockData.class);
        BlockData copiedData = mock(BlockData.class);
        when(before.getType()).thenReturn(Material.DIAMOND_BLOCK);
        when(before.getLocation()).thenReturn(location);
        when(before.getBlockData()).thenReturn(data);
        when(data.clone()).thenReturn(copiedData);
        when(api.logRemoval(anyString(), any(), any(), any())).thenReturn(true);

        bridge.logRemoval("Angus", before);
        verify(api).logRemoval("Angus", location, Material.DIAMOND_BLOCK, copiedData);

        Provider replacement = mock(Provider.class);
        CoreProtectAPI replacementApi = mock(CoreProtectAPI.class);
        when(plugins.getPlugin("CoreProtect")).thenReturn(replacement);
        when(replacement.isEnabled()).thenReturn(true);
        when(replacement.getAPI()).thenReturn(replacementApi);
        when(replacementApi.isEnabled()).thenReturn(true);
        when(replacementApi.APIVersion()).thenReturn(13);
        when(replacementApi.logInteraction("Angus", location)).thenReturn(true);
        bridge.logInteraction("Angus", location);
        verify(replacementApi).logInteraction("Angus", location);
        verify(api, never()).logInteraction(anyString(), any());
    }

    @Test
    void disabledApiAndOldApiDoNotReceiveRecords() {
        enable();
        when(api.isEnabled()).thenReturn(false);
        bridge.logInteraction("Angus", location);
        when(api.isEnabled()).thenReturn(true);
        when(api.APIVersion()).thenReturn(6);
        bridge.logInteraction("Angus", location);
        verify(api, never()).logInteraction(anyString(), any());
    }

    @Test
    void rejectionAndExceptionsAreContainedAndWarningsAreThrottled() {
        enable();
        bridge.logInteraction("Angus", location);
        bridge.logInteraction("Angus", location);
        verify(logger, times(1)).warning(contains("rejected"));
        when(api.logInteraction(anyString(), any())).thenThrow(new IllegalStateException("provider failed"));
        assertDoesNotThrow(() -> bridge.logInteraction("Angus", location));
        assertDoesNotThrow(() -> bridge.logInteraction("Angus", location));
        verify(logger, times(1)).warning(contains("provider failed"));
        doReturn(true).when(api).logInteraction(anyString(), any());
        bridge.logInteraction("Angus", location);
        verify(logger).info(contains("active"));
    }

    @Test
    void incompatibleProviderDoesNotThrow() {
        JavaPlugin unsupported = mock(JavaPlugin.class);
        when(unsupported.isEnabled()).thenReturn(true);
        when(plugins.getPlugin("CoreProtect")).thenReturn(unsupported);
        assertDoesNotThrow(() -> bridge.logInteraction("Angus", location));
        verify(logger).warning(contains("failed"));
    }
}
