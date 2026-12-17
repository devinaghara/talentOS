package com.talentOS.talentos.job.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.talentOS.talentos.common.exception.BusinessRuleException;

/** The lifecycle and content rules, without Spring or a database: plain objects, milliseconds to run. */
class JobTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @CsvSource({
            "DRAFT, PUBLISHED, true", "DRAFT, CLOSED, true", "DRAFT, DRAFT, false",
            "PUBLISHED, DRAFT, true", "PUBLISHED, CLOSED, true", "PUBLISHED, PUBLISHED, false",
            "CLOSED, DRAFT, false", "CLOSED, PUBLISHED, false", "CLOSED, CLOSED, false"})
    void transitionTableIsExactlyAsDesigned(JobStatus from, JobStatus to, boolean allowed) {
        assertThat(from.canTransitionTo(to)).isEqualTo(allowed);
    }

    @Test
    void newJobIsADraft() {
        assertThat(completeJob().getStatus()).isEqualTo(JobStatus.DRAFT);
    }

    @Test
    void publishUnpublishClose() {
        Job job = completeJob();

        job.publish(NOW);
        assertThat(job.getStatus()).isEqualTo(JobStatus.PUBLISHED);
        assertThat(job.getPublishedAt()).isEqualTo(NOW);

        job.unpublish();
        assertThat(job.getStatus()).isEqualTo(JobStatus.DRAFT);
        assertThat(job.getPublishedAt()).isNull();

        job.publish(NOW);
        job.close(NOW.plusSeconds(60));
        assertThat(job.getStatus()).isEqualTo(JobStatus.CLOSED);
        assertThat(job.getClosedAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void anIncompleteDraftCannotBePublished() {
        Job job = new Job(UUID.randomUUID(), UUID.randomUUID(),
                details(null, List.of(), List.of("Kubernetes")));

        assertThatThrownBy(() -> job.publish(NOW))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("A job needs a description and at least one required skill before it can be published");
        assertThat(job.getStatus()).isEqualTo(JobStatus.DRAFT);
    }

    @Test
    void closedIsFinalAndReadOnly() {
        Job job = completeJob();
        job.close(NOW);

        assertThatThrownBy(() -> job.publish(NOW)).hasMessage("A CLOSED job cannot become PUBLISHED");
        assertThatThrownBy(job::unpublish).hasMessage("A CLOSED job cannot become DRAFT");
        assertThatThrownBy(() -> job.close(NOW)).hasMessage("A CLOSED job cannot become CLOSED");
        assertThatThrownBy(() -> job.update(details("New", List.of("Go"), List.of())))
                .hasMessage("A closed job cannot be edited");
    }

    @Test
    void unpublishingADraftIsRefused() {
        assertThatThrownBy(completeJob()::unpublish).hasMessage("A DRAFT job cannot become DRAFT");
    }

    @Test
    void onlyDraftsAreDeletable() {
        Job job = completeJob();
        job.requireDeletable(); // fine

        job.publish(NOW);
        assertThatThrownBy(job::requireDeletable).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void skillsAreTrimmedDeduplicatedIgnoringCaseAndKeepTheirOrder() {
        JobDetails details = details("d", List.of("  Spring   Boot ", "Java", "java", "", "spring boot"), List.of("Docker"));

        assertThat(details.requiredSkills()).containsExactly("Spring Boot", "Java");
        assertThat(details.preferredSkills()).containsExactly("Docker");
        assertThat(details.skills()).extracting(JobSkill::requirement)
                .containsExactly(SkillRequirement.REQUIRED, SkillRequirement.REQUIRED, SkillRequirement.PREFERRED);
    }

    @Test
    void aSkillCannotBeBothRequiredAndPreferred() {
        assertThatThrownBy(() -> details("d", List.of("Java"), List.of(" JAVA ")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("'JAVA' cannot be both a required and a preferred skill");
    }

    @Test
    void minimumExperienceCannotExceedMaximum() {
        assertThatThrownBy(() -> new JobDetails("T", null, null, null, WorkplaceType.REMOTE, EmploymentType.CONTRACT,
                9, 3, null, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be more than maximum");
    }

    @Test
    void blankOptionalTextBecomesNull() {
        JobDetails details = new JobDetails("  Engineer ", "  ", " ", "\t", WorkplaceType.ONSITE, EmploymentType.FULL_TIME,
                null, null, null, null);

        assertThat(details.title()).isEqualTo("Engineer");
        assertThat(details.description()).isNull();
        assertThat(details.department()).isNull();
        assertThat(details.location()).isNull();
    }

    private static Job completeJob() {
        return new Job(UUID.randomUUID(), UUID.randomUUID(), details("Build things", List.of("Java"), List.of()));
    }

    private static JobDetails details(String description, List<String> required, List<String> preferred) {
        return new JobDetails("Backend Engineer", description, "Engineering", "Pune", WorkplaceType.HYBRID,
                EmploymentType.FULL_TIME, 2, 5, required, preferred);
    }
}
