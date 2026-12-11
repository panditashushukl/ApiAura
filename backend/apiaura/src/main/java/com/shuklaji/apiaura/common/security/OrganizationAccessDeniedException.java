package com.shuklaji.apiaura.common.security;

import org.springframework.security.access.AccessDeniedException;

/**
 * Thrown when an authenticated user requests access to a tenant organization
 * for which they do not hold an active membership.
 */
public class OrganizationAccessDeniedException extends AccessDeniedException {

    public OrganizationAccessDeniedException(String message) {
        super(message);
    }
}
