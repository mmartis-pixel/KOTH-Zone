package cz.mmartis.koth;

import cz.mmartis.koth.arena.Arena;
import cz.mmartis.koth.config.KothConfig;
import cz.mmartis.koth.config.Messages;
import cz.mmartis.koth.game.CaptureGame;
import cz.mmartis.koth.game.Snapshot;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Logger;

/** One running event: samples the zone, feeds {@link CaptureGame}, shows the bossbar and chat messages. */
final class KothEvent {

    /** How often the zone is sampled. Only decides how fast the plugin reacts; time comes from the clock. */
    static final long SAMPLE_TICKS = 10;
    private static final double PARTICLE_RANGE = 48;
    private static final float PARTICLE_SIZE = 1.5f;

    private final KothPlugin plugin;
    private final Arena arena;
    private final KothConfig config;
    private final CaptureGame game;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    private final BukkitTask task;
    private final List<Arena.Point> outline;
    private String capperName = "";

    KothEvent(KothPlugin plugin, Arena arena, KothConfig config, Clock clock) {
        this.plugin = plugin;
        this.arena = arena;
        this.config = config;
        this.game = new CaptureGame(clock, config.captureTime(), config.maxDuration());
        this.outline = arena.outline(0.5);
        plugin.broadcast("event-started", Map.of("arena", arena.name(), "capture-time", Messages.time(config.captureTime())));
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 0, SAMPLE_TICKS);
    }

    Arena arena() {
        return arena;
    }

    CaptureGame game() {
        return game;
    }

    /** @return the capper's name, empty when nobody captures */
    String capperName() {
        return game.capper() == null ? "" : capperName;
    }

    private void tick() {
        Map<UUID, Player> inZone = new HashMap<>();
        World world = plugin.getServer().getWorld(arena.world()); // null if it was unloaded meanwhile
        if (world != null) {
            for (Player player : world.getPlayers()) {
                if (counts(player)) {
                    inZone.put(player.getUniqueId(), player);
                }
            }
        }
        for (CaptureGame.Event event : game.update(inZone.keySet())) {
            Player capper = inZone.get(game.capper()); // always in the zone when he is the capper
            switch (event) {
                case CAPPER_CHANGED -> {
                    capperName = capper.getName();
                    plugin.broadcast("capper-new", Map.of("player", capperName, "arena", arena.name()));
                }
                case CONTESTED -> plugin.broadcast("contested", Map.of("arena", arena.name()));
                case WON -> {
                    win(capper);
                    return;
                }
                case TIMEOUT -> {
                    plugin.finished(this);
                    plugin.broadcast("timeout", Map.of("arena", arena.name()));
                    return;
                }
            }
        }
        updateBossBar();
        showZone(world);
        plugin.publishSnapshot();
    }

    /** Outlines the zone for players near it, in the bossbar's colour. */
    private void showZone(World world) {
        if (!config.zoneParticles() || world == null) {
            return;
        }
        Color color = game.contested() ? Color.RED : game.capper() != null ? Color.LIME : Color.WHITE;
        Particle.DustOptions dust = new Particle.DustOptions(color, PARTICLE_SIZE);
        for (Player player : world.getPlayers()) {
            Location at = player.getLocation();
            if (arena.near(world.getName(), at.getX(), at.getZ(), PARTICLE_RANGE)) {
                for (Arena.Point p : outline) {
                    // force: also drawn past the client's normal particle distance, up to PARTICLE_RANGE
                    player.spawnParticle(Particle.DUST, p.x(), p.y(), p.z(), 1, 0, 0, 0, 0, dust, true);
                }
            }
        }
    }

    /** Alive, in survival or adventure, inside the zone. */
    private boolean counts(Player player) {
        GameMode mode = player.getGameMode();
        Location at = player.getLocation();
        return !player.isDead() && (mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE)
                && arena.contains(at.getWorld().getName(), at.getX(), at.getY(), at.getZ());
    }

    private void win(Player winner) {
        plugin.finished(this);
        plugin.broadcast("won", Map.of("player", winner.getName(), "arena", arena.name()));
        plugin.wins().add(winner);
        runRewards(config.rewards(), winner.getName(),
                command -> plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command),
                plugin.getLogger());
    }

    /** Runs every command; a failing one is logged and the rest still run. Main thread only. */
    static void runRewards(List<String> commands, String player, Predicate<String> dispatch, Logger log) {
        for (String command : commands) {
            String line = command.replace("%player%", player);
            line = line.startsWith("/") ? line.substring(1) : line;
            try {
                if (!dispatch.test(line)) {
                    log.warning("Reward command failed or does not exist: " + line);
                }
            } catch (RuntimeException e) {
                log.warning("Reward command threw an error: " + line + " (" + e + ")");
            }
        }
    }

    private void updateBossBar() {
        if (!config.bossbar()) {
            return;
        }
        Map<String, String> placeholders = Map.of("arena", arena.name(), "player", capperName(),
                "time-left", Messages.time(game.captureTimeLeft()),
                "event-time-left", Messages.time(game.eventTimeLeft()));
        boolean capturing = game.capper() != null;
        String key = game.contested() ? "bossbar-contested" : capturing ? "bossbar-capturing" : "bossbar-empty";
        bar.name(plugin.messages().get(key, placeholders))
                .progress(capturing ? game.progress() : 0f)
                .color(game.contested() ? BossBar.Color.RED : capturing ? BossBar.Color.GREEN : BossBar.Color.WHITE);
        // show/hide are no-ops when nothing changes; this also covers players who joined or changed world
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!config.bossbarWorldOnly() || player.getWorld().getName().equals(arena.world())) {
                player.showBossBar(bar);
            } else {
                player.hideBossBar(bar);
            }
        }
    }

    Snapshot snapshot(Instant nextStart) {
        return new Snapshot(true, arena.name(), capperName(), Math.round(game.progress() * 100),
                game.captureTimeLeft(), nextStart);
    }

    void quit(Player player) {
        player.hideBossBar(bar);
        game.playerLeft(player.getUniqueId());
    }

    void died(Player player) {
        game.playerLeft(player.getUniqueId());
    }

    /** Stops sampling and removes the bossbar. Does not announce anything. */
    void end() {
        task.cancel();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.hideBossBar(bar);
        }
    }
}
