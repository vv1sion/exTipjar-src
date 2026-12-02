package github.io.vv1sion.exTipjar.gui;

import github.io.vv1sion.exTipjar.model.TipJar;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class CollectGuiHolder implements InventoryHolder {

    private final TipJar jar;
    private Inventory inventory;

    public CollectGuiHolder(TipJar jar) {
        this.jar = jar;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public TipJar jar() {
        return jar;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
