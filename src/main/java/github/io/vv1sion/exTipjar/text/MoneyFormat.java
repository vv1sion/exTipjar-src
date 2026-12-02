package github.io.vv1sion.exTipjar.text;

import github.io.vv1sion.exTipjar.ExTipjar;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class MoneyFormat {

    private static final DecimalFormatSymbols ROOT_SYMBOLS = new DecimalFormatSymbols(Locale.ROOT);
    private static final DecimalFormat PLAIN = new DecimalFormat("0.##", ROOT_SYMBOLS);
    private static final DecimalFormat GROUPED = groupedFormat(',', '.');
    private static final DecimalFormat GROUPED_EU = groupedFormat('.', ',');
    private static final DecimalFormat COMPACT_SCALE = new DecimalFormat("0.#", ROOT_SYMBOLS);

    private MoneyFormat() {
    }

    public static synchronized String format(ExTipjar plugin, double amount) {
        String mode = plugin.getConfig().getString("number-format.selected", "GROUPED").toUpperCase(Locale.ROOT);
        return switch (mode) {
            case "PLAIN" -> PLAIN.format(amount);
            case "COMPACT" -> compact(amount);
            case "GROUPED_EU" -> GROUPED_EU.format(amount);
            default -> GROUPED.format(amount);
        };
    }

    private static String compact(double amount) {
        double abs = Math.abs(amount);
        if (abs >= 1_000_000_000) {
            return COMPACT_SCALE.format(amount / 1_000_000_000) + "B";
        }
        if (abs >= 1_000_000) {
            return COMPACT_SCALE.format(amount / 1_000_000) + "M";
        }
        if (abs >= 1_000) {
            return COMPACT_SCALE.format(amount / 1_000) + "K";
        }
        return PLAIN.format(amount);
    }

    private static DecimalFormat groupedFormat(char groupingSeparator, char decimalSeparator) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator(groupingSeparator);
        symbols.setDecimalSeparator(decimalSeparator);
        DecimalFormat format = new DecimalFormat("#,##0.##", symbols);
        format.setGroupingSize(3);
        return format;
    }
}
