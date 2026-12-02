package github.io.vv1sion.exTipjar.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import github.io.vv1sion.exTipjar.model.TipJar;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public final class SqliteStorage implements AutoCloseable {

    private static final long WRITER_SHUTDOWN_TIMEOUT_SECONDS = 30;

    private record PendingBalance(double balance, CompletableFuture<Void> saved) {
    }

    private final HikariDataSource dataSource;
    private final Logger logger;
    private final Map<UUID, PendingBalance> pendingBalances = new ConcurrentHashMap<>();
    private final ExecutorService balanceWriter = Executors.newSingleThreadExecutor(
        runnable -> new Thread(runnable, "exTipjar-balance-writer"));

    public SqliteStorage(File dataFolder, String fileName, Logger logger) {
        this.logger = logger;
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + new File(dataFolder, fileName).getAbsolutePath());
        config.setMaximumPoolSize(1);
        config.setPoolName("exTipjar-sqlite");
        this.dataSource = new HikariDataSource(config);
        createSchema();
    }

    private void createSchema() {
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS tipjars (
                    id          TEXT PRIMARY KEY,
                    world       TEXT    NOT NULL,
                    x           INTEGER NOT NULL,
                    y           INTEGER NOT NULL,
                    z           INTEGER NOT NULL,
                    chunk_x     INTEGER NOT NULL,
                    chunk_z     INTEGER NOT NULL,
                    owner_uuid  TEXT    NOT NULL,
                    owner_name  TEXT    NOT NULL,
                    balance     REAL    NOT NULL DEFAULT 0,
                    created_at  INTEGER NOT NULL,
                    UNIQUE (world, x, y, z)
                )
                """);
            s.execute("CREATE INDEX IF NOT EXISTS idx_chunk ON tipjars (world, chunk_x, chunk_z)");
            s.execute("CREATE INDEX IF NOT EXISTS idx_owner ON tipjars (owner_uuid)");
            s.execute("""
                CREATE TABLE IF NOT EXISTS migrated_legacy_jars (
                    source     TEXT NOT NULL,
                    legacy_id  TEXT NOT NULL,
                    PRIMARY KEY (source, legacy_id)
                )
                """);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite schema", e);
        }
    }

    public boolean isAlreadyMigrated(String source, UUID legacyId) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM migrated_legacy_jars WHERE source = ? AND legacy_id = ?")) {
            ps.setString(1, source);
            ps.setString(2, legacyId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public void markMigrated(String source, UUID legacyId) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO migrated_legacy_jars (source, legacy_id) VALUES (?, ?)")) {
            ps.setString(1, source);
            ps.setString(2, legacyId.toString());
            ps.executeUpdate();
        }
    }

    public List<TipJar> loadAll() throws SQLException {
        List<TipJar> result = new ArrayList<>();
        String sql = "SELECT id, world, x, y, z, owner_uuid, owner_name, balance, created_at FROM tipjars";
        try (Connection c = dataSource.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            while (rs.next()) {
                result.add(new TipJar(
                    UUID.fromString(rs.getString("id")),
                    rs.getString("world"),
                    rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                    UUID.fromString(rs.getString("owner_uuid")),
                    rs.getString("owner_name"),
                    rs.getDouble("balance"),
                    rs.getLong("created_at")
                ));
            }
        }
        return result;
    }

    public void insert(TipJar jar) throws SQLException {
        String sql = """
            INSERT INTO tipjars (id, world, x, y, z, chunk_x, chunk_z, owner_uuid, owner_name, balance, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, jar.id().toString());
            ps.setString(2, jar.world());
            ps.setInt(3, jar.x());
            ps.setInt(4, jar.y());
            ps.setInt(5, jar.z());
            ps.setInt(6, jar.x() >> 4);
            ps.setInt(7, jar.z() >> 4);
            ps.setString(8, jar.ownerUuid().toString());
            ps.setString(9, jar.ownerName());
            ps.setDouble(10, jar.balance());
            ps.setLong(11, jar.createdAt());
            ps.executeUpdate();
        }
    }

    public void updateBalance(UUID id, double balance) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE tipjars SET balance = ? WHERE id = ?")) {
            ps.setDouble(1, balance);
            ps.setString(2, id.toString());
            ps.executeUpdate();
        }
    }

    public CompletableFuture<Void> saveBalance(UUID id, double balance) {
        boolean[] queued = new boolean[1];
        PendingBalance pending = pendingBalances.compute(id, (key, previous) -> {
            queued[0] = previous != null;
            return new PendingBalance(balance, previous != null ? previous.saved() : new CompletableFuture<>());
        });
        if (!queued[0]) {
            balanceWriter.execute(() -> writePendingBalance(id));
        }
        return pending.saved();
    }

    private void writePendingBalance(UUID id) {
        PendingBalance pending = pendingBalances.remove(id);
        if (pending == null) {
            return;
        }
        try {
            updateBalance(id, pending.balance());
            pending.saved().complete(null);
        } catch (SQLException e) {
            logger.severe("Failed to persist balance " + pending.balance() + " of TipJar " + id + ": " + e);
            pending.saved().completeExceptionally(e);
        }
    }

    public void delete(UUID id) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM tipjars WHERE id = ?")) {
            ps.setString(1, id.toString());
            ps.executeUpdate();
        }
    }

    @Override
    public void close() {
        balanceWriter.shutdown();
        try {
            if (!balanceWriter.awaitTermination(WRITER_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                logger.severe("Pending TipJar balance writes did not finish within "
                    + WRITER_SHUTDOWN_TIMEOUT_SECONDS + "s - recent balance changes may be missing from the database.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.severe("Interrupted while waiting for pending TipJar balance writes.");
        }
        dataSource.close();
    }
}
