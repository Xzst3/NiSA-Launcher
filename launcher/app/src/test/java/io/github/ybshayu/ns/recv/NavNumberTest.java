package io.github.ybshayu.ns.recv;

public final class NavNumberTest {
    public static void main(String[] args) {
        for (Object value : new Object[]{68, 68L, 68.0f, 68.8, "68", " 68.5 ", "6.8e1"}) {
            if (NavNumber.integer(value, -1) != 68) throw new AssertionError(value);
        }
        for (Object value : new Object[]{null, "", "bad", " ", "NaN", "Infinity",
                Float.NEGATIVE_INFINITY, Double.NaN, Boolean.TRUE, "2147483648", Long.MIN_VALUE}) {
            if (NavNumber.integer(value, -1) != -1) throw new AssertionError(value);
        }
        if (NavNumber.integer("10001", -1) != 10001 || NavNumber.integer("0", -1) != 0
                || NavNumber.decimal(" 31.125 ") != 31.125 || NavNumber.decimal(117.5f) != 117.5
                || !Double.isNaN(NavNumber.decimal("Infinity"))
                || !Double.isNaN(NavNumber.decimal(null))) throw new AssertionError();
        System.out.println("PASS 24 navigation number checks");
    }
}
