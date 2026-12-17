package com.talentOS.talentos.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.talentOS.talentos.application.entity.ApplicationStage;
import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditOutcome;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;
import com.talentOS.talentos.candidate.entity.CandidateSource;
import com.talentOS.talentos.candidate.entity.LinkType;
import com.talentOS.talentos.candidate.entity.ResumeFormat;
import com.talentOS.talentos.job.entity.EmploymentType;
import com.talentOS.talentos.job.entity.JobStatus;
import com.talentOS.talentos.job.entity.SkillRequirement;
import com.talentOS.talentos.job.entity.WorkplaceType;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.support.TestcontainersConfiguration;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;

/**
 * Java enums stored as text vs the CHECK constraints in the Flyway-built schema.
 *
 * <p>Adding an enum value in Java without a migration compiles and passes every unit test, then fails in a real
 * database with a 500 ("violates check constraint"). That is exactly what happened in 4.9 with AuditAction.
 * This test reads the constraints from PostgreSQL's catalog and fails the build instead.
 */
@JdbcTest // DataSource + JdbcTemplate + Flyway only: no JPA, no web
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class EnumCheckConstraintsTest {

    /**
     * Every enum CHECK constraint in the schema → the enum it must match. A new enum column must be added here.
     * (Map.ofEntries, not Map.of: Map.of stops at 10 pairs.)
     */
    private static final Map<String, Class<? extends Enum<?>>> CONSTRAINTS = Map.ofEntries(
            Map.entry("organizations_status_check", OrganizationStatus.class),
            Map.entry("users_role_check", UserRole.class),
            Map.entry("users_status_check", UserStatus.class),
            Map.entry("account_tokens_purpose_check", AccountTokenPurpose.class),
            Map.entry("audit_logs_action_check", AuditAction.class),
            Map.entry("audit_logs_outcome_check", AuditOutcome.class),
            Map.entry("jobs_status_check", JobStatus.class),
            Map.entry("jobs_workplace_type_check", WorkplaceType.class),
            Map.entry("jobs_employment_type_check", EmploymentType.class),
            Map.entry("job_skills_requirement_check", SkillRequirement.class),
            Map.entry("job_templates_workplace_type_check", WorkplaceType.class),
            Map.entry("job_templates_employment_type_check", EmploymentType.class),
            Map.entry("job_template_skills_requirement_check", SkillRequirement.class),
            Map.entry("candidates_source_check", CandidateSource.class),
            Map.entry("candidate_links_type_check", LinkType.class),
            Map.entry("candidate_resumes_format_check", ResumeFormat.class),
            Map.entry("applications_stage_check", ApplicationStage.class),
            Map.entry("application_stage_changes_from_stage_check", ApplicationStage.class),
            Map.entry("application_stage_changes_to_stage_check", ApplicationStage.class));

    private static final Pattern QUOTED = Pattern.compile("'([^']+)'");

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void everyEnumMatchesItsCheckConstraintExactly() {
        CONSTRAINTS.forEach((constraint, enumType) -> {
            Set<String> inDatabase = allowedValues(constraint);
            Set<String> inJava = new TreeSet<>(Arrays.stream(enumType.getEnumConstants()).map(Enum::name).toList());

            assertThat(inDatabase)
                    .as("CHECK %s vs %s: add a Flyway migration that replaces the constraint", constraint, enumType.getSimpleName())
                    .isEqualTo(inJava);
        });
    }

    @Test
    void everyCheckConstraintInTheSchemaIsCoveredHere() {
        List<String> all = jdbc.queryForList("""
                select c.conname from pg_constraint c join pg_namespace n on n.oid = c.connamespace
                where c.contype = 'c' and n.nspname = current_schema() and c.conname not like 'ck\\_%'
                """, String.class);
        // Named ck_* constraints are business rules (e.g. ck_jobs_experience_range), not enum lists: see V2's header.
        // (Test-only tables from db/test-migration have no CHECK constraints, so nothing else to exclude.)

        assertThat(CONSTRAINTS.keySet())
                .as("a new enum column needs an entry in CONSTRAINTS")
                .containsExactlyInAnyOrderElementsOf(all);
    }

    private Set<String> allowedValues(String constraint) {
        String definition = jdbc.queryForObject("""
                select pg_get_constraintdef(c.oid) from pg_constraint c join pg_namespace n on n.oid = c.connamespace
                where c.conname = ? and n.nspname = current_schema()
                """, String.class, constraint);
        Set<String> values = new TreeSet<>();
        Matcher matcher = QUOTED.matcher(definition);
        while (matcher.find()) {
            values.add(matcher.group(1));
        }
        return values;
    }
}
