package github.io.vv1sion.exTipjar.migration;

import java.util.UUID;

public record LegacyJar(
    UUID id,
    UUID ownerUuid,
    String world,
    double entityX,
    double entityY,
    double entityZ,
    double balance
) {
}
