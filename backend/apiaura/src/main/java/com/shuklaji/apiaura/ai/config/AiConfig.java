package com.shuklaji.apiaura.ai.config;

import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.common.logging.MdcTaskDecorator;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import lombok.extern.slf4j.Slf4j;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaver;
import org.bsc.langgraph4j.langchain4j.serializer.jackson.LC4jJacksonStateSerializer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutorService;

/**
 * Spring configuration for LangGraph4j state serialization, PostgreSQL checkpointing,
 * isolated Google Gemini clients, and security/MDC-propagating async execution.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    public LC4jJacksonStateSerializer<AuraAgentState> auraStateSerializer() {
        // LC4jJacksonStateSerializer encapsulates its own Jackson 2 ObjectMapper and ChatMessage handlers,
        // keeping Spring Boot 4's primary Jackson 3 (tools.jackson) ObjectMapper completely isolated.
        return new LC4jJacksonStateSerializer<>(AuraAgentState::new);
    }

    @Bean
    public BaseCheckpointSaver auraCheckpointSaver(
            DataSource dataSource,
            LC4jJacksonStateSerializer<AuraAgentState> stateSerializer
    ) {
        try {
            return PostgresSaver.builder()
                    .datasource(dataSource)
                    .stateSerializer(stateSerializer)
                    .createTables(false) // Managed via Flyway V7__ai_langgraph.sql
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize LangGraph4j PostgresSaver", ex);
        }
    }

    @Bean
    public AuraModelProvider auraModelProvider(AiProperties aiProperties) {
        AiProperties.Gemini gemini = aiProperties.getGemini();
        if (gemini == null || !gemini.isConfigured()) {
            log.info("GEMINI_API_KEY is blank; AI assistant will return configuration guidance until configured.");
            return new AuraModelProvider() {
                @Override
                public Optional<ChatModel> chatModel() {
                    return Optional.empty();
                }

                @Override
                public Optional<StreamingChatModel> streamingChatModel() {
                    return Optional.empty();
                }

                @Override
                public String modelName() {
                    return gemini != null ? gemini.getModel() : "gemini-flash-latest";
                }
            };
        }

        Duration timeout = Duration.ofSeconds(aiProperties.getRequestTimeoutSeconds());
        ChatModel syncModel = GoogleAiGeminiChatModel.builder()
                .apiKey(gemini.getApiKey().trim())
                .modelName(gemini.getModel())
                .temperature(gemini.getTemperature())
                .maxOutputTokens(gemini.getMaxOutputTokens())
                .timeout(timeout)
                .build();

        StreamingChatModel streamModel = GoogleAiGeminiStreamingChatModel.builder()
                .apiKey(gemini.getApiKey().trim())
                .modelName(gemini.getModel())
                .temperature(gemini.getTemperature())
                .maxOutputTokens(gemini.getMaxOutputTokens())
                .timeout(timeout)
                .build();

        return new AuraModelProvider() {
            @Override
            public Optional<ChatModel> chatModel() {
                return Optional.of(syncModel);
            }

            @Override
            public Optional<StreamingChatModel> streamingChatModel() {
                return Optional.of(streamModel);
            }

            @Override
            public String modelName() {
                return gemini.getModel();
            }
        };
    }

    @Bean(name = "aiStreamExecutor", destroyMethod = "shutdown")
    public ExecutorService aiStreamExecutor(MdcTaskDecorator mdcTaskDecorator) {
        ThreadPoolTaskExecutor pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(4);
        pool.setMaxPoolSize(16);
        pool.setQueueCapacity(100);
        pool.setThreadNamePrefix("apiaura-ai-");
        pool.setTaskDecorator(mdcTaskDecorator);
        pool.initialize();
        return new DelegatingSecurityContextExecutorService(pool.getThreadPoolExecutor());
    }
}
