package com.shuklaji.apiaura.ai.service;

import com.shuklaji.apiaura.ai.config.AuraModelProvider;
import com.shuklaji.apiaura.ai.dto.request.ConfirmAiActionRequest;
import com.shuklaji.apiaura.ai.dto.request.CreateAiSessionRequest;
import com.shuklaji.apiaura.ai.dto.request.SendAiMessageRequest;
import com.shuklaji.apiaura.ai.dto.response.AiChatTurnResponse;
import com.shuklaji.apiaura.ai.dto.response.AiSessionResponse;
import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.project.repository.ProjectRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessageType;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AiLangGraphIntegrationTest {

    @Autowired
    private AiSessionService aiSessionService;

    @Autowired
    private AiOrchestrationService aiOrchestrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private FolderRepository folderRepository;

    @Autowired
    private EnvironmentRepository environmentRepository;

    @Autowired
    private ApiEndpointRepository apiEndpointRepository;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuraModelProvider modelProvider;

    private ChatModel mockChatModel;
    private User testUser;
    private Project testProject;
    private Folder testFolder;

    @BeforeEach
    void setUp() {
        mockChatModel = mock(ChatModel.class);
        when(modelProvider.chatModel()).thenReturn(Optional.of(mockChatModel));
        when(modelProvider.streamingChatModel()).thenReturn(Optional.empty());
        when(modelProvider.modelName()).thenReturn("gemini-test-model");

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User();
        user.setName("AI Tester");
        user.setEmail("ai-tester-" + suffix + "@apiaura.local");
        user.setPasswordHash("hashed");
        user.setStatus(UserStatus.ACTIVE);
        testUser = userRepository.save(user);

        Project project = new Project();
        project.setName("AI Test Project " + suffix);
        project.setBaseUrl("https://api.example.com");
        project.setCreatedBy(testUser);
        testProject = projectRepository.save(project);

        ProjectMember owner = new ProjectMember();
        owner.setProject(testProject);
        owner.setUser(testUser);
        owner.setRole(ProjectMemberRole.OWNER);
        projectMemberRepository.save(owner);

        Folder folder = new Folder();
        folder.setProject(testProject);
        folder.setName("Users");
        testFolder = folderRepository.save(folder);

        Environment env = new Environment();
        env.setProject(testProject);
        env.setName("Production");
        env.setDefault(true);
        env.setVariables(Map.of(
                "baseUrl", "https://api.example.com",
                "apiSecretToken", "super-secret-value-123"
        ));
        environmentRepository.save(env);
    }

    @AfterEach
    void tearDown() {
        if (testProject != null && testProject.getId() != null) {
            projectRepository.deleteById(testProject.getId());
        }
        if (testUser != null && testUser.getId() != null) {
            userRepository.deleteById(testUser.getId());
        }
    }

    @Test
    void executesLowRiskInspectToolWithSecretRedaction() {
        ToolExecutionRequest inspectReq = ToolExecutionRequest.builder()
                .id("call-1")
                .name("list_environments")
                .arguments("{}")
                .build();

        when(mockChatModel.chat(any(ChatRequest.class)))
                .thenReturn(ChatResponse.builder()
                        .aiMessage(AiMessage.from(inspectReq))
                        .tokenUsage(new TokenUsage(10, 5, 15))
                        .build())
                .thenAnswer(invocation -> {
                    ChatRequest req = invocation.getArgument(0);
                    String toolOutput = req.messages().stream()
                            .filter(m -> m.type() == ChatMessageType.TOOL_EXECUTION_RESULT)
                            .map(m -> ((ToolExecutionResultMessage) m).text())
                            .findFirst()
                            .orElse("");
                    assertTrue(toolOutput.contains("apiSecretToken"));
                    assertFalse(toolOutput.contains("super-secret-value-123"));
                    assertTrue(toolOutput.contains("***REDACTED***"));

                    return ChatResponse.builder()
                            .aiMessage(AiMessage.from("Found Production environment with baseUrl and redacted apiSecretToken."))
                            .tokenUsage(new TokenUsage(20, 10, 30))
                            .build();
                });

        AiSessionResponse session = aiSessionService.createSession(
                testProject.getId(), testUser.getId(), new CreateAiSessionRequest()
        );

        SendAiMessageRequest msgReq = new SendAiMessageRequest();
        msgReq.setMessage("What environments exist in this project?");

        AiChatTurnResponse turn = aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), msgReq);

        assertFalse(turn.isAwaitingConfirmation());
        assertEquals(AiSessionStatus.ACTIVE, turn.getSessionStatus());
        assertTrue(turn.getAssistantMessage().getContent().contains("Production"));
        assertEquals(1, turn.getActions().size());
        assertEquals(AiActionRisk.LOW, turn.getActions().get(0).getRiskLevel());
        assertEquals(AiActionStatus.SUCCESS, turn.getActions().get(0).getStatus());
    }

    @Test
    void pausesMediumRiskToolAtPostgresCheckpointAndExecutesOnConfirmWithEdits() {
        ToolExecutionRequest createApiReq = ToolExecutionRequest.builder()
                .id("call-create-api")
                .name("create_api_endpoint")
                .arguments("""
                        {
                          "folderId": "%s",
                          "name": "List Users",
                          "method": "GET",
                          "url": "/v1/users"
                        }
                        """.formatted(testFolder.getId()))
                .build();

        when(mockChatModel.chat(any(ChatRequest.class)))
                .thenReturn(ChatResponse.builder()
                        .aiMessage(AiMessage.from(createApiReq))
                        .tokenUsage(new TokenUsage(12, 8, 20))
                        .build())
                .thenAnswer(invocation -> {
                    ChatRequest req = invocation.getArgument(0);
                    String toolOutput = req.messages().stream()
                            .filter(m -> m.type() == ChatMessageType.TOOL_EXECUTION_RESULT)
                            .map(m -> ((ToolExecutionResultMessage) m).text())
                            .reduce((a, b) -> b)
                            .orElse("");
                    assertTrue(toolOutput.contains("List Active Users"), "Actual toolOutput: " + toolOutput);
                    return ChatResponse.builder()
                            .aiMessage(AiMessage.from("Created the 'List Active Users' endpoint in folder Users."))
                            .tokenUsage(new TokenUsage(25, 10, 35))
                            .build();
                });

        AiSessionResponse session = aiSessionService.createSession(
                testProject.getId(), testUser.getId(), new CreateAiSessionRequest()
        );

        SendAiMessageRequest msgReq = new SendAiMessageRequest();
        msgReq.setMessage("Create a GET endpoint to list users");

        AiChatTurnResponse pausedTurn = aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), msgReq);

        assertTrue(pausedTurn.isAwaitingConfirmation());
        assertEquals(AiSessionStatus.PAUSED_FOR_APPROVAL, pausedTurn.getSessionStatus());
        assertEquals(1, pausedTurn.getActions().size());
        assertEquals(AiActionRisk.MEDIUM, pausedTurn.getActions().get(0).getRiskLevel());
        assertEquals(AiActionStatus.PENDING, pausedTurn.getActions().get(0).getStatus());
        assertTrue(apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(testFolder.getId()).isEmpty());

        // Sending a new message while an action is PENDING is blocked
        SendAiMessageRequest blockedReq = new SendAiMessageRequest();
        blockedReq.setMessage("Do something else");
        assertThrows(BadRequestException.class,
                () -> aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), blockedReq));

        // Confirm with edited payload and verify PostgresSaver checkpoint resume + DB creation
        UUID actionId = pausedTurn.getActions().get(0).getId();
        ConfirmAiActionRequest confirmReq = new ConfirmAiActionRequest();
        confirmReq.setEditedPayload(Map.of("name", "List Active Users"));

        AiChatTurnResponse resumedTurn = aiOrchestrationService.confirmAction(actionId, testUser.getId(), confirmReq);

        assertFalse(resumedTurn.isAwaitingConfirmation());
        assertEquals(AiSessionStatus.ACTIVE, resumedTurn.getSessionStatus());
        assertTrue(resumedTurn.getAssistantMessage().getContent().contains("List Active Users"));

        List<ApiEndpoint> savedApis = apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(testFolder.getId());
        assertEquals(1, savedApis.size());
        assertEquals("List Active Users", savedApis.get(0).getName());
        assertEquals("/v1/users", savedApis.get(0).getUrl());
        assertNotNull(savedApis.get(0).getId());
    }

    @Test
    void handlesHumanRejectionGracefullyWhenResumingCheckpoint() {
        ToolExecutionRequest execHttpReq = ToolExecutionRequest.builder()
                .id("call-exec")
                .name("execute_adhoc_http")
                .arguments("""
                        {
                          "method": "POST",
                          "url": "https://api.example.com/danger"
                        }
                        """)
                .build();

        when(mockChatModel.chat(any(ChatRequest.class)))
                .thenReturn(ChatResponse.builder()
                        .aiMessage(AiMessage.from(execHttpReq))
                        .build())
                .thenAnswer(invocation -> {
                    ChatRequest req = invocation.getArgument(0);
                    String toolOutput = req.messages().stream()
                            .filter(m -> m.type() == ChatMessageType.TOOL_EXECUTION_RESULT)
                            .map(m -> ((ToolExecutionResultMessage) m).text())
                            .reduce((a, b) -> b)
                            .orElse("");
                    assertTrue(toolOutput.contains("rejected"));
                    return ChatResponse.builder()
                            .aiMessage(AiMessage.from("Understood, I did not send the POST request."))
                            .build();
                });

        AiSessionResponse session = aiSessionService.createSession(
                testProject.getId(), testUser.getId(), new CreateAiSessionRequest()
        );

        SendAiMessageRequest msgReq = new SendAiMessageRequest();
        msgReq.setMessage("Send POST to https://api.example.com/danger");

        AiChatTurnResponse pausedTurn = aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), msgReq);
        assertTrue(pausedTurn.isAwaitingConfirmation());
        assertEquals(AiActionRisk.HIGH, pausedTurn.getActions().get(0).getRiskLevel());

        UUID actionId = pausedTurn.getActions().get(0).getId();
        ConfirmAiActionRequest rejectReq = new ConfirmAiActionRequest();
        rejectReq.setReason("Do not hit prod endpoint");

        AiChatTurnResponse rejectedTurn = aiOrchestrationService.rejectAction(actionId, testUser.getId(), rejectReq);
        assertFalse(rejectedTurn.isAwaitingConfirmation());
        assertEquals(AiSessionStatus.ACTIVE, rejectedTurn.getSessionStatus());
        assertTrue(rejectedTurn.getAssistantMessage().getContent().contains("did not send"));
        assertEquals(AiActionStatus.REJECTED,
                aiSessionService.listSessionActions(session.getId(), testUser.getId()).get(0).getStatus());
    }

    @Test
    void allowsIdenticalConsecutiveUserPromptsInSameSessionWithoutEndingInModelTurn() {
        when(modelProvider.chatModel()).thenReturn(Optional.empty()).thenReturn(Optional.of(mockChatModel));
        when(mockChatModel.chat(any(ChatRequest.class))).thenAnswer(invocation -> {
            ChatRequest req = invocation.getArgument(0);
            List<dev.langchain4j.data.message.ChatMessage> msgs = req.messages();
            assertFalse(msgs.isEmpty());
            assertEquals(ChatMessageType.USER, msgs.get(msgs.size() - 1).type(),
                    "Final message sent to Gemini must be a USER turn");
            return ChatResponse.builder()
                    .aiMessage(AiMessage.from("Live Gemini answer after key configured."))
                    .tokenUsage(new TokenUsage(12, 6, 18))
                    .build();
        });

        AiSessionResponse session = aiSessionService.createSession(
                testProject.getId(), testUser.getId(), new CreateAiSessionRequest()
        );

        SendAiMessageRequest firstReq = new SendAiMessageRequest();
        firstReq.setMessage("hi");
        AiChatTurnResponse firstTurn = aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), firstReq);
        assertTrue(firstTurn.getAssistantMessage().getContent().contains("GEMINI_API_KEY"));

        // Re-sending the exact same prompt "hi" after Gemini is enabled must append the new UserMessage
        SendAiMessageRequest repeatReq = new SendAiMessageRequest();
        repeatReq.setMessage("hi");
        AiChatTurnResponse secondTurn = aiOrchestrationService.sendMessage(session.getId(), testUser.getId(), repeatReq);
        assertEquals("Live Gemini answer after key configured.", secondTurn.getAssistantMessage().getContent());
    }

    @Test
    void streamsTokensAndCompletesCleanlyWhenStreamingModelErrors() throws Exception {
        StreamingChatModel mockStreamingModel = mock(StreamingChatModel.class);
        when(modelProvider.streamingChatModel()).thenReturn(Optional.of(mockStreamingModel));

        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onPartialResponse("Streamed ");
            handler.onPartialResponse("response.");
            handler.onCompleteResponse(ChatResponse.builder()
                    .aiMessage(AiMessage.from("Streamed response."))
                    .tokenUsage(new TokenUsage(8, 4, 12))
                    .build());
            return null;
        }).doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onError(new RuntimeException("{\"error\":{\"code\":400,\"message\":\"Simulated Gemini error\"}}"));
            return null;
        }).when(mockStreamingModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

        AiSessionResponse session = aiSessionService.createSession(
                testProject.getId(), testUser.getId(), new CreateAiSessionRequest()
        );

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        Cookie authCookie = new Cookie("accessToken", jwtService.generateAccessToken(testUser.getId(), null));

        MvcResult firstAsync = mockMvc.perform(post("/ai/sessions/" + session.getId() + "/messages/stream")
                        .cookie(authCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello stream\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        firstAsync.getAsyncResult(10_000L);

        MvcResult firstCompleted = mockMvc.perform(asyncDispatch(firstAsync))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();
        String firstBody = firstCompleted.getResponse().getContentAsString();
        assertTrue(firstBody.contains("event:token"));
        assertTrue(firstBody.contains("event:turn_complete"));
        assertTrue(firstBody.contains("Streamed response."));

        // Second stream simulates Gemini error: SSE must emit clean ERROR event and close cleanly without HttpMessageNotWritableException
        MvcResult secondAsync = mockMvc.perform(post("/ai/sessions/" + session.getId() + "/messages/stream")
                        .cookie(authCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hello stream\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        secondAsync.getAsyncResult(10_000L);

        MvcResult secondCompleted = mockMvc.perform(asyncDispatch(secondAsync))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();
        String secondBody = secondCompleted.getResponse().getContentAsString();
        assertTrue(secondBody.contains("event:error"), "Actual SSE body: " + secondBody);
        assertTrue(secondBody.contains("Simulated Gemini error"), "Actual SSE body: " + secondBody);
    }
}
