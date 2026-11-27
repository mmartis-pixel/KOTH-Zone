package cz.mmartis.koth.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MessagesTest {

    private static Messages messages(String yaml) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return new Messages(config);
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    @Test
    void fillsPrefixAndPlaceholders() throws Exception {
        Messages messages = messages("""
                prefix: "<gold>[KOTH]</gold> "
                won: "<prefix><player> won on <arena>!"
                """);

        assertEquals("[KOTH] Steve won on hill!", plain(messages.get("won", Map.of("player", "Steve", "arena", "hill"))));
    }

    @Test
    void placeholderValuesAreNotParsedAsMiniMessage() throws Exception {
        assertEquals("Hi <red>X", plain(messages("hi: \"Hi <player>\"\n").get("hi", Map.of("player", "<red>X"))));
    }

    @Test
    void missingKeyFallsBackToDefaults() throws Exception {
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString("hi: \"default hi\"\n");
        YamlConfiguration user = new YamlConfiguration();
        user.setDefaults(defaults);

        assertEquals("default hi", plain(new Messages(user).get("hi")));
    }

    @Test
    void unknownKeyShowsTheKey() throws Exception {
        assertEquals("nope", plain(messages("a: b\n").get("nope")));
    }

    @Test
    void formatsCountdowns() {
        assertEquals("0:00", Messages.time(Duration.ZERO));
        assertEquals("0:00", Messages.time(Duration.ofSeconds(-5)));
        assertEquals("0:01", Messages.time(Duration.ofMillis(1)));
        assertEquals("2:59", Messages.time(Duration.ofSeconds(179)));
        assertEquals("1:02:03", Messages.time(Duration.ofSeconds(3723)));
        assertEquals("2d 3:04:05", Messages.time(Duration.ofSeconds(2 * 86_400 + 3 * 3600 + 4 * 60 + 5)));
    }
}
