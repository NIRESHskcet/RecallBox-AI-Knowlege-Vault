package com.recallbox.service;

import java.util.Arrays;
import java.util.List;

public final class SummaryText {

    private SummaryText() { }

    /** Splits the stored "- a\n- b\n- c" summary into plain bullet strings. */
    public static List<String> bullets(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.stream(text.split("\\r?\\n")).map(l -> l.replaceFirst("^\\s*[-•*]\\s*", "").trim()).filter(l -> !l.isEmpty()).toList();
    }
}
