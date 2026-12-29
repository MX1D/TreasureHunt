package net.mx1d.treasurehunt;

import net.mx1d.treasurehunt.database.ClaimResult;
import net.mx1d.treasurehunt.database.Database;
import net.mx1d.treasurehunt.database.Treasure;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "TEST_MYSQL", matches = ".+")
class DatabaseTest {
    private Database first;
    private Database second;

    @BeforeEach
    void setUp() throws SQLException {
        TestDatabase.clear();
        first = new Database(TestDatabase.settings());
        second = new Database(TestDatabase.settings());
        first.createTables();
        second.createTables();
    }

    @AfterEach
    void tearDown() {
        first.close();
        second.close();
    }

    @Test
    void theOtherServerReadsWhatWasSaved() throws SQLException {
        String command = "/say it's \"%player%\" \uD83D\uDC8E <red>";
        Treasure saved = first.create("Spawn", "world", -5, -60, 7, "CHEST", command);
        assertEquals(new Treasure(saved.number(), "Spawn", "world", -5, -60, 7, "CHEST", command), second.find("spawn"));
        assertNull(second.find("spaw_"));
        first.create("cave", "world", 1, 2, 3, "CHEST", "a");
        assertEquals(List.of("cave", "Spawn"), second.getTreasures().stream().map(Treasure::id).toList());
    }

    @Test
    void idsAndBlocksAreUnique() throws SQLException {
        assertNotNull(first.create("a", "world", 1, 2, 3, "CHEST", "x"));
        assertNull(second.create("A", "world", 4, 5, 6, "CHEST", "x"));
        assertNull(second.create("b", "world", 1, 2, 3, "CHEST", "x"));
        assertNotNull(second.create("b", "World", 1, 2, 3, "CHEST", "x"));
        assertNotNull(second.create("c", "world_nether", 1, 2, 3, "CHEST", "x"));
        assertEquals(3, first.getTreasures().size());
    }

    @Test
    void anIdThatIsUsedAgainStartsWithoutClaims() throws SQLException {
        Treasure old = first.create("a", "world", 1, 2, 3, "CHEST", "x");
        TestDatabase.claim(old.number(), "Steve", 2);
        TestDatabase.claim(old.number(), "Alex", 1);
        assertEquals(List.of("Alex", "Steve"), second.getFinders(old));

        assertTrue(second.delete(old));
        assertFalse(first.delete(old));
        assertThrows(SQLIntegrityConstraintViolationException.class, () -> TestDatabase.claim(old.number(), "Hollis", 3));

        Treasure again = first.create("a", "world", 1, 2, 3, "CHEST", "x");
        assertNotEquals(old.number(), again.number());
        assertEquals(List.of(), first.getFinders(again));
    }

    @Test
    void onlyOneServerGetsAnId() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            for (int round = 0; round < 25; round++) {
                String id = "id" + round;
                int y = round;
                List<Callable<Treasure>> tasks = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    Database database = i % 2 == 0 ? first : second;
                    int x = i;
                    tasks.add(() -> database.create(id, "world", x, y, 0, "CHEST", "x"));
                }
                int saved = 0;
                for (Future<Treasure> result : threads.invokeAll(tasks)) {
                    if (result.get() != null) saved++;
                }
                assertEquals(1, saved);
            }
        }
    }

    @Test
    void onePlayerGetsATreasureOnce() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(16)) {
            for (int round = 0; round < 50; round++) {
                Treasure treasure = first.create("id" + round, "world", round, 0, 0, "CHEST", "x");
                UUID player = UUID.randomUUID();
                List<Callable<ClaimResult>> tasks = new ArrayList<>();
                for (int i = 0; i < 16; i++) {
                    Database database = i % 2 == 0 ? first : second;
                    tasks.add(() -> database.claim(treasure, player, "Alex", UUID.randomUUID(), Set.of()));
                }
                List<ClaimResult> results = new ArrayList<>();
                for (Future<ClaimResult> result : threads.invokeAll(tasks)) results.add(result.get());
                assertEquals(1, results.stream().filter(result -> result == ClaimResult.FOUND).count());
                assertEquals(15, results.stream().filter(result -> result == ClaimResult.ALREADY_FOUND).count());
                assertEquals(List.of("Alex"), first.getFinders(treasure));
            }
        }
    }

    @Test
    void claimsDuringADeleteDoNotFail() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
            for (int round = 0; round < 50; round++) {
                Treasure treasure = first.create("id" + round, "world", round, 0, 0, "CHEST", "x");
                List<Callable<ClaimResult>> tasks = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    Database database = i % 2 == 0 ? first : second;
                    boolean delete = i == 4;
                    tasks.add(() -> {
                        if (!delete) return database.claim(treasure, UUID.randomUUID(), "Alex", UUID.randomUUID(), Set.of());
                        assertTrue(database.delete(treasure));
                        return ClaimResult.GONE;
                    });
                }
                for (Future<ClaimResult> result : threads.invokeAll(tasks)) assertNotEquals(ClaimResult.ALREADY_FOUND, result.get());
                assertEquals(List.of(), first.getFinders(treasure));
            }
        }
    }

    @Test
    void aClaimWithoutAnAnswerCanBeRepeatedOnTheSameServer() throws SQLException {
        Treasure treasure = first.create("a", "world", 1, 2, 3, "CHEST", "x");
        UUID player = UUID.randomUUID();
        UUID lost = UUID.randomUUID();
        UUID again = UUID.randomUUID();
        Set<UUID> unpaid = ConcurrentHashMap.newKeySet();
        unpaid.add(lost);
        assertEquals(ClaimResult.FOUND, first.claim(treasure, player, "Alex", lost, unpaid));

        assertEquals(ClaimResult.ALREADY_FOUND, second.claim(treasure, player, "Alex", UUID.randomUUID(), Set.of()));
        unpaid.add(again);
        assertEquals(ClaimResult.FOUND, first.claim(treasure, player, "Alex", again, unpaid));
        unpaid.remove(again);
        first.giveBack(lost);
        assertEquals(ClaimResult.ALREADY_FOUND, first.claim(treasure, player, "Alex", UUID.randomUUID(), unpaid));
        assertEquals(List.of("Alex"), first.getFinders(treasure));
    }
}
