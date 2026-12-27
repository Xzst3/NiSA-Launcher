package io.github.ybshayu.ns.recv;

/** Different versions of the navigation app encode numbers as either numbers or text. */
final class NavNumber {
    private NavNumber() {}

    static double decimal(Object raw) {
        double value;
        if (raw instanceof Number) {
            value = ((Number) raw).doubleValue();
        } else if (raw instanceof String) {
            String text = ((String) raw).trim();
            if (text.length() == 0 || text.length() > 64) return Double.NaN;
            try { value = Double.parseDouble(text); }
            catch (NumberFormatException invalid) { return Double.NaN; }
        } else return Double.NaN;
        return Double.isInfinite(value) ? Double.NaN : value;
    }

    static int integer(Object raw, int fallback) {
        if (raw instanceof Integer) return (Integer) raw;
        double value = decimal(raw);
        return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE ? (int) value : fallback;
    }
}
