package github.io.vv1sion.exTipjar.gui;

import github.io.vv1sion.exTipjar.ExTipjar;
import github.io.vv1sion.exTipjar.model.TipJar;
import github.io.vv1sion.exTipjar.text.MoneyFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class CollectGui {

    private CollectGui() {
    }

    public static void open(ExTipjar plugin, Player owner, TipJar jar) {
        int rows = plugin.getConfig().getInt("gui.collect-rows", 1);
        int size = Math.max(9, Math.min(54, rows * 9));

        Component title = plugin.getLanguage().component("gui.collect.title");
        CollectGuiHolder holder = new CollectGuiHolder(jar);
        Inventory inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);

        inventory.setItem(centerSlot(size), jar.balance() > 0 ? balanceItem(plugin, jar) : emptyItem(plugin));

        owner.openInventory(inventory);
    }

    public static int centerSlot(int size) {
        return size / 2;
    }

    private static ItemStack balanceItem(ExTipjar plugin, TipJar jar) {
        ItemStack item = new ItemStack(Material.GOLD_INGOT);
        item.editMeta(meta -> {
            meta.displayName(plugin.getLanguage().component("gui.collect.balance.name",
                Placeholder.unparsed("collected", MoneyFormat.format(plugin, jar.balance()))));
            meta.lore(plugin.getLanguage().componentList("gui.collect.balance.lore"));
        });
        return item;
    }

    private static ItemStack emptyItem(ExTipjar plugin) {
        ItemStack item = new ItemStack(Material.GRAY_DYE);
        item.editMeta(meta -> {
            meta.displayName(plugin.getLanguage().component("gui.collect.empty.name"));
            meta.lore(plugin.getLanguage().componentList("gui.collect.empty.lore"));
        });
        return item;
    }
}
