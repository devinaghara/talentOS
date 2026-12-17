package com.talentOS.talentos.candidate.repository;

import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import org.springframework.data.jpa.domain.Specification;

import com.talentOS.talentos.candidate.dto.CandidateSearchCriteria;
import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.common.text.SkillNames;

/** Candidate search, built the same way as JobSpecifications: one small predicate per filter that was sent. */
public final class CandidateSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private CandidateSpecifications() {
    }

    public static Specification<Candidate> matching(UUID organizationId, CandidateSearchCriteria criteria) {
        Specification<Candidate> spec = (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
        if (hasText(criteria.q())) {
            spec = spec.and(nameEmailOrHeadlineContains(criteria.q()));
        }
        if (hasText(criteria.location())) {
            String pattern = containsPattern(criteria.location());
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("location")), pattern, LIKE_ESCAPE));
        }
        if (criteria.source() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("source"), criteria.source()));
        }
        if (criteria.minYearsOfExperience() != null) {
            spec = spec.and((root, query, cb) ->
                    cb.greaterThanOrEqualTo(root.get("yearsOfExperience"), criteria.minYearsOfExperience()));
        }
        if (hasText(criteria.skill())) {
            spec = spec.and(hasSkill(criteria.skill()));
        }
        return spec;
    }

    /** "riya sharma" matches first + ' ' + last name, so a full-name search works too. */
    static Specification<Candidate> nameEmailOrHeadlineContains(String text) {
        return (root, query, cb) -> {
            String pattern = containsPattern(text);
            return cb.or(
                    cb.like(cb.lower(cb.concat(cb.concat(root.get("firstName"), " "), root.get("lastName"))), pattern, LIKE_ESCAPE),
                    cb.like(root.get("email"), pattern, LIKE_ESCAPE), // already stored lower-case
                    cb.like(cb.lower(root.get("headline")), pattern, LIKE_ESCAPE));
        };
    }

    /** EXISTS over the skills collection (a collection of plain strings, so the join IS the name). */
    static Specification<Candidate> hasSkill(String skill) {
        String wanted = SkillNames.key(skill);
        return (root, query, cb) -> {
            Subquery<Integer> subquery = query.subquery(Integer.class);
            Root<Candidate> same = subquery.correlate(root);
            Join<Candidate, String> skills = same.join("skills");
            subquery.select(cb.literal(1)).where(cb.equal(cb.lower(skills), wanted));
            return cb.exists(subquery);
        };
    }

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
