package com.recallbox.service;

import java.util.Locale;

public final class TagNames {

    private TagNames() { }

    /** Display form: leading '#' removed, whitespace collapsed, at most 80 characters. */
    public static String clean(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replaceFirst("^#+", "").replaceAll("\\s+", " ").trim();
        return t.length() > 80 ? t.substring(0, 80).trim() : t;
    }

    /** Case-insensitive identity used by the unique (user_id, normalized_name) constraint. */
    public static String normalize(String raw) {
        return clean(raw).toLowerCase(Locale.ROOT);
    }
}
