package com.partnerfinder.app.utils;

public final class SearchBy {

    public static final String[] LABELS = { "Name", "Email", "Private No" };
    public static final String[] VALUES = { "NAME", "EMAIL", "PRIVATE_NO" };

    private SearchBy() {
    }

    public static String valueOf(int index) {
        if (index < 0 || index >= VALUES.length) {
            return VALUES[0];
        }
        return VALUES[index];
    }

    public static boolean isNumeric(int index) {
        return index >= 0 && index < VALUES.length && "PRIVATE_NO".equals(VALUES[index]);
    }

    /** Human-readable label for a backend value. */
    public static String labelOf(String value) {
        if (value == null) {
            return LABELS[0];
        }
        for (int i = 0; i < VALUES.length; i++) {
            if (VALUES[i].equalsIgnoreCase(value)) {
                return LABELS[i];
            }
        }
        return LABELS[0];
    }
}