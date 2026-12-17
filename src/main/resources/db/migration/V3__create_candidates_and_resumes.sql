-- =====================================================================================================
-- V3 — Recruitment core, slice 7.2: candidates (recruiter-managed profiles) and their resumes.
-- Conventions as in V1/V2: unnamed enum CHECKs (<table>_<column>_check), named business CHECKs (ck_*).
--
-- Personal data. Deliberately no columns for date of birth/age, gender, photo, marital status, nationality,
-- religion or similar protected attributes: what is never stored can never leak into screening or AI prompts.
-- =====================================================================================================

-- ---- candidates ------------------------------------------------------------------------------------
create table candidates (
    id                   uuid                        not null,
    organization_id      uuid                        not null,
    first_name           varchar(100)                not null,
    last_name            varchar(100)                not null,
    email                varchar(254)                not null,  -- stored lower-cased by the application
    phone                varchar(30),
    headline             varchar(150),
    location             varchar(150),
    summary              varchar(2000),
    years_of_experience  integer,
    source               varchar(20)                 check (source in (
                             'REFERRAL', 'CAREERS_PAGE', 'JOB_BOARD', 'LINKEDIN', 'AGENCY', 'SOURCED', 'OTHER')),
    created_by_user_id   uuid                        not null,
    created_at           timestamp(6) with time zone not null,
    updated_at           timestamp(6) with time zone not null,
    version              bigint                      not null,
    primary key (id),
    -- One profile per person per organization. Two organizations may of course both know the same person.
    constraint uk_candidates_org_email unique (organization_id, email),
    constraint fk_candidates_organization foreign key (organization_id) references organizations (id),
    constraint fk_candidates_created_by foreign key (created_by_user_id) references users (id),
    constraint ck_candidates_years_of_experience check (years_of_experience between 0 and 60)
);
-- uk_candidates_org_email already indexes (organization_id, email): no separate organization index needed.
create index idx_candidates_org_created on candidates (organization_id, created_at);

-- ---- value collections: rows live and die with their candidate (on delete cascade) ----------------
create table candidate_skills (
    candidate_id  uuid         not null,
    sort_order    integer      not null,
    name          varchar(60)  not null,
    primary key (candidate_id, sort_order),
    constraint fk_candidate_skills_candidate foreign key (candidate_id) references candidates (id) on delete cascade
);
create index idx_candidate_skills_lower_name on candidate_skills (lower(name));

create table candidate_experiences (
    candidate_id  uuid           not null,
    sort_order    integer        not null,
    title         varchar(150)   not null,
    company       varchar(150)   not null,
    start_date    date           not null,
    end_date      date,                      -- null = current position
    description   varchar(2000),
    primary key (candidate_id, sort_order),
    constraint fk_candidate_experiences_candidate foreign key (candidate_id) references candidates (id) on delete cascade,
    constraint ck_candidate_experiences_dates check (end_date >= start_date)
);

create table candidate_education (
    candidate_id    uuid          not null,
    sort_order      integer       not null,
    institution     varchar(150)  not null,
    degree          varchar(150),
    field_of_study  varchar(150),
    start_year      integer,
    end_year        integer,
    primary key (candidate_id, sort_order),
    constraint fk_candidate_education_candidate foreign key (candidate_id) references candidates (id) on delete cascade,
    constraint ck_candidate_education_years check (
        start_year between 1900 and 2100 and end_year between 1900 and 2100 and end_year >= start_year)
);

create table candidate_links (
    candidate_id  uuid          not null,
    sort_order    integer       not null,
    type          varchar(20)   not null check (type in ('LINKEDIN', 'GITHUB', 'PORTFOLIO', 'WEBSITE', 'OTHER')),
    url           varchar(500)  not null,
    primary key (candidate_id, sort_order),
    constraint fk_candidate_links_candidate foreign key (candidate_id) references candidates (id) on delete cascade,
    -- Same rule as the application (CandidateProfile): only http(s) links, never javascript:/data:/file:.
    constraint ck_candidate_links_http check (url ~* '^https?://')
);

-- ---- candidate_resumes: metadata only; the bytes live in FileStorage under storage_key -------------
-- No ON DELETE CASCADE here on purpose: each row points at a file, so the application deletes rows itself
-- and removes the files after the commit. A cascade would silently orphan files.
create table candidate_resumes (
    id                   uuid                        not null,
    organization_id      uuid                        not null,
    candidate_id         uuid                        not null,
    file_name            varchar(255)                not null,
    format               varchar(10)                 not null check (format in ('PDF', 'DOCX')),
    size_bytes           bigint                      not null,
    sha256               varchar(64)                 not null,
    storage_key          varchar(200)                not null,
    uploaded_by_user_id  uuid                        not null,
    created_at           timestamp(6) with time zone not null,
    updated_at           timestamp(6) with time zone not null,
    version              bigint                      not null,
    primary key (id),
    constraint uk_candidate_resumes_storage_key unique (storage_key),
    constraint fk_candidate_resumes_organization foreign key (organization_id) references organizations (id),
    constraint fk_candidate_resumes_candidate foreign key (candidate_id) references candidates (id),
    constraint fk_candidate_resumes_uploaded_by foreign key (uploaded_by_user_id) references users (id),
    constraint ck_candidate_resumes_size check (size_bytes > 0)
);
-- "This candidate's resumes, newest first".
create index idx_candidate_resumes_candidate_created on candidate_resumes (candidate_id, created_at);

-- ---- audit_logs: two new actions --------------------------------------------------------------------
-- The FIRST change to an existing enum since Flyway took over, i.e. exactly the 4.9 bug (Java enum grew, CHECK
-- did not) done properly: drop the constraint and re-create it under the same name with the complete new list.
-- Both statements run in this migration's transaction (PostgreSQL has transactional DDL), so there is no moment
-- in which audit_logs accepts any value.
alter table audit_logs drop constraint audit_logs_action_check;
alter table audit_logs add constraint audit_logs_action_check check (action in (
    'ORGANIZATION_REGISTERED', 'LOGIN_SUCCEEDED', 'LOGIN_FAILED', 'REFRESH_TOKEN_REUSE_DETECTED',
    'EMAIL_VERIFIED', 'PASSWORD_RESET_REQUESTED', 'PASSWORD_RESET_COMPLETED',
    'USER_CREATED', 'USER_UPDATED', 'USER_DISABLED', 'USER_ENABLED',
    'ORGANIZATION_CREATED', 'ORGANIZATION_RENAMED', 'ORGANIZATION_SUSPENDED',
    'ORGANIZATION_ACTIVATED', 'ORGANIZATION_DELETED',
    'CANDIDATE_DELETED', 'RESUME_DOWNLOADED'));
