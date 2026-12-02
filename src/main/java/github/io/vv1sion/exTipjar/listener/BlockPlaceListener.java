package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.head.HeadFactory;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.PlatformAdapter;
import java.sql.SQLException;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Skull;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class BlockPlaceListener implements Listener {

    private final ExTipjar plugin;

    public BlockPlaceListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!isJarItem(event.getItemInHand())) {
            return;
        }

        Block block = event.getBlockPlaced();
        if (block.getType() != Material.PLAYER_HEAD && block.getType() != Material.PLAYER_WALL_HEAD) {
            return;
        }

        Player player = event.getPlayer();
        if (!player.hasPermission("tipjar.place")) {
            event.setCancelled(true);
            player.sendMessage(plugin.getLanguage().component("messages.errors.no-permission"));
            PlatformAdapter.play(player, plugin.getConfig().getString("sounds.denied", ""), 1f, 1f);
            return;
        }

        int max = plugin.getConfig().getInt("limits.max-jars-per-player", 3);
        if (plugin.getCache().countOwnedBy(player.getUniqueId()) >= max) {
            event.setCancelled(true);
            player.sendMessage(plugin.getLanguage().component("messages.errors.limit-reached",
                Placeholder.unparsed("max", String.valueOf(max))));
            PlatformAdapter.play(player, plugin.getConfig().getString("sounds.denied", ""), 1f, 1f);
            return;
        }

        TipJar jar = new TipJar(UUID.randomUUID(), block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
            player.getUniqueId(), player.getName(), 0.0, System.currentTimeMillis());

        BlockState state = block.getState();
        Skull skull = (Skull) state;
        HeadFactory.applyTexture(skull, plugin.getConfig().getString("head.texture", ""));
        skull.getPersistentDataContainer().set(plugin.getJarIdKey(), PersistentDataType.STRING, jar.id().toString());
        skull.update(true, false);

        try {
            plugin.getStorage().insert(jar);
        } catch (SQLException e) {
            event.setCancelled(true);
            plugin.getLogger().severe("Failed to insert TipJar at " + jar.world() + " " + jar.x() + "," + jar.y() + "," + jar.z() + ": " + e);
            player.sendMessage(plugin.getLanguage().component("messages.errors.place-failed"));
            return;
        }
        plugin.getCache().put(jar);
        plugin.getHologramManager().spawnForChunk(block.getChunk());

        player.sendMessage(plugin.getLanguage().component("messages.placed"));
    }

    private boolean isJarItem(ItemStack item) {
        if (item == null) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(plugin.getMarkerKey(), PersistentDataType.BYTE);
    }
}
