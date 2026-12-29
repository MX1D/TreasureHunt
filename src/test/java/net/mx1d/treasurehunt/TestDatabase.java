package net.mx1d.treasurehunt;

import net.mx1d.treasurehunt.database.Database;
import net.mx1d.treasurehunt.database.Treasure;
import org.bukkit.configuration.file.YamlConfiguration;

import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

final class TestDatabase {
    private static final URI ADDRESS = URI.create(System.getenv().getOrDefault("TEST_MYSQL", "mysql://none:none@127.0.0.1:1/none_test"));
    private static final String[] LOGIN = ADDRESS.getUserInfo().split(":", 2);

    static YamlConfiguration settings() {
        if (!ADDRESS.getPath().endsWith("_test")) throw new IllegalStateException("the name of the test database has to end with _test");
        YamlConfiguration settings = new YamlConfiguration();
        settings.set("mysql.host", ADDRESS.getHost());
        settings.set("mysql.port", ADDRESS.getPort());
        settings.set("mysql.database", ADDRESS.getPath().substring(1));
        settings.set("mysql.username", LOGIN[0]);
        settings.set("mysql.password", LOGIN[1]);
        return settings;
    }

    static void run(String... statements) throws SQLException {
        settings();
        String url = "jdbc:mysql://" + ADDRESS.getHost() + ":" + ADDRESS.getPort() + ADDRESS.getPath();
        try (Connection connection = DriverManager.getConnection(url, LOGIN[0], LOGIN[1]); Statement statement = connection.createStatement()) {
            for (String sql : statements) statement.executeUpdate(sql);
        }
    }

    static void waitForClaim(int treasure) throws Exception {
        Database database = new Database(settings());
        Treasure claimed = new Treasure(treasure, "", "", 0, 0, 0, "", "");
        for (int i = 0; i < 100 && database.getFinders(claimed).isEmpty(); i++) Thread.sleep(20);
        database.close();
    }

    static void clear() throws SQLException {
        run("DROP TABLE IF EXISTS treasure_claims", "DROP TABLE IF EXISTS treasures");
    }

    static void claim(int treasure, String name, int second) throws SQLException {
        run("INSERT INTO treasure_claims (treasure, uuid, attempt, name, claimed_at) VALUES (" + treasure + ", UUID(), UUID(), '" + name
                + "', '2026-01-01 12:00:00' + INTERVAL " + second + " SECOND)");
    }
}
