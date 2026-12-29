package net.mx1d.treasurehunt.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.mx1d.treasurehunt.TreasureHunt;
import net.mx1d.treasurehunt.database.Treasure;
import net.mx1d.treasurehunt.gui.TreasureMenu;
import net.mx1d.treasurehunt.utils.Messages;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import static net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed;

public class TreasureCommand {
    private static final int MAX_ID = 32;
    private static final int LIST_SIZE = 10;
    private static final int COMPLETED_SIZE = 50;

    private final TreasureHunt plugin;

    public TreasureCommand(TreasureHunt plugin) {
        this.plugin = plugin;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("treasure")
                .requires(source -> source.getSender().hasPermission("treasurehunt.admin"))
                .then(Commands.literal("create")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .then(Commands.argument("command", StringArgumentType.greedyString())
                                        .executes(this::create))))
                .then(Commands.literal("cancel").executes(this::cancel))
                .then(Commands.literal("delete").then(id().executes(this::delete)))
                .then(Commands.literal("completed")
                        .then(id()
                                .executes(context -> completed(context, 1))
                                .then(page().executes(context -> completed(context, IntegerArgumentType.getInteger(context, "page"))))))
                .then(Commands.literal("list")
                        .executes(context -> list(context, 1))
                        .then(page().executes(context -> list(context, IntegerArgumentType.getInteger(context, "page")))))
                .then(Commands.literal("gui").executes(this::gui))
                .build();
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> id() {
        return Commands.argument("id", StringArgumentType.word()).suggests(this::suggest);
    }

    private RequiredArgumentBuilder<CommandSourceStack, Integer> page() {
        return Commands.argument("page", IntegerArgumentType.integer(1));
    }

    private CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        for (String id : plugin.getTreasures().getIds()) {
            if (id.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase())) builder.suggest(id);
        }
        return builder.buildFuture();
    }

    private int create(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String id = StringArgumentType.getString(context, "id");
        String command = StringArgumentType.getString(context, "command");
        if (!(sender instanceof Player player)) {
            plugin.getMessages().send(sender, "players_only");
            return 0;
        }
        if (id.length() > MAX_ID) {
            plugin.getMessages().send(player, "id_too_long", unparsed("max", String.valueOf(MAX_ID)));
            return 0;
        }

        plugin.async(player, () -> {
            if (plugin.getDatabase().find(id) != null) {
                plugin.getMessages().send(player, "id_taken", unparsed("id", id));
                return;
            }
            plugin.sync(() -> plugin.getSelections().start(player, id, command));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int cancel(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        boolean cancelled = sender instanceof Player player && plugin.getSelections().cancel(player);
        plugin.getMessages().send(sender, cancelled ? "cancelled" : "nothing_to_cancel");
        return Command.SINGLE_SUCCESS;
    }

    private int delete(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String id = StringArgumentType.getString(context, "id");
        Treasure loaded = plugin.getTreasures().get(id);
        plugin.async(sender, () -> {
            Treasure treasure = plugin.getDatabase().find(id);
            boolean deleted = treasure != null && plugin.getDatabase().delete(treasure);
            plugin.sync(() -> {
                plugin.getTreasures().remove(loaded);
                plugin.getTreasures().remove(treasure);
            });
            plugin.getMessages().send(sender, deleted ? "deleted" : "unknown_treasure", unparsed("id", id));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int completed(CommandContext<CommandSourceStack> context, int page) {
        CommandSender sender = context.getSource().getSender();
        String id = StringArgumentType.getString(context, "id");
        plugin.async(sender, () -> {
            Treasure treasure = plugin.getDatabase().find(id);
            if (treasure == null) {
                plugin.getMessages().send(sender, "unknown_treasure", unparsed("id", id));
                return;
            }
            List<String> names = plugin.getDatabase().getFinders(treasure);
            if (names.isEmpty()) {
                plugin.getMessages().send(sender, "completed.empty", unparsed("id", treasure.id()));
                return;
            }
            plugin.getMessages().send(sender, "completed.header", unparsed("id", treasure.id()), unparsed("amount", String.valueOf(names.size())));
            String players = String.join(", ", page(names, page, COMPLETED_SIZE));
            plugin.getMessages().send(sender, "completed.line", unparsed("players", players));
            sendPage(sender, names.size(), page, COMPLETED_SIZE);
        });
        return Command.SINGLE_SUCCESS;
    }

    private int list(CommandContext<CommandSourceStack> context, int page) {
        CommandSender sender = context.getSource().getSender();
        plugin.async(sender, () -> {
            List<Treasure> treasures = plugin.getDatabase().getTreasures();
            if (treasures.isEmpty()) {
                plugin.getMessages().send(sender, "list.empty");
                return;
            }
            plugin.getMessages().send(sender, "list.header", unparsed("amount", String.valueOf(treasures.size())));
            for (Treasure treasure : page(treasures, page, LIST_SIZE)) {
                plugin.getMessages().send(sender, "list.line", Messages.describe(treasure));
            }
            sendPage(sender, treasures.size(), page, LIST_SIZE);
        });
        return Command.SINGLE_SUCCESS;
    }

    private int gui(CommandContext<CommandSourceStack> context) {
        if (!(context.getSource().getSender() instanceof Player player)) {
            plugin.getMessages().send(context.getSource().getSender(), "players_only");
            return 0;
        }
        new TreasureMenu(plugin, player).open();
        return Command.SINGLE_SUCCESS;
    }

    private <T> List<T> page(List<T> all, int page, int size) {
        int start = (Math.min(page, pages(all.size(), size)) - 1) * size;
        return all.subList(start, Math.min(start + size, all.size()));
    }

    private int pages(int amount, int size) {
        return (amount + size - 1) / size;
    }

    private void sendPage(CommandSender sender, int amount, int page, int size) {
        int pages = pages(amount, size);
        if (pages == 1) return;
        plugin.getMessages().send(sender, "page",
                unparsed("page", String.valueOf(Math.min(page, pages))), unparsed("pages", String.valueOf(pages)));
    }
}
