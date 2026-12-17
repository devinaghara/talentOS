package com.talentOS.talentos.application.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.candidate.entity.CandidateProfile;
import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.job.entity.EmploymentType;
import com.talentOS.talentos.job.entity.Job;
import com.talentOS.talentos.job.entity.JobDetails;
import com.talentOS.talentos.job.entity.WorkplaceType;

/** The pipeline rules as plain Java: no Spring, no database. */
class ApplicationTest {

    private static final Instant T0 = Instant.parse("2026-12-18T09:00:00Z");
    private static final UUID RECRUITER = UUID.randomUUID();

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"APPLIED, SCREENING", "SCREENING, SHORTLISTED", "SHORTLISTED, INTERVIEW", "INTERVIEW, OFFER", "OFFER, HIRED"})
    void eachActiveStageHasExactlyOneNext(ApplicationStage from, ApplicationStage to) {
        assertThat(from.next()).contains(to);
        assertThat(from.isTerminal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStage.class, names = {"HIRED", "REJECTED", "WITHDRAWN"})
    void terminalStagesGoNowhere(ApplicationStage stage) {
        assertThat(stage.isTerminal()).isTrue();
        assertThat(stage.next()).isEmpty();
    }

    @Test
    void walkingThePipelineRecordsEveryMove() {
        Application application = newApplication();
        ApplicationStage stage = ApplicationStage.APPLIED;
        for (int i = 1; i <= 5; i++) {
            stage = stage.next().orElseThrow();
            application.advanceTo(stage, RECRUITER, null, T0.plusSeconds(i));
        }

        assertThat(application.getStage()).isEqualTo(ApplicationStage.HIRED);
        assertThat(application.isActive()).isFalse();
        assertThat(application.getHistory()).extracting(ApplicationStageChange::getToStage).containsExactly(
                ApplicationStage.APPLIED, ApplicationStage.SCREENING, ApplicationStage.SHORTLISTED,
                ApplicationStage.INTERVIEW, ApplicationStage.OFFER, ApplicationStage.HIRED);
        assertThat(application.getHistory().getFirst().getFromStage()).isNull();
        assertThat(application.getHistory().getLast().getFromStage()).isEqualTo(ApplicationStage.OFFER);
    }

    @Test
    void cannotSkipOrGoBack() {
        Application application = newApplication();

        assertThatThrownBy(() -> application.advanceTo(ApplicationStage.INTERVIEW, RECRUITER, null, T0))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("This application is in APPLIED; it can only advance to SCREENING");
        assertThatThrownBy(() -> application.advanceTo(ApplicationStage.APPLIED, RECRUITER, null, T0))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(application.getHistory()).hasSize(1);
    }

    @Test
    void aDoubleClickDoesNotSkipAStage() {
        Application application = newApplication();
        application.advanceTo(ApplicationStage.SCREENING, RECRUITER, null, T0);

        // The second click still says "to SCREENING", which is no longer the next stage.
        assertThatThrownBy(() -> application.advanceTo(ApplicationStage.SCREENING, RECRUITER, null, T0))
                .hasMessage("This application is in SCREENING; it can only advance to SHORTLISTED");
        assertThat(application.getStage()).isEqualTo(ApplicationStage.SCREENING);
    }

    @Test
    void rejectAndWithdrawWorkFromAnyActiveStageAndAreFinal() {
        Application rejected = newApplication();
        rejected.advanceTo(ApplicationStage.SCREENING, RECRUITER, null, T0);
        rejected.reject(RECRUITER, "Not enough Kafka experience", T0.plusSeconds(1));
        assertThat(rejected.getStage()).isEqualTo(ApplicationStage.REJECTED);
        assertThat(rejected.getHistory().getLast().getReason()).isEqualTo("Not enough Kafka experience");

        Application withdrawn = newApplication();
        withdrawn.withdraw(RECRUITER, null, T0);
        assertThat(withdrawn.getStage()).isEqualTo(ApplicationStage.WITHDRAWN);

        for (Application done : List.of(rejected, withdrawn)) {
            assertThatThrownBy(() -> done.reject(RECRUITER, null, T0)).isInstanceOf(BusinessRuleException.class);
            assertThatThrownBy(() -> done.withdraw(RECRUITER, null, T0)).isInstanceOf(BusinessRuleException.class);
            assertThatThrownBy(() -> done.advanceTo(ApplicationStage.SCREENING, RECRUITER, null, T0))
                    .hasMessageEndingWith("it can no longer change");
        }
    }

    private static Application newApplication() {
        UUID organizationId = UUID.randomUUID();
        Job job = new Job(organizationId, RECRUITER, new JobDetails("Engineer", "d", null, null, WorkplaceType.REMOTE,
                EmploymentType.FULL_TIME, null, null, List.of("Java"), List.of()));
        Candidate candidate = new Candidate(organizationId, RECRUITER, new CandidateProfile("Riya", "Sharma",
                "riya@example.com", null, null, null, null, null, null, null, null, null, null));
        return new Application(candidate, job, RECRUITER, "Referred", T0);
    }
}
