package cz.mmartis.koth;

import cz.mmartis.koth.papi.KothExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KothPluginTest {

    /** Arena "hill": x 100..104, y 64 (zone up to 66), z 100..104; far from spawn. */
    private static final String SHORT_GAME = """
            capture-time: 10
            max-duration: 1
            timezone: UTC
            rewards:
              - "thiscommanddoesnotexist %player%"
              - "/koth create reward_%player%"
            """;

    private ServerMock server;
    private KothPlugin plugin;
    private final TestClock clock = new TestClock();
    private World world;
    private PlayerMock admin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(KothPlugin.class);
        plugin.useClock(clock);
        world = server.addSimpleWorld("world"); // MockBukkit starts with no world
        admin = server.addPlayer("Admin");
        admin.setOp(true);
        admin.setGameMode(GameMode.CREATIVE); // never counts in the zone
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    /** All chat messages the player got since the last call. */
    private static List<String> chat(PlayerMock player) {
        List<String> lines = new ArrayList<>();
        for (Component c = player.nextComponentMessage(); c != null; c = player.nextComponentMessage()) {
            lines.add(plain(c));
        }
        return lines;
    }

    private void writeDataFile(String name, String content) throws IOException {
        Files.writeString(new File(plugin.getDataFolder(), name).toPath(), content);
    }

    private void reloadWith(String config) throws IOException {
        writeDataFile("config.yml", config);
        admin.performCommand("koth reload");
        chat(admin);
    }

    private void createHill() {
        admin.setLocation(new Location(world, 100.5, 64, 100.5));
        admin.performCommand("koth create hill");
        admin.performCommand("koth pos1 hill");
        admin.setLocation(new Location(world, 104.5, 64, 104.5));
        admin.performCommand("koth pos2 hill");
        chat(admin);
    }

    private PlayerMock player(String name) {
        PlayerMock player = server.addPlayer(name);
        player.setGameMode(GameMode.SURVIVAL);
        outside(player);
        return player;
    }

    private void inZone(PlayerMock player) {
        player.setLocation(new Location(world, 102.5, 64, 102.5));
    }

    private void outside(PlayerMock player) {
        player.setLocation(new Location(world, 0.5, 64, 0.5));
    }

    /** Lets the clock run {@code seconds}, then one zone sample happens. */
    private void sampleAfter(long seconds) {
        clock.advanceSeconds(seconds);
        server.getScheduler().performTicks(KothEvent.SAMPLE_TICKS);
    }

    /** Warnings the plugin logs from now on. */
    private List<String> warnings() {
        List<String> warnings = new ArrayList<>();
        plugin.getLogger().addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel() == Level.WARNING) {
                    warnings.add(record.getMessage());
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return warnings;
    }

    @Test
    void adminWithoutKothUseCanStillManageArenas() { // a server may take koth.use from everyone to hide /koth
        PlayerMock mod = server.addPlayer("Mod");
        mod.addAttachment(plugin, "koth.use", false);
        mod.addAttachment(plugin, "koth.admin", true);
        mod.performCommand("koth list");
        assertEquals(List.of("[KOTH] No arenas yet. /koth create NAME"), chat(mod));

        PlayerMock player = server.addPlayer("Player");
        player.addAttachment(plugin, "koth.use", false);
        player.performCommand("koth");
        assertTrue(chat(player).stream().noneMatch(line -> line.contains("KOTH event")));
    }

    @Test
    void scheduleWithAnUnknownArenaWarnsOnReload() throws IOException {
        createHill();
        List<String> warnings = warnings();
        reloadWith(SHORT_GAME + "schedule: [\"DAILY 20:00 hill\", \"DAILY 21:00 hil\"]\n");
        assertEquals(1, warnings.stream().filter(w -> w.contains("'hil'")).count(), warnings.toString());
        assertTrue(warnings.stream().noneMatch(w -> w.contains("'hill'")), warnings.toString());
    }

    @Test
    void enableCreatesDefaultFiles() {
        assertTrue(plugin.isEnabled());
        assertTrue(new File(plugin.getDataFolder(), "config.yml").isFile());
        assertTrue(new File(plugin.getDataFolder(), "messages.yml").isFile());
        assertTrue(plugin.arenasLoaded());
    }

    @Test
    void arenaCommandsCreateSetAndSave() throws IOException {
        createHill();

        admin.performCommand("koth info hill");
        assertEquals(List.of("[KOTH] hill: world " + world.getName() + ", pos1 100 64 100, pos2 104 64 104"), chat(admin));
        admin.performCommand("koth list");
        assertEquals(List.of("[KOTH] Arenas: hill"), chat(admin));
        String saved = Files.readString(new File(plugin.getDataFolder(), "arenas.yml").toPath());
        assertTrue(saved.contains("hill:"), saved);

        admin.performCommand("koth reload"); // read back from arenas.yml
        assertTrue(plugin.arenas().get("HILL").complete());
    }

    @Test
    void badArenaNamesAndDuplicatesAreRefused() {
        admin.performCommand("koth create a.b");
        admin.performCommand("koth create hill");
        admin.performCommand("koth create Hill");

        List<String> replies = chat(admin);
        assertTrue(replies.get(0).contains("letters, digits"), replies.get(0));
        assertTrue(replies.get(2).contains("already exists"), replies.get(2));
        assertEquals(1, plugin.arenas().size());
    }

    @Test
    void playersWithoutAdminCannotManageArenas() {
        PlayerMock player = server.addPlayer();

        player.performCommand("koth create hill");

        assertTrue(plugin.arenas().isEmpty());
    }

    @Test
    void startNeedsBothPoints() { // edge 7
        admin.performCommand("koth create half");
        admin.performCommand("koth pos1 half");
        chat(admin);

        admin.performCommand("koth start half");

        assertEquals(List.of("[KOTH] Arena half needs both pos1 and pos2 first."), chat(admin));
        assertNull(plugin.event());
    }

    @Test
    void startInUnloadedWorldIsRefused() throws IOException { // edge 7
        writeDataFile("arenas.yml", "arenas:\n  far: { world: not_loaded, pos1: [0, 0, 0], pos2: [1, 1, 1] }\n");
        admin.performCommand("koth reload");
        chat(admin);

        admin.performCommand("koth start far");

        assertEquals(List.of("[KOTH] World not_loaded of arena far is not loaded."), chat(admin));
        assertNull(plugin.event());
    }

    @Test
    void settingPointInAnotherWorldClearsTheOther() { // edge 7
        createHill();
        World other = server.addSimpleWorld("other");
        admin.setLocation(new Location(other, 5, 70, 5));

        admin.performCommand("koth pos1 hill");

        assertTrue(chat(admin).getFirst().contains("The other point was in another world"));
        assertFalse(plugin.arenas().get("hill").complete());
    }

    @Test
    void runningArenaCannotBeDeleted() { // edge 7
        createHill();
        admin.performCommand("koth start hill");

        admin.performCommand("koth delete hill");

        assertTrue(chat(admin).getLast().contains("used by the running event"));
        assertNotNull(plugin.arenas().get("hill"));
    }

    @Test
    void loneCapperWinsGetsWinAndRewardsAndBossbarGoes() throws IOException { // edge 10
        reloadWith(SHORT_GAME);
        createHill();
        PlayerMock steve = player("Steve");
        admin.performCommand("koth start hill");
        inZone(steve);

        sampleAfter(0);
        assertEquals("Steve", plugin.snapshot().capper());
        assertEquals(1, steve.getBossBars().size());
        sampleAfter(10);

        assertNull(plugin.event());
        assertTrue(steve.getBossBars().isEmpty());
        assertEquals(1, plugin.wins().get(steve));
        assertNotNull(plugin.arenas().get("reward_Steve")); // second reward ran although the first failed
        List<String> chat = chat(steve);
        assertTrue(chat.contains("[KOTH] Steve is capturing hill!"), chat.toString());
        assertTrue(chat.contains("[KOTH] Steve won KOTH on hill!"), chat.toString());
    }

    @Test
    void creativeSpectatorAndDeadPlayersDoNotCount() throws IOException { // edge 8
        reloadWith(SHORT_GAME);
        createHill();
        PlayerMock steve = player("Steve");
        admin.performCommand("koth start hill");
        inZone(steve);
        sampleAfter(0);

        steve.setGameMode(GameMode.SPECTATOR);
        sampleAfter(5);
        assertEquals("", plugin.snapshot().capper());

        steve.setGameMode(GameMode.SURVIVAL);
        sampleAfter(0);
        assertEquals("Steve", plugin.snapshot().capper());
        steve.setHealth(0); // death resets right away
        sampleAfter(9);
        assertEquals("", plugin.snapshot().capper());
        assertNotNull(plugin.event());
    }

    @Test
    void contestedPausesAndWinnerIsTheOneLeft() throws IOException { // edge 2
        reloadWith(SHORT_GAME);
        createHill();
        PlayerMock steve = player("Steve");
        PlayerMock alex = player("Alex");
        admin.performCommand("koth start hill");
        inZone(steve);
        sampleAfter(0);
        sampleAfter(4);
        inZone(alex);
        sampleAfter(0);
        sampleAfter(30); // contested: nobody gains time

        outside(steve); // capper leaves, Alex starts from zero
        sampleAfter(0);
        assertEquals("Alex", plugin.snapshot().capper());
        sampleAfter(10);

        assertEquals(1, plugin.wins().get(alex));
        assertTrue(chat(alex).contains("[KOTH] hill is contested!"));
    }

    @Test
    void timeoutEndsWithoutWinner() throws IOException {
        reloadWith(SHORT_GAME);
        createHill();
        PlayerMock steve = player("Steve");
        admin.performCommand("koth start hill");
        sampleAfter(0);

        sampleAfter(60);

        assertNull(plugin.event());
        assertEquals(0, plugin.wins().get(steve));
        assertTrue(chat(steve).contains("[KOTH] Time is up, KOTH on hill ended without a winner."));
    }

    @Test
    void joiningPlayerGetsBossbarAndQuittingLeavesNothing() { // edge 11
        createHill();
        admin.performCommand("koth start hill");
        sampleAfter(0);

        PlayerMock late = player("Late");
        sampleAfter(0);
        assertEquals(1, late.getBossBars().size());

        late.disconnect();
        assertTrue(late.getBossBars().isEmpty());
    }

    @Test
    void worldOnlyBossbarIsHiddenInOtherWorlds() throws IOException {
        reloadWith("bossbar: { visible-to: world }\n");
        createHill();
        PlayerMock away = player("Away");
        away.setLocation(new Location(server.addSimpleWorld("other"), 0, 64, 0));
        admin.performCommand("koth start hill");

        sampleAfter(0);

        assertTrue(away.getBossBars().isEmpty());
        assertEquals(1, admin.getBossBars().size());
    }

    @Test
    void stopAndReloadEndTheEventAndTellEveryone() { // edge 4
        createHill();
        admin.performCommand("koth start hill");
        sampleAfter(0);
        admin.performCommand("koth stop");
        assertNull(plugin.event());
        assertTrue(admin.getBossBars().isEmpty());
        assertTrue(chat(admin).contains("[KOTH] The KOTH event on hill was stopped."));

        admin.performCommand("koth start hill");
        sampleAfter(0);
        admin.performCommand("koth reload");

        assertNull(plugin.event());
        assertTrue(admin.getBossBars().isEmpty());
        List<String> chat = chat(admin);
        assertTrue(chat.contains("[KOTH] The KOTH event on hill was stopped."), chat.toString());
        assertTrue(chat.contains("[KOTH] Configuration reloaded."), chat.toString());
    }

    @Test
    void disableRemovesBossbar() { // edge 5: restart during an event
        createHill();
        admin.performCommand("koth start hill");
        sampleAfter(0);

        server.getPluginManager().disablePlugin(plugin);

        assertTrue(admin.getBossBars().isEmpty());
    }

    @Test
    void scheduleStartsFirstEventAndSkipsTheSecond() throws IOException { // edge 6
        reloadWith("""
                timezone: UTC
                announce-before: [1]
                schedule: ["DAILY 12:01 hill", "DAILY 12:01 hill"]
                """); // clock is at 12:00:00 UTC
        createHill();
        plugin.useClock(clock);

        clock.advanceSeconds(1); // 12:00:01 is less than a minute before, the announcement at 12:00:00 is past
        server.getScheduler().performTicks(20);
        assertFalse(chat(admin).stream().anyMatch(line -> line.contains("starts in")));
        admin.performCommand("koth next");
        assertEquals(List.of("[KOTH] Next KOTH: hill at 2026-11-20 12:01 (in 0:59)."), chat(admin));

        clock.advanceSeconds(59);
        server.getScheduler().performTicks(20);

        assertNotNull(plugin.event());
        assertEquals(1, chat(admin).stream().filter(line -> line.contains("has started")).count());
    }

    @Test
    void scheduleAnnouncesBeforeStart() throws IOException {
        reloadWith("""
                timezone: UTC
                announce-before: [5]
                schedule: ["DAILY 12:05 hill"]
                """);
        clock.advanceSeconds(-1);
        plugin.useClock(clock); // 11:59:59

        clock.advanceSeconds(1);
        server.getScheduler().performTicks(20);

        assertTrue(chat(admin).contains("[KOTH] KOTH on hill starts in 5 min!"));
    }

    @Test
    void placeholders() { // edge 9
        createHill();
        KothExpansion expansion = new KothExpansion(plugin);
        assertEquals("false", expansion.onRequest(null, "active"));
        assertEquals("", expansion.onRequest(null, "wins"));
        assertEquals("", expansion.onRequest(null, "next_start"));
        assertNull(expansion.onRequest(null, "nonsense"));

        PlayerMock steve = player("Steve");
        admin.performCommand("koth start hill");
        inZone(steve);
        sampleAfter(0);
        sampleAfter(45);

        assertEquals("true", expansion.onRequest(null, "active"));
        assertEquals("hill", expansion.onRequest(null, "arena"));
        assertEquals("Steve", expansion.onRequest(null, "capper"));
        assertEquals("25", expansion.onRequest(null, "progress"));
        assertEquals("2:15", expansion.onRequest(null, "time_left"));
    }

    @Test
    void winsPlaceholderOffMainThreadLoadsOnNextTick() throws Exception {
        PlayerMock steve = player("Steve");
        KothExpansion expansion = new KothExpansion(plugin);

        String offThread = CompletableFuture.supplyAsync(() -> expansion.onRequest(steve, "wins")).get();
        assertEquals("", offThread);
        server.getScheduler().performOneTick();

        assertEquals("0", CompletableFuture.supplyAsync(() -> expansion.onRequest(steve, "wins")).get());
    }

    @Test
    void rewardsWithEmptyListOrThrowingCommandDoNotBreak() { // edge 10
        List<String> ran = new ArrayList<>();
        KothEvent.runRewards(List.of(), "Steve", ran::add, plugin.getLogger());
        assertTrue(ran.isEmpty());

        KothEvent.runRewards(List.of("boom", "eco give %player% 5"), "Steve", command -> {
            if (command.equals("boom")) {
                throw new IllegalStateException("boom");
            }
            return ran.add(command);
        }, plugin.getLogger());

        assertEquals(List.of("eco give Steve 5"), ran);
    }
}
