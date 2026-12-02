package github.io.vv1sion.exTipjar.migration;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.head.HeadFactory;
import github.io.vv1sion.exTipjar.model.BalanceChange;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.Tasks;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Skull;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;

public final class JarMigrator {

    private static final double ENTITY_MATCH_EPSILON = 0.05;

    private JarMigrator() {
    }

    public static CompletableFuture<MigrationResult> apply(ExTipjar plugin, String sourceKey, List<LegacyJar> legacyJars) {
        List<CompletableFuture<MigrationOutcome>> pending = new ArrayList<>(legacyJars.size());
        for (LegacyJar legacy : legacyJars) {
            pending.add(migrate(plugin, sourceKey, legacy));
        }
        return CompletableFuture.allOf(pending.toArray(CompletableFuture[]::new)).thenApply(ignored -> {
            int migrated = 0;
            int merged = 0;
            int skippedDuplicate = 0;
            int skippedError = 0;
            for (CompletableFuture<MigrationOutcome> outcome : pending) {
                switch (outcome.join()) {
                    case MIGRATED -> migrated++;
                    case MERGED -> merged++;
                    case SKIPPED_DUPLICATE -> skippedDuplicate++;
                    case SKIPPED_ERROR -> skippedError++;
                }
            }
            return new MigrationResult(migrated, merged, skippedDuplicate, skippedError, legacyJars.size());
        });
    }

    private static CompletableFuture<MigrationOutcome> migrate(ExTipjar plugin, String sourceKey, LegacyJar legacy) {
        try {
            if (plugin.getStorage().isAlreadyMigrated(sourceKey, legacy.id())) {
                return CompletableFuture.completedFuture(MigrationOutcome.SKIPPED_DUPLICATE);
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to check migration ledger for legacy jar " + legacy.id() + ": " + e);
            return CompletableFuture.completedFuture(MigrationOutcome.SKIPPED_ERROR);
        }

        World world = Bukkit.getWorld(legacy.world());
        if (world == null) {
            plugin.getLogger().warning("Skipping legacy jar " + legacy.id() + ": world '" + legacy.world() + "' not found");
            return CompletableFuture.completedFuture(MigrationOutcome.SKIPPED_ERROR);
        }

        int blockX = (int) Math.floor(legacy.entityX());
        int blockZ = (int) Math.floor(legacy.entityZ());
        int blockY = (int) Math.round(legacy.entityY() + 0.69);
        int chunkX = blockX >> 4;
        int chunkZ = blockZ >> 4;

        CompletableFuture<MigrationOutcome> outcome = new CompletableFuture<>();
        world.getChunkAtAsync(chunkX, chunkZ).whenComplete((chunk, error) -> {
            if (error != null) {
                plugin.getLogger().severe("Failed to load chunk for legacy jar " + legacy.id() + ": " + error);
                outcome.complete(MigrationOutcome.SKIPPED_ERROR);
                return;
            }
            Tasks.atChunk(plugin, world, chunkX, chunkZ, () -> {
                try {
                    outcome.complete(migrateAt(plugin, sourceKey, legacy, world.getBlockAt(blockX, blockY, blockZ)));
                } catch (RuntimeException e) {
                    plugin.getLogger().severe("Failed to migrate legacy jar " + legacy.id() + ": " + e);
                    outcome.complete(MigrationOutcome.SKIPPED_ERROR);
                }
            });
        });
        return outcome;
    }

    private static MigrationOutcome migrateAt(ExTipjar plugin, String sourceKey, LegacyJar legacy, Block block) {
        removeLegacyEntity(block, legacy);

        TipJar existing = plugin.getCache().atBlock(block);
        if (existing != null) {
            BalanceChange change = plugin.getCache().deposit(existing.id(), legacy.balance());
            if (change == null) {
                plugin.getLogger().severe("Failed to merge legacy balance: TipJar " + existing.id() + " was removed meanwhile");
                return MigrationOutcome.SKIPPED_ERROR;
            }
            try {
                change.saved().join();
            } catch (CompletionException e) {
                plugin.getCache().deposit(existing.id(), -legacy.balance());
                plugin.getLogger().severe("Failed to merge legacy balance into existing TipJar " + existing.id() + ": " + e.getCause());
                return MigrationOutcome.SKIPPED_ERROR;
            }
            markMigrated(plugin, sourceKey, legacy);
            return MigrationOutcome.MERGED;
        }

        block.setType(Material.PLAYER_HEAD);
        Skull skull = (Skull) block.getState();
        HeadFactory.applyTexture(skull, plugin.getConfig().getString("head.texture", ""));
        skull.getPersistentDataContainer().set(plugin.getJarIdKey(), PersistentDataType.STRING, legacy.id().toString());
        skull.update(true, false);

        TipJar jar = new TipJar(legacy.id(), block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
            legacy.ownerUuid(), resolveOwnerName(legacy), legacy.balance(), System.currentTimeMillis());

        try {
            plugin.getStorage().insert(jar);
        } catch (SQLException e) {
            block.setType(Material.AIR);
            plugin.getLogger().severe("Failed to insert migrated TipJar " + jar.id() + ": " + e);
            return MigrationOutcome.SKIPPED_ERROR;
        }

        plugin.getCache().put(jar);
        plugin.getHologramManager().spawnForChunk(block.getChunk());
        markMigrated(plugin, sourceKey, legacy);
        return MigrationOutcome.MIGRATED;
    }

    private static void removeLegacyEntity(Block block, LegacyJar legacy) {
        for (Entity entity : block.getChunk().getEntities()) {
            if (!(entity instanceof ArmorStand)) {
                continue;
            }
            var loc = entity.getLocation();
            if (Math.abs(loc.getX() - legacy.entityX()) < ENTITY_MATCH_EPSILON
                && Math.abs(loc.getY() - legacy.entityY()) < ENTITY_MATCH_EPSILON
                && Math.abs(loc.getZ() - legacy.entityZ()) < ENTITY_MATCH_EPSILON) {
                entity.remove();
            }
        }
    }

    private static void markMigrated(ExTipjar plugin, String sourceKey, LegacyJar legacy) {
        try {
            plugin.getStorage().markMigrated(sourceKey, legacy.id());
        } catch (SQLException e) {
            plugin.getLogger().severe("Migrated legacy jar " + legacy.id() + " but failed to record it in the migration ledger"
                + " - a re-run of this migration would apply it again: " + e);
        }
    }

    private static String resolveOwnerName(LegacyJar legacy) {
        OfflinePlayer owner = Bukkit.getOfflinePlayer(legacy.ownerUuid());
        String name = owner.getName();
        return name != null ? name : legacy.ownerUuid().toString();
    }
}
