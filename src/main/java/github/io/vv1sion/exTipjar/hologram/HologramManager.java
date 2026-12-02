package github.io.vv1sion.exTipjar.hologram;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.Tasks;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;

public final class HologramManager {

    public static final String TAG = "extipjar_holo";

    private final ExTipjar plugin;
    private final Map<UUID, TextDisplay> spawned = new ConcurrentHashMap<>();

    public HologramManager(ExTipjar plugin) {
        this.plugin = plugin;
    }

    public void spawnForChunk(Chunk chunk) {
        cleanupOrphans(chunk);
        purgeMissingJars(chunk);
        String key = TipJar.chunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        for (TipJar jar : plugin.getCache().inChunk(key)) {
            spawn(jar);
        }
    }

    public void spawnForLoadedChunks() {
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                Tasks.atChunk(plugin, world, chunk.getX(), chunk.getZ(), () -> spawnForChunk(chunk));
            }
        }
    }

    public CompletableFuture<Integer> cleanupAllLoadedChunks() {
        List<CompletableFuture<Integer>> pending = new ArrayList<>();
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                CompletableFuture<Integer> removed = new CompletableFuture<>();
                Tasks.atChunk(plugin, world, chunk.getX(), chunk.getZ(), () -> {
                    try {
                        removed.complete(cleanupOrphans(chunk) + purgeMissingJars(chunk));
                    } catch (RuntimeException e) {
                        removed.completeExceptionally(e);
                    }
                });
                pending.add(removed);
            }
        }
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new))
            .thenApply(ignored -> pending.stream().mapToInt(CompletableFuture::join).sum());
    }

    public void despawn(UUID jarId) {
        TextDisplay display = spawned.remove(jarId);
        if (display != null) {
            Tasks.remove(plugin, display);
        }
    }

    public void despawnForChunk(Chunk chunk) {
        String key = TipJar.chunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        for (TipJar jar : plugin.getCache().inChunk(key)) {
            despawn(jar.id());
        }
    }

    public void removeAll() {
        for (TextDisplay display : spawned.values()) {
            if (plugin.getServer().isOwnedByCurrentRegion(display)) {
                display.remove();
            }
        }
        spawned.clear();
    }

    private void spawn(TipJar jar) {
        if (spawned.containsKey(jar.id())) {
            return;
        }
        World world = Bukkit.getWorld(jar.world());
        if (world == null) {
            return;
        }

        double yOffset = plugin.getConfig().getDouble("hologram.y-offset", 1.2);
        float viewRange = (float) plugin.getConfig().getDouble("hologram.view-range", 0.5);
        Location location = new Location(world, jar.x() + 0.5, jar.y() + yOffset, jar.z() + 0.5);

        TextDisplay display = world.spawn(location, TextDisplay.class, entity -> {
            entity.setPersistent(false);
            entity.setBillboard(Display.Billboard.CENTER);
            entity.setDefaultBackground(false);
            entity.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            entity.setAlignment(TextDisplay.TextAlignment.CENTER);
            entity.setViewRange(viewRange);
            entity.addScoreboardTag(TAG);
            entity.getPersistentDataContainer().set(plugin.getJarIdKey(), PersistentDataType.STRING, jar.id().toString());
            entity.text(plugin.getLanguage().component(jar.isServerOwned() ? "hologram.text-server" : "hologram.text"));
        });
        spawned.put(jar.id(), display);
    }

    private int purgeMissingJars(Chunk chunk) {
        int removed = 0;
        World world = chunk.getWorld();
        String key = TipJar.chunkKey(world.getName(), chunk.getX(), chunk.getZ());
        for (TipJar jar : plugin.getCache().inChunk(key)) {
            if (isJarBlock(world, jar)) {
                continue;
            }
            despawn(jar.id());
            plugin.getCache().remove(jar.id());
            try {
                plugin.getStorage().delete(jar.id());
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to delete orphaned TipJar " + jar.id() + " (block missing): " + e);
            }
            removed++;
        }
        return removed;
    }

    private boolean isJarBlock(World world, TipJar jar) {
        Material type = world.getBlockAt(jar.x(), jar.y(), jar.z()).getType();
        return type == Material.PLAYER_HEAD || type == Material.PLAYER_WALL_HEAD;
    }

    private int cleanupOrphans(Chunk chunk) {
        int removed = 0;
        for (Entity entity : chunk.getEntities()) {
            if (!entity.getScoreboardTags().contains(TAG)) {
                continue;
            }
            String rawId = entity.getPersistentDataContainer().get(plugin.getJarIdKey(), PersistentDataType.STRING);
            TipJar jar = rawId != null ? plugin.getCache().byId(UUID.fromString(rawId)) : null;
            if (jar == null || !isRegistered(jar, entity)) {
                entity.remove();
                removed++;
            }
        }
        return removed;
    }

    private boolean isRegistered(TipJar jar, Entity entity) {
        TextDisplay registered = spawned.get(jar.id());
        return registered != null && registered.getUniqueId().equals(entity.getUniqueId());
    }
}
