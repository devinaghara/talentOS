package com.talentOS.talentos.user.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;

/**
 * Tenant rule: every method used for tenant-facing APIs takes an organizationId.
 * "OrganizationId" in a derived name means organization.id; Hibernate compares the FK column directly (no join).
 */
public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByEmail(String email);

    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Page<User> findAllByOrganizationId(UUID organizationId, Pageable pageable);

    long countByOrganizationIdAndRoleAndStatus(UUID organizationId, UserRole role, UserStatus status);

    /**
     * JOIN FETCH loads the user and its organization in ONE query. Login needs the organization's
     * status, and without the fetch join the lazy association would trigger a second query.
     */
    @Query("select u from User u join fetch u.organization where u.email = :email")
    Optional<User> findByEmailWithOrganization(@Param("email") String email);

    @Query("select u from User u join fetch u.organization where u.id = :id")
    Optional<User> findByIdWithOrganization(@Param("id") UUID id);
}
