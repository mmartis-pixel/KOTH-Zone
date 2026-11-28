package cz.mmartis.koth;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import cz.mmartis.koth.arena.Arena;
import cz.mmartis.koth.config.Messages;
import cz.mmartis.koth.schedule.Schedule;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** /koth and its subcommands (Brigadier). */
final class KothCommand {

    private static final DateTimeFormatter START_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final KothPlugin plugin;

    KothCommand(KothPlugin plugin) {
        this.plugin = plugin;
    }

    LiteralCommandNode<CommandSourceStack> node() {
        return Commands.literal("koth")
                // koth.admin alone is enough: a server may take koth.use from everyone to hide /koth from players
                .requires(source -> source.getSender().hasPermission("koth.use")
                        || source.getSender().hasPermission("koth.admin"))
                .executes(ctx -> status(sender(ctx)))
                .then(Commands.literal("next").executes(ctx -> next(sender(ctx))))
                .then(admin("create").then(Commands.argument("arena", StringArgumentType.word())
                        .executes(ctx -> create(sender(ctx), arena(ctx)))))
                .then(admin("delete").then(arenaArgument().executes(ctx -> delete(sender(ctx), arena(ctx)))))
                .then(admin("pos1").then(arenaArgument().executes(ctx -> pos(sender(ctx), arena(ctx), 1))))
                .then(admin("pos2").then(arenaArgument().executes(ctx -> pos(sender(ctx), arena(ctx), 2))))
                .then(admin("list").executes(ctx -> list(sender(ctx))))
                .then(admin("info").then(arenaArgument().executes(ctx -> info(sender(ctx), arena(ctx)))))
                .then(admin("start").then(arenaArgument().executes(ctx -> start(sender(ctx), arena(ctx)))))
                .then(admin("stop").executes(ctx -> stop(sender(ctx))))
                .then(admin("reload").executes(ctx -> reload(sender(ctx))))
                .build();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(source -> source.getSender().hasPermission("koth.admin"));
    }

    /** Arena name argument that suggests existing arenas. */
    private RequiredArgumentBuilder<CommandSourceStack, String> arenaArgument() {
        return Commands.argument("arena", StringArgumentType.word()).suggests((ctx, builder) -> {
            String typed = builder.getRemainingLowerCase();
            plugin.arenas().keySet().stream()
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                    .forEach(builder::suggest);
            return builder.buildFuture();
        });
    }

    private static CommandSender sender(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getSender();
    }

    private static String arena(CommandContext<CommandSourceStack> ctx) {
        return StringArgumentType.getString(ctx, "arena");
    }

    private int reply(CommandSender sender, String key, Map<String, ?> placeholders) {
        sender.sendMessage(plugin.messages().get(key, placeholders));
        return Command.SINGLE_SUCCESS;
    }

    private int reply(CommandSender sender, String key) {
        return reply(sender, key, Map.of());
    }

    // --- koth.use ---

    private int status(CommandSender sender) {
        KothEvent event = plugin.event();
        if (event == null) {
            return reply(sender, "status-idle");
        }
        String capper = event.capperName();
        return reply(sender, "status-running", Map.of(
                "arena", event.arena().name(),
                "player", capper.isEmpty() ? plugin.messages().get("status-nobody") : capper,
                "time-left", Messages.time(event.game().captureTimeLeft()),
                "event-time-left", Messages.time(event.game().eventTimeLeft())));
    }

    private int next(CommandSender sender) {
        Instant now = plugin.clock().instant();
        Optional<Schedule.Start> next = plugin.config().schedule().next(now, plugin.config().timezone());
        if (next.isEmpty()) {
            return reply(sender, "next-none");
        }
        return reply(sender, "next", Map.of(
                "arena", next.get().arena(),
                "time", next.get().at().atZone(plugin.config().timezone()).format(START_TIME),
                "in", Messages.time(Duration.between(now, next.get().at()))));
    }

    // --- koth.admin: arenas ---

    private int create(CommandSender sender, String name) {
        if (!plugin.arenasLoaded()) {
            return reply(sender, "arenas-broken");
        }
        if (!Arena.validName(name)) {
            return reply(sender, "arena-invalid-name");
        }
        Arena existing = plugin.arenas().get(name);
        if (existing != null) {
            return reply(sender, "arena-exists", Map.of("arena", existing.name()));
        }
        plugin.arenas().put(name, new Arena(name, null, null, null));
        return saved(sender, "arena-created", Map.of("arena", name));
    }

    private int delete(CommandSender sender, String name) {
        if (!plugin.arenasLoaded()) {
            return reply(sender, "arenas-broken");
        }
        Arena arena = plugin.arenas().get(name);
        if (arena == null) {
            return reply(sender, "arena-unknown", Map.of("arena", name));
        }
        KothEvent event = plugin.event();
        if (event != null && event.arena().name().equalsIgnoreCase(arena.name())) {
            return reply(sender, "arena-in-use", Map.of("arena", arena.name()));
        }
        plugin.arenas().remove(name);
        return saved(sender, "arena-deleted", Map.of("arena", arena.name()));
    }

    private int pos(CommandSender sender, String name, int which) {
        if (!(sender instanceof Player player)) {
            return reply(sender, "players-only");
        }
        if (!plugin.arenasLoaded()) {
            return reply(sender, "arenas-broken");
        }
        Arena arena = plugin.arenas().get(name);
        if (arena == null) {
            return reply(sender, "arena-unknown", Map.of("arena", name));
        }
        Location at = player.getLocation();
        Arena.BlockPos pos = new Arena.BlockPos(at.getBlockX(), at.getBlockY(), at.getBlockZ());
        Arena changed = arena.withPos(which, at.getWorld().getName(), pos);
        plugin.arenas().put(arena.name(), changed);
        boolean otherCleared = (which == 1 ? arena.pos2() : arena.pos1()) != null
                && (which == 1 ? changed.pos2() : changed.pos1()) == null;
        return saved(sender, otherCleared ? "pos-set-other-cleared" : "pos-set", Map.of(
                "pos", "pos" + which, "arena", arena.name(), "world", changed.world(),
                "x", pos.x(), "y", pos.y(), "z", pos.z()));
    }

    /** Saves arenas.yml, then replies with {@code key} or the save error. */
    private int saved(CommandSender sender, String key, Map<String, ?> placeholders) {
        String error = plugin.saveArenas();
        return error == null ? reply(sender, key, placeholders) : reply(sender, "save-failed", Map.of("error", error));
    }

    private int list(CommandSender sender) {
        if (plugin.arenas().isEmpty()) {
            return reply(sender, "arena-list-empty");
        }
        return reply(sender, "arena-list", Map.of("arenas", String.join(", ", plugin.arenas().keySet())));
    }

    private int info(CommandSender sender, String name) {
        Arena arena = plugin.arenas().get(name);
        if (arena == null) {
            return reply(sender, "arena-unknown", Map.of("arena", name));
        }
        Component notSet = plugin.messages().get("not-set");
        return reply(sender, "arena-info", Map.of(
                "arena", arena.name(),
                "world", arena.world() != null ? arena.world() : notSet,
                "pos1", arena.pos1() != null ? arena.pos1().toString() : notSet,
                "pos2", arena.pos2() != null ? arena.pos2().toString() : notSet));
    }

    // --- koth.admin: events ---

    private int start(CommandSender sender, String arena) {
        Component error = plugin.start(arena);
        if (error != null) {
            sender.sendMessage(error);
        }
        return Command.SINGLE_SUCCESS; // on success everybody, the sender included, gets the start broadcast
    }

    private int stop(CommandSender sender) {
        return plugin.stop() ? Command.SINGLE_SUCCESS : reply(sender, "not-running");
    }

    private int reload(CommandSender sender) {
        plugin.stop(); // a running event ends and everybody is told
        String error = plugin.reloadFiles();
        return error == null
                ? reply(sender, "reload-success")
                : reply(sender, "reload-failed", Map.of("error", error));
    }
}
