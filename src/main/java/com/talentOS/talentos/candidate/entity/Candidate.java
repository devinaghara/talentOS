package com.talentOS.talentos.candidate.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import org.hibernate.annotations.BatchSize;

import com.talentOS.talentos.common.tenant.TenantScopedEntity;

/**
 * A person in the organization's talent pool, managed by recruiters (no login of their own yet).
 * Personal data: see CandidateProfile for what is deliberately NOT stored.
 *
 * <p>Four value collections, each in its own side table. They are loaded lazily and in batches; they are never
 * JOIN FETCHed together, because fetching two List collections in one query multiplies rows (a "cartesian
 * product": 10 skills × 5 jobs × 3 degrees = 150 rows for one candidate), which Hibernate refuses with a
 * MultipleBagFetchException.
 */
@Entity
@Table(name = "candidates")
public class Candidate extends TenantScopedEntity {

    @Column(name = "first_name", nullable = false, length = CandidateProfile.NAME_MAX_LENGTH)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = CandidateProfile.NAME_MAX_LENGTH)
    private String lastName;

    /** Lower-cased; unique per organization (uk_candidates_org_email), so the same person is not added twice. */
    @Column(name = "email", nullable = false, length = CandidateProfile.EMAIL_MAX_LENGTH)
    private String email;

    @Column(name = "phone", length = CandidateProfile.PHONE_MAX_LENGTH)
    private String phone;

    @Column(name = "headline", length = CandidateProfile.HEADLINE_MAX_LENGTH)
    private String headline;

    @Column(name = "location", length = CandidateProfile.LOCATION_MAX_LENGTH)
    private String location;

    @Column(name = "summary", length = CandidateProfile.SUMMARY_MAX_LENGTH)
    private String summary;

    @Column(name = "years_of_experience")
    private Integer yearsOfExperience;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 20)
    private CandidateSource source;

    @ElementCollection
    @CollectionTable(name = "candidate_skills", joinColumns = @JoinColumn(name = "candidate_id",
            foreignKey = @ForeignKey(name = "fk_candidate_skills_candidate")))
    @Column(name = "name", nullable = false, length = 60)
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<String> skills = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "candidate_experiences", joinColumns = @JoinColumn(name = "candidate_id",
            foreignKey = @ForeignKey(name = "fk_candidate_experiences_candidate")))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<WorkExperience> experience = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "candidate_education", joinColumns = @JoinColumn(name = "candidate_id",
            foreignKey = @ForeignKey(name = "fk_candidate_education_candidate")))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<Education> education = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "candidate_links", joinColumns = @JoinColumn(name = "candidate_id",
            foreignKey = @ForeignKey(name = "fk_candidate_links_candidate")))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<CandidateLink> links = new ArrayList<>();

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    protected Candidate() {
        // for JPA
    }

    public Candidate(UUID organizationId, UUID createdByUserId, CandidateProfile profile) {
        super(organizationId);
        this.createdByUserId = createdByUserId;
        update(profile);
    }

    public void update(CandidateProfile profile) {
        this.firstName = profile.firstName();
        this.lastName = profile.lastName();
        this.email = profile.email();
        this.phone = profile.phone();
        this.headline = profile.headline();
        this.location = profile.location();
        this.summary = profile.summary();
        this.yearsOfExperience = profile.yearsOfExperience();
        this.source = profile.source();
        replace(skills, profile.skills());
        replace(experience, profile.experience());
        replace(education, profile.education());
        replace(links, profile.links());
    }

    public CandidateProfile profile() {
        return new CandidateProfile(firstName, lastName, email, phone, headline, location, summary,
                yearsOfExperience, source, List.copyOf(skills), List.copyOf(experience), List.copyOf(education),
                List.copyOf(links));
    }

    /** Cheap accessors for lists that show a name (profile() would load all four collections). */
    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    /** Mutate the managed collection instead of replacing it: Hibernate tracks THIS list instance. */
    private static <T> void replace(List<T> managed, List<T> values) {
        managed.clear();
        managed.addAll(values);
    }
}
