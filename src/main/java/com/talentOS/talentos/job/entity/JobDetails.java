package com.talentOS.talentos.job.entity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.talentOS.talentos.common.exception.BusinessRuleException;

/**
 * Everything that describes a job, shared by {@link Job} and {@link JobTemplate}. A value object: it normalizes
 * and validates itself in the constructor, so an invalid combination can never reach an entity.
 *
 * <p>Two layers of validation, on purpose:
 * <ul>
 *   <li>Bean Validation on the request DTO: shape (required, max length, 0–50). Answers 400 with field errors.</li>
 *   <li>This constructor: rules that need several fields at once (min ≤ max, a skill cannot be both required
 *       and preferred). Answers 422. It also protects every non-HTTP caller (templates, imports, tests).</li>
 * </ul>
 */
public record JobDetails(
        String title,
        String description,
        String department,
        String location,
        WorkplaceType workplaceType,
        EmploymentType employmentType,
        Integer minExperienceYears,
        Integer maxExperienceYears,
        List<String> requiredSkills,
        List<String> preferredSkills
) {

    public static final int TITLE_MAX_LENGTH = 150;
    public static final int DESCRIPTION_MAX_LENGTH = 10_000;
    public static final int DEPARTMENT_MAX_LENGTH = 100;
    public static final int LOCATION_MAX_LENGTH = 150;
    public static final int MAX_EXPERIENCE_YEARS = 50;
    public static final int MAX_SKILLS_PER_REQUIREMENT = 30;

    public JobDetails {
        title = blankToNull(title);
        if (title == null) {
            throw new BusinessRuleException("A job needs a title");
        }
        if (workplaceType == null || employmentType == null) {
            throw new BusinessRuleException("A job needs a workplace type and an employment type");
        }
        description = blankToNull(description);
        department = blankToNull(department);
        location = blankToNull(location);
        if (minExperienceYears != null && maxExperienceYears != null && minExperienceYears > maxExperienceYears) {
            throw new BusinessRuleException("Minimum experience (%d years) cannot be more than maximum experience (%d years)"
                    .formatted(minExperienceYears, maxExperienceYears));
        }
        requiredSkills = normalizeSkills(requiredSkills);
        preferredSkills = normalizeSkills(preferredSkills);
        List<String> requiredKeys = requiredSkills.stream().map(JobDetails::skillKey).toList();
        for (String preferred : preferredSkills) {
            if (requiredKeys.contains(skillKey(preferred))) {
                throw new BusinessRuleException("'%s' cannot be both a required and a preferred skill".formatted(preferred));
            }
        }
    }

    /** Rebuilds the value from what an entity stored (the inverse of {@link #skills()}). */
    public static JobDetails from(String title, String description, String department, String location,
                                  WorkplaceType workplaceType, EmploymentType employmentType,
                                  Integer minExperienceYears, Integer maxExperienceYears, List<JobSkill> skills) {
        return new JobDetails(title, description, department, location, workplaceType, employmentType,
                minExperienceYears, maxExperienceYears,
                namesWith(skills, SkillRequirement.REQUIRED), namesWith(skills, SkillRequirement.PREFERRED));
    }

    /** Required skills first, then preferred, each in the order the recruiter listed them. */
    public List<JobSkill> skills() {
        List<JobSkill> skills = new ArrayList<>(requiredSkills.size() + preferredSkills.size());
        requiredSkills.forEach(name -> skills.add(new JobSkill(name, SkillRequirement.REQUIRED)));
        preferredSkills.forEach(name -> skills.add(new JobSkill(name, SkillRequirement.PREFERRED)));
        return skills;
    }

    public static List<String> namesWith(List<JobSkill> skills, SkillRequirement requirement) {
        return skills.stream().filter(skill -> skill.requirement() == requirement).map(JobSkill::name).toList();
    }

    /**
     * Keeps the recruiter's spelling and casing ("Spring Boot"), only
     * trimming and collapsing whitespace. Duplicates are detected case-insensitively; the first spelling wins.
     */
    private static List<String> normalizeSkills(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        Map<String, String> byKey = new LinkedHashMap<>(); // keeps insertion order
        for (String name : raw) {
            String cleaned = blankToNull(name);
            if (cleaned != null) {
                byKey.putIfAbsent(skillKey(cleaned), cleaned.replaceAll("\s+", " "));
            }
        }
        return List.copyOf(byKey.values());
    }

    /** Locale.ROOT: lower-casing must not depend on the server's language (the Turkish dotless-i problem). */
    private static String skillKey(String name) {
        return name.strip().replaceAll("\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
