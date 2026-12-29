package net.mx1d.treasurehunt.listeners;

import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.Treasure;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public class TreasureListener implements Listener {
    private final TreasureHunt plugin;

    public TreasureListener(TreasureHunt plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        if (block == null || event.getAction() == Action.PHYSICAL) return;
        if (player.getGameMode() == GameMode.SPECTATOR || plugin.getSelections().isSelecting(player)) return;
        Treasure treasure = plugin.getTreasures().get(block);
        if (treasure == null) return;

        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND) plugin.getClaims().claim(player, treasure);
    }
}
