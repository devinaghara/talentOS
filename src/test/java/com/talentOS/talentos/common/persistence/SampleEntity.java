package com.talentOS.talentos.common.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Test-only entity used to verify BaseEntity behavior. Never part of the production schema. */
@Entity
@Table(name = "sample_entities")
class SampleEntity extends BaseEntity {

    @Column(name = "name", nullable = false)
    private String name;

    /** JPA requires a no-arg constructor; protected so application code cannot create half-built entities. */
    protected SampleEntity() {
    }

    SampleEntity(String name) {
        this.name = name;
    }

    String getName() {
        return name;
    }

    void rename(String name) {
        this.name = name;
    }
}
