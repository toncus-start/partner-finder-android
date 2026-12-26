package com.partnerfinder.app.utils;

import android.content.Context;

import com.partnerfinder.app.R;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small, dependency-free formatting helpers shared by the adapters and
 * activities: relative timestamps, age labels and interest-tag handling.
 *
 * Dates are parsed with {@link SimpleDateFormat} (not java.time) so the app
 * keeps working on API 24–25, where java.time is unavailable.
 */
public final class FormatUtils {

    private FormatUtils() {
    }

    /** Backend LocalDateTime shape: "2024-12-31T23:59:59" (millis optional). */
    private static final String[] ISO_PATTERNS = {
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
    };

    /** "32 yrs" for a present age, "" when unknown. */
    public static String ageLabel(Integer age) {
        return age == null ? "" : age + " yrs";
    }

    /** Splits the backend's comma-separated interests into clean tags. */
    public static List<String> splitInterests(String interests) {
        List<String> out = new ArrayList<>();
        if (interests == null || interests.trim().isEmpty()) {
            return out;
        }
        for (String raw : interests.split(",")) {
            String tag = raw.trim();
            if (!tag.isEmpty()) {
                out.add(tag);
            }
        }
        return out;
    }

    /**
     * Previous display names of a partner, derived from the backend's
     * {@code search_names} index (which contains the current name plus every
     * alias). The current name is filtered out, so the result is only the
     * aliases worth showing ("also known as").
     */
    public static List<String> aliasesOf(String searchNames, String currentName) {
        List<String> aliases = new ArrayList<>();
        if (searchNames == null || searchNames.trim().isEmpty()) {
            return aliases;
        }
        String current = currentName == null ? "" : currentName.trim();
        for (String tag : splitInterests(searchNames)) {
            if (!tag.equalsIgnoreCase(current) && !containsIgnoreCase(aliases, tag)) {
                aliases.add(tag);
            }
        }
        return aliases;
    }

    /** Case-insensitive "does {@code value} contain {@code query}". */
    public static boolean matchesQuery(String value, String query) {
        if (value == null || query == null) {
            return false;
        }
        String q = query.trim();
        return !q.isEmpty() && value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
    }

    /** First alias that matches the query, or null when none does. */
    public static String firstMatchingAlias(List<String> aliases, String query) {
        if (aliases == null) {
            return null;
        }
        for (String alias : aliases) {
            if (matchesQuery(alias, query)) {
                return alias;
            }
        }
        return null;
    }

    /**
     * Google avatars carry the requested size in the URL ({"=s96-c"}).
     * Asking for a slightly larger square keeps the 48dp circle crisp on
     * high-density screens instead of upscaling a 96px thumbnail.
     */
    private static final int AVATAR_REQUEST_PX = 256;

    private static final Pattern GOOGLE_AVATAR_SIZE =
            Pattern.compile("=s(\\d+)(-c)?$");

    /**
     * Normalizes the backend's {@code photoUrl} ({@code partners.photo_url},
     * filled by the nightly OpenTalk sync) into something an ImageView can
     * load, or null when there is nothing usable.
     *
     * <p>Handles protocol-relative URLs ({@code //host/path}) that some CDNs
     * return, rejects non-http(s) schemes, and bumps Google avatar URLs to a
     * 256px square so the circle is sharp. Anything else is returned as-is.
     */
    public static String photoUrlOf(String rawUrl) {
        if (rawUrl == null) {
            return null;
        }
        String url = rawUrl.trim();
        if (url.isEmpty()) {
            return null;
        }
        if (url.startsWith("//")) {
            url = "https:" + url;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return null;
        }
        Matcher m = GOOGLE_AVATAR_SIZE.matcher(url);
        if (m.find()) {
            try {
                int size = Integer.parseInt(m.group(1));
                if (size < AVATAR_REQUEST_PX) {
                    url = url.substring(0, m.start())
                            + "=s" + AVATAR_REQUEST_PX
                            + (m.group(2) == null ? "" : m.group(2));
                }
            } catch (NumberFormatException ignored) {
                // Absurdly long size parameter: keep the URL untouched.
            }
        }
        return url;
    }

    /**
     * Single-letter avatar placeholder: the first letter of the name, upper
     * case. Returns "" when there is no usable name (caller then shows the
     * generic person icon), so the circle is never blank.
     */
    public static String initialsOf(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        int first = trimmed.codePointAt(0);
        if (!Character.isLetter(first)) {
            return "";
        }
        return new String(Character.toChars(first)).toUpperCase(Locale.ROOT);
    }

    private static boolean containsIgnoreCase(List<String> values, String value) {
        for (String existing : values) {
            if (existing.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    /** Joins selected interest tags into the backend's comma-separated form. */
    public static String joinInterests(Collection<String> interests) {
        if (interests == null || interests.isEmpty()) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (String tag : interests) {
            if (tag == null || tag.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(tag.trim());
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** "2024-12-31T23:59:59" -> "31 Dec 2024"; null/blank -> null. */
    public static String formatDate(String iso) {
        Date date = parseIso(iso);
        if (date == null) {
            return null;
        }
        return new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(date);
    }

    /**
     * "just now" / "5 min ago" / "3 hr ago" / "2 days ago" / "12 Jan 2026".
     * Returns "" when the timestamp is missing or unparseable.
     */
    public static String relativeTime(Context context, String iso) {
        Date date = parseIso(iso);
        if (date == null) {
            return "";
        }
        long diffMs = System.currentTimeMillis() - date.getTime();
        if (diffMs < 0) {
            diffMs = 0;
        }
        long minutes = diffMs / 60_000L;
        if (minutes < 1) {
            return text(context, R.string.time_just_now, "just now");
        }
        if (minutes < 60) {
            return text(context, R.string.time_minutes, "%1$d min ago", minutes);
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return text(context, R.string.time_hours, "%1$d hr ago", hours);
        }
        long days = hours / 24;
        if (days < 7) {
            return text(context, R.string.time_days, "%1$d days ago", days);
        }
        return new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(date);
    }

    private static String text(Context context, int resId, String fallback, Object... args) {
        if (context == null) {
            return String.format(Locale.getDefault(), fallback, args);
        }
        return context.getString(resId, args);
    }

    private static Date parseIso(String iso) {
        if (iso == null || iso.trim().isEmpty()) {
            return null;
        }
        String value = iso.trim();
        for (String pattern : ISO_PATTERNS) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
                format.setLenient(false);
                return format.parse(value);
            } catch (ParseException ignored) {
                // try the next pattern
            }
        }
        return null;
    }
}
