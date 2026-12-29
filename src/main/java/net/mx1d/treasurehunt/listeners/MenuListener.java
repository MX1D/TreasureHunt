package net.mx1d.treasurehunt.listeners;

import net.mx1d.treasurehunt.gui.TreasureMenu;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class MenuListener implements Listener {
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof TreasureMenu menu)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == event.getView().getTopInventory() && (event.isLeftClick() || event.isRightClick())) menu.click(event.getSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof TreasureMenu) event.setCancelled(true);
    }
}
