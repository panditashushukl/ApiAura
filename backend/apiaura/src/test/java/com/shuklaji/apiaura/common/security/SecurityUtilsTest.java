package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityUtilsTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldExtractPrincipalOrgAndAuthoritiesWhenAuthenticated() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                userId,
                "admin@apiaura.com",
                "Admin",
                null,
                UserStatus.ACTIVE,
                orgId,
                Set.of("ADMIN"),
                Set.of("users:read"),
                Set.of(
                        new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("ADMIN"),
                        new SimpleGrantedAuthority("users:read")
                )
        );
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities())
        );

        assertThat(SecurityUtils.getCurrentUserId()).isEqualTo(userId);
        assertThat(SecurityUtils.getCurrentOrganizationId()).contains(orgId);
        assertThat(SecurityUtils.requireCurrentOrganizationId()).isEqualTo(orgId);
        assertThat(SecurityUtils.getCurrentUserEmail()).contains("admin@apiaura.com");
        assertThat(SecurityUtils.isAdmin()).isTrue();
        assertThat(SecurityUtils.isSuperAdmin()).isFalse();
        assertThat(SecurityUtils.hasAuthority("users:read")).isTrue();
        assertThat(SecurityUtils.hasAuthority("users:delete")).isFalse();
    }

    @Test
    void shouldThrowUnauthorizedWhenAnonymousOrUnauthenticated() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")))
        );

        assertThat(SecurityUtils.getAuthentication()).isEmpty();
        assertThatThrownBy(SecurityUtils::getCurrentUserId)
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void shouldThrowForbiddenWhenOrganizationContextMissing() {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                userId,
                "user@apiaura.com",
                "User",
                null,
                UserStatus.ACTIVE,
                null,
                Set.of(),
                Set.of(),
                Set.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities())
        );

        assertThat(SecurityUtils.getCurrentOrganizationId()).isEmpty();
        assertThatThrownBy(SecurityUtils::requireCurrentOrganizationId)
                .isInstanceOf(ForbiddenException.class);
    }
}
