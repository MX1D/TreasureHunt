package net.mx1d.treasurehunt.gui;

import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.FoundTreasure;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed;

public class TreasureMenu implements InventoryHolder {
    private static final int SIZE = 54;
    private static final List<Integer> SLOTS = IntStream.range(9, SIZE - 9).filter(slot -> slot % 9 > 0 && slot % 9 < 8).boxed().toList();
    private static final int PREVIOUS = 48;
    private static final int CLOSE = 49;
    private static final int NEXT = 50;

    private static final int SELECTED = 22;
    private static final int CANCEL = 48;
    private static final int DELETE = 50;

    private final TreasureHunt plugin;
    private final Player player;
    private final Inventory inventory;

    private List<FoundTreasure> treasures = List.of();
    private Treasure selected;
    private int page;
    private boolean opened;
    private boolean loading;

    public TreasureMenu(TreasureHunt plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        inventory = plugin.getServer().createInventory(this, SIZE, plugin.getMessages().get("menu.title"));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void open() {
        run(() -> load(0));
    }

    public void click(int slot) {
        if (loading) return;
        if (!player.hasPermission("treasurehunt.admin")) {
            plugin.sync(this::close);
            return;
        }

        if (selected != null) {
            if (slot == DELETE) delete(selected);
            if (slot == CANCEL) drawPage();
            return;
        }
        if (slot == PREVIOUS && page > 0) run(() -> load(page - 1));
        if (slot == NEXT && hasNext()) run(() -> load(page + 1));
        if (slot == CLOSE) plugin.sync(this::close);

        int index = SLOTS.indexOf(slot);
        if (index >= 0 && index < treasures.size()) drawSelected(treasures.get(index));
    }

    private void run(TreasureHunt.DatabaseTask task) {
        loading = true;
        plugin.async(player, () -> {
            try {
                task.run();
            } finally {
                plugin.sync(() -> loading = false);
            }
        });
    }

    private void load(int number) throws SQLException {
        List<FoundTreasure> found = plugin.getDatabase().getFoundTreasures(number * SLOTS.size(), SLOTS.size() + 1);
        if (found.isEmpty() && number > 0) {
            load(number - 1);
            return;
        }
        plugin.sync(() -> show(number, found));
    }

    private void delete(Treasure treasure) {
        run(() -> {
            boolean deleted = plugin.getDatabase().delete(treasure);
            plugin.sync(() -> plugin.getTreasures().remove(treasure));
            plugin.getMessages().send(player, deleted ? "deleted" : "gone", Messages.describe(treasure));
            load(page);
        });
    }

    private void show(int number, List<FoundTreasure> found) {
        if (!player.isOnline()) return;
        if (found.isEmpty()) {
            plugin.getMessages().send(player, "list.empty");
            close();
            return;
        }

        page = number;
        treasures = found;
        drawPage();
        if (!opened) player.openInventory(inventory);
        opened = true;
    }

    private void drawPage() {
        selected = null;
        ItemStack[] items = filled();
        for (int i = 0; i < SLOTS.size(); i++) {
            items[SLOTS.get(i)] = i < treasures.size() ? plugin.getMenuItems().treasure(treasures.get(i), true) : null;
        }
        if (page > 0) items[PREVIOUS] = plugin.getMenuItems().button("previous", unparsed("page", String.valueOf(page)));
        if (hasNext()) items[NEXT] = plugin.getMenuItems().button("next", unparsed("page", String.valueOf(page + 2)));
        items[CLOSE] = plugin.getMenuItems().button("close");
        inventory.setContents(items);
    }

    private void drawSelected(FoundTreasure found) {
        selected = found.treasure();
        ItemStack[] items = filled();
        items[SELECTED] = plugin.getMenuItems().treasure(found, false);
        items[CANCEL] = plugin.getMenuItems().button("cancel");
        items[DELETE] = plugin.getMenuItems().button("delete", Messages.describe(selected));
        inventory.setContents(items);
    }

    private ItemStack[] filled() {
        ItemStack[] items = new ItemStack[SIZE];
        Arrays.fill(items, plugin.getMenuItems().filler());
        return items;
    }

    private boolean hasNext() {
        return treasures.size() > SLOTS.size();
    }

    private void close() {
        if (player.getOpenInventory().getTopInventory().getHolder(false) == this) player.closeInventory();
    }
}
