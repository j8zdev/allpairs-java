package allpairs.jexl;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Datumsfunktionen, die in Ausdrücken ohne Präfix aufrufbar sind. */
public final class DateFunctions {
    public LocalDate date(String text) {
        return LocalDate.parse(text);
    }

    public LocalDate date(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    public long days(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }

    public long months(LocalDate from, LocalDate to) {
        return ChronoUnit.MONTHS.between(from, to);
    }

    public long years(LocalDate from, LocalDate to) {
        return ChronoUnit.YEARS.between(from, to);
    }
}
