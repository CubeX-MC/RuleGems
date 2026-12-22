package net.coreprotect;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

/** Test-only API contract; never packaged in the plugin. */
public interface CoreProtectAPI {
    boolean isEnabled();
    int APIVersion();
    boolean logPlacement(String actor, Location location, Material material, BlockData data);
    boolean logRemoval(String actor, Location location, Material material, BlockData data);
    boolean logInteraction(String actor, Location location);
}
