package com.talentOS.talentos.candidate.entity;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.text.SkillNames;

/**
 * Everything a recruiter records about a candidate, as one self-validating value (same idea as JobDetails).
 *
 * <p>Deliberately ABSENT: date of birth/age, gender, photo, marital status, nationality, religion, caste and
 * similar protected attributes. What is never stored can never leak into screening, matching or AI prompts.
 * (A resume may still contain them; later AI features must ignore them, see the spec's fairness rules.)
 */
public record CandidateProfile(
        String firstName,
        String lastName,
        String email,
        String phone,
        String headline,
        String location,
        String summary,
        Integer yearsOfExperience,
        CandidateSource source,
        List<String> skills,
        List<WorkExperience> experience,
        List<Education> education,
        List<CandidateLink> links
) {

    public static final int NAME_MAX_LENGTH = 100;
    public static final int EMAIL_MAX_LENGTH = 254;
    public static final int PHONE_MAX_LENGTH = 30;
    public static final int HEADLINE_MAX_LENGTH = 150;
    public static final int LOCATION_MAX_LENGTH = 150;
    public static final int SUMMARY_MAX_LENGTH = 2000;
    public static final int MAX_YEARS_OF_EXPERIENCE = 60;

    public CandidateProfile {
        firstName = required(firstName, "first name");
        lastName = required(lastName, "last name");
        // Lower-cased so uk_candidates_org_email treats Riya@Acme.com and riya@acme.com as the same person.
        email = required(email, "email").toLowerCase(Locale.ROOT);
        phone = blankToNull(phone);
        headline = blankToNull(headline);
        location = blankToNull(location);
        summary = blankToNull(summary);
        skills = SkillNames.normalize(skills);
        experience = experience == null ? List.of() : experience.stream().map(CandidateProfile::clean).toList();
        education = education == null ? List.of() : education.stream().map(CandidateProfile::clean).toList();
        links = links == null ? List.of() : links.stream().map(CandidateProfile::clean).toList();
    }

    private static WorkExperience clean(WorkExperience item) {
        String title = required(item.title(), "job title");
        String company = required(item.company(), "company");
        if (item.startDate() == null) {
            throw new BusinessRuleException("Every experience entry needs a start date");
        }
        if (item.endDate() != null && item.endDate().isBefore(item.startDate())) {
            throw new BusinessRuleException("Experience at %s ends before it starts".formatted(company));
        }
        return new WorkExperience(title, company, item.startDate(), item.endDate(), blankToNull(item.description()));
    }

    private static Education clean(Education item) {
        String institution = required(item.institution(), "institution");
        if (item.startYear() != null && item.endYear() != null && item.endYear() < item.startYear()) {
            throw new BusinessRuleException("Education at %s ends before it starts".formatted(institution));
        }
        return new Education(institution, blankToNull(item.degree()), blankToNull(item.fieldOfStudy()),
                item.startYear(), item.endYear());
    }

    /**
     * Only absolute http(s) URLs. The frontend will render these as links: a {@code javascript:alert(1)} "portfolio"
     * would be stored XSS, and {@code file:} or {@code data:} URLs have no business in a profile either.
     */
    private static CandidateLink clean(CandidateLink link) {
        if (link.type() == null) {
            throw new BusinessRuleException("Every link needs a type");
        }
        String url = required(link.url(), "link URL");
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
                throw new BusinessRuleException("Links must be absolute http(s) URLs");
            }
        } catch (URISyntaxException ex) {
            throw new BusinessRuleException("Links must be absolute http(s) URLs");
        }
        return new CandidateLink(link.type(), url);
    }

    private static String required(String value, String what) {
        String cleaned = blankToNull(value);
        if (cleaned == null) {
            throw new BusinessRuleException("A value is required for " + what);
        }
        return cleaned;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
