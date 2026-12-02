package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.gui.CollectGui;
import github.io.vv1sion.exTipjar.gui.CollectGuiHolder;
import github.io.vv1sion.exTipjar.model.BalanceChange;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.PlatformAdapter;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public final class CollectGuiListener implements Listener {

    private static final long CLICK_COOLDOWN_MS = 200;

    private final ExTipjar plugin;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();

    public CollectGuiListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CollectGuiHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CollectGuiHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getSlot() != CollectGui.centerSlot(event.getInventory().getSize())) {
            return;
        }

        long now = System.currentTimeMillis();
        Long previous = lastClick.put(player.getUniqueId(), now);
        if (previous != null && now - previous < CLICK_COOLDOWN_MS) {
            return;
        }

        TipJar currentJar = plugin.getCache().byId(holder.jar().id());
        if (currentJar == null) {
            return;
        }
        collect(player, currentJar);
    }

    private void collect(Player player, TipJar jar) {
        BalanceChange drained = plugin.getCache().drain(jar.id());
        if (drained == null) {
            return;
        }
        double amount = drained.amount();
        if (amount <= 0) {
            player.sendMessage(plugin.getLanguage().component("messages.collect.empty"));
            playDenied(player);
            return;
        }

        try {
            drained.saved().join();
        } catch (CompletionException e) {
            restore(jar.id(), amount);
            player.sendMessage(plugin.getLanguage().component("messages.collect.failed"));
            playDenied(player);
            return;
        }

        Economy economy = plugin.getEconomy();
        EconomyResponse response = economy != null ? economy.depositPlayer(player, amount) : null;
        if (response == null || !response.transactionSuccess()) {
            restore(jar.id(), amount);
            player.sendMessage(plugin.getLanguage().component("messages.collect.failed"));
            playDenied(player);
            return;
        }

        player.sendMessage(plugin.getLanguage().component("messages.collect.success",
            Placeholder.unparsed("amount", MoneyFormat.format(plugin, amount))));
        PlatformAdapter.play(player, plugin.getConfig().getString("sounds.collect", ""), 1f, 1f);
        player.closeInventory();
    }

    private void playDenied(Player player) {
        PlatformAdapter.play(player, plugin.getConfig().getString("sounds.denied", ""), 1f, 1f);
    }

    private void restore(UUID jarId, double amount) {
        if (plugin.getCache().deposit(jarId, amount) == null) {
            plugin.getLogger().severe("Failed to restore " + amount + " to TipJar " + jarId + " after failed payout: jar no longer exists");
        }
    }
}
