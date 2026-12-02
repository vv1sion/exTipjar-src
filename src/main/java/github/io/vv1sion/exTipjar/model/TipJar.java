package github.io.vv1sion.exTipjar.model;

import java.util.UUID;

public record TipJar(
    UUID id,
    String world,
    int x, int y, int z,
    UUID ownerUuid,
    String ownerName,
    double balance,
    long createdAt
) {
    public static final UUID SERVER_OWNER_ID = new UUID(0, 0);

    public boolean isServerOwned() {
        return SERVER_OWNER_ID.equals(ownerUuid);
    }

    public String chunkKey() {
        return chunkKey(world, x >> 4, z >> 4);
    }

    public static String chunkKey(String world, int chunkX, int chunkZ) {
        return world + ':' + chunkX + ':' + chunkZ;
    }

    public TipJar withBalance(double newBalance) {
        return new TipJar(id, world, x, y, z, ownerUuid, ownerName, newBalance, createdAt);
    }
}
