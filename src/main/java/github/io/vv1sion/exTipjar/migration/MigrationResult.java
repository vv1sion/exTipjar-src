package github.io.vv1sion.exTipjar.migration;

public record MigrationResult(int migrated, int merged, int skippedDuplicate, int skippedError, int total) {
}
