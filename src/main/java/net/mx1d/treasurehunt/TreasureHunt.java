package net.mx1d.treasurehunt;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.mx1d.treasurehunt.commands.TreasureCommand;
import net.mx1d.treasurehunt.database.Database;
import net.mx1d.treasurehunt.gui.MenuItems;
import net.mx1d.treasurehunt.gui.TreasureMenu;
import net.mx1d.treasurehunt.listeners.MenuListener;
import net.mx1d.treasurehunt.listeners.ProtectionListener;
import net.mx1d.treasurehunt.listeners.SelectionListener;
import net.mx1d.treasurehunt.listeners.TreasureListener;
import net.mx1d.treasurehunt.managers.ClaimManager;
import net.mx1d.treasurehunt.managers.TreasureManager;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.error.MarkedYAMLException;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class TreasureHunt extends JavaPlugin {
    private final ExecutorService executor = Executors.newFixedThreadPool(Database.CONNECTIONS);
    private final Queue<Runnable> results = new ConcurrentLinkedQueue<>();

    private Database database;
    private Messages messages;
    private MenuItems menuItems;
    private TreasureManager treasures;
    private ClaimManager claims;
    private SelectionListener selections;

    @Override
    public void onEnable() {
        YamlConfiguration settings = loadSettings();
        if (settings == null) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(settings);
        treasures = new TreasureManager();
        try {
            database.createTables();
            database.getTreasures().forEach(treasures::add);
        } catch (SQLException e) {
            Throwable reason = e.getCause() == null ? e : e.getCause();
            getLogger().severe("Could not open the database, treasures are off until this is fixed and the server is restarted: "
                    + String.valueOf(reason.getMessage()).lines().findFirst().orElse(""));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        messages = new Messages(this, settings);
        menuItems = new MenuItems(this, settings);
        claims = new ClaimManager(this);
        selections = new SelectionListener(this);
        getServer().getScheduler().runTaskTimer(this, this::runResults, 1, 1);
        getServer().getScheduler().runTaskTimerAsynchronously(this, claims::giveBackLost, 200, 200);
        getServer().getPluginManager().registerEvents(selections, this);
        getServer().getPluginManager().registerEvents(new TreasureListener(this), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(treasures), this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(new TreasureCommand(this).build(), "Manage the treasures"));
    }

    @Override
    public void onDisable() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            executor.shutdownNow();
        }
        runResults();
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof TreasureMenu) player.closeInventory();
        }
        if (claims != null) claims.giveBackUnpaid();
        if (database != null) database.close();
    }

    private YamlConfiguration loadSettings() {
        saveDefaultConfig();
        YamlConfiguration settings = new YamlConfiguration();
        try (InputStreamReader defaults = new InputStreamReader(getResource("config.yml"), StandardCharsets.UTF_8)) {
            settings.setDefaults(YamlConfiguration.loadConfiguration(defaults));
            settings.load(new File(getDataFolder(), "config.yml"));
            return settings;
        } catch (InvalidConfigurationException e) {
            String line = "";
            if (e.getCause() instanceof MarkedYAMLException yaml && yaml.getProblemMark() != null) {
                line = ", look around line " + (yaml.getProblemMark().getLine() + 1);
            }
            getLogger().severe("config.yml is not valid YAML" + line);
        } catch (IOException e) {
            getLogger().severe("Could not read config.yml: " + e.getMessage());
        }
        return null;
    }

    public void async(CommandSender sender, DatabaseTask task) {
        async(sender, "database_error", task);
    }

    public void async(CommandSender sender, String failed, DatabaseTask task) {
        executor.execute(() -> {
            try {
                task.run();
            } catch (SQLException e) {
                getLogger().log(Level.SEVERE, "The database did not answer", e);
                messages.send(sender, failed);
            }
        });
    }

    public void sync(Runnable task) {
        results.add(task);
    }

    private void runResults() {
        for (Runnable task = results.poll(); task != null; task = results.poll()) task.run();
    }

    public void inASecond(Runnable task) {
        if (isEnabled()) getServer().getScheduler().runTaskLater(this, task, 20);
    }

    public Database getDatabase() {
        return database;
    }

    public Messages getMessages() {
        return messages;
    }

    public MenuItems getMenuItems() {
        return menuItems;
    }

    public TreasureManager getTreasures() {
        return treasures;
    }

    public ClaimManager getClaims() {
        return claims;
    }

    public SelectionListener getSelections() {
        return selections;
    }

    public interface DatabaseTask {
        void run() throws SQLException;
    }
}
