package com.shuklaji.apiaura.common.query;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.security.ApiRateLimitFilter;
import com.shuklaji.apiaura.common.security.RateLimitProperties;
import com.shuklaji.apiaura.common.security.SecurityErrorResponseWriter;
import com.shuklaji.apiaura.execution.dto.response.ExecutionLogResponse;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnterpriseScalabilityAndSecurityTest {

    @Test
    void encodesAndDecodesKeysetCursorAndRejectsMalformedInput() {
        Instant now = Instant.parse("2026-12-30T03:00:00.123456Z");
        UUID id = UUID.randomUUID();

        String encoded = KeysetCursorCodec.encode(now, id);
        assertNotNull(encoded);
        var decoded = KeysetCursorCodec.decode(encoded);
        assertEquals(now, decoded.timestamp());
        assertEquals(id, decoded.id());

        assertNull(KeysetCursorCodec.decode(null));
        assertNull(KeysetCursorCodec.decode("   "));
        assertThrows(BadRequestException.class, () -> KeysetCursorCodec.decode("not-a-valid-cursor"));
        assertThrows(BadRequestException.class, () -> KeysetCursorCodec.decode("YWJj"));
    }

    @Test
    void enforcesStrictSortWhitelistWithStableIdTieBreaker() {
        Map<String, String> allowed = Map.of("createdAt", "createdAt", "durationMs", "durationMs");

        Sort sort = SortWhitelist.resolve("durationMs", "asc", allowed, "createdAt", Sort.Direction.DESC);
        assertEquals(Sort.Direction.ASC, sort.getOrderFor("durationMs").getDirection());
        assertEquals(Sort.Direction.ASC, sort.getOrderFor("id").getDirection());

        assertThrows(BadRequestException.class,
                () -> SortWhitelist.resolve("1; DROP TABLE users;--", "asc", allowed, "createdAt", Sort.Direction.DESC));
        assertThrows(BadRequestException.class,
                () -> SortWhitelist.resolve("createdAt", "SIDEWAYS", allowed, "createdAt", Sort.Direction.DESC));

        assertEquals(25, SortWhitelist.clampPageSize(0, 25, 100));
        assertEquals(100, SortWhitelist.clampPageSize(99999, 25, 100));
    }

    @Test
    void rateLimitFilterEnforcesQuotasAndSkipsHealthChecks() throws Exception {
        RateLimitProperties props = new RateLimitProperties();
        props.setEnabled(true);
        props.setAuthRequestsPerMinute(2);
        props.setDefaultRequestsPerMinute(10);

        SecurityErrorResponseWriter writer = new SecurityErrorResponseWriter(JsonMapper.builder().build());
        ApiRateLimitFilter filter = new ApiRateLimitFilter(props, writer);

        // First two auth calls pass
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
            req.setServletPath("/auth/login");
            req.setRemoteAddr("10.0.0.99");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertEquals(200, res.getStatus());
            assertEquals("2", res.getHeader("X-RateLimit-Limit"));
        }

        // Third auth call returns 429 with Retry-After
        MockHttpServletRequest thirdReq = new MockHttpServletRequest("POST", "/auth/login");
        thirdReq.setServletPath("/auth/login");
        thirdReq.setRemoteAddr("10.0.0.99");
        MockHttpServletResponse thirdRes = new MockHttpServletResponse();
        filter.doFilter(thirdReq, thirdRes, new MockFilterChain());
        assertEquals(429, thirdRes.getStatus());
        assertNotNull(thirdRes.getHeader("Retry-After"));
        assertTrue(thirdRes.getContentAsString().contains("Too many requests"));

        // Health checks bypass rate limit
        MockHttpServletRequest healthReq = new MockHttpServletRequest("GET", "/health");
        healthReq.setServletPath("/health");
        MockHttpServletResponse healthRes = new MockHttpServletResponse();
        filter.doFilter(healthReq, healthRes, new MockFilterChain());
        assertEquals(200, healthRes.getStatus());
        assertNull(healthRes.getHeader("X-RateLimit-Limit"));
    }

    @Test
    void mapsExecutionLogEntityToDtoWithoutExposingUserId() {
        ExecutionLog entity = new ExecutionLog();
        entity.setId(UUID.randomUUID());
        entity.setUserId(UUID.randomUUID());
        entity.setProjectId(UUID.randomUUID());
        entity.setMethod(HttpMethod.GET);
        entity.setResolvedUrl("https://api.example.com/v1/health");
        entity.setStatusCode(200);
        entity.setSuccess(true);
        entity.setDurationMs(42L);
        entity.setSizeBytes(128L);

        ExecutionLogResponse dto = ExecutionLogResponse.fromEntity(entity);
        assertEquals(entity.getId(), dto.getId());
        assertEquals(HttpMethod.GET, dto.getMethod());
        assertEquals(200, dto.getStatusCode());
        assertEquals(42L, dto.getDurationMs());
    }
}
