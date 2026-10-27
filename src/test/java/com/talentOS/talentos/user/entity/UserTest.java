package com.talentOS.talentos.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.organization.entity.Organization;

class UserTest {

    private final Organization organization = new Organization("Acme", "acme");

    @Test
    void newUserIsActive() {
        User user = new User(organization, "a@acme.com", "A", "B", UserRole.RECRUITER, "{bcrypt}hash");

        assertThat(user.isActive()).isTrue();
        assertThat(user.isActiveOrgAdmin()).isFalse();
    }

    @Test
    void disableAndEnableAreStrictTransitions() {
        User user = new User(organization, "a@acme.com", "A", "B", UserRole.ORG_ADMIN, "{bcrypt}hash");

        user.disable();
        assertThat(user.getStatus()).isEqualTo(UserStatus.DISABLED);
        assertThat(user.isActiveOrgAdmin()).isFalse();
        assertThatThrownBy(user::disable).isInstanceOf(BusinessRuleException.class);

        user.enable();
        assertThat(user.isActiveOrgAdmin()).isTrue();
        assertThatThrownBy(user::enable).isInstanceOf(BusinessRuleException.class);
    }
}
