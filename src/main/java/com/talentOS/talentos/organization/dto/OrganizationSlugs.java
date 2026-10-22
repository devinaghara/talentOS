package com.talentOS.talentos.organization.dto;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

import com.talentOS.talentos.organization.entity.Organization;

/**
 * Slug rules in one place: the validation pattern used by the request DTO,
 * and generation of a slug from an organization name.
 */
public final class OrganizationSlugs {

    /** Lowercase alphanumerics separated by single hyphens: "acme", "acme-corp-2". */
    public static final String PATTERN = "^[a-z0-9]+(?:-[a-z0-9]+)*$";

    private OrganizationSlugs() {
    }

    /**
     * "Café Ünïcode, Inc." → "cafe-unicode-inc".
     * Returns empty when nothing usable remains (e.g. a name made only of symbols or non-Latin script).
     */
    public static Optional<String> fromName(String name) {
        String slug = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")          // strip accents: é → e
                .toLowerCase(Locale.ROOT)           // ROOT: avoids locale surprises (Turkish 'I')
                .replaceAll("[^a-z0-9]+", "-")      // every run of other chars → one hyphen
                .replaceAll("^-|-$", "");           // no leading/trailing hyphen

        if (slug.length() > Organization.SLUG_MAX_LENGTH) {
            slug = slug.substring(0, Organization.SLUG_MAX_LENGTH).replaceAll("-$", "");
        }
        return slug.length() >= Organization.SLUG_MIN_LENGTH ? Optional.of(slug) : Optional.empty();
    }
}
