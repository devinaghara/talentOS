-- TEST-ONLY schema, loaded only by the test profile (spring.flyway.locations in application-test.yml).
-- The production schema never contains it.
--
-- sample_entities backs SampleEntity (src/test), the minimal entity BaseEntityIntegrationTest uses to test
-- BaseEntity's id, auditing and @Version behaviour. Because it lives in the scanned base package, every test
-- context sees it, and Hibernate's schema validation requires its table.
--
-- "R__" = repeatable migration: Flyway runs it after all versioned ones (V1, V2, ...) and again only if this file
-- changes. Test-only objects therefore never take a version number that a real migration might need.
create table if not exists sample_entities (
    id          uuid                        not null,
    name        varchar(255)                not null,
    created_at  timestamp(6) with time zone not null,
    updated_at  timestamp(6) with time zone not null,
    version     bigint                      not null,
    primary key (id)
);
