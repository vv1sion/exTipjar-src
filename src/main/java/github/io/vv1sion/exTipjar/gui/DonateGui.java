package github.io.vv1sion.exTipjar.gui;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

public final class DonateGui {

    private DonateGui() {
    }

    public static void open(ExTipjar plugin, Player donor, TipJar jar) {
        int rows = plugin.getConfig().getInt("gui.donate-rows", 3);
        int size = Math.max(9, Math.min(54, rows * 9));

        Component title = plugin.getLanguage().component("gui.donate.title",
            Placeholder.unparsed("owner", jar.ownerName()));

        DonateGuiHolder holder = new DonateGuiHolder(jar);
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);

        ItemStack filler = fillerItem(plugin);
        for (int i = 0; i < size; i++) {
            inventory.setItem(i, filler);
        }

        refresh(plugin, inventory, donor, jar);

        donor.openInventory(inventory);
    }

    public static void refresh(ExTipjar plugin, Inventory inventory, Player donor, TipJar jar) {
        inventory.setItem(4, infoItem(plugin, jar));
        double donorBalance = plugin.getEconomy() != null ? plugin.getEconomy().getBalance(donor) : 0.0;
        int size = inventory.getSize();
        placeAmountButtons(plugin, inventory, plugin.getConfig().getDoubleList("donation-amounts"), donorBalance, size);
        int totalRows = size / 9;
        int customRow = Math.max(1, totalRows - 1);
        inventory.setItem(customRow * 9 + 4, customAmountItem(plugin));
    }

    private static void placeAmountButtons(ExTipjar plugin, Inventory inventory, List<Double> amounts, double donorBalance, int size) {
        int totalRows = size / 9;
        int rowsAvailable = Math.max(1, totalRows - 1);
        int rowsNeeded = Math.max(1, (int) Math.ceil(amounts.size() / 9.0));
        int startRow = Math.min(1 + Math.max(0, (rowsAvailable - rowsNeeded) / 2), totalRows - 1);

        int index = 0;
        for (int row = startRow; row < totalRows && index < amounts.size(); row++) {
            int itemsInRow = Math.min(9, amounts.size() - index);
            int startCol = (9 - itemsInRow) / 2;
            for (int col = 0; col < itemsInRow; col++) {
                inventory.setItem(row * 9 + startCol + col, amountItem(plugin, amounts.get(index), donorBalance));
                index++;
            }
        }
    }

    private static ItemStack fillerItem(ExTipjar plugin) {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        item.editMeta(meta -> meta.displayName(plugin.getLanguage().component("gui.donate.filler.name")));
        return item;
    }

    private static ItemStack infoItem(ExTipjar plugin, TipJar jar) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        item.editMeta(SkullMeta.class, meta -> {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(jar.ownerUuid()));
            meta.displayName(plugin.getLanguage().component("gui.donate.info.name",
                Placeholder.unparsed("owner", jar.ownerName())));
            meta.lore(plugin.getLanguage().componentList("gui.donate.info.lore",
                Placeholder.unparsed("collected", MoneyFormat.format(plugin, jar.balance()))));
        });
        return item;
    }

    private static ItemStack customAmountItem(ExTipjar plugin) {
        ItemStack item = new ItemStack(Material.WRITABLE_BOOK);
        item.editMeta(meta -> {
            meta.displayName(plugin.getLanguage().component("gui.donate.custom-amount.name"));
            meta.lore(plugin.getLanguage().componentList("gui.donate.custom-amount.lore"));
            meta.getPersistentDataContainer().set(plugin.getCustomAmountKey(), PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    private static ItemStack amountItem(ExTipjar plugin, double amount, double donorBalance) {
        ItemStack item = new ItemStack(Material.GOLD_INGOT);
        String amountStr = MoneyFormat.format(plugin, amount);
        item.editMeta(meta -> {
            meta.displayName(plugin.getLanguage().component("gui.donate.amount-button.name",
                Placeholder.unparsed("amount", amountStr)));
            meta.lore(plugin.getLanguage().componentList("gui.donate.amount-button.lore",
                Placeholder.unparsed("amount", amountStr),
                Placeholder.unparsed("balance", MoneyFormat.format(plugin, donorBalance))));
            meta.getPersistentDataContainer().set(plugin.getAmountKey(), PersistentDataType.DOUBLE, amount);
        });
        return item;
    }
}
