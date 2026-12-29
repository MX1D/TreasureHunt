package net.mx1d.treasurehunt;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.gui.TreasureMenu;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.DragType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreasureMenuTest extends PluginTest {
    private static final int FIRST = 10;
    private static final int LAST = 43;
    private static final int PREVIOUS = 48;
    private static final int CLOSE = 49;
    private static final int NEXT = 50;
    private static final int CANCEL = 48;
    private static final int DELETE = 50;

    private void fill(int amount) throws SQLException {
        for (int i = 0; i < amount; i++) plugin.getDatabase().create("t" + (100 + i), "elsewhere", i, 4, -3, "CHEST", "say hi");
    }

    private Inventory menu() {
        Inventory top = admin.getOpenInventory().getTopInventory();
        return top.getHolder(false) instanceof TreasureMenu ? top : null;
    }

    private String text(int slot) {
        ItemStack item = menu().getItem(slot);
        if (item == null) return "";
        List<String> lines = new ArrayList<>();
        lines.add(PlainTextComponentSerializer.plainText().serialize(item.getItemMeta().displayName()));
        item.getItemMeta().lore().forEach(line -> lines.add(PlainTextComponentSerializer.plainText().serialize(line)));
        return String.join("\n", lines);
    }

    private InventoryClickEvent clickSlot(int slot, ClickType type) {
        InventoryClickEvent event = new InventoryClickEvent(admin.getOpenInventory(), InventoryType.SlotType.CONTAINER, slot, type, InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private String clickSlot(int slot) throws InterruptedException {
        clickSlot(slot, ClickType.LEFT);
        settle();
        return read(admin);
    }

    @Test
    void showsATreasure() throws Exception {
        int number = plugin.getDatabase().create("<red>odd", "elsewhere", 1, 2, 3, "CHEST", "give %player% <bold>diamond 5").number();
        TestDatabase.claim(number, "Steve", 1);
        TestDatabase.claim(number, "Alex", 2);
        assertEquals("", run("treasure gui"));
        assertEquals("""
                <red>odd
                World: elsewhere
                Position: 1, 2, 3
                Players who found it: 2

                Command:
                give %player% <bold>diamond
                5

                Click to delete""", text(FIRST));
        assertEquals(Material.CHEST, menu().getItem(FIRST).getType());
        assertNull(menu().getItem(FIRST + 1));
    }

    @Test
    void cutsLongCommands() throws Exception {
        plugin.getDatabase().create("long", "elsewhere", 1, 2, 3, "CHEST", "x".repeat(30) + " " + "word ".repeat(40));
        run("treasure gui");
        List<String> lines = text(FIRST).lines().skip(6).limit(5).toList();
        assertEquals(List.of("x".repeat(28), "xx word word word word word", "word word word word word", "word word word word word...", ""), lines);
    }

    @Test
    void usesTheBlockAsIcon() throws Exception {
        List<String> blocks = List.of("GOLD_BLOCK", "WALL_TORCH", "AIR", "BLOCK_OF_A_NEWER_VERSION");
        for (String block : blocks) plugin.getDatabase().create("t" + blocks.indexOf(block), "elsewhere", blocks.indexOf(block), 4, 0, block, "say hi");
        run("treasure gui");
        assertEquals(Material.GOLD_BLOCK, menu().getItem(FIRST).getType());
        for (int i = 1; i < blocks.size(); i++) assertEquals(Material.CHEST, menu().getItem(FIRST + i).getType());
    }

    @Test
    void turnsPages() throws Exception {
        fill(28);
        run("treasure gui");
        assertTrue(text(LAST).startsWith("t127"));
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, menu().getItem(NEXT).getType());

        plugin.getDatabase().create("t200", "elsewhere", 0, 0, 0, "CHEST", "say hi");
        run("treasure gui");
        assertEquals("Next page\nGo to page 2", text(NEXT));
        clickSlot(NEXT);
        assertTrue(text(FIRST).startsWith("t200"));
        assertEquals("", text(FIRST + 1));
        assertEquals("Previous page\nGo to page 1", text(PREVIOUS));
        clickSlot(NEXT);
        assertTrue(text(FIRST).startsWith("t200"));
        clickSlot(PREVIOUS);
        assertTrue(text(FIRST).startsWith("t100"));
        clickSlot(CLOSE);
        assertNull(menu());
    }

    @Test
    void deletesAfterAQuestion() throws Exception {
        fill(29);
        Treasure loaded = plugin.getDatabase().find("t128");
        plugin.getTreasures().add(loaded);
        run("treasure gui");
        clickSlot(NEXT);
        clickSlot(FIRST);
        assertEquals("Delete t128\nThis can't be undone.", text(DELETE));
        assertFalse(text(22).contains("Click to delete"));
        clickSlot(CANCEL);
        assertTrue(text(FIRST).startsWith("t128"));

        clickSlot(FIRST);
        clickSlot(FIRST);
        assertEquals(29, plugin.getDatabase().getTreasures().size());
        assertEquals("Deleted t128.", clickSlot(DELETE));
        assertNull(plugin.getDatabase().find("t128"));
        assertEquals(List.of(), plugin.getTreasures().getIds());
        assertTrue(text(FIRST).startsWith("t100"));
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, menu().getItem(NEXT).getType());
    }

    @Test
    void neverDeletesTheNewTreasureWithTheSameId() throws Exception {
        fill(2);
        run("treasure gui");
        clickSlot(FIRST);
        plugin.getDatabase().delete(plugin.getDatabase().find("t100"));
        plugin.getDatabase().create("t100", "elsewhere", 9, 9, 9, "CHEST", "say new");
        assertEquals("This treasure no longer exists.", clickSlot(DELETE));
        assertTrue(text(FIRST).contains("Position: 9, 9, 9"));
        assertEquals(2, plugin.getDatabase().getTreasures().size());
    }

    @Test
    void anEmptyMenuIsNotShown() throws Exception {
        assertEquals("There are no treasures yet.", run("treasure gui"));
        assertNull(menu());

        fill(1);
        run("treasure gui");
        clickSlot(FIRST);
        assertEquals("Deleted t100.\nThere are no treasures yet.", clickSlot(DELETE));
        assertNull(menu());
    }

    @Test
    void aClosedMenuStaysClosed() throws Exception {
        fill(30);
        run("treasure gui");
        clickSlot(NEXT, ClickType.LEFT);
        admin.closeInventory();
        settle();
        assertNull(menu());

        run("treasure gui");
        clickSlot(FIRST);
        clickSlot(DELETE, ClickType.LEFT);
        admin.closeInventory();
        settle();
        assertNull(menu());
        assertEquals("Deleted t100.", read(admin));
    }

    @Test
    void needsThePermissionForEveryClick() throws Exception {
        fill(1);
        run("treasure gui");
        clickSlot(FIRST);
        admin.setOp(false);
        clickSlot(DELETE);
        assertNull(menu());
        assertNotNull(plugin.getDatabase().find("t100"));
        run("treasure gui");
        assertNull(menu());
    }

    @Test
    void nothingCanBeTaken() throws Exception {
        fill(1);
        run("treasure gui");
        for (int slot : new int[]{0, FIRST, FIRST + 1, 60, 85, -999}) {
            for (ClickType type : ClickType.values()) {
                assertTrue(clickSlot(slot, type).isCancelled(), slot + " " + type);
                settle();
                if (menu() == null) run("treasure gui");
            }
        }
        InventoryDragEvent drag = new InventoryDragEvent(admin.getOpenInventory(), null, new ItemStack(Material.STONE), false, Map.of(FIRST + 1, new ItemStack(Material.STONE)));
        server.getPluginManager().callEvent(drag);
        assertTrue(drag.isCancelled());
        assertEquals(DragType.EVEN, drag.getType());
        assertNotNull(plugin.getDatabase().find("t100"));

        admin.closeInventory();
        admin.openInventory(server.createInventory(null, 54));
        assertFalse(clickSlot(0, ClickType.LEFT).isCancelled());
    }

    @Test
    void closesWhenThePluginIsTurnedOff() throws Exception {
        fill(1);
        run("treasure gui");
        server.getPluginManager().disablePlugin(plugin);
        assertNull(menu());
    }

    @Test
    void aBrokenDatabaseLeavesTheMenuUsable() throws Exception {
        fill(1);
        run("treasure gui");
        clickSlot(FIRST);
        TestDatabase.run("RENAME TABLE treasures TO treasures_gone");
        assertEquals("The database did not answer, look at the console.", clickSlot(DELETE));
        TestDatabase.run("RENAME TABLE treasures_gone TO treasures");
        assertEquals("Deleted t100.\nThere are no treasures yet.", clickSlot(DELETE));
    }

    @Test
    void consoleHasNoMenu() throws Exception {
        run(server.getConsoleSender(), "treasure gui");
        assertEquals("Only players can do that.", PlainTextComponentSerializer.plainText().serialize(server.getConsoleSender().nextComponentMessage()));
    }
}
