package com.talentOS.talentos.common.text;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One rule for skill names, used by jobs and candidates alike (so "Spring  Boot" on a job matches "spring boot"
 * on a candidate). Skill Intelligence (M10) will replace free text with a taxonomy; until then this is the contract.
 */
public final class SkillNames {

    public static final int MAX_LENGTH = 60;

    private SkillNames() {
    }

    /**
     * Keeps the author's spelling and casing ("Spring Boot"), only trimming and collapsing whitespace.
     * Blank entries are dropped; duplicates are detected case-insensitively and the first spelling wins.
     */
    public static List<String> normalize(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        Map<String, String> byKey = new LinkedHashMap<>(); // keeps insertion order
        for (String name : raw) {
            if (name != null && !name.isBlank()) {
                String cleaned = clean(name);
                byKey.putIfAbsent(key(cleaned), cleaned);
            }
        }
        return List.copyOf(byKey.values());
    }

    /** The comparison key. Locale.ROOT: lower-casing must not depend on the server's language (Turkish dotless i). */
    public static String key(String name) {
        return clean(name).toLowerCase(Locale.ROOT);
    }

    private static String clean(String name) {
        return name.strip().replaceAll("\\s+", " ");
    }
}
