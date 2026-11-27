package cz.mmartis.koth.game;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Rules of one capture event, without any server classes. The caller samples who stands in the zone
 * (only alive players in survival/adventure) and passes the set to {@link #update}; time comes from the clock,
 * so a lagging or sped-up server ({@code /tick}) never changes how long a capture takes.
 * <p>
 * Between two samples the zone is assumed to stay as it was at the earlier one.
 */
public final class CaptureGame {

    public enum Event {
        /** {@link #capper()} is a new capper starting from zero. */
        CAPPER_CHANGED,
        /** Two or more players are in the zone now; the capper's time pauses. */
        CONTESTED,
        /** {@link #capper()} held the zone for the whole capture time. Final. */
        WON,
        /** Max duration ran out without a winner. Final. */
        TIMEOUT
    }

    private final Clock clock;
    private final Duration captureTime;
    private final Duration maxDuration;
    private final Instant startedAt;

    private Instant lastUpdate;
    private UUID capper;
    private Duration held = Duration.ZERO;
    private boolean contested;
    private boolean finished;

    public CaptureGame(Clock clock, Duration captureTime, Duration maxDuration) {
        this.clock = clock;
        this.captureTime = captureTime;
        this.maxDuration = maxDuration;
        this.startedAt = clock.instant();
        this.lastUpdate = startedAt;
    }

    /** @param inZone players standing in the zone now (only those who count) */
    public List<Event> update(Set<UUID> inZone) {
        if (finished) {
            return List.of();
        }
        Instant now = clock.instant();
        Duration elapsed = Duration.between(lastUpdate, now);
        lastUpdate = now;
        // the capper was alone at the last sample and is still here: he held the zone the whole time
        if (capper != null && !contested && inZone.contains(capper) && !elapsed.isNegative()) {
            held = held.plus(elapsed);
        }
        // the win is checked first, so it beats a timeout in the same instant
        if (capper != null && held.compareTo(captureTime) >= 0) {
            finished = true;
            return List.of(Event.WON);
        }
        if (Duration.between(startedAt, now).compareTo(maxDuration) >= 0) {
            finished = true;
            return List.of(Event.TIMEOUT);
        }

        List<Event> events = new ArrayList<>(1);
        if (capper != null && !inZone.contains(capper)) {
            playerLeft(capper);
        }
        boolean nowContested = inZone.size() >= 2;
        if (nowContested && !contested) {
            events.add(Event.CONTESTED);
        }
        if (inZone.size() == 1 && capper == null) {
            capper = inZone.iterator().next();
            held = Duration.ZERO;
            events.add(Event.CAPPER_CHANGED);
        }
        contested = nowContested;
        return events;
    }

    /**
     * The player left the zone right now (died, quit). Resets the capper even if the next sample
     * finds him in the zone again, e.g. after an instant respawn inside it.
     */
    public void playerLeft(UUID player) {
        if (player.equals(capper)) {
            capper = null;
            held = Duration.ZERO;
        }
    }

    /** @return the capper (the winner after {@link Event#WON}), or null when nobody captures */
    public UUID capper() {
        return capper;
    }

    public Duration held() {
        return held;
    }

    public boolean contested() {
        return contested;
    }

    public boolean finished() {
        return finished;
    }

    /** @return 0 to 1, the capper's share of the capture time */
    public float progress() {
        return Math.min(1f, (float) held.toMillis() / captureTime.toMillis());
    }

    public Duration captureTimeLeft() {
        return captureTime.minus(held);
    }

    public Duration eventTimeLeft() {
        return Duration.between(clock.instant(), startedAt.plus(maxDuration));
    }

    public Duration captureTime() {
        return captureTime;
    }
}
