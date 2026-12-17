package com.talentOS.talentos.job.repository;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import org.springframework.data.jpa.domain.Specification;

import com.talentOS.talentos.common.text.SkillNames;
import com.talentOS.talentos.job.dto.JobSearchCriteria;
import com.talentOS.talentos.job.entity.Job;
import com.talentOS.talentos.job.entity.JobSkill;

/**
 * Builds the job search query from small, composable predicates. Each method returns ONE condition;
 * {@link #matching} AND-s together only the ones the caller actually asked for.
 *
 * <p>Why Specifications instead of a derived method or one big @Query? With 7 optional filters a derived method
 * would need 2^7 = 128 variants, and a single JPQL query full of "(:x is null or ...)" defeats index usage.
 * A Specification adds a condition only when its filter is present, so PostgreSQL sees the simplest query.
 *
 * <p>All user input reaches the database as bind parameters (the Criteria API never concatenates SQL),
 * so a search for {@code ' or 1=1 --} is just a strange job title.
 */
public final class JobSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private JobSpecifications() {
    }

    public static Specification<Job> matching(UUID organizationId, JobSearchCriteria criteria) {
        // Explicit tenant condition even though @TenantId adds one too: defence in depth, and it keeps the
        // repository usable from ROOT-scoped code without silently returning every tenant's jobs.
        Specification<Job> spec = inOrganization(organizationId);
        if (criteria.status() != null) {
            spec = spec.and(equalTo("status", criteria.status()));
        }
        if (criteria.employmentType() != null) {
            spec = spec.and(equalTo("employmentType", criteria.employmentType()));
        }
        if (criteria.workplaceType() != null) {
            spec = spec.and(equalTo("workplaceType", criteria.workplaceType()));
        }
        if (hasText(criteria.q())) {
            spec = spec.and(titleOrDescriptionContains(criteria.q()));
        }
        if (hasText(criteria.location())) {
            spec = spec.and(contains("location", criteria.location()));
        }
        if (hasText(criteria.department())) {
            spec = spec.and(contains("department", criteria.department()));
        }
        if (hasText(criteria.skill())) {
            spec = spec.and(hasSkill(criteria.skill()));
        }
        return spec;
    }

    static Specification<Job> inOrganization(UUID organizationId) {
        return (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
    }

    static Specification<Job> equalTo(String attribute, Object value) {
        return (root, query, cb) -> cb.equal(root.get(attribute), value);
    }

    static Specification<Job> contains(String attribute, String text) {
        return (root, query, cb) -> cb.like(cb.lower(root.get(attribute)), containsPattern(text), LIKE_ESCAPE);
    }

    static Specification<Job> titleOrDescriptionContains(String text) {
        return (root, query, cb) -> {
            String pattern = containsPattern(text);
            return cb.or(
                    cb.like(cb.lower(root.get("title")), pattern, LIKE_ESCAPE),
                    cb.like(cb.lower(root.get("description")), pattern, LIKE_ESCAPE));
        };
    }

    /**
     * "Has a skill named X" (required or preferred, case-insensitive) as an EXISTS subquery.
     *
     * <p>A plain join would return a job once per matching skill row, so a page could hold duplicates and the
     * total count would be wrong. EXISTS asks a yes/no question per job and never multiplies rows.
     * {@code correlate(root)} makes the subquery refer to the outer job: "...where job_skills.job_id = jobs.id".
     */
    static Specification<Job> hasSkill(String skill) {
        String wanted = SkillNames.key(skill);
        return (root, query, cb) -> {
            Subquery<Integer> subquery = query.subquery(Integer.class);
            Root<Job> sameJob = subquery.correlate(root);
            Join<Job, JobSkill> skills = sameJob.join("skills");
            subquery.select(cb.literal(1)).where(cb.equal(cb.lower(skills.get("name")), wanted));
            return cb.exists(subquery);
        };
    }

    /**
     * User text inside LIKE must be escaped: otherwise searching "100%" matches everything starting with "100",
     * and "_" matches any character. Escaping makes the user's % and _ literal.
     */
    static String containsPattern(String text) {
        String escaped = text.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
