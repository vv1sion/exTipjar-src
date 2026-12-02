package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;

public final class ChunkListener implements Listener {

    private final ExTipjar plugin;

    public ChunkListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        plugin.getHologramManager().spawnForChunk(event.getChunk());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        plugin.getHologramManager().despawnForChunk(event.getChunk());
    }
}
