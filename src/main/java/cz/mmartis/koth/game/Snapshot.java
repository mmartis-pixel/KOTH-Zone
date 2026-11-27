package cz.mmartis.koth.game;

import java.time.Duration;
import java.time.Instant;

/**
 * Event state for PlaceholderAPI, which may ask from any thread. Built on the main thread and swapped whole.
 *
 * @param capper    empty when nobody captures
 * @param progress  0-100
 * @param nextStart null when nothing is scheduled
 */
public record Snapshot(boolean active, String arena, String capper, int progress, Duration captureTimeLeft,
                       Instant nextStart) {

    public static Snapshot idle(Instant nextStart) {
        return new Snapshot(false, "", "", 0, Duration.ZERO, nextStart);
    }
}
