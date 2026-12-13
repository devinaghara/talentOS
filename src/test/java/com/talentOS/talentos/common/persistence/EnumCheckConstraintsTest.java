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

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditOutcome;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;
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

    /** Every CHECK constraint in the schema → the enum it must match. A new enum column must be added here. */
    private static final Map<String, Class<? extends Enum<?>>> CONSTRAINTS = Map.of(
            "organizations_status_check", OrganizationStatus.class,
            "users_role_check", UserRole.class,
            "users_status_check", UserStatus.class,
            "account_tokens_purpose_check", AccountTokenPurpose.class,
            "audit_logs_action_check", AuditAction.class,
            "audit_logs_outcome_check", AuditOutcome.class);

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
                where c.contype = 'c' and n.nspname = current_schema()
                """, String.class);
        // (Test-only tables from db/test-migration have no CHECK constraints, so nothing to exclude.)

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
