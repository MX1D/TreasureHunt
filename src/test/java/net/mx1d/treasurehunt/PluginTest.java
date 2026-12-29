package net.mx1d.treasurehunt;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.InventoryView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.inventory.PlayerInventoryViewMock;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "TEST_MYSQL", matches = ".+")
abstract class PluginTest {
    final List<String> rewards = new ArrayList<>();

    ServerMock server;
    TreasureHunt plugin;
    PlayerMock admin;

    @BeforeEach
    void setUp() throws Exception {
        TestDatabase.clear();
        start();
        admin = join("Admin");
        admin.setOp(true);
    }

    PlayerMock join(String name) {
        PlayerMock player = new PlayerMock(server, name) {
            @Override
            public InventoryView getOpenInventory() {
                InventoryView view = super.getOpenInventory();
                return view.getTopInventory() == null ? new PlayerInventoryViewMock(this, getInventory()) : view;
            }
        };
        server.addPlayer(player);
        return player;
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    void start() throws IOException {
        server = MockBukkit.mock();
        server.addSimpleWorld("world");
        plugin = (TreasureHunt) server.getPluginManager().loadPlugin(TreasureHunt.class, new Object[0]);
        TestDatabase.settings().save(new File(plugin.getDataFolder(), "config.yml"));
        server.getPluginManager().enablePlugin(plugin);
        assertTrue(plugin.isEnabled());
        rewards.clear();
        server.getCommandMap().register("test", new Command("reward") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                assertEquals(server.getConsoleSender(), sender);
                assertTrue(server.isPrimaryThread());
                if (args[0].equals("broken")) throw new CommandException("broken");
                rewards.add(String.join(" ", args));
                return true;
            }
        });
    }

    void settle() throws InterruptedException {
        for (int i = 0; i < 3; i++) {
            CountDownLatch done = new CountDownLatch(4);
            for (int thread = 0; thread < 4; thread++) {
                plugin.async(admin, () -> {
                    done.countDown();
                    try {
                        done.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            assertTrue(done.await(10, TimeUnit.SECONDS));
            server.getScheduler().performOneTick();
        }
    }

    String read(PlayerMock player) {
        StringBuilder text = new StringBuilder();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            text.append(PlainTextComponentSerializer.plainText().serialize(line)).append('\n');
        }
        return text.toString().strip();
    }

    String run(CommandSender sender, String command) throws InterruptedException {
        read(admin);
        server.dispatchCommand(sender, command);
        settle();
        return read(admin);
    }

    String run(String command) throws InterruptedException {
        return run(admin, command);
    }
}
