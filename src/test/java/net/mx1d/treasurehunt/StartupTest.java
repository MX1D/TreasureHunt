package net.mx1d.treasurehunt;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupTest {
    private final StringBuffer log = new StringBuffer();

    private ServerMock server;
    private TreasureHunt plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = (TreasureHunt) server.getPluginManager().loadPlugin(TreasureHunt.class, new Object[0]);
        plugin.getLogger().addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                log.append(record.getMessage()).append('\n');
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void assertOff(String config, String reason) throws IOException {
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, config);
        server.getPluginManager().enablePlugin(plugin);
        assertFalse(plugin.isEnabled());
        assertTrue(log.toString().contains(reason), log.toString());
        assertFalse(log.toString().contains("hunter2"));
    }

    @Test
    void turnsOffWithoutADatabase() throws IOException {
        assertOff("mysql: {host: 127.0.0.1, port: 1, password: hunter2}", "restarted: Communications link failure");
    }

    @Test
    void namesTheBrokenLineWithoutThePassword() throws IOException {
        assertOff("mysql:\n  password: \"hunter2", "config.yml is not valid YAML, look around line");
    }
}
