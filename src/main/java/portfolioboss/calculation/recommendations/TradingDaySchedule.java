package portfolioboss.calculation.recommendations;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Something done once a trading day — the Recommendations lists' download from Finviz, their stocks' daily closes from
 * IB: due again only when the US market has closed since it was last done, since before that there is nothing new.
 * Measured in New York, not in the local calendar: the market closes late in the evening here, and a morning run would
 * otherwise block the one after a whole trading day. The market's holidays are not known, so a holiday counts as a
 * trading day: one extra run, the same as the day before. The old page's scan for hot stocks was the first to follow it
 * (RECOMMENDATIONS_TODO.md, decision 3), as {@code ScanSchedule}.
 *
 * @param lastDoneAt when it was last done; {@code null} before the first time
 * @param now        the moment of the check
 */
public record TradingDaySchedule(Instant lastDoneAt, Instant now) {

    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalTime MARKET_CLOSE = LocalTime.of(16, 0);

    /** Due before the first time, and when the latest market close came after the last time. */
    public boolean isDue() {
        return lastDoneAt == null || lastDoneAt.isBefore(latestMarketClose().toInstant());
    }

    /** The latest weekday 16:00 in New York at or before {@code now}. */
    public ZonedDateTime latestMarketClose() {
        ZonedDateTime nowInNewYork = now.atZone(NEW_YORK);
        LocalDate closeDate = nowInNewYork.toLocalTime().isBefore(MARKET_CLOSE)
                ? nowInNewYork.toLocalDate().minusDays(1)
                : nowInNewYork.toLocalDate();
        while (isWeekend(closeDate)) {
            closeDate = closeDate.minusDays(1);
        }
        return closeDate.atTime(MARKET_CLOSE).atZone(NEW_YORK);
    }

    private boolean isWeekend(LocalDate date) {
        return date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
    }
}
