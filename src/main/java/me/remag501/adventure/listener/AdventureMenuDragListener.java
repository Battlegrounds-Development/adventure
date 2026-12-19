package me.remag501.adventure.listener;

import me.remag501.adventure.gui.AdventureMenuHolder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryDragEvent;

/**
 * Cancels item drags while the /adventure menu is open.
 *
 * <p>Clicks were already cancelled, but drags were not, so a player could drag a stack into
 * the menu's slots. The menu is a throwaway inventory, so those items were gone when it
 * closed. This is a plain Bukkit listener because core's EventService does not forward
 * InventoryDragEvent.
 */
public class AdventureMenuDragListener implements Listener {

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (AdventureMenuHolder.isAdventureMenu(event.getView().getTopInventory())) {
            event.setCancelled(true);
        }
    }
}
