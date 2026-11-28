package cz.mmartis.koth;

import cz.mmartis.koth.arena.Arena;
import cz.mmartis.koth.config.KothConfig;
import cz.mmartis.koth.config.Messages;
import cz.mmartis.koth.game.Snapshot;
import cz.mmartis.koth.game.Wins;
import cz.mmartis.koth.papi.KothExpansion;
import cz.mmartis.koth.schedule.Schedule;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentSkipListMap;

public class KothPlugin extends JavaPlugin implements Listener {

    private static final String MESSAGES_FILE = "messages.yml";
    private static final String ARENAS_FILE = "arenas.yml";

    private YamlConfiguration bundledMessages;
    private KothConfig config = KothConfig.DEFAULT;
    private Messages messages;
    /** Concurrent: Paper may build tab suggestions off the main thread while a command changes the arenas. */
    private Map<String, Arena> arenas = new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
    /** False while arenas.yml could not be read: arena changes are refused so the file is not overwritten. */
    private boolean arenasLoaded;
    private Clock clock = Clock.systemUTC();
    private Instant lastScheduleCheck;
    private KothEvent event;
    private volatile Snapshot snapshot = Snapshot.idle(null);
    private Wins wins;
    private KothExpansion expansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), MESSAGES_FILE).exists()) {
            saveResource(MESSAGES_FILE, false);
        }
        bundledMessages = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getResource(MESSAGES_FILE)), StandardCharsets.UTF_8));
        messages = new Messages(bundledMessages);

        String error = reloadFiles();
        if (error != null) {
            getLogger().severe("Could not load " + error + ". Using defaults and no arenas until /koth reload succeeds.");
        }

        wins = new Wins(this);
        getServer().getPluginManager().registerEvents(this, this);
        // Paper way: Brigadier command registered in the lifecycle event, no commands: section in plugin.yml
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, commands ->
                commands.registrar().register(new KothCommand(this).node(), "King of the Hill events"));

        lastScheduleCheck = clock.instant(); // starts missed while the server was off are not made up
        getServer().getScheduler().runTaskTimer(this, this::checkSchedule, 20, 20);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            expansion = new KothExpansion(this);
            expansion.register();
        }
        publishSnapshot();
    }

    @Override
    public void onDisable() {
        // the event is not saved: after a restart nothing runs and no bossbar is left behind
        if (event != null) {
            event.end();
            event = null;
        }
        if (expansion != null) {
            expansion.unregister();
        }
    }

    // --- state for commands, the event and placeholders ---

    KothConfig config() {
        return config;
    }

    Messages messages() {
        return messages;
    }

    Map<String, Arena> arenas() {
        return arenas;
    }

    boolean arenasLoaded() {
        return arenasLoaded;
    }

    KothEvent event() {
        return event;
    }

    public Wins wins() {
        return wins;
    }

    public Clock clock() {
        return clock;
    }

    /** Any thread. */
    public Snapshot snapshot() {
        return snapshot;
    }

    /** Tests only: a clock the test controls. */
    void useClock(Clock testClock) {
        clock = testClock;
        lastScheduleCheck = testClock.instant();
    }

    /** To all players and the console. */
    void broadcast(String key, Map<String, ?> placeholders) {
        Component message = messages.get(key, placeholders);
        // ponytail: loop instead of getServer().sendMessage(), which MockBukkit 4.120.0 does not implement
        for (Player player : getServer().getOnlinePlayers()) {
            player.sendMessage(message);
        }
        getServer().getConsoleSender().sendMessage(message);
    }

    void publishSnapshot() {
        Instant next = config.schedule().next(clock.instant(), config.timezone()).map(Schedule.Start::at).orElse(null);
        snapshot = event == null ? Snapshot.idle(next) : event.snapshot(next);
    }

    // --- event lifecycle ---

    /** @return null when the event started, otherwise the reason for the sender */
    Component start(String arenaName) {
        if (event != null) {
            return messages.get("already-running", Map.of("arena", event.arena().name()));
        }
        Arena arena = arenas.get(arenaName);
        if (arena == null) {
            return messages.get("arena-unknown", Map.of("arena", arenaName));
        }
        if (!arena.complete()) {
            return messages.get("arena-incomplete", Map.of("arena", arena.name()));
        }
        if (getServer().getWorld(arena.world()) == null) {
            return messages.get("world-not-loaded", Map.of("world", arena.world(), "arena", arena.name()));
        }
        event = new KothEvent(this, arena, config, clock);
        publishSnapshot();
        return null;
    }

    /** Stops a running event and announces it. @return false when nothing was running */
    boolean stop() {
        if (event == null) {
            return false;
        }
        String arena = event.arena().name();
        finished(event);
        broadcast("event-stopped", Map.of("arena", arena));
        return true;
    }

    /** Called by the event when it ends (win, timeout) and by {@link #stop()}. */
    void finished(KothEvent ended) {
        ended.end();
        if (event == ended) {
            event = null;
        }
        publishSnapshot();
    }

    private void checkSchedule() {
        Instant now = clock.instant();
        Instant from = lastScheduleCheck;
        lastScheduleCheck = now;
        if (now.isAfter(from)) {
            Schedule schedule = config.schedule();
            for (Duration lead : config.announceBefore()) {
                for (Schedule.Start start : schedule.startsBetween(from.plus(lead), now.plus(lead), config.timezone())) {
                    broadcast("announce", Map.of("arena", start.arena(), "minutes", lead.toMinutes()));
                }
            }
            for (Schedule.Start start : schedule.startsBetween(from, now, config.timezone())) {
                if (event != null) {
                    getLogger().warning("Scheduled KOTH on '" + start.arena() + "' skipped: an event is already running on '"
                            + event.arena().name() + "'");
                    continue;
                }
                Component error = start(start.arena());
                if (error != null) {
                    getLogger().warning("Scheduled KOTH on '" + start.arena() + "' not started: "
                            + PlainTextComponentSerializer.plainText().serialize(error));
                }
            }
        }
        publishSnapshot();
    }

    // --- players ---

    @EventHandler
    public void onQuit(PlayerQuitEvent quit) {
        if (event != null) {
            event.quit(quit.getPlayer());
        }
    }

    /** The zone is sampled every half second; a death resets the capper even if he respawns in the zone sooner. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent death) {
        if (event != null) {
            event.died(death.getPlayer());
        }
    }

    // --- files ---

    /**
     * Loads config.yml, messages.yml and arenas.yml. All or nothing: if any file is broken YAML,
     * everything stays as it was.
     *
     * @return null on success, otherwise a short "file: reason" description
     */
    String reloadFiles() {
        YamlConfiguration configYaml;
        YamlConfiguration messagesYaml;
        YamlConfiguration arenasYaml;
        try {
            configYaml = loadYaml("config.yml");
            messagesYaml = loadYaml(MESSAGES_FILE);
            arenasYaml = new File(getDataFolder(), ARENAS_FILE).exists() ? loadYaml(ARENAS_FILE) : new YamlConfiguration();
        } catch (InvalidConfigurationException e) {
            getLogger().warning(e.getMessage() + System.lineSeparator() + e.getCause().getMessage());
            return e.getMessage();
        }
        messagesYaml.setDefaults(bundledMessages);
        config = KothConfig.parse(configYaml, getLogger()::warning);
        messages = new Messages(messagesYaml);
        arenas = Arena.load(arenasYaml, getLogger()::warning);
        arenasLoaded = true;
        for (Schedule.Entry entry : config.schedule().entries()) { // a typo shows now, not at the start time
            if (!arenas.containsKey(entry.arena())) {
                getLogger().warning("Schedule line for arena '" + entry.arena() + "': there is no such arena (/koth list)");
            }
        }
        publishSnapshot();
        return null;
    }

    /** @return null on success, otherwise the reason */
    String saveArenas() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of("KOTH arenas. Manage them in game with /koth create, pos1, pos2 and delete."));
        Arena.save(yaml, arenas.values());
        try {
            yaml.save(new File(getDataFolder(), ARENAS_FILE));
            return null;
        } catch (IOException e) {
            getLogger().severe("Could not save " + ARENAS_FILE + ": " + e.getMessage());
            return String.valueOf(e.getMessage());
        }
    }

    /** Unlike YamlConfiguration.loadConfiguration, this fails on broken YAML instead of returning an empty config. */
    private YamlConfiguration loadYaml(String name) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(new File(getDataFolder(), name));
        } catch (IOException | InvalidConfigurationException e) {
            String reason = String.valueOf(e.getMessage()).lines().findFirst().orElse("");
            throw new InvalidConfigurationException(name + ": " + reason, e);
        }
        return yaml;
    }
}
