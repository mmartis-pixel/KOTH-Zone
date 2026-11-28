package cz.mmartis.koth.arena;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Box between two corner blocks in one world. The zone contains both corner blocks whole and reaches
 * {@value #HEADROOM} blocks above the top corner, so a jumping player does not fall out of it.
 *
 * @param world null until the first point is set
 * @param pos1  null until set
 * @param pos2  null until set
 */
public record Arena(String name, String world, BlockPos pos1, BlockPos pos2) {

    public static final int HEADROOM = 2;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    public record BlockPos(int x, int y, int z) {
        @Override
        public String toString() {
            return x + " " + y + " " + z;
        }
    }

    public record Point(double x, double y, double z) {
    }

    /**
     * Points around the zone's border, just above the floor of its lowest block: the block edges, so the line
     * is exactly where counting starts.
     *
     * @param spacing about how far apart the points are, in blocks
     * @return empty while the arena is not complete
     */
    public List<Point> outline(double spacing) {
        if (!complete()) {
            return List.of();
        }
        double x1 = Math.min(pos1.x, pos2.x);
        double x2 = Math.max(pos1.x, pos2.x) + 1;
        double z1 = Math.min(pos1.z, pos2.z);
        double z2 = Math.max(pos1.z, pos2.z) + 1;
        double y = Math.min(pos1.y, pos2.y) + 0.1;
        double[][] corners = {{x1, z1}, {x2, z1}, {x2, z2}, {x1, z2}};
        List<Point> points = new ArrayList<>();
        for (int side = 0; side < 4; side++) {
            double[] from = corners[side];
            double[] to = corners[(side + 1) % 4];
            int steps = Math.max(1, (int) Math.round((Math.abs(to[0] - from[0]) + Math.abs(to[1] - from[1])) / spacing));
            for (int i = 0; i < steps; i++) { // the end corner is the next side's start
                points.add(new Point(from[0] + (to[0] - from[0]) * i / steps, y, from[1] + (to[1] - from[1]) * i / steps));
            }
        }
        return points;
    }

    /** @return whether x, z in that world is at most {@code range} blocks from the zone, measured flat */
    public boolean near(String worldName, double x, double z, double range) {
        if (!complete() || !world.equals(worldName)) {
            return false;
        }
        double dx = Math.max(0, Math.max(Math.min(pos1.x, pos2.x) - x, x - (Math.max(pos1.x, pos2.x) + 1)));
        double dz = Math.max(0, Math.max(Math.min(pos1.z, pos2.z) - z, z - (Math.max(pos1.z, pos2.z) + 1)));
        return dx * dx + dz * dz <= range * range;
    }

    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    public boolean complete() {
        return world != null && pos1 != null && pos2 != null;
    }

    /** @param x, y, z exact position (a player's feet) */
    public boolean contains(String worldName, double x, double y, double z) {
        if (!complete() || !world.equals(worldName)) {
            return false;
        }
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        return bx >= Math.min(pos1.x, pos2.x) && bx <= Math.max(pos1.x, pos2.x)
                && by >= Math.min(pos1.y, pos2.y) && by <= Math.max(pos1.y, pos2.y) + HEADROOM
                && bz >= Math.min(pos1.z, pos2.z) && bz <= Math.max(pos1.z, pos2.z);
    }

    /**
     * @param which 1 or 2
     * @return a copy with the point set; if it is in another world than before, the other point is removed
     */
    public Arena withPos(int which, String newWorld, BlockPos pos) {
        boolean sameWorld = newWorld.equals(world);
        BlockPos other = sameWorld ? (which == 1 ? pos2 : pos1) : null;
        return which == 1 ? new Arena(name, newWorld, pos, other) : new Arena(name, newWorld, other, pos);
    }

    // --- arenas.yml ---

    /** @return arenas by name, lookup ignores case */
    public static Map<String, Arena> load(ConfigurationSection root, Consumer<String> warn) {
        Map<String, Arena> arenas = new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
        ConfigurationSection section = root.getConfigurationSection("arenas");
        if (section == null) {
            return arenas;
        }
        for (String name : section.getKeys(false)) {
            ConfigurationSection arena = section.getConfigurationSection(name);
            if (arena == null || !validName(name)) {
                warn.accept("arenas.yml: arena '" + name + "' is invalid, skipped");
                continue;
            }
            arenas.put(name, new Arena(name, arena.getString("world"),
                    point(arena, "pos1", warn), point(arena, "pos2", warn)));
        }
        return arenas;
    }

    private static BlockPos point(ConfigurationSection arena, String key, Consumer<String> warn) {
        if (!arena.contains(key)) {
            return null;
        }
        List<Integer> xyz = arena.getIntegerList(key);
        if (xyz.size() != 3) {
            warn.accept("arenas.yml: " + arena.getName() + "." + key + " must be [x, y, z], point removed");
            return null;
        }
        return new BlockPos(xyz.get(0), xyz.get(1), xyz.get(2));
    }

    public static void save(ConfigurationSection root, Collection<Arena> arenas) {
        root.set("arenas", null);
        ConfigurationSection section = root.createSection("arenas");
        for (Arena arena : arenas) {
            ConfigurationSection out = section.createSection(arena.name());
            out.set("world", arena.world());
            if (arena.pos1() != null) {
                out.set("pos1", List.of(arena.pos1().x, arena.pos1().y, arena.pos1().z));
            }
            if (arena.pos2() != null) {
                out.set("pos2", List.of(arena.pos2().x, arena.pos2().y, arena.pos2().z));
            }
        }
    }
}
