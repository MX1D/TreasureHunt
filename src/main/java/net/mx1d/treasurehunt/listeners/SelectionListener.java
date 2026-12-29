package net.mx1d.treasurehunt.listeners;

import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Blocks;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed;

public class SelectionListener implements Listener {
    private final TreasureHunt plugin;
    private final Map<UUID, Selection> selections = new HashMap<>();

    public SelectionListener(TreasureHunt plugin) {
        this.plugin = plugin;
    }

    public void start(Player player, String id, String command) {
        if (!player.isOnline()) return;
        selections.put(player.getUniqueId(), new Selection(id, command));
        plugin.getMessages().send(player, "click_block", unparsed("id", id));
    }

    public boolean isSelecting(Player player) {
        return selections.containsKey(player.getUniqueId());
    }

    public boolean cancel(Player player) {
        Selection selection = selections.get(player.getUniqueId());
        if (selection == null || selection.saving) return false;
        selections.remove(player.getUniqueId());
        return true;
    }

    @EventHandler
    public void onClick(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getClickedBlock();
        Selection selection = selections.get(player.getUniqueId());
        if (selection == null || block == null || event.getAction() == Action.PHYSICAL) return;

        event.setCancelled(true);
        if (selection.saving || event.getHand() != EquipmentSlot.HAND) return;
        if (!player.hasPermission("treasurehunt.admin")) {
            selections.remove(player.getUniqueId());
            return;
        }
        selection.saving = true;
        save(player, selection, block);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        selections.remove(event.getPlayer().getUniqueId());
    }

    private void save(Player player, Selection selection, Block block) {
        String world = block.getWorld().getName();
        int x = block.getX();
        int y = block.getY();
        int z = block.getZ();
        String material = block.getBlockData().getPlacementMaterial().name();
        Block half = Blocks.getOtherHalf(block);

        plugin.async(player, () -> {
            try {
                Treasure treasure = plugin.getDatabase().create(selection.id, world, x, y, z, material, selection.command);
                if (treasure != null && half != null && plugin.getDatabase().isTaken(world, half.getX(), half.getY(), half.getZ())) {
                    plugin.getDatabase().delete(treasure);
                    plugin.getMessages().send(player, "block_taken");
                    return;
                }
                if (treasure != null) {
                    plugin.sync(() -> plugin.getTreasures().add(treasure));
                    plugin.getMessages().send(player, "created", Messages.describe(treasure));
                    return;
                }
                boolean idTaken = plugin.getDatabase().find(selection.id) != null;
                plugin.getMessages().send(player, idTaken ? "id_taken" : "block_taken", unparsed("id", selection.id));
            } finally {
                plugin.sync(() -> plugin.inASecond(() -> selections.remove(player.getUniqueId(), selection)));
            }
        });
    }

    private static class Selection {
        private final String id;
        private final String command;
        private boolean saving;

        private Selection(String id, String command) {
            this.id = id;
            this.command = command;
        }
    }
}
