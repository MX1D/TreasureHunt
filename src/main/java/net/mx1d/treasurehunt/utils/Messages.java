package net.mx1d.treasurehunt.utils;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.Treasure;
import org.bukkit.configuration.ConfigurationSection;

import static net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed;

public class Messages {
    private final TreasureHunt plugin;
    private final ConfigurationSection settings;

    public Messages(TreasureHunt plugin, ConfigurationSection settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public Component get(String path, TagResolver... tags) {
        return parse(path, settings.getString(path), tags);
    }

    public Component parse(String path, String text, TagResolver... tags) {
        try {
            return MiniMessage.miniMessage().deserialize(text, tags);
        } catch (ParsingException | IllegalArgumentException e) {
            plugin.getLogger().warning(path + " in config.yml is not valid MiniMessage: " + e.getMessage());
            return Component.text(text);
        }
    }

    public void send(Audience audience, String key, TagResolver... tags) {
        Component message = get("messages." + key, tags);
        if (!message.equals(Component.empty())) audience.sendMessage(message);
    }

    public static TagResolver describe(Treasure treasure) {
        return TagResolver.resolver(
                unparsed("id", treasure.id()),
                unparsed("world", treasure.world()),
                unparsed("x", String.valueOf(treasure.x())),
                unparsed("y", String.valueOf(treasure.y())),
                unparsed("z", String.valueOf(treasure.z())),
                unparsed("command", treasure.command())
        );
    }
}
