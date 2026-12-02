package github.io.vv1sion.exTipjar.head;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Skull;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

public final class HeadFactory {

    private HeadFactory() {
    }

    public static ItemStack createJarItem(String textureValue, Component name, List<Component> lore, NamespacedKey markerKey) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        item.editMeta(SkullMeta.class, meta -> {
            meta.setPlayerProfile(profileWithTexture(textureValue));
            meta.displayName(name);
            meta.lore(lore);
            meta.getPersistentDataContainer().set(markerKey, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    public static void applyTexture(Skull skull, String textureValue) {
        skull.setPlayerProfile(profileWithTexture(textureValue));
        skull.update(true, false);
    }

    private static PlayerProfile profileWithTexture(String textureValue) {
        PlayerProfile profile = Bukkit.createProfile(UUID.randomUUID(), null);
        profile.setProperty(new ProfileProperty("textures", textureValue));
        return profile;
    }
}
