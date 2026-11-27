package cz.mmartis.koth.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.util.Map;

/** Texts from messages.yml in MiniMessage format. Every message may use {@code <prefix>}. */
public final class Messages {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final ConfigurationSection yaml;

    /** Missing keys fall back to {@code yaml}'s defaults (the bundled messages.yml). */
    public Messages(ConfigurationSection yaml) {
        this.yaml = yaml;
    }

    public Component get(String key) {
        return get(key, Map.of());
    }

    /**
     * @param placeholders Components are inserted as they are; anything else as plain text,
     *                     so a value (like a player or arena name) can never inject formatting or click events.
     */
    public Component get(String key, Map<String, ?> placeholders) {
        TagResolver.Builder tags = TagResolver.builder()
                .resolver(Placeholder.parsed("prefix", text("prefix", "")));
        placeholders.forEach((name, value) -> tags.resolver(value instanceof ComponentLike component
                ? Placeholder.component(name, component)
                : Placeholder.unparsed(name, String.valueOf(value))));
        return MINI_MESSAGE.deserialize(text(key, key), tags.build());
    }

    private String text(String key, String fallback) {
        String raw = yaml.getString(key); // getString(key, def) would bypass setDefaults()
        return raw != null ? raw : fallback;
    }

    /** Countdown format: 0:05, 2:59, 1:02:03, 2d 3:04:05. Partial seconds round up, negative shows 0:00. */
    public static String time(Duration duration) {
        long total = Math.max(0, (duration.toMillis() + 999) / 1000);
        long days = total / 86_400;
        long hours = total / 3600 % 24;
        long minutes = total / 60 % 60;
        long seconds = total % 60;
        if (days > 0) {
            return "%dd %d:%02d:%02d".formatted(days, hours, minutes, seconds);
        }
        return hours > 0
                ? "%d:%02d:%02d".formatted(hours, minutes, seconds)
                : "%d:%02d".formatted(minutes, seconds);
    }
}
