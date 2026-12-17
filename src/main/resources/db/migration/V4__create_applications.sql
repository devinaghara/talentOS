-- =====================================================================================================
-- V4 — Recruitment core, slice 7.3: applications (a candidate in a job's pipeline) and their stage history.
-- Conventions as in V1–V3: unnamed enum CHECKs (<table>_<column>_check), named business CHECKs (ck_*).
-- =====================================================================================================

create table applications (
    id                  uuid                        not null,
    organization_id     uuid                        not null,
    candidate_id        uuid                        not null,
    job_id              uuid                        not null,
    stage               varchar(20)                 not null check (stage in (
                            'APPLIED', 'SCREENING', 'SHORTLISTED', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED', 'WITHDRAWN')),
    stage_changed_at    timestamp(6) with time zone not null,
    created_by_user_id  uuid                        not null,
    created_at          timestamp(6) with time zone not null,
    updated_at          timestamp(6) with time zone not null,
    version             bigint                      not null,
    primary key (id),
    constraint fk_applications_organization foreign key (organization_id) references organizations (id),
    -- No ON DELETE CASCADE on purpose. Candidate erasure deletes applications explicitly (CandidateErasureEvent),
    -- and a job with applications must never disappear (JobService turns this FK's violation into a 422).
    constraint fk_applications_candidate foreign key (candidate_id) references candidates (id),
    constraint fk_applications_job foreign key (job_id) references jobs (id),
    constraint fk_applications_created_by foreign key (created_by_user_id) references users (id)
);

-- Business rule "one application per candidate and job, unless they withdrew" as a PARTIAL unique index:
-- uniqueness only among rows matching the WHERE clause. Any number of WITHDRAWN rows may exist for a pair,
-- but at most one that is active, HIRED or REJECTED. So a withdrawn candidate may re-apply; a rejected one may not.
create unique index uk_applications_candidate_job_not_withdrawn
    on applications (candidate_id, job_id)
    where stage <> 'WITHDRAWN';

-- The pipeline board and its counts: "applications of job X (in stage Y)".
create index idx_applications_org_job_stage on applications (organization_id, job_id, stage);
-- "This candidate's applications" (profile page, erasure).
create index idx_applications_candidate on applications (candidate_id);

-- ---- application_stage_changes: append-only history, one row per move (including the initial APPLIED) ----
create table application_stage_changes (
    id                  uuid                        not null,
    organization_id     uuid                        not null,
    application_id      uuid                        not null,
    from_stage          varchar(20)                 check (from_stage in (
                            'APPLIED', 'SCREENING', 'SHORTLISTED', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED', 'WITHDRAWN')),
    to_stage            varchar(20)                 not null check (to_stage in (
                            'APPLIED', 'SCREENING', 'SHORTLISTED', 'INTERVIEW', 'OFFER', 'HIRED', 'REJECTED', 'WITHDRAWN')),
    reason              varchar(500),
    changed_by_user_id  uuid                        not null,
    changed_at          timestamp(6) with time zone not null,
    created_at          timestamp(6) with time zone not null,
    updated_at          timestamp(6) with time zone not null,
    version             bigint                      not null,
    primary key (id),
    constraint fk_application_stage_changes_organization foreign key (organization_id) references organizations (id),
    constraint fk_application_stage_changes_application foreign key (application_id) references applications (id),
    constraint fk_application_stage_changes_changed_by foreign key (changed_by_user_id) references users (id),
    -- A row is a MOVE: from and to must differ (from is null only for the very first row).
    constraint ck_application_stage_changes_moves check (from_stage is distinct from to_stage)
);
create index idx_application_stage_changes_application on application_stage_changes (application_id, changed_at);
