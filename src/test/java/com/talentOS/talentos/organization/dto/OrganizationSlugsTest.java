package com.talentOS.talentos.organization.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class OrganizationSlugsTest {

    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @CsvSource(delimiter = '|', value = {
            "Acme Corp                | acme-corp",
            "  Hello,   World!!       | hello-world",
            "Café Ünïcode, Inc.       | cafe-unicode-inc",
            "TalentOS 2.0             | talentos-2-0",
            "AI                       | ai",
            "--Already--Sluggy--      | already-sluggy"
    })
    void generatesUrlSafeSlugs(String name, String expected) {
        assertThat(OrganizationSlugs.fromName(name)).contains(expected);
    }

    @Test
    void truncatesLongNamesWithoutTrailingHyphen() {
        String name = "a".repeat(62) + " b c";

        String slug = OrganizationSlugs.fromName(name).orElseThrow();

        assertThat(slug).hasSizeLessThanOrEqualTo(63).doesNotEndWith("-").matches(OrganizationSlugs.PATTERN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"!!!", "X", "株式会社"})
    void returnsEmptyWhenNoUsableSlugRemains(String name) {
        assertThat(OrganizationSlugs.fromName(name)).isEmpty();
    }
}
