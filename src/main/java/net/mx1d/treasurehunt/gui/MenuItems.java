package net.mx1d.treasurehunt.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.FoundTreasure;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed;

public class MenuItems {
    private static final Pattern COMMAND_LINE = Pattern.compile(".{1,28}(?:\\s+|$)|.{28}");
    private static final int MAX_COMMAND_LINES = 4;

    private final TreasureHunt plugin;
    private final ConfigurationSection settings;
    private final Map<String, Material> materials = new HashMap<>();

    public MenuItems(TreasureHunt plugin, ConfigurationSection settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public ItemStack filler() {
        ItemStack item = new ItemStack(material("menu.filler"));
        item.editMeta(meta -> meta.setHideTooltip(true));
        return item;
    }

    public ItemStack button(String key, TagResolver... tags) {
        return item(material("menu." + key + ".material"), key, lore(key + ".lore", tags), tags);
    }

    public ItemStack treasure(FoundTreasure found, boolean hint) {
        Treasure treasure = found.treasure();
        TagResolver tags = TagResolver.resolver(Messages.describe(treasure), unparsed("finders", String.valueOf(found.finders())));
        List<Component> lore = new ArrayList<>();
        for (String line : settings.getStringList("menu.treasure.lore")) {
            if (!line.contains("<command>")) {
                lore.add(parse("treasure.lore", line, tags));
                continue;
            }
            for (String part : split(treasure.command())) lore.add(parse("treasure.lore", line, tags, unparsed("command", part)));
        }
        if (hint) lore.addAll(lore("treasure.hint", tags));

        Material block = findItem(treasure.material());
        return item(block == null ? material("menu.treasure.material") : block, "treasure", lore, tags);
    }

    private ItemStack item(Material material, String key, List<Component> lore, TagResolver... tags) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(parse(key + ".name", settings.getString("menu." + key + ".name"), tags));
            meta.lore(lore);
        });
        return item;
    }

    private List<Component> lore(String key, TagResolver... tags) {
        return settings.getStringList("menu." + key).stream().map(line -> parse(key, line, tags)).toList();
    }

    private Component parse(String key, String text, TagResolver... tags) {
        return plugin.getMessages().parse("menu." + key, text, tags).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private List<String> split(String command) {
        List<String> lines = COMMAND_LINE.matcher(command).results().map(MatchResult::group).map(String::strip).toList();
        if (lines.size() <= MAX_COMMAND_LINES) return lines;
        List<String> shown = new ArrayList<>(lines.subList(0, MAX_COMMAND_LINES));
        shown.set(MAX_COMMAND_LINES - 1, shown.getLast() + "...");
        return shown;
    }

    private Material material(String path) {
        return materials.computeIfAbsent(path, key -> {
            String name = settings.getString(key);
            Material material = findItem(name);
            if (material != null) return material;
            plugin.getLogger().warning(key + " in config.yml is not an item: " + name);
            return Material.matchMaterial(settings.getRoot().getDefaults().getString(key));
        });
    }

    private Material findItem(String name) {
        Material material = Material.matchMaterial(name);
        return material != null && material.isItem() && !material.isAir() ? material : null;
    }
}
