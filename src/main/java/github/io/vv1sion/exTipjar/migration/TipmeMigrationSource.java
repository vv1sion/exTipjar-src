package github.io.vv1sion.exTipjar.migration;

import github.io.vv1sion.exTipjar.ExTipjar;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class TipmeMigrationSource implements MigrationSource {

    @Override
    public String key() {
        return "tipme";
    }

    @Override
    public List<LegacyJar> read(ExTipjar plugin) throws MigrationException {
        ConfigurationSection mysql = loadLegacyMysqlSection(plugin);
        String host = mysql.getString("host");
        String port = mysql.getString("port");
        String database = mysql.getString("database");
        String user = mysql.getString("user");
        String password = mysql.getString("password");
        if (host == null || port == null || database == null || user == null || password == null) {
            throw new MigrationException("Incomplete 'mysql' section in plugins/TipMe/config.yml");
        }

        try {
            Class.forName(org.mariadb.jdbc.Driver.class.getName());
        } catch (ClassNotFoundException e) {
            throw new MigrationException("MariaDB JDBC driver not available", e);
        }

        String url = String.format("jdbc:mysql://%s:%s/%s?allowPublicKeyRetrieval=true&characterEncoding=UTF-8&useSSL=false", host, port, database);
        List<LegacyJar> result = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, user, password);
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT jar_uuid, jar_owner_uuid, entity_x, entity_y, entity_z, world_name, balance FROM tipjars")) {
            while (rs.next()) {
                result.add(new LegacyJar(
                    UUID.fromString(rs.getString("jar_uuid")),
                    UUID.fromString(rs.getString("jar_owner_uuid")),
                    rs.getString("world_name"),
                    rs.getDouble("entity_x"),
                    rs.getDouble("entity_y"),
                    rs.getDouble("entity_z"),
                    rs.getDouble("balance")
                ));
            }
        } catch (SQLException e) {
            throw new MigrationException("Could not read the legacy TipMe database", e);
        }
        return result;
    }

    private ConfigurationSection loadLegacyMysqlSection(ExTipjar plugin) throws MigrationException {
        File legacyConfigFile = new File(plugin.getDataFolder().getParentFile(), "TipMe/config.yml");
        if (!legacyConfigFile.exists()) {
            throw new MigrationException("plugins/TipMe/config.yml not found");
        }
        YamlConfiguration legacyConfig = YamlConfiguration.loadConfiguration(legacyConfigFile);
        ConfigurationSection mysql = legacyConfig.getConfigurationSection("mysql");
        if (mysql == null) {
            throw new MigrationException("plugins/TipMe/config.yml has no 'mysql' section");
        }
        return mysql;
    }
}
