package cz.mmartis.koth.arena;

import cz.mmartis.koth.arena.Arena.BlockPos;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaTest {

    /** Corners given in "wrong" order on purpose: x 10..12, y 64..65, z -5..-3; zone reaches y 67. */
    private static final Arena ARENA = new Arena("hill", "world", new BlockPos(12, 64, -3), new BlockPos(10, 65, -5));

    @Test
    void outlineRunsAroundTheZoneFloorEvenly() {
        List<Arena.Point> outline = ARENA.outline(0.5);

        assertEquals(24, outline.size()); // block edges x 10..13, z -5..-2: 4 sides of 3 blocks, every half block
        assertEquals(24, outline.stream().distinct().count());
        for (Arena.Point p : outline) {
            assertEquals(64.1, p.y(), 1e-9); // just above the floor of the lowest corner block
            boolean onSide = p.x() == 10 || p.x() == 13 || p.z() == -5 || p.z() == -2;
            boolean inRange = p.x() >= 10 && p.x() <= 13 && p.z() >= -5 && p.z() <= -2;
            assertTrue(onSide && inRange, p.toString());
        }
        for (double[] corner : new double[][] {{10, -5}, {13, -5}, {13, -2}, {10, -2}}) {
            assertTrue(outline.contains(new Arena.Point(corner[0], 64.1, corner[1])));
        }
        assertEquals(List.of(), new Arena("a", null, null, null).outline(0.5));
    }

    @Test
    void nearMeansWithinRangeOfTheZoneInTheSameWorld() {
        assertTrue(ARENA.near("world", 11, -4, 48)); // inside
        assertTrue(ARENA.near("world", 13 + 48, -4, 48)); // 48 blocks from the east side
        assertFalse(ARENA.near("world", 13 + 48.5, -4, 48));
        assertFalse(ARENA.near("world", 13 + 40, -2 + 40, 48)); // diagonal: about 56.6
        assertFalse(ARENA.near("nether", 11, -4, 48));
    }

    @Test
    void containsBothCornerBlocksWhole() {
        assertTrue(ARENA.contains("world", 10, 64, -5));
        assertTrue(ARENA.contains("world", 12, 65, -3));
        assertTrue(ARENA.contains("world", 12.99, 64.0, -2.01)); // far edge of the corner block
        assertTrue(ARENA.contains("world", 10.0, 64.0, -5.0));
    }

    @Test
    void edgesOutsideAreNotInside() {
        assertFalse(ARENA.contains("world", 9.99, 64, -4));
        assertFalse(ARENA.contains("world", 13.0, 64, -4));
        assertFalse(ARENA.contains("world", 11, 63.99, -4));
        assertFalse(ARENA.contains("world", 11, 64, -5.01));
        assertFalse(ARENA.contains("world", 11, 64, -2.0));
    }

    @Test
    void zoneReachesTwoBlocksAboveTheTopCorner() {
        assertTrue(ARENA.contains("world", 11, 67.99, -4));
        assertFalse(ARENA.contains("world", 11, 68.0, -4));
    }

    @Test
    void jumpingInOneBlockHighZoneStaysInside() { // edge 12
        Arena flat = new Arena("flat", "world", new BlockPos(0, 70, 0), new BlockPos(4, 70, 4));
        assertTrue(flat.contains("world", 2.5, 70.0, 2.5)); // standing
        assertTrue(flat.contains("world", 2.5, 71.25, 2.5)); // top of a normal jump
    }

    @Test
    void otherWorldOrIncompleteArenaContainsNothing() {
        assertFalse(ARENA.contains("world_nether", 11, 64, -4));
        assertFalse(new Arena("half", "world", new BlockPos(0, 0, 0), null).contains("world", 0, 0, 0));
    }

    @Test
    void settingPointInAnotherWorldClearsTheOtherOne() { // edge 7: points in different worlds
        Arena moved = ARENA.withPos(1, "world_nether", new BlockPos(1, 2, 3));

        assertEquals("world_nether", moved.world());
        assertEquals(new BlockPos(1, 2, 3), moved.pos1());
        assertNull(moved.pos2());
        assertFalse(moved.complete());
    }

    @Test
    void settingPointInSameWorldKeepsTheOtherOne() {
        Arena changed = ARENA.withPos(2, "world", new BlockPos(1, 2, 3));

        assertEquals(ARENA.pos1(), changed.pos1());
        assertEquals(new BlockPos(1, 2, 3), changed.pos2());
        assertTrue(changed.complete());
    }

    @Test
    void savesAndLoadsAllArenas() throws Exception {
        Arena half = new Arena("Half", "world", null, new BlockPos(5, 6, 7));
        Arena empty = new Arena("empty", null, null, null);
        YamlConfiguration saved = new YamlConfiguration();
        Arena.save(saved, List.of(ARENA, half, empty));

        YamlConfiguration reread = new YamlConfiguration();
        reread.loadFromString(saved.saveToString());
        List<String> warnings = new ArrayList<>();
        Map<String, Arena> loaded = Arena.load(reread, warnings::add);

        assertEquals(List.of(), warnings);
        assertEquals(ARENA, loaded.get("hill"));
        assertEquals(half, loaded.get("half")); // lookup ignores case
        assertEquals(empty, loaded.get("EMPTY"));
    }

    @Test
    void brokenPointIsDroppedWithWarning() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                arenas:
                  a: { world: world, pos1: [1, 2], pos2: [1, 2, 3] }
                """);
        List<String> warnings = new ArrayList<>();

        Arena a = Arena.load(yaml, warnings::add).get("a");

        assertNull(a.pos1());
        assertEquals(new BlockPos(1, 2, 3), a.pos2());
        assertEquals(1, warnings.size());
    }

    @Test
    void validNames() {
        assertTrue(Arena.validName("arena_1-B"));
        assertFalse(Arena.validName("a.b")); // a dot would nest the YAML key
        assertFalse(Arena.validName("x".repeat(33)));
    }
}
