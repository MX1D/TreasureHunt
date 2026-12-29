package net.mx1d.treasurehunt.managers;

import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.ClaimResult;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.command.CommandException;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class ClaimManager {
    private static final long LOST_TIME = TimeUnit.MINUTES.toMillis(2);

    private final TreasureHunt plugin;
    private final Set<Click> clicks = new HashSet<>();
    private final Set<UUID> unpaid = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lost = new ConcurrentHashMap<>();

    public ClaimManager(TreasureHunt plugin) {
        this.plugin = plugin;
    }

    public void claim(Player player, Treasure treasure) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        Click click = new Click(uuid, treasure.number());
        if (!clicks.add(click)) return;

        UUID attempt = UUID.randomUUID();
        plugin.async(player, "claim_failed", () -> {
            try {
                unpaid.add(attempt);
                ClaimResult result = plugin.getDatabase().claim(treasure, uuid, name, attempt, unpaid);
                plugin.sync(() -> finish(uuid, treasure, attempt, result));
            } catch (SQLException e) {
                lost.put(attempt, System.currentTimeMillis());
                throw e;
            } finally {
                plugin.sync(() -> plugin.inASecond(() -> clicks.remove(click)));
            }
        });
    }

    private void finish(UUID uuid, Treasure treasure, UUID attempt, ClaimResult result) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (result == ClaimResult.FOUND) {
            if (!plugin.isEnabled()) return;
            if (player == null) {
                giveBack(attempt);
                return;
            }
            reward(player, treasure, attempt);
            return;
        }

        unpaid.remove(attempt);
        if (result == ClaimResult.GONE) plugin.getTreasures().remove(treasure);
        if (player != null) plugin.getMessages().send(player, result == ClaimResult.GONE ? "gone" : "already_found", Messages.describe(treasure));
    }

    private void reward(Player player, Treasure treasure, UUID attempt) {
        String command = treasure.command().replace("%player%", player.getName());
        if (command.startsWith("/")) command = command.substring(1);
        String description = "treasure " + treasure.id() + " for " + player.getName() + ": " + command;
        plugin.getLogger().info("Running the command of " + description);

        unpaid.remove(attempt);
        try {
            if (plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command)) {
                plugin.getMessages().send(player, "found", Messages.describe(treasure));
                return;
            }
            plugin.getLogger().warning("Unknown command of " + description);
            unpaid.add(attempt);
            giveBack(attempt);
        } catch (CommandException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not run the command of " + description, e);
        }
        plugin.getMessages().send(player, "reward_failed", Messages.describe(treasure));
    }

    private void giveBack(UUID attempt) {
        lost.put(attempt, System.currentTimeMillis());
        plugin.async(plugin.getServer().getConsoleSender(), () -> giveBackLost(attempt));
    }

    public void giveBackLost() {
        try {
            for (UUID attempt : lost.keySet()) giveBackLost(attempt);
        } catch (SQLException e) {
            plugin.getLogger().warning("Could not give back " + lost.size() + " claims without a reward yet, trying again");
        }
    }

    private void giveBackLost(UUID attempt) throws SQLException {
        Long since = lost.get(attempt);
        if (since == null) return;
        if (!plugin.getDatabase().giveBack(attempt) && System.currentTimeMillis() - since < LOST_TIME) return;
        lost.remove(attempt);
        unpaid.remove(attempt);
    }

    public void giveBackUnpaid() {
        try {
            for (UUID attempt : unpaid) plugin.getDatabase().giveBack(attempt);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not give back " + unpaid.size() + " claims without a reward", e);
        }
    }

    private record Click(UUID player, int treasure) {
    }
}
