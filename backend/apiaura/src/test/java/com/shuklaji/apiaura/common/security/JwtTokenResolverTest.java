package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.config.JwtProperties;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenResolverTest {

    private JwtTokenResolver resolver;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("0123456789abcdef0123456789abcdef0123456789abcdef");
        properties.setAccessTokenCookieName("accessToken");
        resolver = new JwtTokenResolver(properties);
    }

    @Test
    void shouldResolveBearerHeaderCaseInsensitively() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "bearer  header-jwt-token ");

        assertThat(resolver.resolveToken(request)).isEqualTo("header-jwt-token");
    }

    @Test
    void shouldPreferBearerHeaderOverAccessTokenCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer header-token");
        request.setCookies(new Cookie("accessToken", "cookie-token"));

        assertThat(resolver.resolveToken(request)).isEqualTo("header-token");
    }

    @Test
    void shouldFallbackToConfiguredHttpOnlyAccessTokenCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie("refreshToken", "should-be-ignored"),
                new Cookie("accessToken", "cookie-jwt-token")
        );

        assertThat(resolver.resolveToken(request)).isEqualTo("cookie-jwt-token");
    }

    @Test
    void shouldIgnoreEmptyAccessTokenCookieAfterLogout() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("accessToken", ""));

        assertThat(resolver.resolveToken(request)).isNull();
    }

    @Test
    void shouldRejectMalformedBearerHeadersAndLiteralNullStrings() {
        MockHttpServletRequest emptyBearer = new MockHttpServletRequest();
        emptyBearer.addHeader(HttpHeaders.AUTHORIZATION, "Bearer   ");

        assertThatThrownBy(() -> resolver.resolveToken(emptyBearer))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.MALFORMED_TOKEN);

        MockHttpServletRequest nullBearer = new MockHttpServletRequest();
        nullBearer.addHeader(HttpHeaders.AUTHORIZATION, "Bearer null");

        assertThatThrownBy(() -> resolver.resolveToken(nullBearer))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.MALFORMED_TOKEN);
    }
}
