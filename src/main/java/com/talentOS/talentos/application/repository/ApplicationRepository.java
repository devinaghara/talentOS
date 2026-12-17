package com.talentOS.talentos.application.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.talentOS.talentos.application.entity.Application;
import com.talentOS.talentos.application.entity.ApplicationStage;

public interface ApplicationRepository extends JpaRepository<Application, UUID>, JpaSpecificationExecutor<Application> {

    /**
     * A page of applications shows each candidate's name and job title. Without help that is 1 query for the page
     * plus 2 per row (N+1). @EntityGraph tells Hibernate to JOIN FETCH both to-one associations in the SAME query.
     * Safe with paging because they are to-one (one row per application); Spring Data runs the count query
     * without the graph.
     */
    @Override
    @EntityGraph(attributePaths = {"candidate", "job"})
    Page<Application> findAll(Specification<Application> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"candidate", "job"})
    Optional<Application> findByIdAndOrganizationId(UUID id, UUID organizationId);

    /** Is there an application for this pair that blocks a new one (anything but WITHDRAWN)? */
    Optional<Application> findFirstByCandidateIdAndJobIdAndStageNot(UUID candidateId, UUID jobId, ApplicationStage stage);

    List<Application> findAllByJobIdAndOrganizationIdAndStageIn(UUID jobId, UUID organizationId,
                                                                Collection<ApplicationStage> stages);

    List<Application> findAllByCandidateIdAndOrganizationId(UUID candidateId, UUID organizationId);

    /**
     * An aggregation straight into an interface PROJECTION: Spring Data maps the "stage" and "total" aliases onto
     * the getters of {@link StageCount}. The database counts; only 8 tiny rows travel back, never the applications.
     */
    @Query("""
            select a.stage as stage, count(a) as total
            from Application a
            where a.job.id = :jobId and a.organizationId = :organizationId
            group by a.stage
            """)
    List<StageCount> countByStage(@Param("jobId") UUID jobId, @Param("organizationId") UUID organizationId);

    interface StageCount {
        ApplicationStage getStage();

        long getTotal();
    }
}
