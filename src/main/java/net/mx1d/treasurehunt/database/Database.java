package net.mx1d.treasurehunt.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class Database {
    public static final int CONNECTIONS = 4;

    private static final int DUPLICATE = 1062;
    private static final int DEADLOCK = 1213;
    private static final int MISSING_TREASURE = 1452;

    private final HikariDataSource source;

    public Database(ConfigurationSection settings) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("TreasureHunt");
        config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        config.setJdbcUrl("jdbc:mysql://" + settings.getString("mysql.host") + ":" + settings.getString("mysql.port") + "/" + settings.getString("mysql.database"));
        config.setUsername(settings.getString("mysql.username"));
        config.setPassword(settings.getString("mysql.password"));
        config.setMaximumPoolSize(CONNECTIONS);
        config.setConnectionTimeout(5000);
        config.setInitializationFailTimeout(-1);
        config.addDataSourceProperty("connectTimeout", "5000");
        config.addDataSourceProperty("socketTimeout", "10000");
        source = new HikariDataSource(config);
    }

    public void createTables() throws SQLException {
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasures (
                        number INT AUTO_INCREMENT PRIMARY KEY,
                        id VARCHAR(32) NOT NULL UNIQUE,
                        world VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,
                        x INT NOT NULL,
                        y INT NOT NULL,
                        z INT NOT NULL,
                        material VARCHAR(64) NOT NULL,
                        command TEXT NOT NULL,
                        UNIQUE (world, x, y, z)
                    ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS treasure_claims (
                        treasure INT NOT NULL,
                        uuid CHAR(36) NOT NULL,
                        name VARCHAR(32) NOT NULL,
                        attempt CHAR(36) NOT NULL UNIQUE,
                        claimed_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                        PRIMARY KEY (treasure, uuid),
                        FOREIGN KEY (treasure) REFERENCES treasures (number) ON DELETE CASCADE
                    ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci
                    """);
        }
    }

    public Treasure create(String id, String world, int x, int y, int z, String material, String command) throws SQLException {
        try {
            update("INSERT INTO treasures (id, world, x, y, z, material, command) VALUES (?, ?, ?, ?, ?, ?, ?)", id, world, x, y, z, material, command);
            return find(id);
        } catch (SQLIntegrityConstraintViolationException e) {
            return null;
        }
    }

    public Treasure find(String id) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM treasures WHERE id = ?")) {
            statement.setString(1, id);
            ResultSet result = statement.executeQuery();
            return result.next() ? read(result) : null;
        }
    }

    public boolean isTaken(String world, int x, int y, int z) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT number FROM treasures WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
            statement.setString(1, world);
            statement.setInt(2, x);
            statement.setInt(3, y);
            statement.setInt(4, z);
            return statement.executeQuery().next();
        }
    }

    public List<Treasure> getTreasures() throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM treasures ORDER BY id")) {
            ResultSet result = statement.executeQuery();
            List<Treasure> treasures = new ArrayList<>();
            while (result.next()) treasures.add(read(result));
            return treasures;
        }
    }

    public List<FoundTreasure> getFoundTreasures(int start, int amount) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT treasures.*, (SELECT COUNT(*) FROM treasure_claims WHERE treasure = number) AS finders
                     FROM treasures ORDER BY id LIMIT ?, ?
                     """)) {
            statement.setInt(1, start);
            statement.setInt(2, amount);
            ResultSet result = statement.executeQuery();
            List<FoundTreasure> treasures = new ArrayList<>();
            while (result.next()) treasures.add(new FoundTreasure(read(result), result.getInt("finders")));
            return treasures;
        }
    }

    public boolean delete(Treasure treasure) throws SQLException {
        return update("DELETE FROM treasures WHERE number = ?", treasure.number()) == 1;
    }

    public ClaimResult claim(Treasure treasure, UUID player, String name, UUID attempt, Set<UUID> unpaid) throws SQLException {
        while (true) {
            try {
                update("INSERT INTO treasure_claims (treasure, uuid, name, attempt) VALUES (?, ?, ?, ?)", treasure.number(), player, name, attempt);
                return ClaimResult.FOUND;
            } catch (SQLException e) {
                if (e.getErrorCode() == MISSING_TREASURE) return ClaimResult.GONE;
                if (e.getErrorCode() != DUPLICATE) throw e;
            }
            UUID earlier = getAttempt(treasure, player);
            if (earlier == null) continue;
            if (!unpaid.contains(earlier)) return ClaimResult.ALREADY_FOUND;
            if (update("UPDATE treasure_claims SET attempt = ? WHERE attempt = ?", attempt, earlier) == 1) return ClaimResult.FOUND;
        }
    }

    public boolean giveBack(UUID attempt) throws SQLException {
        return update("DELETE FROM treasure_claims WHERE attempt = ?", attempt) == 1;
    }

    private UUID getAttempt(Treasure treasure, UUID player) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT attempt FROM treasure_claims WHERE treasure = ? AND uuid = ?")) {
            statement.setInt(1, treasure.number());
            statement.setString(2, player.toString());
            ResultSet result = statement.executeQuery();
            return result.next() ? UUID.fromString(result.getString("attempt")) : null;
        }
    }

    public List<String> getFinders(Treasure treasure) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT name FROM treasure_claims WHERE treasure = ? ORDER BY claimed_at, name")) {
            statement.setInt(1, treasure.number());
            ResultSet result = statement.executeQuery();
            List<String> names = new ArrayList<>();
            while (result.next()) names.add(result.getString("name"));
            return names;
        }
    }

    public void close() {
        source.close();
    }

    private int update(String sql, Object... values) throws SQLException {
        while (true) {
            try (Connection connection = source.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < values.length; i++) {
                    statement.setObject(i + 1, values[i] instanceof UUID ? values[i].toString() : values[i]);
                }
                return statement.executeUpdate();
            } catch (SQLException e) {
                if (e.getErrorCode() != DEADLOCK) throw e;
            }
        }
    }

    private Treasure read(ResultSet result) throws SQLException {
        return new Treasure(
                result.getInt("number"),
                result.getString("id"),
                result.getString("world"),
                result.getInt("x"),
                result.getInt("y"),
                result.getInt("z"),
                result.getString("material"),
                result.getString("command")
        );
    }
}
