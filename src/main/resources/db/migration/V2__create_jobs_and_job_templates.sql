-- =====================================================================================================
-- V2 — Recruitment core, slice 7.1: jobs and job templates.
--
-- Conventions (see V1):
--   * enum columns get an UNNAMED inline CHECK → PostgreSQL names it <table>_<column>_check, and
--     EnumCheckConstraintsTest compares it with the Java enum;
--   * every other CHECK is a business rule and is NAMED ck_<table>_<rule>, so the test can tell the two apart;
--   * tenant tables carry organization_id + an index starting with it (every query filters on it).
-- =====================================================================================================

-- ---- jobs: an open position, with a DRAFT → PUBLISHED ⇄ DRAFT → CLOSED lifecycle ---------------------
create table jobs (
    id                    uuid                        not null,
    organization_id       uuid                        not null,
    title                 varchar(150)                not null,
    -- optional while DRAFT, required to publish (a rule that depends on state lives in the entity, not here)
    description           varchar(10000),
    department            varchar(100),
    location              varchar(150),
    workplace_type        varchar(10)                 not null check (workplace_type in ('ONSITE', 'HYBRID', 'REMOTE')),
    employment_type       varchar(20)                 not null check (employment_type in (
                              'FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP', 'TEMPORARY')),
    min_experience_years  integer,
    max_experience_years  integer,
    status                varchar(20)                 not null check (status in ('DRAFT', 'PUBLISHED', 'CLOSED')),
    published_at          timestamp(6) with time zone,
    closed_at             timestamp(6) with time zone,
    created_by_user_id    uuid                        not null,
    created_at            timestamp(6) with time zone not null,
    updated_at            timestamp(6) with time zone not null,
    version               bigint                      not null,
    primary key (id),
    constraint fk_jobs_organization foreign key (organization_id) references organizations (id),
    constraint fk_jobs_created_by foreign key (created_by_user_id) references users (id),
    -- Last line of defence behind the API validation: the database never holds an impossible range.
    -- SQL three-valued logic does the null handling: a CHECK rejects only FALSE, a NULL operand makes its
    -- comparison NULL, and "NULL AND FALSE" is still FALSE. So min=NULL/max=10 passes (NULL), min=60 fails
    -- (FALSE AND ...), min=5/max=3 fails, and leaving both empty passes.
    constraint ck_jobs_experience_range check (
        min_experience_years between 0 and 50
        and max_experience_years between 0 and 50
        and min_experience_years <= max_experience_years)
);
-- The job board query: "this organization's jobs in status X, newest first".
create index idx_jobs_organization_status on jobs (organization_id, status, created_at);

-- ---- job_skills: required / preferred skills of a job, in the order the recruiter listed them ---------
-- An @ElementCollection: rows have no identity of their own and live and die with their job.
create table job_skills (
    job_id       uuid         not null,
    sort_order   integer      not null,
    name         varchar(60)  not null,
    requirement  varchar(10)  not null check (requirement in ('REQUIRED', 'PREFERRED')),
    primary key (job_id, sort_order),
    constraint fk_job_skills_job foreign key (job_id) references jobs (id) on delete cascade
);
-- "Jobs that need Java": the skill filter compares case-insensitively.
create index idx_job_skills_lower_name on job_skills (lower(name));

-- ---- job_templates: reusable starting points ("Senior Backend Engineer") for new jobs ---------------
create table job_templates (
    id                    uuid                        not null,
    organization_id       uuid                        not null,
    name                  varchar(100)                not null,
    title                 varchar(150)                not null,
    description           varchar(10000),
    department            varchar(100),
    location              varchar(150),
    workplace_type        varchar(10)                 not null check (workplace_type in ('ONSITE', 'HYBRID', 'REMOTE')),
    employment_type       varchar(20)                 not null check (employment_type in (
                              'FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERNSHIP', 'TEMPORARY')),
    min_experience_years  integer,
    max_experience_years  integer,
    created_at            timestamp(6) with time zone not null,
    updated_at            timestamp(6) with time zone not null,
    version               bigint                      not null,
    primary key (id),
    constraint fk_job_templates_organization foreign key (organization_id) references organizations (id),
    constraint ck_job_templates_experience_range check (
        min_experience_years between 0 and 50
        and max_experience_years between 0 and 50
        and min_experience_years <= max_experience_years)
);
-- Template names are unique per organization, ignoring case ("Backend" and "backend" are the same template).
-- An expression index, because a plain UNIQUE constraint cannot contain lower(...).
create unique index uk_job_templates_org_name on job_templates (organization_id, lower(name));

create table job_template_skills (
    job_template_id  uuid         not null,
    sort_order       integer      not null,
    name             varchar(60)  not null,
    requirement      varchar(10)  not null check (requirement in ('REQUIRED', 'PREFERRED')),
    primary key (job_template_id, sort_order),
    constraint fk_job_template_skills_template foreign key (job_template_id) references job_templates (id) on delete cascade
);
