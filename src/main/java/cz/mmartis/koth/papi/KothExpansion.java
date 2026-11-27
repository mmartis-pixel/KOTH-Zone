package cz.mmartis.koth.papi;

import cz.mmartis.koth.KothPlugin;
import cz.mmartis.koth.config.Messages;
import cz.mmartis.koth.game.Snapshot;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.Locale;

/**
 * %koth_...% placeholders. PlaceholderAPI may call this from any thread, so it only reads the immutable
 * {@link Snapshot} (and the wins cache), never the live game or other Bukkit API.
 * Registered only when PlaceholderAPI is enabled.
 */
public final class KothExpansion extends PlaceholderExpansion {

    private final KothPlugin plugin;
    private final String version;

    public KothExpansion(KothPlugin plugin) {
        this.plugin = plugin;
        this.version = plugin.getPluginMeta().getVersion();
    }

    @Override
    public @NotNull String getIdentifier() {
        return "koth";
    }

    @Override
    public @NotNull String getAuthor() {
        return "mmartis";
    }

    @Override
    public @NotNull String getVersion() {
        return version;
    }

    /** Internal expansion: must survive /papi reload. */
    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        Snapshot state = plugin.snapshot();
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "active" -> String.valueOf(state.active());
            case "arena" -> state.arena();
            case "capper" -> state.capper();
            case "progress" -> String.valueOf(state.progress());
            case "time_left" -> state.active() ? Messages.time(state.captureTimeLeft()) : "";
            case "next_start" -> state.nextStart() == null ? ""
                    : Messages.time(Duration.between(plugin.clock().instant(), state.nextStart()));
            case "wins" -> player == null ? "" : plugin.wins().placeholder(player);
            default -> null; // PlaceholderAPI leaves an unknown placeholder as it is
        };
    }
}
