package org.jestron.charm;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/**
 * Menu acikken her turlu esya hareketini engeller.
 * event.getView() kullanilmaz: InventoryView 1.21'de siniftan arayuze donustu.
 */
final class CharmMenuListener implements Listener {

    private final Charm plugin;

    CharmMenuListener(Charm plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        CharmMenu menu = CharmMenu.of(event.getInventory());
        if (menu == null) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize() || !(event.getWhoClicked() instanceof Player)) return;
        menu.click((Player) event.getWhoClicked(), slot, event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (CharmMenu.of(event.getInventory()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        CharmMenu menu = CharmMenu.of(event.getInventory());
        if (menu != null) CharmMenu.closed(menu);
    }
}
