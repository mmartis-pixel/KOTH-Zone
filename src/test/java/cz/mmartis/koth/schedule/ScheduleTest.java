package cz.mmartis.koth.schedule;

import cz.mmartis.koth.schedule.Schedule.Entry;
import cz.mmartis.koth.schedule.Schedule.Start;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleTest {

    private static final ZoneId PRAGUE = ZoneId.of("Europe/Prague");

    private final List<String> warnings = new ArrayList<>();

    private Schedule parse(String... lines) {
        return Schedule.parse(List.of(lines), warnings::add);
    }

    @Test
    void parsesDayAndDailyLines() {
        Schedule schedule = parse("SAT 18:00 arena1", "DAILY 20:00 arena2", "mon 8:05 Hill");

        assertEquals(List.of(
                new Entry(DayOfWeek.SATURDAY, LocalTime.of(18, 0), "arena1"),
                new Entry(null, LocalTime.of(20, 0), "arena2"),
                new Entry(DayOfWeek.MONDAY, LocalTime.of(8, 5), "Hill")), schedule.entries());
        assertEquals(List.of(), warnings);
    }

    @Test
    void badLinesAreSkippedWithAWarning() { // edge 6
        Schedule schedule = parse(
                "SATURDAY 18:00 a", "XYZ 18:00 a", "SAT 25:00 a", "SAT 18 a", "SAT 18:00", "SAT 18:00 a b", "",
                "SUN 12:00 ok");

        assertEquals(1, schedule.entries().size());
        assertEquals(7, warnings.size());
        assertTrue(warnings.get(1).contains("XYZ 18:00 a"), warnings.get(1));
    }

    @Test
    void nextPicksTheEarliestStartStrictlyAfter() {
        Schedule schedule = parse("SAT 18:00 weekly", "DAILY 20:00 daily");
        // Friday 2026-11-20 21:00 Prague (CET, +1)
        Instant fridayEvening = Instant.parse("2026-11-20T20:00:00Z");

        assertEquals(new Start(Instant.parse("2026-11-21T17:00:00Z"), "weekly"),
                schedule.next(fridayEvening, PRAGUE).orElseThrow());
        // exactly at the start: that start is not "next" any more
        assertEquals(new Start(Instant.parse("2026-11-21T19:00:00Z"), "daily"),
                schedule.next(Instant.parse("2026-11-21T17:00:00Z"), PRAGUE).orElseThrow());
    }

    @Test
    void weeklyStartJustPassedComesBackInSevenDays() {
        Schedule schedule = parse("SAT 18:00 weekly");
        Instant saturdayAfterStart = Instant.parse("2026-11-21T17:00:01Z");

        assertEquals(Instant.parse("2026-11-28T17:00:00Z"), schedule.next(saturdayAfterStart, PRAGUE).orElseThrow().at());
    }

    @Test
    void emptyScheduleHasNoNextStart() {
        assertTrue(parse().next(Instant.now(), PRAGUE).isEmpty());
    }

    @Test
    void startsBetweenReturnsBothStartsAtTheSameTime() { // edge 6: the plugin runs the first, skips the second
        Schedule schedule = parse("DAILY 20:00 first", "DAILY 20:00 second");
        Instant at = Instant.parse("2026-11-20T19:00:00Z");

        assertEquals(List.of(new Start(at, "first"), new Start(at, "second")),
                schedule.startsBetween(at.minusSeconds(1), at, PRAGUE));
        assertEquals(List.of(), schedule.startsBetween(at, at.plusSeconds(1), PRAGUE));
    }

    @Test
    void startInNonExistentHourMovesForward() { // edge 6: spring forward, 02:00 -> 03:00 on 2027-03-28
        Schedule schedule = parse("DAILY 02:30 a");

        assertEquals(List.of(Instant.parse("2027-03-28T01:30:00Z")), // 03:30 CEST
                startsEverySecond(schedule, Instant.parse("2027-03-27T22:00:00Z"), Duration.ofHours(6)));
    }

    @Test
    void startInRepeatedHourRunsOnlyOnce() { // edge 6: fall back, 02:00-03:00 happens twice on 2026-10-25
        Schedule schedule = parse("DAILY 02:30 a");

        assertEquals(List.of(Instant.parse("2026-10-25T00:30:00Z")), // first 02:30 (CEST)
                startsEverySecond(schedule, Instant.parse("2026-10-24T22:00:00Z"), Duration.ofHours(6)));
    }

    @Test
    void announcementWindowIsTheStartWindowShiftedByTheLeadTime() {
        Schedule schedule = parse("DAILY 20:00 a");
        Instant start = Instant.parse("2026-11-20T19:00:00Z");
        Duration lead = Duration.ofMinutes(5);
        Instant now = start.minus(lead);

        assertEquals(List.of(new Start(start, "a")),
                schedule.startsBetween(now.minusSeconds(1).plus(lead), now.plus(lead), PRAGUE));
    }

    /** Like the plugin's once-a-second check: every start found in (t, t+1s], for the whole period. */
    private static List<Instant> startsEverySecond(Schedule schedule, Instant from, Duration period) {
        List<Instant> found = new ArrayList<>();
        for (Instant t = from; t.isBefore(from.plus(period)); t = t.plusSeconds(1)) {
            schedule.startsBetween(t, t.plusSeconds(1), PRAGUE).forEach(start -> found.add(start.at()));
        }
        return found;
    }
}
