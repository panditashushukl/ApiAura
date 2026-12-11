package com.shuklaji.apiaura.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Industry-standard stateless JWT authentication filter.
 * <p>
 * Extracts tokens from {@code Authorization: Bearer} or {@code HttpOnly} cookies, validates cryptographic
 * signatures, claims, revocation state, active user status, and multi-tenant organization membership,
 * populates an immutable {@link SecurityContext} with {@link UserPrincipal}, enriches MDC safely,
 * and delegates authorization decisions to Spring Security's filter chain.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ORGANIZATION_ID_HEADER = "X-Organization-Id";
    public static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".AUTH_ERROR";
    public static final String MDC_USER_ID = "userId";
    public static final String MDC_ORG_ID = "orgId";

    private final JwtTokenResolver tokenResolver;
    private final JwtService jwtService;
    private final CustomUserDetailsService customUserDetailsService;
    private final SecurityErrorResponseWriter errorResponseWriter;
    private final RestAccessDeniedHandler accessDeniedHandler;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication existingAuth = SecurityContextHolder.getContext().getAuthentication();
        if (existingAuth != null
                && !(existingAuth instanceof AnonymousAuthenticationToken)
                && existingAuth.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean addedUserMdc = false;
        boolean addedOrgMdc = false;

        try {
            String token = tokenResolver.resolveToken(request);
            if (token != null) {
                JwtClaimsPayload claims = jwtService.parseAndValidateAccessToken(token);
                UUID headerOrgId = parseOrganizationHeader(request);

                UserPrincipal principal = customUserDetailsService.loadUserPrincipalForJwt(
                        claims.userId(),
                        headerOrgId,
                        claims.organizationId()
                );

                UsernamePasswordAuthenticationToken authentication =
                        UsernamePasswordAuthenticationToken.authenticated(
                                principal,
                                null,
                                principal.getAuthorities()
                        );
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);

                MDC.put(MDC_USER_ID, principal.getUserId().toString());
                addedUserMdc = true;
                if (principal.getOrganizationId() != null) {
                    MDC.put(MDC_ORG_ID, principal.getOrganizationId().toString());
                    addedOrgMdc = true;
                }
            }
        } catch (InvalidOrganizationHeaderException ex) {
            SecurityContextHolder.clearContext();
            errorResponseWriter.writeError(request, response, HttpStatus.BAD_REQUEST, ex.getMessage());
            return;
        } catch (OrganizationAccessDeniedException ex) {
            SecurityContextHolder.clearContext();
            log.warn("Organization boundary check failed for path={}: {}", request.getRequestURI(), ex.getMessage());
            accessDeniedHandler.handle(request, response, ex);
            return;
        } catch (JwtValidationException ex) {
            SecurityContextHolder.clearContext();
            request.setAttribute(AUTH_ERROR_ATTRIBUTE, ex);
            log.debug("JWT authentication rejected for method={} path={} code={}",
                    request.getMethod(), request.getRequestURI(), ex.getErrorCode());
        } catch (Exception ex) {
            SecurityContextHolder.clearContext();
            log.error("Unexpected error while authenticating request path={}", request.getRequestURI(), ex);
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (addedUserMdc) {
                MDC.remove(MDC_USER_ID);
            }
            if (addedOrgMdc) {
                MDC.remove(MDC_ORG_ID);
            }
        }
    }

    private UUID parseOrganizationHeader(HttpServletRequest request) {
        String rawOrgId = request.getHeader(ORGANIZATION_ID_HEADER);
        if (!StringUtils.hasText(rawOrgId)) {
            return null;
        }
        try {
            return UUID.fromString(rawOrgId.trim());
        } catch (IllegalArgumentException ex) {
            throw new InvalidOrganizationHeaderException(
                    "Invalid " + ORGANIZATION_ID_HEADER + " header: expected a valid UUID"
            );
        }
    }

    private static final class InvalidOrganizationHeaderException extends RuntimeException {
        private InvalidOrganizationHeaderException(String message) {
            super(message);
        }
    }
}
