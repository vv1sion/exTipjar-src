package github.io.vv1sion.exTipjar.platform;

import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

public final class Tasks {

    private Tasks() {
    }

    public static void on(Plugin plugin, CommandSender sender, Runnable action) {
        if (sender instanceof Entity entity) {
            entity.getScheduler().run(plugin, task -> action.run(), null);
        } else {
            plugin.getServer().getGlobalRegionScheduler().execute(plugin, action);
        }
    }

    public static void atChunk(Plugin plugin, World world, int chunkX, int chunkZ, Runnable action) {
        if (plugin.getServer().isOwnedByCurrentRegion(world, chunkX, chunkZ)) {
            action.run();
        } else {
            plugin.getServer().getRegionScheduler().execute(plugin, world, chunkX, chunkZ, action);
        }
    }

    public static void remove(Plugin plugin, Entity entity) {
        if (plugin.getServer().isOwnedByCurrentRegion(entity)) {
            entity.remove();
        } else {
            entity.getScheduler().run(plugin, task -> entity.remove(), null);
        }
    }
}
