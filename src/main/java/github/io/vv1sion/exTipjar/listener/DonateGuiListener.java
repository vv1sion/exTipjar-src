package github.io.vv1sion.exTipjar.listener;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.gui.DonateGui;
import github.io.vv1sion.exTipjar.gui.DonateGuiHolder;
import github.io.vv1sion.exTipjar.model.BalanceChange;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.platform.PlatformAdapter;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class DonateGuiListener implements Listener {

    private static final long CLICK_COOLDOWN_MS = 200;
    private static final long CUSTOM_AMOUNT_TIMEOUT_MS = 30_000;

    private record PendingDonation(UUID jarId, long expiresAt) {
    }

    private final ExTipjar plugin;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();
    private final Map<UUID, PendingDonation> pendingCustomAmount = new ConcurrentHashMap<>();

    public DonateGuiListener(ExTipjar plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof DonateGuiHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof DonateGuiHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player donor)) {
            return;
        }

        long now = System.currentTimeMillis();
        Long previous = lastClick.put(donor.getUniqueId(), now);
        if (previous != null && now - previous < CLICK_COOLDOWN_MS) {
            return;
        }

        TipJar currentJar = plugin.getCache().byId(holder.jar().id());
        if (currentJar == null) {
            return;
        }

        if (isCustomAmountButton(event.getCurrentItem())) {
            pendingCustomAmount.put(donor.getUniqueId(), new PendingDonation(currentJar.id(), now + CUSTOM_AMOUNT_TIMEOUT_MS));
            donor.closeInventory();
            donor.sendMessage(plugin.getLanguage().component("messages.donate.enter-amount"));
            return;
        }

        Double amount = readAmount(event.getCurrentItem());
        if (amount == null) {
            return;
        }
        donate(donor, currentJar, amount, event.getInventory());
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Player donor = event.getPlayer();
        PendingDonation pending = pendingCustomAmount.get(donor.getUniqueId());
        if (pending == null) {
            return;
        }
        if (System.currentTimeMillis() > pending.expiresAt()) {
            pendingCustomAmount.remove(donor.getUniqueId());
            return;
        }

        event.setCancelled(true);
        pendingCustomAmount.remove(donor.getUniqueId());
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();

        if (text.equalsIgnoreCase("cancel")) {
            donor.getScheduler().run(plugin, task ->
                donor.sendMessage(plugin.getLanguage().component("messages.donate.cancelled")), null);
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(text.replace(",", "."));
        } catch (NumberFormatException e) {
            donor.getScheduler().run(plugin, task ->
                donor.sendMessage(plugin.getLanguage().component("messages.errors.invalid-number")), null);
            return;
        }

        donor.getScheduler().run(plugin, task -> {
            TipJar currentJar = plugin.getCache().byId(pending.jarId());
            if (currentJar == null) {
                return;
            }
            donate(donor, currentJar, amount, null);
        }, null);
    }

    private boolean isCustomAmountButton(ItemStack item) {
        if (item == null) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(plugin.getCustomAmountKey(), PersistentDataType.BYTE);
    }

    private Double readAmount(ItemStack item) {
        if (item == null) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }
        return meta.getPersistentDataContainer().get(plugin.getAmountKey(), PersistentDataType.DOUBLE);
    }

    private void donate(Player donor, TipJar jar, double amount, Inventory inventory) {
        if (donor.getUniqueId().equals(jar.ownerUuid())) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.self"));
            playDenied(donor);
            return;
        }

        double min = plugin.getConfig().getDouble("limits.min-donation", 1.0);
        double max = plugin.getConfig().getDouble("limits.max-donation", 100000.0);
        if (amount < min) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.below-min",
                Placeholder.unparsed("min", MoneyFormat.format(plugin, min))));
            playDenied(donor);
            return;
        }
        if (amount > max) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.above-max",
                Placeholder.unparsed("max", MoneyFormat.format(plugin, max))));
            playDenied(donor);
            return;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.failed"));
            playDenied(donor);
            return;
        }
        if (!economy.has(donor, amount)) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.not-enough"));
            playDenied(donor);
            return;
        }

        EconomyResponse withdraw = economy.withdrawPlayer(donor, amount);
        if (!withdraw.transactionSuccess()) {
            donor.sendMessage(plugin.getLanguage().component("messages.donate.failed"));
            playDenied(donor);
            return;
        }

        BalanceChange change = plugin.getCache().deposit(jar.id(), amount);
        if (change == null) {
            EconomyResponse refund = economy.depositPlayer(donor, amount);
            if (!refund.transactionSuccess()) {
                plugin.getLogger().severe("Failed to refund " + amount + " to " + donor.getName()
                    + " after TipJar " + jar.id() + " was removed during the donation: " + refund.errorMessage);
            }
            donor.sendMessage(plugin.getLanguage().component("messages.donate.failed"));
            playDenied(donor);
            return;
        }
        TipJar updated = change.jar();

        String amountStr = MoneyFormat.format(plugin, amount);
        donor.sendMessage(plugin.getLanguage().component("messages.donate.success",
            Placeholder.unparsed("amount", amountStr),
            Placeholder.unparsed("owner", jar.ownerName())));
        PlatformAdapter.play(donor, plugin.getConfig().getString("sounds.donate", ""), 1f, 1f);
        if (inventory != null) {
            DonateGui.refresh(plugin, inventory, donor, updated);
        }

        Player owner = plugin.getServer().getPlayer(jar.ownerUuid());
        if (owner != null) {
            owner.sendMessage(plugin.getLanguage().component("messages.donate.received",
                Placeholder.unparsed("amount", amountStr),
                Placeholder.unparsed("donor", donor.getName())));
        }
    }

    private void playDenied(Player player) {
        PlatformAdapter.play(player, plugin.getConfig().getString("sounds.denied", ""), 1f, 1f);
    }
}
