package portfolioboss.calculation.alerts;

import java.util.Locale;

/**
 * How an alert's message writes a price and a percent — the same in every rule's words. {@code Locale.ROOT}, so that the
 * decimal point is a point on any computer. A helper with a private constructor: there is nothing to hold.
 */
final class AlertNumberTexts {

    private AlertNumberTexts() {
    }

    /** "182.40". */
    protected static String priceText(double price) {
        return String.format(Locale.ROOT, "%.2f", price);
    }

    /** "17.3%". */
    protected static String percentText(double percent) {
        return String.format(Locale.ROOT, "%.1f%%", percent);
    }
}
