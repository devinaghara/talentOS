package com.talentOS.talentos.candidate.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.talentOS.talentos.common.exception.BusinessRuleException;

class CandidateProfileTest {

    @Test
    void normalizesEmailTextAndSkills() {
        CandidateProfile profile = profile(" Riya@Example.COM ", List.of(" java", "Java ", "Spring  Boot"), List.of(), List.of());

        assertThat(profile.email()).isEqualTo("riya@example.com");
        assertThat(profile.skills()).containsExactly("java", "Spring Boot");
        assertThat(profile.phone()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(document.cookie)", "JAVASCRIPT:alert(1)", "data:text/html,<script>x</script>",
            "file:///etc/passwd", "ftp://example.com/cv", "//example.com/no-scheme", "https://", "not a url"})
    void onlyAbsoluteHttpLinksAreAccepted(String url) {
        assertThatThrownBy(() -> profile("r@x.com", List.of(), List.of(), List.of(new CandidateLink(LinkType.WEBSITE, url))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void httpAndHttpsLinksAreKept() {
        CandidateProfile profile = profile("r@x.com", List.of(), List.of(), List.of(
                new CandidateLink(LinkType.GITHUB, "https://github.com/riya"),
                new CandidateLink(LinkType.WEBSITE, "HTTP://riya.dev/about?x=1")));
        assertThat(profile.links()).hasSize(2);
    }

    @Test
    void experienceCannotEndBeforeItStarts() {
        WorkExperience backwards = new WorkExperience("Engineer", "Globex",
                LocalDate.of(2022, 5, 1), LocalDate.of(2021, 1, 1), null);
        assertThatThrownBy(() -> profile("r@x.com", List.of(), List.of(backwards), List.of()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Experience at Globex ends before it starts");

        WorkExperience current = new WorkExperience(" Engineer ", "Globex", LocalDate.of(2022, 5, 1), null, " ");
        assertThat(profile("r@x.com", List.of(), List.of(current), List.of()).experience().getFirst())
                .isEqualTo(new WorkExperience("Engineer", "Globex", LocalDate.of(2022, 5, 1), null, null));
    }

    private static CandidateProfile profile(String email, List<String> skills, List<WorkExperience> experience,
                                            List<CandidateLink> links) {
        return new CandidateProfile("Riya", "Sharma", email, "  ", null, null, null, 4, CandidateSource.REFERRAL,
                skills, experience, List.of(), links);
    }
}
