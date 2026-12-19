package me.remag501.adventure.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * Marks an inventory as the /adventure menu. Listeners check for this holder instead of
 * comparing the window title, which any other inventory with the same title would match.
 */
public final class AdventureMenuHolder implements InventoryHolder {

    private Inventory inventory;

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }

    public static boolean isAdventureMenu(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof AdventureMenuHolder;
    }
}
