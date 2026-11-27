package cz.mmartis.koth.game;

import cz.mmartis.koth.TestClock;
import cz.mmartis.koth.game.CaptureGame.Event;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static cz.mmartis.koth.game.CaptureGame.Event.CAPPER_CHANGED;
import static cz.mmartis.koth.game.CaptureGame.Event.CONTESTED;
import static cz.mmartis.koth.game.CaptureGame.Event.TIMEOUT;
import static cz.mmartis.koth.game.CaptureGame.Event.WON;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaptureGameTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();

    private final TestClock clock = new TestClock();
    /** capture-time 100 s, max-duration 1000 s */
    private final CaptureGame game = new CaptureGame(clock, Duration.ofSeconds(100), Duration.ofSeconds(1000));

    /** Moves the clock by {@code seconds}, then samples the zone. */
    private List<Event> after(long seconds, UUID... inZone) {
        clock.advanceSeconds(seconds);
        return game.update(Set.of(inZone));
    }

    @Test
    void lonePlayerBecomesCapperAndWinsAfterCaptureTime() {
        assertEquals(List.of(CAPPER_CHANGED), after(0, A));
        assertEquals(A, game.capper());
        assertEquals(List.of(), after(99, A));
        assertEquals(Duration.ofSeconds(99), game.held());

        assertEquals(List.of(WON), after(1, A));
        assertEquals(A, game.capper());
        assertTrue(game.finished());
    }

    @Test
    void timeIsMeasuredByTheClockNotByTheNumberOfSamples() {
        after(0, A);
        assertEquals(List.of(WON), after(100, A)); // one late sample (lag, /tick slow) still counts real time
    }

    @Test
    void capperLeavingResetsTimeAndComingBackStartsFromZero() { // edge 1: logs out, dies, teleports, changes world
        after(0, A);
        after(50, A);
        assertEquals(List.of(), after(1));
        assertNull(game.capper());
        assertEquals(Duration.ZERO, game.held());

        assertEquals(List.of(CAPPER_CHANGED), after(1, A));
        assertEquals(Duration.ZERO, game.held());
        assertEquals(List.of(), after(99, A));
        assertFalse(game.finished());
    }

    @Test
    void playerLeftResetsCapperEvenWhenBackInZoneByNextSample() { // edge 1: death with instant respawn in the zone
        after(0, A);
        after(60, A);

        game.playerLeft(A);

        assertEquals(List.of(CAPPER_CHANGED), after(0, A));
        assertEquals(Duration.ZERO, game.held());
    }

    @Test
    void playerLeftOfSomeoneElseChangesNothing() {
        after(0, A);
        after(60, A);

        game.playerLeft(B);

        assertEquals(List.of(), after(10, A));
        assertEquals(Duration.ofSeconds(70), game.held());
    }

    @Test
    void leavingSurvivalOrAdventureCountsAsLeaving() { // edge 8: the sampler drops spectator/creative players
        after(0, A);
        after(40, A);
        after(1); // A switched to creative: no longer in the sampled set
        assertNull(game.capper());
        after(1, A); // back to survival
        assertEquals(Duration.ZERO, game.held());
    }

    @Test
    void secondPlayerPausesCapperAndContestEndsWithCapperKeepingTime() { // edge 2
        after(0, A);
        after(30, A);

        assertEquals(List.of(CONTESTED), after(0, A, B));
        assertTrue(game.contested());
        assertEquals(List.of(), after(50, A, B));
        assertEquals(Duration.ofSeconds(30), game.held()); // paused, not reset

        assertEquals(List.of(), after(1, A)); // B left, A continues
        assertFalse(game.contested());
        assertEquals(A, game.capper());
        assertEquals(Duration.ofSeconds(30), game.held());
        assertEquals(List.of(), after(69, A));
        assertEquals(List.of(WON), after(1, A));
    }

    @Test
    void contestEndingByCapperLeavingGivesTheOtherPlayerAFreshStart() { // edge 2
        after(0, A);
        after(30, A);
        after(0, A, B);

        assertEquals(List.of(CAPPER_CHANGED), after(5, B));
        assertEquals(B, game.capper());
        assertEquals(Duration.ZERO, game.held());
        assertFalse(game.contested());
    }

    @Test
    void contestedFromTheStartHasNoCapperAndNoTimeRuns() { // edge 2: two players enter an empty zone at once
        assertEquals(List.of(CONTESTED), after(0, A, B));
        assertNull(game.capper());
        after(500, A, B);
        assertNull(game.capper());
        assertEquals(Duration.ZERO, game.held());

        assertEquals(List.of(CAPPER_CHANGED), after(1, B)); // A left: B starts from zero
        assertEquals(Duration.ZERO, game.held());
    }

    @Test
    void capperLeavingWhileTwoOthersStayKeepsItContestedWithoutCapper() {
        after(0, A);
        after(10, A);
        after(0, A, B, C);

        assertEquals(List.of(), after(1, B, C)); // still contested, no new announcement
        assertNull(game.capper());
        assertTrue(game.contested());
        assertEquals(List.of(CAPPER_CHANGED), after(1, C));
        assertEquals(C, game.capper());
    }

    @Test
    void contestedIsAnnouncedOnlyWhenItStarts() {
        after(0, A);
        assertEquals(List.of(CONTESTED), after(1, A, B));
        assertEquals(List.of(), after(1, A, B, C));
        assertEquals(List.of(), after(1, A, B));
        after(1, A);
        assertEquals(List.of(CONTESTED), after(1, A, C));
    }

    @Test
    void timeoutEndsWithoutWinner() {
        after(0, A);
        after(1, A, B); // contested for the rest of the event
        assertEquals(List.of(), after(998, A, B));

        assertEquals(List.of(TIMEOUT), after(1, A, B));
        assertTrue(game.finished());
    }

    @Test
    void winBeatsTimeoutInTheSameInstant() { // edge 3
        after(900, A); // A enters exactly 100 s before max-duration
        assertEquals(List.of(WON), after(100, A));
    }

    @Test
    void nothingHappensAfterTheGameFinished() {
        after(0, A);
        after(100, A);
        assertEquals(List.of(), after(5000, B));
        assertEquals(A, game.capper());
    }

    @Test
    void progressAndTimeLeft() {
        after(0, A);
        after(25, A);
        assertEquals(0.25f, game.progress(), 0.0001f);
        assertEquals(Duration.ofSeconds(75), game.captureTimeLeft());
        assertEquals(Duration.ofSeconds(975), game.eventTimeLeft());
    }

    @Test
    void clockGoingBackwardsDoesNotRemoveTime() {
        after(0, A);
        after(30, A);
        clock.advanceSeconds(-10);
        game.update(Set.of(A));
        assertEquals(Duration.ofSeconds(30), game.held());
    }
}
