package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.head.HeadFactory;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.PlatformAdapter;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import java.sql.SQLException;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;

public final class BlockBreakListener implements Listener {

    private final ExTipjar plugin;

    public BlockBreakListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        TipJar placed = plugin.getCache().atBlock(event.getBlock());
        if (placed == null) {
            return;
        }

        Player player = event.getPlayer();
        boolean isOwner = player.getUniqueId().equals(placed.ownerUuid());
        if (!isOwner && !player.hasPermission("tipjar.admin")) {
            event.setCancelled(true);
            player.sendMessage(plugin.getLanguage().component("messages.errors.not-owner"));
            PlatformAdapter.play(player, plugin.getConfig().getString("sounds.denied", ""), 1f, 1f);
            return;
        }

        TipJar jar = plugin.getCache().remove(placed.id());
        if (jar == null) {
            event.setCancelled(true);
            return;
        }

        if (jar.balance() > 0 && plugin.getEconomy() == null) {
            plugin.getCache().put(jar);
            event.setCancelled(true);
            plugin.getLogger().severe("No Economy provider available — cannot pay out TipJar " + jar.id());
            player.sendMessage(plugin.getLanguage().component("messages.collect.failed"));
            return;
        }

        try {
            plugin.getStorage().delete(jar.id());
        } catch (SQLException e) {
            plugin.getCache().put(jar);
            event.setCancelled(true);
            plugin.getLogger().severe("Failed to delete TipJar " + jar.id() + " before payout: " + e);
            player.sendMessage(plugin.getLanguage().component("messages.collect.failed"));
            return;
        }

        if (jar.balance() > 0) {
            EconomyResponse response = plugin.getEconomy().depositPlayer(player, jar.balance());
            if (!response.transactionSuccess()) {
                restoreAfterFailedPayout(jar);
                event.setCancelled(true);
                player.sendMessage(plugin.getLanguage().component("messages.collect.failed"));
                return;
            }
        }

        plugin.getHologramManager().despawn(jar.id());

        event.setDropItems(false);
        ItemStack drop = HeadFactory.createJarItem(
            plugin.getConfig().getString("head.texture", ""),
            plugin.getLanguage().component("item.name"),
            plugin.getLanguage().componentList("item.lore"),
            plugin.getMarkerKey());
        event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation(), drop);

        player.sendMessage(plugin.getLanguage().component("messages.broken",
            Placeholder.unparsed("amount", MoneyFormat.format(plugin, jar.balance()))));
    }

    private void restoreAfterFailedPayout(TipJar jar) {
        plugin.getCache().put(jar);
        try {
            plugin.getStorage().insert(jar);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to restore TipJar " + jar.id() + " after failed payout: " + e);
        }
    }
}
