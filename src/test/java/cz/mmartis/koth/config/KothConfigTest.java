package cz.mmartis.koth.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KothConfigTest {

    private final List<String> warnings = new ArrayList<>();

    private KothConfig parse(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return KothConfig.parse(config, warnings::add);
    }

    @Test
    void bundledConfigLoadsWithoutWarnings() {
        YamlConfiguration bundled = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/config.yml")), StandardCharsets.UTF_8));

        KothConfig config = KothConfig.parse(bundled, warnings::add);

        assertEquals(List.of(), warnings);
        assertEquals(Duration.ofSeconds(180), config.captureTime());
        assertEquals(Duration.ofMinutes(15), config.maxDuration());
        assertEquals(ZoneId.of("Europe/Prague"), config.timezone());
        assertEquals(List.of(Duration.ofMinutes(10), Duration.ofMinutes(5), Duration.ofMinutes(1)), config.announceBefore());
        assertTrue(config.bossbar());
        assertFalse(config.bossbarWorldOnly());
        assertTrue(config.zoneParticles());
        assertEquals(1, config.rewards().size());
    }

    @Test
    void invalidTimezoneWarnsAndUsesServerZone() throws Exception { // edge 6
        KothConfig config = parse("timezone: Mars/Olympus\n");

        assertEquals(ZoneId.systemDefault(), config.timezone());
        assertEquals(1, warnings.size());
    }

    @Test
    void wrongNumbersFallBackToDefaults() throws Exception {
        KothConfig config = parse("""
                capture-time: abc
                max-duration: -5
                announce-before: [10, x, 0, 3]
                bossbar: { visible-to: everyone }
                """);

        assertEquals(Duration.ofSeconds(180), config.captureTime());
        assertEquals(Duration.ofMinutes(15), config.maxDuration());
        assertEquals(List.of(Duration.ofMinutes(10), Duration.ofMinutes(3)), config.announceBefore());
        assertFalse(config.bossbarWorldOnly());
        assertEquals(5, warnings.size());
    }

    @Test
    void emptyFileUsesDefaults() throws Exception {
        KothConfig config = parse("");

        assertEquals(KothConfig.DEFAULT.captureTime(), config.captureTime());
        assertEquals(KothConfig.DEFAULT.announceBefore(), config.announceBefore());
        assertTrue(config.rewards().isEmpty());
        assertTrue(config.schedule().entries().isEmpty());
        assertTrue(config.zoneParticles());
        assertEquals(List.of(), warnings);
    }

    @Test
    void captureTimeLongerThanTheEventWarns() throws Exception { // nobody could ever win
        KothConfig config = parse("capture-time: 1200\nmax-duration: 15\n");
        assertEquals(Duration.ofSeconds(1200), config.captureTime()); // kept: the admin may raise max-duration next
        assertEquals(1, warnings.size(), warnings.toString());
        warnings.clear();
        parse("capture-time: 900\nmax-duration: 15\n");
        assertEquals(List.of(), warnings);
    }

    @Test
    void zoneParticlesCanBeTurnedOff() throws Exception {
        assertFalse(parse("zone-particles: false\n").zoneParticles());
    }
}
