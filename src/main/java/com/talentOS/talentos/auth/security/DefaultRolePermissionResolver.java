package com.talentOS.talentos.auth.security;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.PlatformRole;
import com.talentOS.talentos.common.security.RolePermissionResolver;
import com.talentOS.talentos.user.entity.UserRole;

/**
 * Combines both role families into one lookup table, built once at startup.
 * Lookup happens on every authenticated request, so it is a plain in-memory map: no DB, no cache needed.
 */
@Component
public class DefaultRolePermissionResolver implements RolePermissionResolver {

    private final Map<String, Set<Permission>> permissionsByRole;

    public DefaultRolePermissionResolver() {
        Stream<Map.Entry<String, Set<Permission>>> tenantRoles = Arrays.stream(UserRole.values())
                .map(role -> Map.entry(role.name(), role.permissions()));
        Stream<Map.Entry<String, Set<Permission>>> platformRoles = Arrays.stream(PlatformRole.values())
                .map(role -> Map.entry(role.name(), role.permissions()));

        // toUnmodifiableMap throws on duplicate keys: a UserRole and PlatformRole with the same
        // name would be ambiguous, so startup fails instead of silently picking one.
        this.permissionsByRole = Stream.concat(tenantRoles, platformRoles)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public Optional<Set<Permission>> permissionsFor(String roleName) {
        return Optional.ofNullable(permissionsByRole.get(roleName));
    }

    /** Exposed for tests/diagnostics: the complete role → permission matrix. */
    public Map<String, Set<Permission>> matrix() {
        return permissionsByRole;
    }
}
