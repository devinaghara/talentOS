package com.talentOS.talentos.organization.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.talentOS.talentos.common.exception.BusinessRuleException;

/** Pure unit tests of the state machine: no Spring, no database. */
class OrganizationTest {

    private static final Instant NOW = Instant.parse("2026-10-14T10:00:00Z");

    @Test
    void newOrganizationIsActive() {
        assertThat(new Organization("Acme", "acme").getStatus()).isEqualTo(OrganizationStatus.ACTIVE);
    }

    @Test
    void activeCanBeSuspendedAndReactivated() {
        Organization organization = new Organization("Acme", "acme");

        organization.suspend();
        assertThat(organization.getStatus()).isEqualTo(OrganizationStatus.SUSPENDED);

        organization.activate();
        assertThat(organization.getStatus()).isEqualTo(OrganizationStatus.ACTIVE);
    }

    @Test
    void cannotSuspendTwice() {
        Organization organization = new Organization("Acme", "acme");
        organization.suspend();

        assertThatThrownBy(organization::suspend)
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Only an active organization can be suspended");
    }

    @Test
    void cannotActivateAnActiveOrganization() {
        assertThatThrownBy(new Organization("Acme", "acme")::activate)
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Only a suspended organization can be activated");
    }

    @Test
    void deleteIsTerminalAndRecordsTimestamp() {
        Organization organization = new Organization("Acme", "acme");
        organization.suspend();

        organization.markDeleted(NOW);

        assertThat(organization.isDeleted()).isTrue();
        assertThat(organization.getDeletedAt()).isEqualTo(NOW);
        assertThatThrownBy(organization::activate).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> organization.markDeleted(NOW)).isInstanceOf(BusinessRuleException.class);
    }
}
