package com.partnerfinder.app.utils;

/**
 * The four search modes supported by the backend (see SearchMode on the server).
 * The order of LABELS must match the order of VALUES.
 */
public final class SearchModes {

    public static final String[] LABELS = {
            "Contains (default)",
            "Exact match (ignore case)",
            "Exact match (case sensitive)",
            "Starts with"
    };

    public static final String[] VALUES = {
            "PATTERN",
            "EXACT_IGNORE_CASE",
            "EXACT",
            "PREFIX"
    };

    public static final String DEFAULT_VALUE = "PATTERN";

    private SearchModes() {
    }

    /** Returns the backend value for the given index, or DEFAULT_VALUE if the index is out of range. */
    public static String valueOf(int index) {
        if (index < 0 || index >= VALUES.length) {
            return DEFAULT_VALUE;
        }
        return VALUES[index];
    }

    /** Returns the index for the given backend value, or 0 if not found. */
    public static int indexOf(String value) {
        if (value == null) {
            return 0;
        }
        for (int i = 0; i < VALUES.length; i++) {
            if (VALUES[i].equalsIgnoreCase(value)) {
                return i;
            }
        }
        return 0;
    }

    /** Human-readable label for a backend value (used in history rows). */
    public static String labelOf(String value) {
        return LABELS[indexOf(value)];
    }
}