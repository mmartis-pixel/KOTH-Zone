package cz.mmartis.koth.schedule;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/** Weekly and daily start times from config.yml ("SAT 18:00 arena1", "DAILY 20:00 arena2"). No server classes. */
public record Schedule(List<Entry> entries) {

    public static final Schedule EMPTY = new Schedule(List.of());

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    public Schedule {
        entries = List.copyOf(entries);
    }

    /** @param day null = every day */
    public record Entry(DayOfWeek day, LocalTime time, String arena) {

        /**
         * First start strictly after {@code after}. Local times are resolved by {@link ZonedDateTime#of}:
         * a time in the spring-forward gap moves forward by the gap, a time in the fall-back overlap
         * uses the earlier offset only, so it runs once.
         */
        Instant nextAfter(Instant after, ZoneId zone) {
            LocalDate today = after.atZone(zone).toLocalDate();
            for (int i = 0; i <= 7; i++) {
                LocalDate date = today.plusDays(i);
                if (day != null && date.getDayOfWeek() != day) {
                    continue;
                }
                Instant start = ZonedDateTime.of(date, time, zone).toInstant();
                if (start.isAfter(after)) {
                    return start;
                }
            }
            throw new IllegalStateException("no start within 8 days"); // unreachable: every day or weekday fits
        }
    }

    public record Start(Instant at, String arena) {
    }

    /** Invalid lines are skipped and reported through {@code warn}. */
    public static Schedule parse(List<String> lines, Consumer<String> warn) {
        List<Entry> entries = new ArrayList<>();
        for (String line : lines) {
            String where = "Schedule line '" + line + "': ";
            String[] parts = line.trim().split("\\s+");
            if (parts.length != 3) {
                warn.accept(where + "expected '<DAY> <HH:mm> <arena>', skipped");
                continue;
            }
            String dayText = parts[0].toUpperCase(Locale.ROOT);
            DayOfWeek day = null;
            if (!dayText.equals("DAILY")) {
                day = dayOfWeek(dayText);
                if (day == null) {
                    warn.accept(where + "unknown day '" + parts[0] + "' (use MON, TUE, WED, THU, FRI, SAT, SUN or DAILY), skipped");
                    continue;
                }
            }
            LocalTime time;
            try {
                time = LocalTime.parse(parts[1], TIME);
            } catch (DateTimeParseException e) {
                warn.accept(where + "time '" + parts[1] + "' is not HH:mm (00:00-23:59), skipped");
                continue;
            }
            entries.add(new Entry(day, time, parts[2]));
        }
        return new Schedule(entries);
    }

    private static DayOfWeek dayOfWeek(String threeLetters) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (threeLetters.length() == 3 && day.name().startsWith(threeLetters)) {
                return day;
            }
        }
        return null;
    }

    /** The earliest start strictly after {@code after}. */
    public Optional<Start> next(Instant after, ZoneId zone) {
        return entries.stream()
                .map(entry -> new Start(entry.nextAfter(after, zone), entry.arena()))
                .min(Comparator.comparing(Start::at));
    }

    /** Starts in the window (from, to], in config order. */
    public List<Start> startsBetween(Instant from, Instant to, ZoneId zone) {
        List<Start> starts = new ArrayList<>();
        for (Entry entry : entries) {
            Instant at = entry.nextAfter(from, zone);
            if (!at.isAfter(to)) {
                starts.add(new Start(at, entry.arena()));
            }
        }
        return starts;
    }
}
