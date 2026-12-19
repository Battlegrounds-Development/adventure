package me.remag501.adventure.listener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import me.remag501.adventure.gui.AdventureMenuHolder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class AdventureMenuDragListenerTest {

    private static final String TITLE = "§6Adventure Menu";

    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        player = server.addPlayer();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private InventoryDragEvent dragInto(Inventory top) {
        InventoryView view = player.openInventory(top);
        ItemStack stack = new ItemStack(Material.DIAMOND, 2);
        return new InventoryDragEvent(view, null, stack, false, Map.of(0, new ItemStack(Material.DIAMOND, 1)));
    }

    @Test
    void cancelsDragsIntoTheAdventureMenu() {
        AdventureMenuHolder holder = new AdventureMenuHolder();
        Inventory menu = Bukkit.createInventory(holder, 36, TITLE);
        holder.setInventory(menu);

        InventoryDragEvent event = dragInto(menu);
        new AdventureMenuDragListener().onDrag(event);

        assertTrue(event.isCancelled());
    }

    @Test
    void ignoresOtherInventoriesEvenWithTheSameTitle() {
        Inventory chest = Bukkit.createInventory(null, 36, TITLE);

        InventoryDragEvent event = dragInto(chest);
        new AdventureMenuDragListener().onDrag(event);

        assertFalse(event.isCancelled());
        assertFalse(AdventureMenuHolder.isAdventureMenu(chest));
    }
}
