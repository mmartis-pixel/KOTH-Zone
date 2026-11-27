package cz.mmartis.koth.game;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Number of KOTH wins, stored in the player's persistent data container (saved with the player file).
 * Reading an offline player's container is blocking disk IO and Bukkit API, so reads are cached and done
 * on the main thread only.
 */
public final class Wins {

    private final Plugin plugin;
    private final NamespacedKey key;
    private final Map<UUID, Integer> cache = new ConcurrentHashMap<>();

    public Wins(Plugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "wins");
    }

    /** Main thread only. @return the new number of wins */
    public int add(Player player) {
        int wins = player.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0) + 1;
        player.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, wins);
        cache.put(player.getUniqueId(), wins);
        return wins;
    }

    /** Main thread only. */
    public int get(OfflinePlayer player) {
        Integer cached = cache.get(player.getUniqueId());
        return cached != null ? cached : load(player);
    }

    /**
     * For {@code %koth_wins%}, from any thread. Off the main thread an uncached player gets an empty text
     * and is loaded on the next tick, so the next refresh of the placeholder shows the number.
     */
    public String placeholder(OfflinePlayer player) {
        Integer cached = cache.get(player.getUniqueId());
        if (cached != null) {
            return cached.toString();
        }
        if (Bukkit.isPrimaryThread()) {
            return String.valueOf(load(player));
        }
        // ponytail: one task per request until loaded (at most a tick of duplicates), dedupe if it ever shows up in timings
        plugin.getServer().getScheduler().runTask(plugin, () -> load(player));
        return "";
    }

    private int load(OfflinePlayer player) {
        Player online = player.getPlayer();
        int wins = (online != null ? online.getPersistentDataContainer() : player.getPersistentDataContainer())
                .getOrDefault(key, PersistentDataType.INTEGER, 0);
        cache.put(player.getUniqueId(), wins);
        return wins;
    }
}
