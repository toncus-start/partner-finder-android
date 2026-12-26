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
}