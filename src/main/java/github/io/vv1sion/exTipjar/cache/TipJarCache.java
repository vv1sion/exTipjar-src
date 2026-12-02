package github.io.vv1sion.exTipjar.cache;

import github.io.vv1sion.exTipjar.model.BalanceChange;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.storage.SqliteStorage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.block.Block;

public final class TipJarCache {

    private final SqliteStorage storage;
    private final Map<String, Set<UUID>> byChunk = new ConcurrentHashMap<>();
    private final Map<String, UUID> byPosition = new ConcurrentHashMap<>();
    private final Map<UUID, TipJar> byId = new ConcurrentHashMap<>();

    public TipJarCache(SqliteStorage storage) {
        this.storage = storage;
    }

    public static String posKey(String world, int x, int y, int z) {
        return world + ':' + x + ':' + y + ':' + z;
    }

    public synchronized void put(TipJar jar) {
        TipJar previous = byId.put(jar.id(), jar);
        if (previous != null && !previous.chunkKey().equals(jar.chunkKey())) {
            removeFromChunk(previous);
        }
        byPosition.put(posKey(jar.world(), jar.x(), jar.y(), jar.z()), jar.id());
        byChunk.computeIfAbsent(jar.chunkKey(), k -> ConcurrentHashMap.newKeySet()).add(jar.id());
    }

    public synchronized BalanceChange deposit(UUID id, double amount) {
        TipJar current = byId.get(id);
        if (current == null) {
            return null;
        }
        TipJar updated = current.withBalance(current.balance() + amount);
        byId.put(id, updated);
        return new BalanceChange(updated, amount, storage.saveBalance(id, updated.balance()));
    }

    public synchronized BalanceChange drain(UUID id) {
        TipJar current = byId.get(id);
        if (current == null) {
            return null;
        }
        if (current.balance() <= 0) {
            return new BalanceChange(current, 0.0, CompletableFuture.completedFuture(null));
        }
        TipJar emptied = current.withBalance(0.0);
        byId.put(id, emptied);
        return new BalanceChange(emptied, current.balance(), storage.saveBalance(id, 0.0));
    }

    public TipJar atBlock(Block block) {
        UUID id = byPosition.get(posKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
        return id != null ? byId.get(id) : null;
    }

    public TipJar byId(UUID id) {
        return byId.get(id);
    }

    public List<TipJar> inChunk(String chunkKey) {
        Set<UUID> ids = byChunk.get(chunkKey);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<TipJar> result = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            TipJar jar = byId.get(id);
            if (jar != null) {
                result.add(jar);
            }
        }
        return result;
    }

    public synchronized TipJar remove(UUID id) {
        TipJar removed = byId.remove(id);
        if (removed == null) {
            return null;
        }
        byPosition.remove(posKey(removed.world(), removed.x(), removed.y(), removed.z()));
        removeFromChunk(removed);
        return removed;
    }

    private void removeFromChunk(TipJar jar) {
        Set<UUID> chunkSet = byChunk.get(jar.chunkKey());
        if (chunkSet == null) {
            return;
        }
        chunkSet.remove(jar.id());
        if (chunkSet.isEmpty()) {
            byChunk.remove(jar.chunkKey());
        }
    }

    public int countOwnedBy(UUID owner) {
        int count = 0;
        for (TipJar jar : byId.values()) {
            if (jar.ownerUuid().equals(owner)) {
                count++;
            }
        }
        return count;
    }

    public Collection<TipJar> all() {
        return byId.values();
    }
}
