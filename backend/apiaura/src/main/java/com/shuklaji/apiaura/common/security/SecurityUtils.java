package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

/**
 * Convenience helpers for accessing the authenticated principal, active organization tenant,
 * and authorization checks from {@link SecurityContextHolder}.
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<Authentication> getAuthentication() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null
                || !auth.isAuthenticated()
                || auth instanceof AnonymousAuthenticationToken
                || "anonymousUser".equals(auth.getPrincipal())) {
            return Optional.empty();
        }
        return Optional.of(auth);
    }

    public static Optional<UserPrincipal> getCurrentPrincipal() {
        return getAuthentication()
                .map(Authentication::getPrincipal)
                .filter(UserPrincipal.class::isInstance)
                .map(UserPrincipal.class::cast);
    }

    public static UUID getCurrentUserId() {
        return getAuthentication()
                .map(auth -> {
                    if (auth.getPrincipal() instanceof UserPrincipal principal) {
                        return principal.getUserId();
                    }
                    try {
                        return UUID.fromString(auth.getName());
                    } catch (IllegalArgumentException exception) {
                        throw new UnauthorizedException("Invalid authenticated user");
                    }
                })
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }

    public static Optional<UUID> getCurrentOrganizationId() {
        return getCurrentPrincipal()
                .map(UserPrincipal::getOrganizationId);
    }

    public static UUID requireCurrentOrganizationId() {
        return getCurrentOrganizationId()
                .orElseThrow(() -> new ForbiddenException("Active organization context is required"));
    }

    public static Optional<String> getCurrentUserEmail() {
        return getCurrentPrincipal()
                .map(UserPrincipal::getEmail);
    }

    public static boolean hasAuthority(String authority) {
        if (authority == null) {
            return false;
        }
        if (isSuperAdmin()) {
            return true;
        }
        return getAuthentication()
                .map(Authentication::getAuthorities)
                .map(authorities -> authorities.stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(a -> a.equalsIgnoreCase(authority) || "*".equals(a)))
                .orElse(false);
    }

    public static boolean hasRole(String role) {
        if (role == null) {
            return false;
        }
        String roleWithPrefix = role.startsWith("ROLE_") ? role : "ROLE_" + role;
        return getAuthentication()
                .map(Authentication::getAuthorities)
                .map(authorities -> authorities.stream()
                        .map(GrantedAuthority::getAuthority)
                        .anyMatch(a -> a.equalsIgnoreCase(roleWithPrefix) || a.equalsIgnoreCase(role)))
                .orElse(false);
    }

    public static boolean isSuperAdmin() {
        return hasRole("SUPER_ADMIN");
    }

    public static boolean isAdmin() {
        return isSuperAdmin() || hasRole("ADMIN");
    }
}
