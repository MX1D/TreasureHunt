package net.mx1d.treasurehunt;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.mx1d.treasurehunt.database.Database;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.Chest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.block.data.BlockDataMock;
import org.mockbukkit.mockbukkit.block.data.ChestDataMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreasureHuntTest extends PluginTest {
    private PlayerInteractEvent click(PlayerMock player, int x, Action action, EquipmentSlot hand) {
        Block block = server.getWorld("world").getBlockAt(x, 4, 0);
        if (block.getType() != Material.CHEST) block.setBlockData(new ItemBlockData(block.getType()));
        PlayerInteractEvent event = new PlayerInteractEvent(player, action, null, block, BlockFace.UP, hand);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private void setChest(int x, Chest.Type type) {
        ItemChestData chest = new ItemChestData();
        chest.setFacing(BlockFace.NORTH);
        chest.setType(type);
        server.getWorld("world").getBlockAt(x, 4, 0).setBlockData(chest);
    }

    private String click(int x) throws InterruptedException {
        click(admin, x, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        settle();
        return read(admin);
    }

    @Test
    void savesTheClickedBlock() throws Exception {
        assertEquals("Click the block that should become example. [Cancel]", run("treasure create example say %player% found a <red>treasure"));
        assertNull(plugin.getDatabase().find("example"));
        server.getWorld("world").getBlockAt(3, 4, 0).setType(Material.GOLD_BLOCK);
        assertEquals("Saved example at 3, 4, 0 in world.", click(3));

        Treasure treasure = plugin.getDatabase().find("example");
        assertEquals("say %player% found a <red>treasure", treasure.command());
        assertEquals("world", treasure.world());
        assertEquals("GOLD_BLOCK", treasure.material());
        assertEquals("", click(5));
        assertEquals(1, plugin.getDatabase().getTreasures().size());
    }

    @Test
    void onlyTheFirstClickOfTheMainHandCounts() throws Exception {
        PlayerMock other = join("Other");
        run("treasure create example say hi");
        assertFalse(click(other, 1, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND).useInteractedBlock() == Event.Result.DENY);
        for (EquipmentSlot hand : List.of(EquipmentSlot.OFF_HAND, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            PlayerInteractEvent event = click(admin, 3, Action.LEFT_CLICK_BLOCK, hand);
            assertEquals(Event.Result.DENY, event.useInteractedBlock());
            assertEquals(Event.Result.DENY, event.useItemInHand());
        }
        click(admin, 4, Action.LEFT_CLICK_BLOCK, EquipmentSlot.HAND);
        settle();
        assertEquals("Saved example at 3, 4, 0 in world.", read(admin));
    }

    @Test
    void pickingCanBeCancelled() throws Exception {
        assertEquals("You are not picking a block.", run("treasure cancel"));
        run("treasure create example say hi");
        assertEquals("You are no longer picking a block.", run("treasure cancel"));
        assertEquals("", click(3));

        run("treasure create example say hi");
        admin.disconnect();
        admin.reconnect();
        assertEquals("", click(3));
        assertEquals(List.of(), plugin.getDatabase().getTreasures());
    }

    @Test
    void refusesTakenIdsAndBlocks() throws Exception {
        run("treasure create first say hi");
        click(3);
        assertEquals("There is already a treasure called FIRST.", run("treasure create FIRST say hi"));
        run("treasure create second say hi");
        assertEquals("That block already is a treasure.", click(3));

        run("treasure create second say hi");
        plugin.getDatabase().create("second", "world", 9, 9, 9, "CHEST", "made on another server");
        assertEquals("There is already a treasure called second.", click(4));
        assertEquals("An id can't be longer than 32 characters.", run("treasure create " + "a".repeat(33) + " say hi"));
    }

    @Test
    void refusesTheOtherHalfOfATreasureOfAnotherServer() throws Exception {
        setChest(3, Chest.Type.LEFT);
        setChest(4, Chest.Type.RIGHT);
        plugin.getDatabase().create("first", "world", 3, 4, 0, "CHEST", "say hi");
        run("treasure create second say hi");
        assertEquals("That block already is a treasure.", click(4));
        assertNull(plugin.getDatabase().find("second"));
    }

    @Test
    void deletes() throws Exception {
        run("treasure create example say hi");
        click(3);
        assertEquals("Deleted example.", run("treasure delete example"));
        assertEquals(List.of(), plugin.getTreasures().getIds());
        assertEquals("There is no treasure called example.", run("treasure delete example"));
        assertEquals("There is no treasure called example.", run("treasure completed example"));
    }

    @Test
    void listsInPages() throws Exception {
        assertEquals("There are no treasures yet.", run("treasure list"));
        for (int i = 10; i < 22; i++) plugin.getDatabase().create("t" + i, "world", i, 4, -3, "CHEST", "say hi");
        String first = run("treasure list");
        assertTrue(first.startsWith("Treasures (12)\nt10 - world 10, 4, -3\nt11"), first);
        assertTrue(first.endsWith("t19 - world 19, 4, -3\nPage 1 of 2"), first);
        assertEquals("Treasures (12)\nt20 - world 20, 4, -3\nt21 - world 21, 4, -3\nPage 2 of 2", run("treasure list 9"));
    }

    @Test
    void showsWhoFoundATreasure() throws Exception {
        int number = plugin.getDatabase().create("example", "world", 1, 2, 3, "CHEST", "say hi").number();
        assertEquals("Nobody found example yet.", run("treasure completed example"));
        TestDatabase.claim(number, "Steve", 2);
        TestDatabase.claim(number, "Alex", 1);
        assertEquals("Players who found example (2)\nAlex, Steve", run("treasure completed EXAMPLE"));
    }

    @Test
    void needsThePermission() throws Exception {
        run("treasure create example say hi");
        click(3);
        admin.setOp(false);
        run("treasure delete example");
        assertEquals(1, plugin.getDatabase().getTreasures().size());
    }

    @Test
    void consoleCanDoEverythingButCreate() throws Exception {
        run("treasure create example say hi");
        click(3);
        run(server.getConsoleSender(), "treasure create second say hi");
        assertEquals("Only players can do that.", PlainTextComponentSerializer.plainText().serialize(server.getConsoleSender().nextComponentMessage()));
        run(server.getConsoleSender(), "treasure delete example");
        assertEquals("Deleted example.", PlainTextComponentSerializer.plainText().serialize(server.getConsoleSender().nextComponentMessage()));
    }

    @Test
    void loadsTheTreasuresAtTheStart() throws SQLException, IOException {
        plugin.getDatabase().create("example", "a_world_of_another_server", 1, 2, 3, "CHEST", "say hi");
        MockBukkit.unmock();
        start();
        assertEquals(List.of("example"), plugin.getTreasures().getIds());
    }

    @Test
    void aBrokenDatabaseReleasesTheClick() throws Exception {
        run("treasure create example say hi");
        TestDatabase.run("RENAME TABLE treasures TO treasures_gone");
        assertEquals("The database did not answer, look at the console.", click(3));
        TestDatabase.run("RENAME TABLE treasures_gone TO treasures");
        assertEquals("You are not picking a block.", run("treasure cancel"));
    }

    private Treasure treasure(int x, String command) throws Exception {
        Treasure treasure = plugin.getDatabase().create("t" + x, "world", x, 4, 0, "CHEST", command);
        plugin.getTreasures().add(treasure);
        return treasure;
    }

    private String clickAgain(int x) throws InterruptedException {
        server.getScheduler().performTicks(25);
        return click(x);
    }

    @Test
    void aTreasureIsFoundOnce() throws Exception {
        treasure(3, "/reward %player% and %player%");
        for (int i = 0; i < 5; i++) {
            for (EquipmentSlot hand : List.of(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
                assertEquals(Event.Result.DENY, click(admin, 3, i % 2 == 0 ? Action.LEFT_CLICK_BLOCK : Action.RIGHT_CLICK_BLOCK, hand).useInteractedBlock());
            }
        }
        settle();
        assertEquals("You found the treasure t3!", read(admin));
        assertEquals("You already found this treasure.", clickAgain(3));
        assertEquals(List.of("Admin and Admin"), rewards);

        PlayerMock other = join("Other");
        click(other, 3, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        settle();
        assertEquals("You found the treasure t3!", read(other));
        assertEquals("Players who found t3 (2)\nAdmin, Other", run("treasure completed t3"));
    }

    @Test
    void aDeletedTreasureIsForgottenWhenItIsClicked() throws Exception {
        Treasure old = treasure(3, "reward old");
        plugin.getDatabase().delete(old);
        plugin.getDatabase().create("t3", "world", 3, 4, 0, "CHEST", "reward new");
        assertEquals("This treasure no longer exists.", click(3));
        assertNull(plugin.getTreasures().get("t3"));
        assertEquals("", clickAgain(3));
        assertEquals(List.of(), rewards);
    }

    @Test
    void theOldTreasureDoesNotTakeTheNewOneWithIt() throws Exception {
        Treasure old = treasure(3, "reward old");
        plugin.getDatabase().delete(old);
        Treasure made = treasure(3, "reward new");
        plugin.getTreasures().remove(old);
        assertEquals(made, plugin.getTreasures().get("t3"));
    }

    @Test
    void anUnknownCommandGivesTheClaimBack() throws Exception {
        treasure(3, "nosuchcommand %player%");
        assertEquals("Something is wrong with this treasure, please tell the staff.", click(3));
        settle();
        assertEquals("Nobody found t3 yet.", run("treasure completed t3"));
    }

    @Test
    void aBrokenCommandIsNotRepeated() throws Exception {
        treasure(3, "reward broken");
        assertEquals("Something is wrong with this treasure, please tell the staff.", click(3));
        assertEquals("You already found this treasure.", clickAgain(3));
    }

    @Test
    void aPlayerWhoLeavesTooEarlyCanComeBack() throws Exception {
        treasure(3, "reward %player%");
        click(admin, 3, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        admin.disconnect();
        settle();
        settle();
        assertEquals(List.of(), rewards);
        admin.reconnect();
        assertEquals("You found the treasure t3!", clickAgain(3));
        assertEquals(List.of("Admin"), rewards);
    }

    @Test
    void aClaimDuringTheShutdownIsGivenBack() throws Exception {
        Treasure treasure = treasure(3, "reward %player%");
        click(admin, 3, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        server.getPluginManager().disablePlugin(plugin);
        assertEquals(List.of(), rewards);
        Database database = new Database(TestDatabase.settings());
        assertEquals(List.of(), database.getFinders(treasure));
        database.close();
    }

    @Test
    void pickingATreasureDoesNotClaimIt() throws Exception {
        treasure(3, "reward %player%");
        run("treasure create second say hi");
        assertEquals("That block already is a treasure.", click(3));
        assertEquals("", click(3));
        assertEquals("You found the treasure t3!", clickAgain(3));
    }

    @Test
    void spectatorsFindNothing() throws Exception {
        treasure(3, "reward %player%");
        admin.setGameMode(GameMode.SPECTATOR);
        assertEquals("", click(3));
    }

    @Test
    void bothHalvesOfAChestAreTheTreasure() throws Exception {
        treasure(3, "reward %player%");
        for (int x = 3; x < 6; x++) {
            Block block = server.getWorld("world").getBlockAt(x, 4, 0);
            setChest(x, x == 3 ? Chest.Type.LEFT : x == 4 ? Chest.Type.RIGHT : Chest.Type.SINGLE);
            BlockBreakEvent event = new BlockBreakEvent(block, admin);
            server.getPluginManager().callEvent(event);
            assertEquals(x < 5, event.isCancelled());
        }
        assertEquals("", click(5));
        assertEquals("You found the treasure t3!", click(4));
        assertEquals("You already found this treasure.", clickAgain(3));
    }

    @Test
    void aFailedClaimCanBeRepeated() throws Exception {
        treasure(3, "reward %player%");
        TestDatabase.run("RENAME TABLE treasure_claims TO claims_gone");
        assertEquals("That did not work, please click the treasure again.", click(3));
        TestDatabase.run("RENAME TABLE claims_gone TO treasure_claims");
        assertEquals("You found the treasure t3!", clickAgain(3));
        assertEquals(List.of("Admin"), rewards);
    }

    @Test
    void aFailedGiveBackIsRepeated() throws Exception {
        Treasure treasure = treasure(3, "nosuchcommand %player%");
        click(admin, 3, Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        TestDatabase.waitForClaim(treasure.number());
        TestDatabase.run("RENAME TABLE treasure_claims TO claims_gone");
        settle();
        TestDatabase.run("RENAME TABLE claims_gone TO treasure_claims");
        assertEquals(List.of("Admin"), plugin.getDatabase().getFinders(treasure));

        plugin.getClaims().giveBackLost();
        assertEquals(List.of(), plugin.getDatabase().getFinders(treasure));
    }

    @Test
    void pickingNeedsThePermissionToo() throws Exception {
        run("treasure create example say hi");
        admin.setOp(false);
        click(3);
        admin.setOp(true);
        assertEquals("", click(3));
        assertNull(plugin.getDatabase().find("example"));
    }

    @Test
    void aBlockIsFreeAfterADeleteOnAnotherServer() throws Exception {
        plugin.getDatabase().delete(treasure(3, "say hi"));
        run("treasure create again say hi");
        assertEquals("Saved again at 3, 4, 0 in world.", click(3));
        assertEquals(List.of("again"), plugin.getTreasures().getIds());
    }

    private boolean isAllowed(Event event) {
        server.getPluginManager().callEvent(event);
        return !((Cancellable) event).isCancelled();
    }

    private BlockPlaceEvent place(Block block, Material before, Material placed) {
        block.setType(before);
        BlockState replaced = block.getState();
        block.setType(placed);
        return new BlockPlaceEvent(block, replaced, block.getRelative(BlockFace.DOWN), new ItemStack(placed), admin, true, EquipmentSlot.HAND);
    }

    @Test
    void nothingCanBePutInPlaceOfATreasure() throws Exception {
        treasure(3, "say hi");
        for (int x = 3; x < 5; x++) {
            Block block = server.getWorld("world").getBlockAt(x, 4, 0);
            boolean free = x == 4;
            assertEquals(free, isAllowed(place(block, Material.SHORT_GRASS, Material.STONE)));
            assertTrue(isAllowed(place(block, Material.AIR, Material.STONE)));
            assertEquals(free, isAllowed(new PlayerBucketEmptyEvent(admin, block, block, BlockFace.UP, Material.WATER_BUCKET, new ItemStack(Material.BUCKET), EquipmentSlot.HAND)));
            assertEquals(free, isAllowed(new BlockFadeEvent(block, block.getState())));
            assertEquals(free, isAllowed(new BlockSpreadEvent(block, block, block.getState())));
            assertEquals(free, isAllowed(new TNTPrimeEvent(block, TNTPrimeEvent.PrimeCause.REDSTONE, null, null)));
            assertEquals(free, isAllowed(new SpongeAbsorbEvent(block, new ArrayList<>(List.of(block.getState())))));
            assertEquals(free, isAllowed(new StructureGrowEvent(block.getLocation(), TreeType.TREE, false, admin, new ArrayList<>(List.of(block.getState())))));
        }
    }

    @Test
    void aChestCanNotBeJoinedToATreasure() throws Exception {
        treasure(3, "say hi");
        setChest(3, Chest.Type.LEFT);
        setChest(4, Chest.Type.RIGHT);
        Block block = server.getWorld("world").getBlockAt(4, 4, 0);
        BlockState air = server.getWorld("world").getBlockAt(9, 9, 9).getState();
        assertFalse(isAllowed(new BlockPlaceEvent(block, air, block, new ItemStack(Material.CHEST), admin, true, EquipmentSlot.HAND)));
        setChest(4, Chest.Type.SINGLE);
        assertTrue(isAllowed(new BlockPlaceEvent(block, air, block, new ItemStack(Material.CHEST), admin, true, EquipmentSlot.HAND)));
    }

    @Test
    void brokenTextsAreShownAsTheyAre() {
        YamlConfiguration settings = new YamlConfiguration();
        for (String text : List.of("<rainbow:-1>odd", "<red")) {
            settings.set("text", text);
            assertEquals(text, PlainTextComponentSerializer.plainText().serialize(new Messages(plugin, settings).get("text")));
        }
    }

    private static class ItemBlockData extends BlockDataMock {
        private ItemBlockData(Material material) {
            super(material);
        }

        @Override
        public Material getPlacementMaterial() {
            return getMaterial();
        }

        @Override
        public BlockDataMock clone() {
            return this;
        }
    }

    private static class ItemChestData extends ChestDataMock {
        private ItemChestData() {
            super(Material.CHEST);
        }

        @Override
        public Material getPlacementMaterial() {
            return getMaterial();
        }

        @Override
        public ChestDataMock clone() {
            return this;
        }
    }
}
