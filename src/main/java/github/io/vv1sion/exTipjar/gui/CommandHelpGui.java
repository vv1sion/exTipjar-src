package github.io.vv1sion.exTipjar.gui;

import github.io.vv1sion.exTipjar.ExTipjar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class CommandHelpGui {

    private static final Material[] ICONS = {
        Material.PLAYER_HEAD, Material.PAPER, Material.ENDER_PEARL,
        Material.LAVA_BUCKET, Material.BOOK, Material.NETHER_STAR, Material.CHEST,
        Material.HOPPER,
    };
    private static final String[] KEYS = {"give", "list", "tp", "cleanup", "reload", "admin", "server", "migrate"};

    private CommandHelpGui() {
    }

    public static void open(ExTipjar plugin, Player player) {
        Component title = plugin.getLanguage().component("gui.help.title");
        CommandHelpGuiHolder holder = new CommandHelpGuiHolder();
        Inventory inventory = Bukkit.createInventory(holder, 9, title);
        holder.setInventory(inventory);

        int startCol = (9 - KEYS.length) / 2;
        for (int i = 0; i < KEYS.length; i++) {
            String key = KEYS[i];
            ItemStack item = new ItemStack(ICONS[i]);
            item.editMeta(meta -> {
                meta.displayName(plugin.getLanguage().component("gui.help." + key + ".name"));
                meta.lore(plugin.getLanguage().componentList("gui.help." + key + ".lore"));
            });
            inventory.setItem(startCol + i, item);
        }

        player.openInventory(inventory);
    }
}
