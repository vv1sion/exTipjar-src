package github.io.vv1sion.exTipjar;

import github.io.vv1sion.exTipjar.cache.TipJarCache;
import github.io.vv1sion.exTipjar.command.TipJarCommand;
import github.io.vv1sion.exTipjar.config.ConfigUpdater;
import github.io.vv1sion.exTipjar.hologram.HologramManager;
import github.io.vv1sion.exTipjar.listener.BlockBreakListener;
import github.io.vv1sion.exTipjar.listener.BlockPlaceListener;
import github.io.vv1sion.exTipjar.listener.ChunkListener;
import github.io.vv1sion.exTipjar.listener.CollectGuiListener;
import github.io.vv1sion.exTipjar.listener.CommandHelpGuiListener;
import github.io.vv1sion.exTipjar.listener.DonateGuiListener;
import github.io.vv1sion.exTipjar.listener.PlayerInteractListener;
import github.io.vv1sion.exTipjar.listener.ProtectionListener;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.storage.SqliteStorage;
import github.io.vv1sion.exTipjar.text.Language;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.milkbowl.vault.economy.Economy;
import org.bstats.bukkit.Metrics;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class ExTipjar extends JavaPlugin {

    private static final int BSTATS_PLUGIN_ID = 33880;

    private final NamespacedKey markerKey = new NamespacedKey(this, "tipjar_marker");
    private final NamespacedKey jarIdKey = new NamespacedKey(this, "tipjar_id");
    private final NamespacedKey amountKey = new NamespacedKey(this, "tipjar_amount");
    private final NamespacedKey customAmountKey = new NamespacedKey(this, "tipjar_custom_amount");
    private final Set<UUID> adminMode = ConcurrentHashMap.newKeySet();

    private Language language;
    private SqliteStorage storage;
    private TipJarCache cache;
    private Economy economy;
    private HologramManager hologramManager;

    @Override
    public void onEnable() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            getLogger().severe("Vault not found - exTipjar requires Vault for economy support. Disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        ConfigUpdater.update(this, "config.yml");
        saveDefaultConfig();
        reloadConfig();

        language = new Language(this);

        new Metrics(this, BSTATS_PLUGIN_ID);
        storage = new SqliteStorage(getDataFolder(), getConfig().getString("storage.file", "data.db"), getLogger());
        cache = new TipJarCache(storage);
        try {
            for (TipJar jar : storage.loadAll()) {
                cache.put(jar);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load TipJars from database", e);
        }

        getServer().getPluginManager().registerEvents(new BlockPlaceListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockBreakListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerInteractListener(this), this);
        getServer().getPluginManager().registerEvents(new DonateGuiListener(this), this);
        getServer().getPluginManager().registerEvents(new CollectGuiListener(this), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(new CommandHelpGuiListener(), this);

        hologramManager = new HologramManager(this);
        getServer().getPluginManager().registerEvents(new ChunkListener(this), this);
        hologramManager.spawnForLoadedChunks();

        TipJarCommand tipJarCommand = new TipJarCommand(this);
        var command = getCommand("tipjar");
        if (command == null) {
            throw new IllegalStateException("Command 'tipjar' is not declared in plugin.yml");
        }
        command.setExecutor(tipJarCommand);
        command.setTabCompleter(tipJarCommand);
    }

    @Override
    public void onDisable() {
        if (hologramManager != null) {
            hologramManager.removeAll();
        }
        if (storage != null) {
            storage.close();
        }
    }

    public Language getLanguage() {
        return language;
    }

    public SqliteStorage getStorage() {
        return storage;
    }

    public TipJarCache getCache() {
        return cache;
    }

    public Economy getEconomy() {
        if (economy == null) {
            RegisteredServiceProvider<Economy> provider = getServer().getServicesManager().getRegistration(Economy.class);
            if (provider != null) {
                economy = provider.getProvider();
            }
        }
        return economy;
    }

    public NamespacedKey getMarkerKey() {
        return markerKey;
    }

    public NamespacedKey getJarIdKey() {
        return jarIdKey;
    }

    public NamespacedKey getAmountKey() {
        return amountKey;
    }

    public NamespacedKey getCustomAmountKey() {
        return customAmountKey;
    }

    public HologramManager getHologramManager() {
        return hologramManager;
    }

    public boolean isAdminMode(UUID playerId) {
        return adminMode.contains(playerId);
    }

    public boolean toggleAdminMode(UUID playerId) {
        return adminMode.remove(playerId) ? false : adminMode.add(playerId);
    }
}
