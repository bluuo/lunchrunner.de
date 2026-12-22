package de.lunchrunner.backend.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bestellfenster: Liefertage + Annahmeschluss, optional manuell überschrieben (auto/open/closed). */
public final class OrderWindow {

    public static final String AUTO = "auto";
    public static final String OPEN = "open";
    public static final String CLOSED = "closed";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private OrderWindow() {}

    public record State(boolean open, String mode, String message, String cutoff, List<String> days) {}

    public static State evaluate(ZonedDateTime now, String mode, Set<DayOfWeek> days, LocalTime cutoff) {
        String cutoffText = cutoff.format(TIME);
        List<String> dayNames = days.stream().sorted().map(OrderWindow::germanName).toList();
        if (CLOSED.equals(mode)) {
            return new State(false, mode, "Bestellannahme ist aktuell geschlossen.", cutoffText, dayNames);
        }
        if (OPEN.equals(mode)) {
            return new State(true, mode, "Bestellannahme ist geöffnet.", cutoffText, dayNames);
        }
        boolean inWindow = days.contains(now.getDayOfWeek()) && now.toLocalTime().isBefore(cutoff);
        if (inWindow) {
            return new State(true, AUTO, "Bestellung möglich bis " + cutoffText + " Uhr.", cutoffText, dayNames);
        }
        return new State(false, AUTO, "Nächste Bestellannahme: " + nextWindow(now, days, cutoff) + ".", cutoffText, dayNames);
    }

    static String nextWindow(ZonedDateTime now, Set<DayOfWeek> days, LocalTime cutoff) {
        if (days.isEmpty()) {
            return "kein Liefertag konfiguriert";
        }
        for (int i = 0; i <= 7; i++) {
            LocalDate date = now.toLocalDate().plusDays(i);
            boolean stillOpen = i > 0 || now.toLocalTime().isBefore(cutoff);
            if (days.contains(date.getDayOfWeek()) && stillOpen) {
                return germanName(date.getDayOfWeek()) + ", " + date.format(DATE) + " bis " + cutoff.format(TIME) + " Uhr";
            }
        }
        return "kein Termin in den nächsten Tagen";
    }

    /** Akzeptiert Kürzel wie TUE, WED oder volle Namen, getrennt durch Komma. */
    public static Set<DayOfWeek> parseDays(String text) {
        Set<DayOfWeek> result = EnumSet.noneOf(DayOfWeek.class);
        if (text == null || text.isBlank()) {
            return result;
        }
        for (String token : text.split(",")) {
            String t = token.trim().toUpperCase(Locale.ROOT);
            if (t.length() < 2) {
                throw new IllegalArgumentException("Ungültiger Wochentag: " + token);
            }
            boolean matched = false;
            for (DayOfWeek d : DayOfWeek.values()) {
                if (d.name().startsWith(t)) {
                    result.add(d);
                    matched = true;
                }
            }
            if (!matched) {
                throw new IllegalArgumentException("Ungültiger Wochentag: " + token);
            }
        }
        return result;
    }

    public static LocalTime parseCutoff(String text) {
        return LocalTime.parse(text.trim(), TIME);
    }

    public static String germanName(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "Montag";
            case TUESDAY -> "Dienstag";
            case WEDNESDAY -> "Mittwoch";
            case THURSDAY -> "Donnerstag";
            case FRIDAY -> "Freitag";
            case SATURDAY -> "Samstag";
            case SUNDAY -> "Sonntag";
        };
    }
}
