package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.gui.CollectGui;
import github.io.vv1sion.exTipjar.gui.DonateGui;
import github.io.vv1sion.exTipjar.model.TipJar;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class PlayerInteractListener implements Listener {

    private final ExTipjar plugin;

    public PlayerInteractListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        TipJar jar = plugin.getCache().atBlock(block);
        if (jar == null) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();

        boolean managingAsAdmin = plugin.isAdminMode(player.getUniqueId()) && player.hasPermission("tipjar.admin");
        if (managingAsAdmin || player.getUniqueId().equals(jar.ownerUuid())) {
            CollectGui.open(plugin, player, jar);
            return;
        }

        if (!player.hasPermission("tipjar.donate")) {
            player.sendMessage(plugin.getLanguage().component("messages.errors.no-permission"));
            return;
        }
        DonateGui.open(plugin, player, jar);
    }
}
