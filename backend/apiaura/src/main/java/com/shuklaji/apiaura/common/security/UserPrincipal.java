package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.enums.UserStatus;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable authenticated user principal carrying identity, account status,
 * active tenant organization context, and resolved RBAC roles/permissions.
 */
@Getter
public class UserPrincipal implements UserDetails, CredentialsContainer {

    private final UUID userId;
    private final String email;
    private final String name;
    private final UserStatus status;
    private final UUID organizationId;
    private final Set<String> roles;
    private final Set<String> permissions;
    private final Collection<? extends GrantedAuthority> authorities;
    private String password;

    public UserPrincipal(
            UUID userId,
            String email,
            String name,
            String password,
            UserStatus status,
            UUID organizationId,
            Set<String> roles,
            Set<String> permissions,
            Collection<? extends GrantedAuthority> authorities
    ) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.name = name;
        this.password = password;
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.organizationId = organizationId;
        this.roles = roles == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(roles));
        this.permissions = permissions == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(permissions));
        this.authorities = authorities == null
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(authorities));
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return status != UserStatus.SUSPENDED;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return status == UserStatus.ACTIVE;
    }

    @Override
    public void eraseCredentials() {
        this.password = null;
    }

    @Override
    public String toString() {
        return "UserPrincipal{" +
                "userId=" + userId +
                ", organizationId=" + organizationId +
                ", status=" + status +
                ", roles=" + roles +
                '}';
    }
}
