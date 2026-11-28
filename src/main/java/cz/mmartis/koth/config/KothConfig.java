package cz.mmartis.koth.config;

import cz.mmartis.koth.schedule.Schedule;
import org.bukkit.configuration.ConfigurationSection;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Immutable snapshot of config.yml. Reload builds a new one and swaps it. */
public record KothConfig(Duration captureTime, Duration maxDuration, ZoneId timezone, Schedule schedule,
                         List<Duration> announceBefore, boolean bossbar, boolean bossbarWorldOnly,
                         boolean zoneParticles, List<String> rewards) {

    private static final int DEFAULT_CAPTURE_SECONDS = 180;
    private static final int DEFAULT_MAX_MINUTES = 15;

    public static final KothConfig DEFAULT = new KothConfig(Duration.ofSeconds(DEFAULT_CAPTURE_SECONDS),
            Duration.ofMinutes(DEFAULT_MAX_MINUTES), ZoneId.systemDefault(), Schedule.EMPTY,
            List.of(Duration.ofMinutes(10), Duration.ofMinutes(5), Duration.ofMinutes(1)), true, false, true, List.of());

    public KothConfig {
        announceBefore = List.copyOf(announceBefore);
        rewards = List.copyOf(rewards);
    }

    /** A wrong value falls back to its default and is reported through {@code warn}. */
    public static KothConfig parse(ConfigurationSection root, Consumer<String> warn) {
        Duration captureTime = Duration.ofSeconds(positive(root, "capture-time", DEFAULT_CAPTURE_SECONDS, warn));
        Duration maxDuration = Duration.ofMinutes(positive(root, "max-duration", DEFAULT_MAX_MINUTES, warn));

        ZoneId timezone = ZoneId.systemDefault();
        String zoneName = root.getString("timezone", "");
        if (!zoneName.isBlank()) {
            try {
                timezone = ZoneId.of(zoneName.trim());
            } catch (DateTimeException e) {
                warn.accept("config.yml: unknown timezone '" + zoneName + "', using the server's time zone " + timezone);
            }
        }

        List<Duration> announceBefore = new ArrayList<>(root.isSet("announce-before") ? List.of() : DEFAULT.announceBefore);
        for (Object minutes : root.getList("announce-before", List.of())) {
            if (minutes instanceof Integer m && m > 0) {
                announceBefore.add(Duration.ofMinutes(m));
            } else {
                warn.accept("config.yml: announce-before value '" + minutes + "' is not a positive whole number, skipped");
            }
        }

        if (captureTime.compareTo(maxDuration) > 0) {
            warn.accept("config.yml: capture-time (" + captureTime.toSeconds() + " s) is longer than max-duration ("
                    + maxDuration.toMinutes() + " min): nobody can win before the event ends");
        }

        String visibleTo = root.getString("bossbar.visible-to", "all").toLowerCase(Locale.ROOT);
        if (!visibleTo.equals("all") && !visibleTo.equals("world")) {
            warn.accept("config.yml: bossbar.visible-to must be 'all' or 'world', using 'all'");
        }

        return new KothConfig(captureTime, maxDuration, timezone,
                Schedule.parse(root.getStringList("schedule"), warn),
                announceBefore,
                root.getBoolean("bossbar.enabled", true),
                visibleTo.equals("world"),
                root.getBoolean("zone-particles", true),
                root.getStringList("rewards"));
    }

    private static int positive(ConfigurationSection root, String key, int def, Consumer<String> warn) {
        Object raw = root.get(key);
        if (raw == null) {
            return def;
        }
        if (raw instanceof Integer value && value > 0) {
            return value;
        }
        warn.accept("config.yml: " + key + " must be a positive whole number, not '" + raw + "', using " + def);
        return def;
    }
}
