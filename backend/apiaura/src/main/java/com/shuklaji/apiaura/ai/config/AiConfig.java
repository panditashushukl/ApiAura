package com.shuklaji.apiaura.ai.config;

import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.common.logging.MdcTaskDecorator;
import lombok.extern.slf4j.Slf4j;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaver;
import org.bsc.langgraph4j.langchain4j.serializer.jackson.LC4jJacksonStateSerializer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;

import javax.sql.DataSource;
import java.util.concurrent.ExecutorService;

/**
 * Spring configuration for LangGraph4j state serialization, PostgreSQL checkpointing,
 * and security/MDC-propagating async execution. LLM routing is handled by
 * {@link com.shuklaji.apiaura.ai.provider.RoutingAuraModelProvider}.
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    @Bean
    public LC4jJacksonStateSerializer<AuraAgentState> auraStateSerializer() {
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
