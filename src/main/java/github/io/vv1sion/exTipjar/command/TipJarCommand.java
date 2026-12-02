package github.io.vv1sion.exTipjar.command;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.config.ConfigUpdater;
import github.io.vv1sion.exTipjar.gui.CommandHelpGui;
import github.io.vv1sion.exTipjar.head.HeadFactory;
import github.io.vv1sion.exTipjar.migration.JarMigrator;
import github.io.vv1sion.exTipjar.migration.MigrationException;
import github.io.vv1sion.exTipjar.migration.MigrationSource;
import github.io.vv1sion.exTipjar.migration.MigrationSources;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.Tasks;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.FluidCollisionMode;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Skull;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class TipJarCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of("give", "list", "tp", "cleanup", "reload", "admin", "server", "migrate");

    private final ExTipjar plugin;

    public TipJarCommand(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("migrate")) {
            migrate(sender, args);
            return true;
        }
        if (!sender.hasPermission("tipjar.admin")) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.no-permission"));
            return true;
        }
        if (args.length == 0) {
            if (sender instanceof Player player) {
                CommandHelpGui.open(plugin, player);
            } else {
                sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> give(sender, args);
            case "list" -> list(sender, args);
            case "tp" -> teleport(sender, args);
            case "cleanup" -> cleanup(sender);
            case "reload" -> reload(sender);
            case "admin" -> adminMode(sender);
            case "server" -> createServerJar(sender);
            default -> sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
        }
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
            return;
        }
        Player target = plugin.getServer().getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.unknown-player"));
            return;
        }

        int amount = 1;
        if (args.length >= 3) {
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                sender.sendMessage(plugin.getLanguage().component("messages.errors.invalid-number"));
                return;
            }
        }

        ItemStack item = HeadFactory.createJarItem(
            plugin.getConfig().getString("head.texture", ""),
            plugin.getLanguage().component("item.name"),
            plugin.getLanguage().componentList("item.lore"),
            plugin.getMarkerKey());
        item.setAmount(amount);

        String amountStr = String.valueOf(amount);
        Tasks.on(plugin, target, () -> {
            target.getInventory().addItem(item);
            target.sendMessage(plugin.getLanguage().component("messages.command.received-item",
                Placeholder.unparsed("amount", amountStr)));
        });
        sender.sendMessage(plugin.getLanguage().component("messages.command.given",
            Placeholder.unparsed("amount", amountStr), Placeholder.unparsed("player", target.getName())));
    }

    private List<TipJar> jarsOwnedBy(String name) {
        return plugin.getCache().all().stream()
            .filter(jar -> jar.ownerName().equalsIgnoreCase(name))
            .sorted(Comparator.comparingLong(TipJar::createdAt).thenComparing(jar -> jar.id().toString()))
            .toList();
    }

    private void list(CommandSender sender, String[] args) {
        String targetName = args.length >= 2 ? args[1] : (sender instanceof Player p ? p.getName() : null);
        if (targetName == null) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
            return;
        }

        List<TipJar> jars = jarsOwnedBy(targetName);

        if (jars.isEmpty()) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.list-empty"));
            return;
        }

        sender.sendMessage(plugin.getLanguage().component("messages.command.list-header",
            Placeholder.unparsed("player", targetName)));
        for (int i = 0; i < jars.size(); i++) {
            TipJar jar = jars.get(i);
            sender.sendMessage(plugin.getLanguage().component("messages.command.list-entry",
                Placeholder.unparsed("world", jar.world()),
                Placeholder.unparsed("x", String.valueOf(jar.x())),
                Placeholder.unparsed("y", String.valueOf(jar.y())),
                Placeholder.unparsed("z", String.valueOf(jar.z())),
                Placeholder.unparsed("collected", MoneyFormat.format(plugin, jar.balance())),
                Placeholder.unparsed("id", String.valueOf(i + 1))));
        }
    }

    private void teleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.player-only"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
            return;
        }

        int index;
        try {
            index = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.invalid-number"));
            return;
        }

        List<TipJar> jars = jarsOwnedBy(args[1]);
        if (index < 1 || index > jars.size()) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.list-empty"));
            return;
        }
        TipJar jar = jars.get(index - 1);

        var world = plugin.getServer().getWorld(jar.world());
        if (world == null) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.list-empty"));
            return;
        }
        player.teleportAsync(new org.bukkit.Location(world, jar.x() + 0.5, jar.y() + 1, jar.z() + 0.5))
            .thenAccept(teleported -> {
                if (teleported) {
                    player.sendMessage(plugin.getLanguage().component("messages.command.teleported"));
                }
            });
    }

    private void cleanup(CommandSender sender) {
        plugin.getHologramManager().cleanupAllLoadedChunks().whenComplete((removed, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.SEVERE, "Hologram cleanup failed", error);
                return;
            }
            sender.sendMessage(plugin.getLanguage().component("messages.command.cleanup-done",
                Placeholder.unparsed("amount", String.valueOf(removed))));
        });
    }

    private void reload(CommandSender sender) {
        ConfigUpdater.update(plugin, "config.yml");
        plugin.reloadConfig();
        plugin.getLanguage().reload();
        sender.sendMessage(plugin.getLanguage().component("messages.command.reloaded"));
    }

    private void adminMode(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.player-only"));
            return;
        }
        boolean nowOn = plugin.toggleAdminMode(player.getUniqueId());
        sender.sendMessage(plugin.getLanguage().component(
            nowOn ? "messages.command.admin-mode-on" : "messages.command.admin-mode-off"));
    }

    private void createServerJar(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.player-only"));
            return;
        }

        Block target = player.getTargetBlockExact(6, FluidCollisionMode.NEVER);
        if (target == null || target.getType().isAir()) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.no-target-block"));
            return;
        }
        Block placeAt = target.getRelative(BlockFace.UP);

        placeAt.setType(org.bukkit.Material.PLAYER_HEAD);
        if (placeAt.getBlockData() instanceof org.bukkit.block.data.Rotatable rotatable) {
            rotatable.setRotation(yawToRotation(player.getLocation().getYaw()));
            placeAt.setBlockData(rotatable);
        }

        TipJar jar = new TipJar(UUID.randomUUID(), placeAt.getWorld().getName(),
            placeAt.getX(), placeAt.getY(), placeAt.getZ(),
            TipJar.SERVER_OWNER_ID, plugin.getConfig().getString("server-jar.owner-name", "Server"),
            0.0, System.currentTimeMillis());

        Skull skull = (Skull) placeAt.getState();
        HeadFactory.applyTexture(skull, plugin.getConfig().getString("head.texture", ""));
        skull.getPersistentDataContainer().set(plugin.getJarIdKey(), PersistentDataType.STRING, jar.id().toString());
        skull.update(true, false);

        try {
            plugin.getStorage().insert(jar);
        } catch (SQLException e) {
            placeAt.setType(org.bukkit.Material.AIR);
            plugin.getLogger().severe("Failed to insert server TipJar: " + e);
            sender.sendMessage(plugin.getLanguage().component("messages.donate.failed"));
            return;
        }
        plugin.getCache().put(jar);
        plugin.getHologramManager().spawnForChunk(placeAt.getChunk());

        sender.sendMessage(plugin.getLanguage().component("messages.command.server-created",
            Placeholder.unparsed("x", String.valueOf(jar.x())),
            Placeholder.unparsed("y", String.valueOf(jar.y())),
            Placeholder.unparsed("z", String.valueOf(jar.z()))));
    }

    private void migrate(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(plugin.getLanguage().component("messages.command.usage"));
            return;
        }
        if (!sender.hasPermission("tipjar.migrate")) {
            sender.sendMessage(plugin.getLanguage().component("messages.errors.no-permission"));
            return;
        }

        String sourceKey = args[1].toLowerCase(Locale.ROOT);
        MigrationSource source = MigrationSources.get(sourceKey);
        if (source == null) {
            sender.sendMessage(plugin.getLanguage().component("messages.migrate.unknown-source",
                Placeholder.unparsed("source", args[1]),
                Placeholder.unparsed("available", String.join(", ", MigrationSources.keys()))));
            return;
        }

        sender.sendMessage(plugin.getLanguage().component("messages.migrate.started",
            Placeholder.unparsed("source", sourceKey)));

        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                var legacyJars = source.read(plugin);
                JarMigrator.apply(plugin, sourceKey, legacyJars).whenComplete((result, error) -> {
                    if (error != null) {
                        plugin.getLogger().log(Level.SEVERE, "Migration from '" + sourceKey + "' failed", error);
                        sender.sendMessage(plugin.getLanguage().component("messages.migrate.failed",
                            Placeholder.unparsed("reason", String.valueOf(error.getMessage()))));
                        return;
                    }
                    plugin.getLogger().info(String.format(
                        "Migration from '%s' finished: %d migrated, %d merged into existing jars, %d skipped (already migrated), %d failed, %d total",
                        sourceKey, result.migrated(), result.merged(), result.skippedDuplicate(), result.skippedError(), result.total()));
                    sender.sendMessage(plugin.getLanguage().component("messages.migrate.done",
                        Placeholder.unparsed("migrated", String.valueOf(result.migrated())),
                        Placeholder.unparsed("merged", String.valueOf(result.merged())),
                        Placeholder.unparsed("skipped", String.valueOf(result.skippedDuplicate())),
                        Placeholder.unparsed("failed", String.valueOf(result.skippedError()))));
                });
            } catch (MigrationException e) {
                plugin.getLogger().severe("Migration from '" + sourceKey + "' failed: " + e.getMessage()
                    + (e.getCause() != null ? " (" + e.getCause() + ")" : ""));
                sender.sendMessage(plugin.getLanguage().component("messages.migrate.failed",
                    Placeholder.unparsed("reason", e.getMessage())));
            }
        });
    }

    private static final BlockFace[] ROTATIONS = {
        BlockFace.SOUTH, BlockFace.SOUTH_SOUTH_WEST, BlockFace.SOUTH_WEST, BlockFace.WEST_SOUTH_WEST,
        BlockFace.WEST, BlockFace.WEST_NORTH_WEST, BlockFace.NORTH_WEST, BlockFace.NORTH_NORTH_WEST,
        BlockFace.NORTH, BlockFace.NORTH_NORTH_EAST, BlockFace.NORTH_EAST, BlockFace.EAST_NORTH_EAST,
        BlockFace.EAST, BlockFace.EAST_SOUTH_EAST, BlockFace.SOUTH_EAST, BlockFace.SOUTH_SOUTH_EAST,
    };

    private static BlockFace yawToRotation(float yaw) {
        int index = Math.round(yaw / 22.5f) & 0xF;
        return ROTATIONS[index];
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        var hasAdmin = sender.hasPermission("tipjar.admin");
        var hasMigrate = sender.hasPermission("tipjar.migrate");
        if (!hasAdmin && !hasMigrate) {
            return List.of();
        }
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                .filter(s -> s.equals("migrate") ? hasMigrate : hasAdmin)
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("migrate")) {
            if (!hasMigrate) {
                return List.of();
            }
            return MigrationSources.keys().stream()
                .filter(k -> k.startsWith(args[1].toLowerCase(Locale.ROOT)))
                .toList();
        }
        if (!hasAdmin) {
            return List.of();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("list") || args[0].equalsIgnoreCase("tp"))) {
            List<String> names = new ArrayList<>();
            for (Player p : plugin.getServer().getOnlinePlayers()) {
                names.add(p.getName());
            }
            return names.stream().filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("tp")) {
            List<TipJar> jars = jarsOwnedBy(args[1]);
            List<String> indices = new ArrayList<>();
            for (int i = 1; i <= jars.size(); i++) {
                String s = String.valueOf(i);
                if (s.startsWith(args[2])) {
                    indices.add(s);
                }
            }
            return indices;
        }
        return List.of();
    }
}
