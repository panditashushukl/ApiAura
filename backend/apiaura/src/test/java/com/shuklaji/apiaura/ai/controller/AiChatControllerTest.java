package com.shuklaji.apiaura.ai.controller;

import com.shuklaji.apiaura.ai.dto.response.AiChatTurnResponse;
import com.shuklaji.apiaura.ai.dto.response.AiMessageResponse;
import com.shuklaji.apiaura.ai.dto.response.AiSessionResponse;
import com.shuklaji.apiaura.ai.dto.response.AiStreamEvent;
import com.shuklaji.apiaura.ai.enums.AiMessageRole;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.ai.service.AiOrchestrationService;
import com.shuklaji.apiaura.ai.service.AiSessionService;
import com.shuklaji.apiaura.common.config.CorsConfig;
import com.shuklaji.apiaura.common.config.SecurityConfig;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.GlobalExceptionHandler;
import com.shuklaji.apiaura.common.security.CustomUserDetailsService;
import com.shuklaji.apiaura.common.security.JwtAuthenticationFilter;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.common.security.JwtTokenResolver;
import com.shuklaji.apiaura.common.security.RestAccessDeniedHandler;
import com.shuklaji.apiaura.common.security.RestAuthenticationEntryPoint;
import com.shuklaji.apiaura.common.security.SecurityErrorResponseWriter;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = AiChatControllerTest.TestConfig.class)
@TestPropertySource(properties = {
        "security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "security.jwt.access-token-expiration=900000",
        "security.jwt.refresh-token-expiration=604800000",
        "security.jwt.issuer=apiaura",
        "security.jwt.audience=apiaura-api",
        "security.jwt.clock-skew-seconds=30",
        "security.cors.allowed-origins=http://localhost:4200"
})
class AiChatControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private AiSessionService aiSessionService;

    @MockitoBean
    private AiOrchestrationService aiOrchestrationService;

    private MockMvc mockMvc;
    private UUID userId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                userId,
                "Dev User",
                "dev@apiaura.local",
                "hash",
                UserStatus.ACTIVE,
                null,
                Set.of("GUEST"),
                Set.of("api:read"),
                List.of(new SimpleGrantedAuthority("ROLE_GUEST"))
        );

        when(customUserDetailsService.loadUserPrincipalForJwt(eq(userId), any(), any())).thenReturn(principal);
        accessToken = jwtService.generateAccessToken(userId, null);
    }

    @Test
    void rejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/ai/projects/" + UUID.randomUUID() + "/sessions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsSessionAndProcessesSyncMessageUsingHttpOnlyCookie() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        AiSessionResponse sessionResponse = AiSessionResponse.builder()
                .id(sessionId)
                .projectId(projectId)
                .title("API Helper")
                .status(AiSessionStatus.ACTIVE)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .messages(List.of())
                .actions(List.of())
                .build();
        when(aiSessionService.createSession(eq(projectId), eq(userId), any())).thenReturn(sessionResponse);

        mockMvc.perform(post("/ai/projects/" + projectId + "/sessions")
                        .cookie(new Cookie("accessToken", accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"API Helper\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(sessionId.toString()));

        AiChatTurnResponse turnResponse = AiChatTurnResponse.builder()
                .sessionStatus(AiSessionStatus.ACTIVE)
                .assistantMessage(AiMessageResponse.builder()
                        .id(UUID.randomUUID())
                        .sessionId(sessionId)
                        .role(AiMessageRole.ASSISTANT)
                        .content("Here are your APIs")
                        .createdAt(Instant.now())
                        .build())
                .actions(List.of())
                .awaitingConfirmation(false)
                .build();
        when(aiOrchestrationService.sendMessage(eq(sessionId), eq(userId), any())).thenReturn(turnResponse);

        mockMvc.perform(post("/ai/sessions/" + sessionId + "/messages")
                        .cookie(new Cookie("accessToken", accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"List my APIs\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assistantMessage.content").value("Here are your APIs"));
    }

    @Test
    void streamsSseErrorEventsAndHandlesPreStreamExceptionsWithoutMessageConverterFailure() throws Exception {
        UUID sessionId = UUID.randomUUID();
        when(aiOrchestrationService.streamMessage(eq(sessionId), eq(userId), any())).thenAnswer(invocation -> {
            SseEmitter emitter = new SseEmitter(5_000L);
            emitter.send(SseEmitter.event()
                    .name("error")
                    .data(AiStreamEvent.builder().type("ERROR").error("Simulated SSE failure").build(),
                            MediaType.APPLICATION_JSON));
            emitter.complete();
            return emitter;
        });

        MvcResult asyncResult = mockMvc.perform(post("/ai/sessions/" + sessionId + "/messages/stream")
                        .cookie(new Cookie("accessToken", accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        MvcResult completed = mockMvc.perform(asyncDispatch(asyncResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();

        String body = completed.getResponse().getContentAsString();
        assertTrue(body.contains("event:error"));
        assertTrue(body.contains("Simulated SSE failure"));

        // Pre-stream validation / business errors must serialize cleanly as JSON ErrorResponse
        when(aiOrchestrationService.streamMessage(eq(sessionId), eq(userId), any()))
                .thenThrow(new BadRequestException("Session has pending actions awaiting approval"));

        mockMvc.perform(post("/ai/sessions/" + sessionId + "/messages/stream")
                        .cookie(new Cookie("accessToken", accessToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello again\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Session has pending actions awaiting approval"));

        // Even if an unexpected runtime error hits GlobalExceptionHandler with Accept: text/event-stream,
        // it must not throw HttpMessageNotWritableException.
        when(aiOrchestrationService.streamMessage(eq(sessionId), eq(userId), any()))
                .thenThrow(new IllegalStateException("Unexpected pre-stream failure"));

        mockMvc.perform(post("/ai/sessions/" + sessionId + "/messages/stream")
                        .cookie(new Cookie("accessToken", accessToken))
                        .accept(MediaType.TEXT_EVENT_STREAM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello accept\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }

    @Configuration
    @EnableWebMvc
    @Import({
            SecurityConfig.class,
            CorsConfig.class,
            JwtService.class,
            JwtTokenResolver.class,
            JwtAuthenticationFilter.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class,
            SecurityErrorResponseWriter.class,
            GlobalExceptionHandler.class,
            AiChatController.class
    })
    static class TestConfig {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }
}
